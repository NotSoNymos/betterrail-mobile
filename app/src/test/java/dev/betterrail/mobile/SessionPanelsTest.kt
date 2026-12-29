package dev.betterrail.mobile

import java.time.ZoneOffset
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class SessionPanelsTest {
    @Test fun collapsedStepsOccupyOneRow() {
        val messages = JSONArray()
            .put(obj("role" to "user", "content" to "Начало"))
            .put(obj("role" to "steps", "count" to 723, "content" to "read ×723", "block" to "group"))
            .put(obj("role" to "assistant", "content" to "Готово"))
        val entries = timeline(patchMessages(emptyList(), obj("first" to 500, "messages" to messages)))
        assertEquals(3, entries.size)
        assertEquals(723, entries[1].line.stepTotal)
        assertEquals(501, entries[1].line.historyIndex)
        assertTrue(entries[1].steps.isEmpty())
        assertEquals("group", entries[1].line.block)
    }

    @Test fun olderRowsRetainAnchorsAndLiveTail() {
        val repeat = obj("role" to "user", "content" to "ещё")
        fun page(first:Int) = obj("first" to first, "messages" to JSONArray().put(repeat))
        val tail = patchMessages(emptyList(), page(1))
        val older = page(0).put("before", 1)
        val both = prependMessages(tail, older)
        assertEquals(timeline(tail).last().key, timeline(both).last().key)
        assertEquals(2, timeline(both).map { it.key }.distinct().size)
        val updated = patchMessages(both, page(0).put("keep",2))
        assertEquals(listOf(0,1,2), updated.map { it.historyIndex })
        assertThrows(IllegalArgumentException::class.java) { prependMessages(both, older) }
    }

    @Test
    fun liveSuffixAndReconnection() {
        val old = listOf(Line("Вы", "first", mine = true), Line("Агент", "old"))
        val tail = JSONArray().put(obj("role" to "assistant", "content" to "new"))
        val next = patchMessages(old, obj("keep" to 1, "messages" to tail))
        assertEquals(listOf("first", "new"), next.map { it.text })
        assertEquals(listOf("new"), patchMessages(next, obj("messages" to tail)).map { it.text })
        assertTrue(patchMessages(next, obj("keep" to 0, "messages" to JSONArray())).isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            patchMessages(next, obj("keep" to 3, "messages" to tail))
        }
    }


    @Test
    fun oldHostAndDirection() {
        val l = intercomLine(obj("incoming" to false, "peer" to "Build", "text" to "hello"))
        val rows = threadRows(listOf(l, l, l.copy(mine = false)))
        assertNull(rows.first().time)
        assertTrue(rows.first().first)
        assertFalse(rows[1].first)
        assertTrue(rows.last().line.mine)
        assertEquals(3, rows.distinctBy { it.key }.size)
    }

    @Test
    fun scopedRepliesAndDates() {
        val first = Line("A", "request", peer = "A", at = 86399000, messageId = "1")
        val response = first.copy(messageId = "2", replyTo = "1", at = 86401000, text = "reply")
        val rows = threadRows(listOf(first, response, response.copy(peer = "B")), ZoneOffset.UTC)
        assertNull(rows[0].target)
        assertEquals(2, rows[1].target)
        assertEquals(first, rows[1].original)
        assertEquals("00:00", rows[1].time)
        assertNotNull(rows[1].day)
        assertTrue(rows[1].first)
    }

    @Test
    fun plansWithSameNameRemainSeparate() {
        val p =
            obj(
                "title" to "Release",
                "todos" to JSONArray().put(obj("title" to "Test", "status" to "in_progress")),
            )
        val lines = plan(obj("groups" to JSONArray().put(p).put(p)))
        assertEquals(listOf(1, 2), lines.map { it.planIndex })
        assertTrue(lines.all { it.inProgress && it.label == "Release" })
    }
}
