package dev.betterrail.mobile
import org.junit.Assert.*
import org.junit.Test

class ActiveTest {
    @Test fun activeAndIdle() {
        val chat = Chat("c", Space("w", "workspace", false), "title")
        assertFalse(chat.active)
        assertTrue(chat.copy(question = true).active)
        assertTrue(chat.copy(paused = true).active)
        assertTrue(chat.copy(running = true).active)
        assertTrue(chat.copy(queue = 1).active)
    }
}
