package com.example.mobile.network

import com.example.mobile.model.UserResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class Session(
    val token: String,
    val user: UserResponse,
    val expiresAtMillis: Long? = null
)

/**
 * In-memory holder of the authenticated session. The bearer token is intentionally not
 * persisted: it lives 15 minutes on the backend and is proactively rotated while active.
 */
class SessionStore {
    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _expired = MutableStateFlow(false)
    /** True when the session ended because the server rejected the token. */
    val expired: StateFlow<Boolean> = _expired.asStateFlow()

    val token: String? get() = _session.value?.token

    fun start(session: Session) {
        _expired.value = false
        _session.value = session
    }

    fun updateUser(user: UserResponse) {
        val current = _session.value ?: return
        _session.value = current.copy(user = user)
    }

    fun isExpiringSoon(
        thresholdMillis: Long = DEFAULT_REFRESH_THRESHOLD_MILLIS,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val expiresAt = _session.value?.expiresAtMillis ?: return false
        val remaining = expiresAt - nowMillis
        return remaining in 1..thresholdMillis
    }

    fun end(expired: Boolean = false) {
        _expired.value = expired
        _session.value = null
    }

    fun acknowledgeExpiration() {
        _expired.value = false
    }

    companion object {
        const val DEFAULT_REFRESH_THRESHOLD_MILLIS = 180_000L

        fun parseIso8601Millis(value: String?): Long? {
            if (value.isNullOrBlank()) return null
            val trimmed = value.trim()
            val normalized = trimmed.replace(Regex("""\.\d+(?=[Z+-])"""), "")
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ssZ"
            )
            for (pattern in patterns) {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = runCatching { parser.parse(normalized)?.time }.getOrNull()
                if (parsed != null) return parsed
            }
            return null
        }
    }
}
