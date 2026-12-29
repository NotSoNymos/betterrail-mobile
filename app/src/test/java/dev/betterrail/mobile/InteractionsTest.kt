package dev.betterrail.mobile

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class InteractionsTest {
    @Test fun projectedQuestions() {
        val page = JSONObject("""{"ask":{"toolCallId":"a","questions":[{"question":"Q","multiSelect":true,"options":[{"label":"A"},{"label":"B"}]}]}}""")
        assertNull(readAsk(page, "b"))
        val ask = readAsk(page, "a")!!
        val q = ask.questions.single()
        assertFalse(Pick().valid(q))
        val response = Pick(listOf(1,0), "C", "note")
        assertTrue(response.valid(q))
        assertFalse(response.valid(q.copy(multi = false)))
        assertTrue(Pick(reason = "context").valid(q))
        assertTrue(Pick(custom = "x").valid(q))
        assertEquals(1, response.json().getJSONArray("selected").getInt(0))
    }
    @Test fun waitingState() {
        val chat = Chat("s",Space("w","space",false),"title")
        val waiting = chat.state(JSONObject("""{"needsInput":{"kind":"tool-response","toolCallId":"x"}}"""))
        assertEquals("x", waiting.callId)
        assertNull(waiting.state(JSONObject("{}")).callId)
    }
}
