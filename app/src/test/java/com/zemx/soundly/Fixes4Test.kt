package com.zemx.soundly

import com.zemx.soundly.data.Moods
import com.zemx.soundly.util.CrashReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Fixes4Test {
    @Test fun crashScrubberRemovesSecretsAndKeepsUuid() {
        val uuid = "550e8400-e29b-41d4-a716-446655440000"
        val raw = "Install: $uuid\nAuthorization: Bearer super_secret_token_12345678901234567890\nurl?token=abc123&ok=1\nrawSecret=ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val clean = CrashReporter.scrub(raw)
        assertTrue("UUID should be kept", clean.contains(uuid))
        assertFalse("Bearer token must be scrubbed", clean.contains("super_secret_token"))
        assertFalse("Query token must be scrubbed", clean.contains("token=abc123"))
        assertFalse("Long secret must be scrubbed", clean.contains("ABCDEFGHIJKLMNOPQRSTUVWXYZ"))
    }

    @Test fun moodOrderingMatchesTimeOfDay() {
        assertEquals("morning", Moods.order(7).first())
        assertEquals("focus", Moods.order(12).first())
        assertEquals("workout", Moods.order(17).first())
        assertEquals("latenight", Moods.order(1).first())
    }
}
