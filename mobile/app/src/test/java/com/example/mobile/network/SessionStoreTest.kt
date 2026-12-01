package com.example.mobile.network

import com.example.mobile.model.UserResponse
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStoreTest {

    @Test
    fun parseIso8601Millis_handlesUtcAndOffsetFormats() {
        assertNotNull(SessionStore.parseIso8601Millis("2026-12-01T15:30:00Z"))
        assertNotNull(SessionStore.parseIso8601Millis("2026-12-01T15:30:00.123Z"))
        assertNotNull(SessionStore.parseIso8601Millis("2026-12-01T12:30:00-03:00"))
    }

    @Test
    fun isExpiringSoon_triggersOnlyInsideThresholdWindow() {
        val store = SessionStore()
        val user = UserResponse(id = 1L, name = "Teste", email = "teste@rubank.com")
        val now = 1_700_000_000_000L

        store.start(Session("tok", user, expiresAtMillis = now + 600_000L))
        assertFalse(store.isExpiringSoon(thresholdMillis = 180_000L, nowMillis = now))

        store.start(Session("tok", user, expiresAtMillis = now + 60_000L))
        assertTrue(store.isExpiringSoon(thresholdMillis = 180_000L, nowMillis = now))

        store.start(Session("tok", user, expiresAtMillis = now - 1_000L))
        assertFalse(store.isExpiringSoon(thresholdMillis = 180_000L, nowMillis = now))
    }
}
