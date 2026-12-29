package dev.betterrail.mobile

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

internal val bg = Color(0xFF0D1116)
internal val panel = Color(0xFF171E26)
internal val raised = Color(0xFF242E39)
internal val hairline = Color(0xFF2B3541)
internal val mint = Color(0xFF86E4BE)
internal val blue = Color(0xFF92C4FF)
internal val gold = Color(0xFFFFCB84)
internal val muted = Color(0xFFA8B5C4)
internal val ink = Color(0xFFEDF2F7)
internal val soft = RoundedCornerShape(10.dp)
internal val tile = RoundedCornerShape(12.dp)
internal val sheet = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
internal val gutter = Modifier.padding(horizontal = 16.dp)
internal val tones =
    listOf(blue, Color(0xFFC1ABFF), mint, gold, Color(0xFFFFA9B6), Color(0xFF75D9E7))
internal val toneNames = listOf("Синий", "Сиреневый", "Мятный", "Янтарный", "Розовый", "Голубой")

@Composable
internal fun RailTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        shapes =
            Shapes(
                RoundedCornerShape(6.dp),
                soft,
                tile,
                RoundedCornerShape(18.dp),
                RoundedCornerShape(22.dp),
            ),
        colorScheme =
            darkColorScheme(
                primary = mint,
                onPrimary = Color(0xFF07291D),
                primaryContainer = Color(0xFF183C34),
                onPrimaryContainer = mint,
                secondary = blue,
                secondaryContainer = raised,
                onSecondaryContainer = ink,
                background = bg,
                surface = panel,
                surfaceVariant = raised,
                surfaceContainer = panel,
                surfaceContainerHigh = panel,
                surfaceContainerHighest = raised,
                onBackground = ink,
                onSurface = ink,
                onSurfaceVariant = muted,
                outline = Color(0xFF728497),
                outlineVariant = hairline,
                error = Color(0xFFFFA4A7),
                surfaceTint = Color.Transparent,
            ),
        content = content,
    )
}

// A fixed-height indicator moves independently of the pages and their scroll states.
@Composable
internal fun RailTabs(labels: List<String>, index: Int, onSelect: (Int) -> Unit) {
    val progress by animateFloatAsState(index.toFloat(), tween(210), label = "Активная вкладка")
    Row(
        Modifier.fillMaxWidth().selectableGroup().drawBehind {
            val width = size.width / labels.size
            val h = 2.dp.toPx()
            drawRect(hairline, Offset(0f, size.height - 1f), Size(size.width, 1f))
            val x =
                if (layoutDirection == LayoutDirection.Rtl) labels.lastIndex - progress
                else progress
            drawRoundRect(
                mint,
                Offset((x + .16f) * width, size.height - h),
                Size(width * .68f, h),
                CornerRadius(h),
            )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { i, label ->
            val selected = index == i
            val color by
                animateColorAsState(if (selected) mint else muted, tween(150), label = "Раздел")
            Box(
                Modifier.weight(1f)
                    .selectable(selected, role = Role.Tab) { if (!selected) onSelect(i) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = color,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

internal fun Chat.phase() =
    when {
        question -> "Ждёт ответа"
        paused -> "Пауза"
        running -> "В работе"
        queue > 0 -> "В очереди"
        else -> ""
    }

internal fun Chat.signal() =
    when {
        question -> blue
        paused -> gold
        running || queue > 0 -> mint
        else -> muted
    }

@Composable
internal fun ChatSignal(chat: Chat) {
    val color by animateColorAsState(chat.signal(), tween(180), label = "Состояние")
    Box(
        Modifier.size(28.dp).background(color.copy(alpha = if (chat.active) .12f else .055f), soft),
        contentAlignment = Alignment.Center,
    ) {
        if (chat.question)
            Text(
                "?",
                color = color,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clearAndSetSemantics {},
            )
        else
            Canvas(Modifier.size(18.dp)) {
                val u = size.width / 18f
                val pen = 1.65f * u
                when {
                    chat.paused ->
                        for (x in listOf(6f, 12f)) drawLine(
                            color,
                            Offset(u * x, 4 * u),
                            Offset(u * x, 14 * u),
                            pen * 1.6f,
                            StrokeCap.Round,
                        )
                    chat.running || chat.queue > 0 ->
                        listOf(5, 11, 7, 3).forEachIndexed { i, h ->
                            val x = (3 + 4 * i) * u
                            drawLine(
                                color,
                                Offset(x, (9 - h * .5f) * u),
                                Offset(x, (9 + h * .5f) * u),
                                pen,
                                StrokeCap.Round,
                            )
                        }
                    else -> {
                        drawRoundRect(
                            color,
                            Offset(1.5f * u, 2.5f * u),
                            Size(15 * u, 12 * u),
                            CornerRadius(3 * u),
                            Stroke(pen),
                        )
                        drawLine(
                            color,
                            Offset(5 * u, 7 * u),
                            Offset(13 * u, 7 * u),
                            pen,
                            StrokeCap.Round,
                        )
                        drawLine(
                            color,
                            Offset(5 * u, 10 * u),
                            Offset(10 * u, 10 * u),
                            pen,
                            StrokeCap.Round,
                        )
                    }
                }
            }
    }
}

@Composable
internal fun ChatRow(
    chat: Chat,
    group: Color?,
    meta: String,
    selected: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    menu: (() -> Unit)?,
) {
    val tint = group ?: mint
    val fill by
        animateColorAsState(
            when {
                selected -> tint.copy(alpha = .16f)
                chat.question -> blue.copy(alpha = .085f)
                group != null -> group.copy(alpha = .035f)
                else -> Color.Transparent
            },
            tween(160),
            label = "Фон чата",
        )
    Row(
        Modifier.fillMaxWidth()
            .background(fill)
            .drawBehind {
                if (group != null)
                    drawRect(tint.copy(alpha = .55f), size = Size(2.dp.toPx(), size.height))
            }
            .selectable(selected, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(start = 12.dp, end = if (menu == null) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatSignal(chat)
        Column(Modifier.weight(1f).padding(start = 10.dp, top = 6.dp, bottom = 6.dp)) {
            Text(
                chat.title,
                color = ink,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                letterSpacing = (-0.15).sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val state = chat.phase()
            if (state.isNotEmpty() || meta.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        if (state.isNotEmpty()) {
                            pushStyle(
                                androidx.compose.ui.text.SpanStyle(
                                    color = chat.signal(),
                                    fontWeight = FontWeight.Medium,
                                )
                            )
                            append(state)
                            pop()
                            if (meta.isNotEmpty()) append("  ·  ")
                        }
                        append(meta)
                    },
                    color = muted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (menu != null)
            IconButton(onClick = menu, enabled = !busy) {
                Icon(
                    Icons.Default.MoreVert,
                    "Действия с чатом «${chat.title}»",
                    Modifier.size(20.dp),
                    tint = muted,
                )
            }
    }
}

@Composable
internal fun GroupHeading(
    group: DesktopGroup,
    chats: List<Chat>,
    folded: Boolean,
    enabled: Boolean,
    expandable: Boolean,
    onClick: () -> Unit,
) {
    val tint = tones[group.color]
    val waiting = chats.count { it.question }
    val angle by animateFloatAsState(if (folded) -90f else 0f, tween(185), label = "Группа")
    Row(
        Modifier.fillMaxWidth()
            .background(tint.copy(alpha = .115f))
            .then(
                if (expandable)
                    Modifier.semantics {
                            stateDescription = if (folded) "Свёрнуто" else "Развёрнуто"
                        }
                        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).background(tint, RoundedCornerShape(3.dp)))
        Text(
            group.title,
            Modifier.weight(1f).padding(horizontal = 10.dp),
            color = tint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 13.sp,
        )
        if (waiting > 0)
            Text(
                "?  $waiting",
                Modifier.padding(end = 12.dp)
                    .background(Color(0xFF173558), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clearAndSetSemantics { contentDescription = "Ожидают ответа: $waiting" },
                color = blue,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        Text(
            chats.size.toString(),
            Modifier.clearAndSetSemantics { contentDescription = "Чатов в группе: ${chats.size}" },
            color = tint,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.sp,
        )
        if (expandable)
            Icon(
                Icons.Default.KeyboardArrowDown,
                null,
                Modifier.padding(start = 8.dp).rotate(angle),
                tint = tint,
            )
    }
}

@Composable
internal fun EmptyPane(title: String, detail: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 400.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(Modifier.size(84.dp, 52.dp)) {
                val u = size.width / 84
                for (i in 0..2) {
                    val y = (9 + i * 16) * u
                    val c = if (i == 1) mint else muted.copy(alpha = .48f)
                    drawCircle(c, 3 * u, Offset((9 + i * 5) * u, y))
                    drawLine(
                        c,
                        Offset((19 + i * 5) * u, y),
                        Offset((66 + i * 4) * u, y),
                        2 * u,
                        StrokeCap.Round,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (detail.isNotEmpty())
                Text(
                    detail,
                    Modifier.padding(top = 6.dp),
                    color = muted,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
        }
    }
}
