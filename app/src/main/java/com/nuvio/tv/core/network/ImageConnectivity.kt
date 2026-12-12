package com.nuvio.tv.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.ConnectivityChecker
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.Call
import java.io.IOException
import okhttp3.Response
import okhttp3.Request
import okhttp3.Callback
import okhttp3.OkHttpClient

/**
 * Coil's default checker only looks at [NetworkCapabilities.NET_CAPABILITY_INTERNET] on the
 * active network. A DNS VPN is that network and omits the capability, so Coil sends
 * `only-if-cached` and OkHttp answers HTTP 504. Treat a VPN transport as online. No active
 * network stays offline so a miss still fails locally instead of occupying the image dispatcher.
 */
internal fun imageNetworkIsOnline(
    activeNetworkPresent: Boolean,
    capabilitiesPresent: Boolean,
    hasInternet: Boolean,
    isVpn: Boolean,
): Boolean {
    if (!activeNetworkPresent || !capabilitiesPresent) return false
    return hasInternet || isVpn
}

@OptIn(ExperimentalCoilApi::class)
internal fun imageConnectivityChecker(context: Context): ConnectivityChecker {
    val manager = context.getSystemService(ConnectivityManager::class.java)
        ?: return ConnectivityChecker.ONLINE
    return ConnectivityChecker {
        runCatching { manager.imageNetworkIsOnline() }.getOrDefault(true)
    }
}

@OptIn(ExperimentalCoilApi::class)
internal fun imageNetworkFetcherFactory(
    callFactory: () -> Call.Factory = ::OkHttpClient,
    cacheStrategy: () -> CacheStrategy = { CacheStrategy.DEFAULT },
) = OkHttpNetworkFetcherFactory(
    callFactory = { TimeoutReportingCallFactory(callFactory()) },
    cacheStrategy = cacheStrategy,
    connectivityChecker = ::imageConnectivityChecker,
)

private fun ConnectivityManager.imageNetworkIsOnline(): Boolean {
    val network = activeNetwork
    val capabilities = network?.let { getNetworkCapabilities(it) }
    return imageNetworkIsOnline(
        activeNetworkPresent = network != null,
        capabilitiesPresent = capabilities != null,
        hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
        isVpn = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
    )
}

/**
 * Passes on time-outs that Coil 3.3 drops. When a call runs out its callTimeout, OkHttp cancels it
 * and then reports the failure; Coil ignores failures of cancelled calls, so the picture would load
 * forever: no error, no retry, no fallback. A real cancel by Coil still goes through as one.
 */
internal class TimeoutReportingCallFactory(private val delegate: Call.Factory) : Call.Factory {
    override fun newCall(request: Request): Call = ReportingCall(delegate.newCall(request))

    private class ReportingCall(private val call: Call) : Call by call {
        @Volatile
        private var cancelledByCaller = false

        override fun cancel() {
            cancelledByCaller = true
            call.cancel()
        }

        override fun isCanceled(): Boolean = cancelledByCaller

        override fun clone(): Call = ReportingCall(call.clone())

        override fun enqueue(responseCallback: Callback) = call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) =
                responseCallback.onFailure(this@ReportingCall, e)

            override fun onResponse(call: Call, response: Response) =
                responseCallback.onResponse(this@ReportingCall, response)
        })
    }
}
