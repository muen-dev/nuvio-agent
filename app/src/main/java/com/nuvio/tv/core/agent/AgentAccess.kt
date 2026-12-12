package com.nuvio.tv.core.agent

import android.content.Context
import com.nuvio.tv.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the agent API is on for this TV, and the key it accepts. */
data class AgentAccessState(val enabled: Boolean, val key: String) {
    override fun toString(): String = "AgentAccessState(enabled=$enabled, key=<redacted>)"
}

/**
 * This TV's switch and key for the agent API.
 *
 * Every TV makes its own random key the first time the API is turned on, so a shared APK never
 * carries a key that opens somebody else's TV. Kept in its own file, outside the profile stores,
 * because those can sync to a Nuvio account and this must not leave the TV.
 */
@Singleton
class AgentAccess @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.getSharedPreferences("agent_access", Context.MODE_PRIVATE)
    private val _state: MutableStateFlow<AgentAccessState>
    val state: StateFlow<AgentAccessState> get() = _state.asStateFlow()

    init {
        // A build with its own AGENT_API_TOKEN was made to have the API on; every other build starts off.
        val enabled = store.getBoolean(ENABLED, BuildConfig.AGENT_API_TOKEN.isNotBlank())
        _state = MutableStateFlow(AgentAccessState(enabled, savedKey(createIfMissing = enabled)))
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        store.edit().putBoolean(ENABLED, enabled).apply()
        _state.value = AgentAccessState(enabled, savedKey(createIfMissing = enabled))
    }

    /** Replaces the key: everything paired with the old one is locked out at once. */
    @Synchronized
    fun newKey() {
        val key = AgentKeys.generate()
        store.edit().putString(KEY, key).apply()
        _state.value = _state.value.copy(key = key)
    }

    fun accepts(provided: String): Boolean {
        val current = _state.value
        if (!current.enabled) return false
        return AgentKeys.matches(provided, current.key) || AgentKeys.same(provided, BuildConfig.AGENT_API_TOKEN)
    }

    private fun savedKey(createIfMissing: Boolean): String {
        store.getString(KEY, null)?.takeIf { it.isNotBlank() }?.let { return it }
        if (!createIfMissing) return ""
        return AgentKeys.generate().also { store.edit().putString(KEY, it).apply() }
    }

    private companion object {
        const val ENABLED = "enabled"
        const val KEY = "key"
    }
}

internal object AgentKeys {
    /** No 0/O or 1/I/L: people may have to read it off the TV. */
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private const val LENGTH = 20
    private const val GROUP = 4

    /** 20 random characters, about 99 bits, in groups of four: too many to guess over a network. */
    fun generate(random: SecureRandom = SecureRandom()): String =
        (1..LENGTH).map { ALPHABET[random.nextInt(ALPHABET.length)] }
            .chunked(GROUP).joinToString("-") { it.joinToString("") }

    /** Typed keys may come without dashes or in lower case. */
    fun matches(provided: String, key: String): Boolean = same(plain(provided), plain(key))

    /** Constant time, and never true for a blank key. */
    fun same(provided: String, key: String): Boolean =
        key.isNotBlank() && provided.isNotBlank() && MessageDigest.isEqual(provided.toByteArray(), key.toByteArray())

    private fun plain(key: String) = key.filter { it.isLetterOrDigit() }.uppercase()
}
