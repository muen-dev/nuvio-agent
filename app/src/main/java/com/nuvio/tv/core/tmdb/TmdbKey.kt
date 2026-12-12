package com.nuvio.tv.core.tmdb

import android.content.Context
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.remote.api.TmdbApi
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The TMDB key in use: the one added on this TV, else the one the app was built with (if any).
 * Kept outside the profile stores because those can sync to a Nuvio account.
 */
object TmdbKey {
    private val own = MutableStateFlow("")

    /** The key added on this TV; blank when there is none. */
    val added: StateFlow<String> = own.asStateFlow()

    val current: String get() = own.value.ifBlank { BuildConfig.TMDB_API_KEY }
    val isBuiltIn: Boolean get() = own.value.isBlank() && BuildConfig.TMDB_API_KEY.isNotBlank()

    /** Call before anything can ask TMDB for something. */
    fun load(context: Context) {
        own.value = prefs(context).getString(KEY, null).orEmpty()
    }

    internal fun store(context: Context, key: String) {
        prefs(context).edit().putString(KEY, key).apply()
        own.value = key
    }

    private fun prefs(context: Context) = context.getSharedPreferences("tmdb_key", Context.MODE_PRIVATE)
    private const val KEY = "key"
}

enum class TmdbKeyResult { SAVED, REJECTED, READ_TOKEN, UNREACHABLE }

/** Checks a TMDB key with TMDB before saving it, for Settings and the agent API alike. */
@Singleton
class TmdbKeyManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tmdbApi: TmdbApi,
    private val settings: TmdbSettingsDataStore
) {
    suspend fun save(raw: String): TmdbKeyResult {
        val key = raw.trim()
        val result = check(key, tmdbApi)
        if (result == TmdbKeyResult.SAVED) {
            TmdbKey.store(context, key)
            settings.setEnabled(true)
        }
        return result
    }

    fun remove() = TmdbKey.store(context, "")

    internal companion object {
        private val API_KEY = Regex("[0-9a-fA-F]{32}")

        suspend fun check(key: String, api: TmdbApi): TmdbKeyResult {
            // TMDB shows two credentials side by side; the long one doesn't work as an API key.
            if (key.startsWith("eyJ")) return TmdbKeyResult.READ_TOKEN
            if (!API_KEY.matches(key)) return TmdbKeyResult.REJECTED
            return try {
                val response = api.getConfiguration(key)
                when {
                    response.isSuccessful -> TmdbKeyResult.SAVED
                    response.code() == 401 || response.code() == 403 -> TmdbKeyResult.REJECTED
                    else -> TmdbKeyResult.UNREACHABLE
                }
            } catch (_: IOException) {
                TmdbKeyResult.UNREACHABLE
            }
        }
    }
}
