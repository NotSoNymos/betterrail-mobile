package dev.betterrail.mobile

import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Heading
import org.commonmark.ext.gfm.tables.TableBlock
import org.junit.Assert.*
import org.junit.Test

class MarkdownTest {
    @Test fun headingsAndSpans() {
        val root = parseAgentText("## Итог\n\n**Готово** *да* ~~нет~~ `x()`")
        assertTrue(root.firstChild is Heading)
        val text = inlineText(root.lastChild)
        assertEquals("Готово да нет x()", text.text)
        assertEquals(4, text.spanStyles.size)
    }
    @Test fun codeAndTables() {
        val root = parseAgentText("```kt\nval a = **b**\n```\n\nA | B\n---|---\n1|2")
        assertEquals("val a = **b**\n", (root.firstChild as FencedCodeBlock).literal)
        assertTrue(root.lastChild is TableBlock)
    }
    @Test fun linksAreRestricted() {
        assertTrue(safeLink("https://example.com/a"))
        listOf("javascript:alert(1)", "file:///etc/hosts", "intent://x", "https://a@b", "/tmp/file").forEach {
            assertFalse(safeLink(it))
        }
    }
    @Test fun unfinishedStream() {
        assertTrue(parseAgentText("```sh\necho hello").firstChild is FencedCodeBlock)
        assertEquals("раз\nдва", inlineText(parseAgentText("раз\nдва").firstChild).text)
    }
}
