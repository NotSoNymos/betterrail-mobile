package dev.betterrail.mobile

import org.junit.Assert.*
import org.junit.Test

class DesktopTabsTest {
    private val w = Space("w", "Space", false)
    private val chats = listOf(Chat("busy", w, "Closed", running = true), Chat("a", w, "Idle"), Chat("b", w, "B"))
    private val g = DesktopGroup("1", "Docs", 3, true)
    private val tabs = listOf(DesktopTab("w","b",g),DesktopTab("w","a",g))

    @Test fun orderAndFoldingComeFromPC() {
        val section = tabBlocks(chats, tabs, false).single()
        assertEquals(g, section.group)
        assertEquals(listOf("b","a"), section.chats.map { it.id })
    }
    @Test fun showAllAppendsClosedSessionsWithoutDuplication() {
        assertEquals(listOf("b","a","busy"), tabBlocks(chats, tabs + tabs, true).flatMap { it.chats }.map { it.id })
    }
    @Test fun noRunningFallbackOrForeignWorkspaces() {
        assertTrue(tabBlocks(chats, emptyList(), false).isEmpty())
        assertTrue(tabBlocks(chats, listOf(DesktopTab("x","a",g)), false).isEmpty())
    }
    @Test fun movingAndClosingTabsChangesProjection() {
        val result = tabBlocks(chats, listOf(DesktopTab("w","a",null)), false).single()
        assertNull(result.group)
        assertEquals("a",result.chats.single().id)
    }
}
