package dev.betterrail.mobile

import org.json.JSONArray

internal data class DesktopGroup(val id: String, val title: String, val color: Int, val folded: Boolean)
internal data class DesktopTab(val workspaceId: String, val sessionId: String, val group: DesktopGroup?)
internal data class TabBlock(val group: DesktopGroup?, val chats: List<Chat>)

internal fun desktopTabs(rows: JSONArray) = rows.rows().map { row ->
    val group = row.optJSONObject("group")?.let {
        DesktopGroup(it.getString("id"), it.getString("title"), it.getInt("color").coerceIn(0, 5),
            it.getBoolean("folded"))
    }
    DesktopTab(row.getString("workspaceId"), row.getString("sessionId"), group)
}

internal fun tabBlocks(chats: List<Chat>, tabs: List<DesktopTab>, all: Boolean): List<TabBlock> {
    val remaining = chats.associateByTo(linkedMapOf()) { it.space.id to it.id }
    val blocks = mutableListOf<TabBlock>()
    var section: MutableList<Chat>? = null
    for (tab in tabs) {
        val chat = remaining.remove(tab.workspaceId to tab.sessionId) ?: continue
        if (section == null || tab.group != blocks.last().group || section.last().space.id != chat.space.id) {
            section = mutableListOf()
            blocks.add(TabBlock(tab.group, section))
        }
        section.add(chat)
    }
    if (all && remaining.isNotEmpty()) blocks.add(TabBlock(null, remaining.values.toList()))
    return blocks
}
