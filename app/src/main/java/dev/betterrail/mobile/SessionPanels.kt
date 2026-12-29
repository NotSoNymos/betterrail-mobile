package dev.betterrail.mobile

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

internal fun intercomLine(o: JSONObject): Line {
    val peer = o.optString("peer").ifBlank { "Сессия" }
    return Line(
        peer,
        o.optString("text"),
        mine = !o.getBoolean("incoming"),
        peer = peer,
        at = o.optLong("at").takeIf { it in 1..253402300799999L } ?: 0L,
        messageId = o.optString("id"),
        replyTo = o.optString("replyTo"),
    )
}

internal data class BubbleRow(
    val key: String,
    val line: Line,
    val first: Boolean,
    val last: Boolean,
    val original: Line?,
    val target: Int?,
    val day: String?,
    val time: String?,
)

internal fun threadRows(lines: List<Line>, zone: ZoneId = ZoneId.systemDefault()): List<BubbleRow> {
    val clock = DateTimeFormatter.ofPattern("HH:mm")
    val date = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))
    val times =
        lines.map { l -> l.at.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone) } }
    val prev = mutableMapOf<Pair<String, String>, Int>()
    val seen = mutableMapOf<String, Int>()
    fun grouped(i: Int, j: Int): Boolean {
        val a = lines.getOrNull(i) ?: return false
        val b = lines.getOrNull(j) ?: return false
        return a.peer == b.peer &&
            a.mine == b.mine &&
            times[i]?.toLocalDate() == times[j]?.toLocalDate() &&
            b.at - a.at in 0L..300000L
    }
    return lines
        .mapIndexed { i, l ->
            val original = prev[l.peer to l.replyTo]
            if (l.messageId.isNotBlank()) prev[l.peer to l.messageId] = i
            val id = l.messageId.ifBlank { "${l.mine}:${l.at}:${l.text.hashCode()}" }
            val base = "${l.peer.length}:${l.peer}/$id"
            val n = seen.getOrDefault(base, 0)
            seen[base] = n + 1
            val stamp = times[i]
            val day =
                if (stamp?.toLocalDate() != times.getOrNull(i - 1)?.toLocalDate())
                    stamp?.format(date)
                else null
            BubbleRow(
                "$base/$n",
                l,
                !grouped(i - 1, i),
                !grouped(i, i + 1),
                original?.let { lines[it] },
                original?.let { lines.lastIndex - it },
                day,
                stamp?.format(clock),
            )
        }
        .asReversed()
}

@Composable
internal fun Bubble(row: BubbleRow, all: Boolean, jump: () -> Unit) {
    val line = row.line
    val mine = line.mine
    val tint = tones[Math.floorMod(line.peer.hashCode(), tones.size)]
    val near = if (row.first) 15.dp else 5.dp
    val tail = if (row.last) 3.dp else 6.dp
    val shape =
        if (mine) RoundedCornerShape(15.dp, near, tail, 15.dp)
        else RoundedCornerShape(near, 15.dp, 15.dp, tail)
    Column(Modifier.fillMaxWidth()) {
        row.day?.let {
            Text(
                it,
                Modifier.align(Alignment.CenterHorizontally)
                    .padding(vertical = 10.dp)
                    .background(panel, soft)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                color = muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Row(
            Modifier.fillMaxWidth()
                .padding(top = if (row.first) 8.dp else 2.dp)
                .padding(start = if (mine) 42.dp else 0.dp, end = if (mine) 0.dp else 34.dp),
            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom,
        ) {
            if (!mine) {
                Box(Modifier.width(36.dp)) {
                    if (row.last)
                        Box(
                            Modifier.size(29.dp).background(tint.copy(alpha = .18f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                line.peer.take(1).uppercase(),
                                color = tint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                }
            }
            Column(
                Modifier.widthIn(max = 530.dp)
                    .background(if (mine) Color(0xff1a423a) else Color(0xff202a36), shape)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                if (row.first && (!mine || all))
                    Text(
                        if (mine) "Кому · ${line.peer}" else line.peer,
                        color = if (mine) mint else tint,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                row.original?.let { source ->
                    Column(
                        Modifier.padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(tint)
                            .padding(start = 3.dp)
                            .background(if (mine) Color(0xff15342e) else panel)
                            .clickable(onClickLabel = "К сообщению", onClick = jump)
                            .heightIn(min = 48.dp)
                            .padding(vertical = 5.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            if (source.mine) "Эта сессия" else source.peer,
                            color = tint,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            source.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = ink,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
                SelectionContainer {
                    Text(line.text, color = ink, fontSize = 15.sp, lineHeight = 20.sp)
                }
                row.time?.let {
                    Text(
                        it,
                        Modifier.align(Alignment.End),
                        color = if (mine) Color(0xffa4d5c6) else muted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlanSummary(lines: List<Line>) {
    val done = lines.count { it.done }
    val progress by animateFloatAsState(done.toFloat() / lines.size, tween(220), label = "План")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Выполнено $done из ${lines.size}",
            color = mint,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(12.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.weight(1f).clip(soft),
            trackColor = raised,
        )
    }
}

@Composable
internal fun PlanTitle(name: String, tasks: List<Line>, closed: Boolean, toggle: () -> Unit) {
    val done = tasks.count { it.done }
    val tint =
        when {
            done == tasks.size -> mint
            tasks.any { it.inProgress } -> gold
            else -> blue
        }
    val angle by animateFloatAsState(if (closed) -90f else 0f, tween(180), label = "План")
    Row(
        Modifier.fillMaxWidth()
            .padding(top = 8.dp)
            .clip(if (closed) tile else RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .background(tint.copy(alpha = .11f))
            .semantics { stateDescription = if (closed) "Свёрнуто" else "Развёрнуто" }
            .clickable(role = Role.Button, onClick = toggle)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            Modifier.weight(1f),
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
        Text(
            "$done / ${tasks.size}",
            Modifier.padding(horizontal = 8.dp),
            color = tint,
            fontSize = 12.sp,
        )
        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.rotate(angle), tint = tint)
    }
}

@Composable
internal fun TaskItem(line: Line, last: Boolean) {
    val tint =
        when {
            line.done -> mint
            line.inProgress -> gold
            else -> muted
        }
    Column(
        Modifier.fillMaxWidth()
            .clip(
                if (last) RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                else androidx.compose.ui.graphics.RectangleShape
            )
            .background(panel)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
            Box(
                Modifier.padding(top = 2.dp).size(16.dp).border(1.dp, tint, CircleShape).semantics {
                    contentDescription =
                        when {
                            line.done -> "Выполнено"
                            line.inProgress -> "В работе"
                            else -> "Ожидает"
                        }
                },
                contentAlignment = Alignment.Center,
            ) {
                if (line.done) Icon(Icons.Default.Check, null, Modifier.size(12.dp), tint = mint)
                else if (line.inProgress) Dot(gold)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                SelectionContainer {
                    Text(
                        line.text,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = if (line.done) muted else ink,
                    )
                }
                if (line.inProgress)
                    Text("В работе", color = gold, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        if (!last)
            HorizontalDivider(
                Modifier.padding(start = 38.dp),
                thickness = Dp.Hairline,
                color = hairline,
            )
    }
}
