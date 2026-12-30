package dev.betterrail.mobile

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class ReadingCacheTest {
    private val a = Chat("one", Space("w", "one", false), "A")
    private val b = a.copy(id = "two")
    private val rows = List(750) { Line("Вы", "message $it", historyIndex = it + 50) }

    @Test fun switchKeepsPagesAndOffsetAndReusesVerifiedPrefix() {
        val c = ReadingCache()
        c.save(a, 0, rows.takeLast(500), "stamp")
        c.save(a, 0, rows)
        c.rememberPosition(a, 0, Viewport(609, 35))
        c.save(a, 1, listOf(Line("Plan", "Task")))
        c.save(b, 0, rows.takeLast(2), "other")
        assertSame(rows, c.page(a, 0))
        assertEquals(Viewport(609, 35), c.position(a, 0))
        assertEquals(Viewport(), c.position(a, 1))
        val cursor = c.resume(a)!!
        assertEquals(50, cursor.getInt("first"))
        assertEquals(800, cursor.getInt("end"))
        assertEquals("stamp", cursor.getString("stamp"))
        assertSame(rows, patchMessages(rows, obj("first" to 50, "keep" to 750, "messages" to JSONArray())))
        val next = patchMessages(rows, obj("first" to 50, "keep" to 750, "messages" to
            JSONArray().put(obj("role" to "assistant", "content" to "done"))))
        assertEquals(800, next.last().historyIndex)
        assertSame(rows[0], next[0])
        assertNull(c.resume(a.copy(space = Space("other", "other", false))))
    }

    @Test fun evictsByRecencyAndClearsOnLock() {
        val c = ReadingCache(2)
        c.save(a, 0, rows, "a")
        c.save(b, 0, rows, "b")
        c.page(a, 0)
        c.save(a.copy(id = "c"), 0, rows, "c")
        assertNull(c.resume(b))
        assertNotNull(c.resume(a))
        c.clear()
        c.rememberPosition(a, 0, Viewport(2, 1))
        assertTrue(c.page(a,0).isEmpty())
        assertEquals(Viewport(), c.position(a,0))
    }

    @Test fun oversizedChatEvictsBackgroundBooks() {
        val c = ReadingCache(maxChars = 1000)
        c.save(a, 0, rows.take(1), "a")
        c.save(b, 0, rows, "b")
        assertTrue(c.page(a, 0).isEmpty())
        assertSame(rows, c.page(b, 0))
    }
}
