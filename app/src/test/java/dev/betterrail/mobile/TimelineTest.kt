package dev.betterrail.mobile

import org.junit.Assert.*
import org.junit.Test

class TimelineTest {
    private val call = Line("Агент", "↳ todo_list", agent = true)
    private val result = Line("todo_list", "[]", tool = true)
    private val prompt = Line("Вы", "↳ todo_list", mine = true)

    @Test fun repeatedCallsBecomeOneExpandableRun() {
        val history = List(34) { listOf(call, result) }.flatten()
        val entry = timeline(history).single()
        assertEquals(34, entry.steps.size)
        assertEquals(timeline(history.take(2)).single().key, entry.key)
        assertEquals("34 шага", stepCount(34))
    }

    @Test fun mixedToolsKeepProseAndResultOrder() {
        val read = Line("read", "a", tool = true)
        val rows = timeline(listOf(call.copy(text = "Проверю\n↳ read\n↳ todo_list"), read, result, prompt))
        assertEquals("Проверю", rows.first().line.text)
        assertEquals(listOf(read, result), rows[1].steps)
        assertEquals(prompt, rows.last().line)
    }

    @Test fun userArrowsUnmatchedCallsAndOtherTabsRemainVisible() {
        val lines = listOf(prompt, result, call, Line("todo_list", "text"), call)
        assertEquals(lines, timeline(lines).map { it.line })
    }

    @Test fun duplicateGroupsHaveDifferentKeysAcrossTurns() {
        val rows = timeline(listOf(result, prompt, result))
        assertEquals(3, rows.map { it.key }.distinct().size)
    }

    @Test fun russianCounts() {
        assertEquals(listOf("1 шаг", "11 шагов", "12 шагов", "21 шаг", "23 шага", "500 шагов"),
            listOf(1,11,12,21,23,500).map(::stepCount))
    }
}
