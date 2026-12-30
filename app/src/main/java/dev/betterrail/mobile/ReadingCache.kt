package dev.betterrail.mobile

import org.json.JSONObject

internal data class Viewport(val index: Int = 0, val offset: Int = 0)

internal class ReadingCache(
    private val maxChats: Int = 8,
    private val maxChars: Long = 12_000_000,
    private val onDrop: (String) -> Unit = {},
) {
    private class Book(val space: String) {
        val pages = Array(3) { emptyList<Line>() }
        val positions = Array(3) { Viewport() }
        val sizes = LongArray(3)
        var stamp = ""
    }

    private val books = LinkedHashMap<String, Book>(16, .75f, true)
    private fun find(chat: Chat) = books[chat.id]?.takeIf { it.space == chat.space.id }
    fun page(chat: Chat, tab: Int) = find(chat)?.pages?.get(tab).orEmpty()
    fun position(chat: Chat, tab: Int) = find(chat)?.positions?.get(tab) ?: Viewport()

    fun rememberPosition(chat: Chat, tab: Int, position: Viewport) {
        find(chat)?.positions?.set(tab, position)
    }

    fun save(chat: Chat, tab: Int, rows: List<Line>, stamp: String? = null) {
        val book = find(chat) ?: Book(chat.space.id).also { books[chat.id] = it }
        book.pages[tab] = rows
        book.sizes[tab] = rows.sumOf { it.text.length.toLong() + it.label.length + 96 }
        if (tab == 0 && stamp != null) book.stamp = stamp
        while (books.size > 1 && (books.size > maxChats || books.values.sumOf { it.sizes.sum() } > maxChars)) {
            remove(books.keys.first())
        }
    }

    fun resume(chat: Chat): JSONObject? {
        val book = find(chat) ?: return null
        val rows = book.pages[0]
        if (book.stamp.isBlank() || rows.isEmpty()) return null
        val first = rows.first().historyIndex
        if (first < 0 || rows.last().historyIndex != first + rows.lastIndex) return null
        return obj("first" to first, "end" to first + rows.size, "stamp" to book.stamp)
    }

    fun remove(id: String) {
        books.remove(id)
        onDrop(id)
    }

    fun clear() = books.clear()
}
