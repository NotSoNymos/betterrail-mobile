package dev.betterrail.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.*
import org.commonmark.node.Text as Literal
import org.commonmark.parser.Parser

private val parser =
    Parser.builder()
        .extensions(listOf(TablesExtension.create(), StrikethroughExtension.create()))
        .build()
private val surface = panel
private val accent = blue

private fun Node.children() = generateSequence(firstChild) { it.next }

internal fun safeLink(url: String): Boolean =
    runCatching {
            val uri = URI(url)
            uri.scheme?.lowercase() in listOf("https", "http") &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null
        }
        .getOrDefault(false)

internal fun parseAgentText(text: String): Node = parser.parse(text)

internal fun inlineText(root: Node): AnnotatedString = buildAnnotatedString {
    fun visit(n: Node, depth: Int) {
        if (depth > 48) {
            append("…")
            return
        }
        fun nested() = n.children().forEach { visit(it, depth + 1) }
        when (n) {
            is Literal -> append(n.literal)
            is SoftLineBreak,
            is HardLineBreak -> append("\n")
            is HtmlInline -> append(n.literal)
            is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { nested() }
            is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { nested() }
            is Strikethrough ->
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { nested() }
            is Code ->
                withStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace, background = surface, color = mint)
                ) {
                    append(n.literal)
                }
            is Image -> {
                append("▧ ")
                nested()
            }
            is Link ->
                if (safeLink(n.destination)) {
                    withLink(
                        LinkAnnotation.Url(
                            n.destination,
                            TextLinkStyles(
                                style =
                                    SpanStyle(
                                        color = accent,
                                        textDecoration = TextDecoration.Underline,
                                    )
                            ),
                        )
                    ) {
                        nested()
                    }
                } else {
                    nested()
                    append(" (${n.destination})")
                }
            else -> nested()
        }
    }
    visit(root, 0)
}

@Composable
internal fun AgentMarkdown(source: String) {
    // Conflate streaming deltas and keep parsing off the UI thread.
    val currentText = rememberUpdatedState(source)
    var document by remember { mutableStateOf<Node?>(null) }
    LaunchedEffect(Unit) {
        val updates = snapshotFlow { currentText.value }
        updates.collect { input ->
            document = withContext(Dispatchers.Default) { parseAgentText(input) }
            delay(100)
        }
    }
    val root = document
    if (root == null) Text(source, fontSize = 15.sp, lineHeight = 21.sp) else Blocks(root)
}

@Composable
private fun Blocks(node: Node, depth: Int = 0) {
    if (depth >= 12) {
        Text(inlineText(node))
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        node.children().forEach { block ->
            when (block) {
                is Heading -> {
                    val size =
                        when (block.level) {
                            1 -> 23
                            2 -> 20
                            else -> 17
                        }
                    Text(
                        inlineText(block),
                        fontWeight = FontWeight.Bold,
                        fontSize = size.sp,
                        lineHeight = (size + 6).sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                is ThematicBreak -> HorizontalDivider()
                is BlockQuote ->
                    Row(
                        Modifier.fillMaxWidth().clip(soft).background(accent).padding(start = 3.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().background(surface).padding(10.dp)) {
                            Blocks(block, depth + 1)
                        }
                    }
                is ListBlock -> {
                    val first = (block as? OrderedList)?.markerStartNumber ?: 1
                    block.children().forEachIndexed { index, item ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                if (block is OrderedList) "${first + index}." else "•",
                                color = accent,
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                            )
                            Box(Modifier.weight(1f)) { Blocks(item, depth + 1) }
                        }
                    }
                }
                is FencedCodeBlock ->
                    CodePanel(block.info.orEmpty().substringBefore(' '), block.literal)
                is IndentedCodeBlock -> CodePanel("", block.literal)
                is HtmlBlock -> CodePanel("HTML", block.literal)
                is TableBlock -> MarkdownTable(block)
                else -> Text(inlineText(block), fontSize = 15.sp, lineHeight = 21.sp)
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun CodePanel(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }
    Column(Modifier.fillMaxWidth().clip(tile).border(1.dp, hairline, tile).background(surface)) {
        Row(
            Modifier.fillMaxWidth().background(raised).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(language.ifBlank { "Код" }, Modifier.weight(1f), fontSize = 12.sp, color = accent)
            TextButton(
                shape = soft,
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    copied = true
                },
            ) {
                Text(if (copied) "Скопировано" else "Копировать", fontSize = 12.sp)
            }
        }
        Text(
            code.removeSuffix("\n"),
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp),
            softWrap = false,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}

@Composable
private fun MarkdownTable(table: TableBlock) {
    val rows =
        remember(table) {
            table
                .children()
                .flatMap { it.children() }
                .map { row ->
                    row.children()
                        .filterIsInstance<TableCell>()
                        .map { it.isHeader to inlineText(it) }
                        .toList()
                }
                .toList()
        }
    val widths =
        remember(rows) {
            List(rows.maxOfOrNull { it.size } ?: 0) { col ->
                ((rows.maxOf { it.getOrNull(col)?.second?.length ?: 0 }) * 8 + 24)
                    .coerceIn(88, 244)
                    .dp
            }
        }
    Column(
        Modifier.clip(soft).border(1.dp, hairline, soft).horizontalScroll(rememberScrollState())
    ) {
        rows.forEach { row ->
            Row(
                Modifier.background(
                    if (row.firstOrNull()?.first == true) surface else Color.Transparent
                )
            ) {
                row.forEachIndexed { i, (header, content) ->
                    Text(
                        content,
                        Modifier.width(widths[i]).padding(6.dp),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
            HorizontalDivider(Modifier.width(widths.fold(0.dp) { a, b -> a + b }))
        }
    }
}
