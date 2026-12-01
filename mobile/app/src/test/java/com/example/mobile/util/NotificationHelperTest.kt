package com.example.mobile.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NotificationHelperTest {
    @Test
    fun channelId_isConfigured() {
        assertEquals("pix_transactions_channel", NotificationHelper.CHANNEL_ID)
    }

    @Test
    fun helper_isAccessible() {
        assertNotNull(NotificationHelper)
    }
}
