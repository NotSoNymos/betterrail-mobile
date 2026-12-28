package dev.betterrail.mobile

import java.util.Base64
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class ProtocolTest {
    @Test
    fun requiresScopedHost() {
        for (role in listOf("viewer", "operator", "developer")) assertEquals(
            role,
            checkedRole(obj("role" to role, "security" to 2, "allProjects" to false)),
        )
        for (caps in
            listOf(
                obj(),
                obj("role" to "developer", "allProjects" to true),
                obj("security" to 2, "role" to "unknown", "allProjects" to true),
                obj("security" to 2, "role" to "operator", "allProjects" to "true"),
            )) assertThrows(IllegalArgumentException::class.java) { checkedRole(caps) }
    }

    @Test
    fun directPromptsRequireExplicitDeveloperCapability() {
        val caps = obj("security" to 2, "role" to "developer", "allProjects" to false)
        assertFalse(hasDirectPrompts(caps))
        assertFalse(hasDirectPrompts(caps.put("directPrompts", "true")))
        assertTrue(hasDirectPrompts(caps.put("directPrompts", true)))
        assertFalse(hasDirectPrompts(caps.put("role", "operator")))
    }

    private val secret = "af".repeat(32)

    private fun qr(url: String, expires: Long = System.currentTimeMillis() + 59000L): String {
        val fields = JSONArray().put(url).put("01".repeat(32)).put(secret).put(expires)
        return "br9:" +
            Base64.getUrlEncoder().withoutPadding().encodeToString(fields.toString().toByteArray())
    }

    @Test
    fun invitationRejectsUntrustedFormats() {
        for (bad in
            listOf(
                "ws://example.org",
                "wss://user@example.org",
                "https://example.org",
                "wss://example.org/path",
                "wss://example.org?token=oops",
            )) {
            assertThrows(IllegalArgumentException::class.java) { Invitation.parse(qr(bad)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            Invitation.parse(qr("wss://example.org", 0))
        }
        val inv = Invitation.parse(qr("wss://example.org"))
        assertEquals(("access:" + secret).hash(), inv.profile.route)
        assertNotEquals(secret.hash(), inv.profile.route)
    }

    @Test
    fun summaryKeepsRunIdAndPause() {
        val s =
            summary(
                obj(
                    "sessionId" to "test",
                    "firstPrompt" to "Build",
                    "state" to obj("execution" to "running", "runId" to "x", "modelPaused" to true),
                ),
                Space("w", "Workspace", false),
            )
        assertTrue(s.paused && s.running)
        assertEquals("x", s.run)
        assertEquals("Build", s.title)
        assertNull(s.state(obj("execution" to "idle")).run)
    }

    @Test
    fun planPreservesLooseItemsAndGroups() {
        val loose = obj("title" to "First", "status" to "done")
        val item = obj("title" to "Second", "status" to "in_progress")
        val group = obj("title" to "Release", "todos" to JSONArray().put(item))
        val lines = plan(obj("todos" to JSONArray().put(loose), "groups" to JSONArray().put(group)))
        assertTrue(lines.first().done)
        assertEquals("Second", lines.last().text)
        assertTrue(lines.last().label.startsWith("Release"))
    }
}
