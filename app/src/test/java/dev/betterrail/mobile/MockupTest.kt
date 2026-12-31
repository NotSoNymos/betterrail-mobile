package dev.betterrail.mobile

import org.junit.Assert.*
import org.junit.Test

class MockupTest {
    @Test fun repeatedFailureWaitsForExplicitRetry() {
        val recovery = PageRecovery()
        assertTrue(recovery.allow(0))
        assertFalse(recovery.allow(12_000))
        assertTrue(recovery.allow(60_000))
        recovery.reset()
        assertTrue(recovery.allow(60_001))
    }

    @Test fun restrictivePolicyPrecedesUntrustedMarkup() {
        for (svg in listOf(true, false)) {
            val payload = "<script>open()</script>"
            val html = Mockup("Example", payload, svg).document()
            val header = html.substringBefore(payload)
            assertTrue(header.contains("default-src 'none'"))
            assertTrue(header.contains("form-action 'none'"))
            assertTrue(header.contains("frame-src 'none'"))
            assertTrue(html.endsWith(payload))
        }
    }
}
