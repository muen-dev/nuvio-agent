package com.nuvio.tv.core.network

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeoutReportingCallFactoryTest {

    /** Whether the failure Coil would see belongs to a cancelled call (which it ignores). */
    private fun failureSeenAsCancelled(factory: Call.Factory, cancel: Boolean = false): Boolean? =
        // Accepts the connection and never answers, like a hung picture host.
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            var cancelled: Boolean? = null
            val done = CountDownLatch(1)
            val call = factory.newCall(Request.Builder().url("http://127.0.0.1:${server.localPort}/a.png").build())
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    cancelled = call.isCanceled()
                    done.countDown()
                }

                override fun onResponse(call: Call, response: Response) = response.close()
            })
            if (cancel) call.cancel()
            assertTrue(done.await(10, TimeUnit.SECONDS))
            cancelled
        }

    private val client = OkHttpClient.Builder().callTimeout(300, TimeUnit.MILLISECONDS).build()

    @Test
    fun `a hung host is reported as a failure, not a cancel`() {
        assertEquals("OkHttp's own behaviour, the reason for the wrapper", true, failureSeenAsCancelled(client))
        assertEquals(false, failureSeenAsCancelled(TimeoutReportingCallFactory(client)))
    }

    @Test
    fun `a real cancel stays a cancel`() {
        assertEquals(true, failureSeenAsCancelled(TimeoutReportingCallFactory(client), cancel = true))
    }
}
