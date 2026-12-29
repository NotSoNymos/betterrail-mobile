package dev.betterrail.mobile

import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatActions(vm: RailModel, chat: Chat) {
    val form = vm.ask
    val enabled = vm.online && !vm.busy
    if (form != null && form.id == chat.callId)
        key(chat.id, form) {
            var open by remember { mutableStateOf(false) }
            val picks = remember { form.questions.map { Pick() }.toMutableStateList() }
            TextButton(
                shape = soft,
                enabled = enabled,
                onClick = { open = true },
                modifier =
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .background(blue.copy(alpha = .12f), tile)
                        .heightIn(min = 56.dp),
            ) {
                Icon(Icons.Default.Info, null, tint = blue)
                Spacer(Modifier.width(10.dp))
                Text(
                    form.questions.first().text,
                    Modifier.weight(1f),
                    color = blue,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("Ответить")
            }
            if (open)
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { open = false },
                    properties =
                        androidx.compose.ui.window.DialogProperties(
                            usePlatformDefaultWidth = false,
                            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn,
                        ),
                ) {
                    var skip by remember { mutableStateOf(false) }
                    Column(
                        Modifier.fillMaxSize().background(bg).safeDrawingPadding().imePadding()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().background(panel).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { open = false }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                            }
                            Text(
                                "Вопросы агента",
                                Modifier.weight(1f),
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "${picks.indices.count { picks[it].valid(form.questions[it]) }} / ${picks.size}",
                                color = mint,
                            )
                        }
                        val completed = picks.indices.count { picks[it].valid(form.questions[it]) }
                        val progress by
                            animateFloatAsState(
                                completed.toFloat() / picks.size,
                                tween(220),
                                label = "Вопросы",
                            )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            trackColor = raised,
                        )
                        Column(
                            Modifier.weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            form.questions.forEachIndexed { index, q ->
                                QuestionEditor(index, q, picks[index]) { picks[index] = it }
                                HorizontalDivider()
                            }
                        }
                        vm.error?.let { Text(it, gutter, color = gold) }
                        Row(
                            Modifier.fillMaxWidth().background(panel).padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(
                                shape = soft,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                onClick = { skip = !skip },
                                enabled = enabled,
                            ) {
                                Text(if (skip) "Назад" else "Пропустить")
                            }
                            Button(
                                shape = soft,
                                modifier = Modifier.weight(1.3f).heightIn(min = 48.dp),
                                enabled =
                                    enabled &&
                                        (skip ||
                                            picks.indices.all {
                                                picks[it].valid(form.questions[it])
                                            }),
                                onClick = { vm.answer(chat, form, picks.toList(), skip) },
                            ) {
                                Text(
                                    if (skip) "Пропустить всё?" else "Отправить",
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
        }
    if (!chat.active && vm.suggestions.isNotEmpty()) {
        var collapsed by remember(chat.id) { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { collapsed = !collapsed }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Следующие шаги · ${vm.suggestions.size}",
                    Modifier.weight(1f),
                    color = muted,
                    style = MaterialTheme.typography.labelLarge,
                )
                val angle by
                    animateFloatAsState(
                        if (collapsed) 0f else 180f,
                        tween(180),
                        label = "Подсказки",
                    )
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    if (collapsed) "Развернуть" else "Свернуть",
                    Modifier.rotate(angle),
                    tint = muted,
                )
            }
            AnimatedVisibility(
                !collapsed,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    Modifier.heightIn(max = 120.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    vm.suggestions.forEach { step ->
                        val edit = {
                            val draft = vm.drafts[chat.id].orEmpty()
                            val merged = if (draft.isBlank()) step else draft + "\n" + step
                            if (merged.length <= 32000) vm.drafts[chat.id] = merged
                            else vm.error = "Черновик слишком длинный"
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(soft).background(panel),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                Modifier.weight(1f)
                                    .combinedClickable(
                                        enabled = enabled,
                                        onClickLabel = "Отправить",
                                        onClick = { vm.send(chat, step) },
                                        onLongClickLabel = "Добавить в черновик",
                                        onLongClick = edit,
                                    )
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    null,
                                    tint = mint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    step,
                                    Modifier.padding(start = 12.dp),
                                    color = ink,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            IconButton(enabled = enabled, onClick = edit) {
                                Icon(
                                    Icons.Default.Edit,
                                    "Добавить в черновик",
                                    Modifier.size(18.dp),
                                    tint = muted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionEditor(index: Int, q: Question, pick: Pick, change: (Pick) -> Unit) {
    Text(
        listOf("${index + 1}", q.header, if (q.multi) "Несколько вариантов" else "Один вариант")
            .filter { it.isNotBlank() }
            .joinToString(" · "),
        color = blue,
        fontSize = 13.sp,
    )
    Text(q.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    if (q.preview.isNotBlank()) SelectionContainer { Text(q.preview, color = muted) }
    q.options.forEachIndexed { i, option ->
        val checked = i in pick.selected
        val fill by
            animateColorAsState(
                if (checked) Color(0xFF1B3B35) else panel,
                tween(150),
                label = "Выбор",
            )
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(tile)
                .background(fill)
                .border(1.dp, if (checked) mint.copy(alpha = .66f) else hairline, tile)
                .selectable(checked, role = if (q.multi) Role.Checkbox else Role.RadioButton) {
                    val choices =
                        when {
                            checked -> pick.selected - i
                            q.multi -> pick.selected + i
                            else -> listOf(i)
                        }
                    change(
                        pick.copy(
                            selected = choices,
                            reason = "",
                            custom = if (q.multi) pick.custom else "",
                        )
                    )
                }
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (q.multi) Checkbox(checked, null) else RadioButton(checked, null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(option.label, fontWeight = FontWeight.SemiBold)
                if (option.description.isNotBlank())
                    Text(option.description, color = muted, fontSize = 14.sp)
                if (option.recommendation.isNotBlank()) Text(option.recommendation, color = mint)
                if (option.preview.isNotBlank())
                    Text(option.preview, fontFamily = FontFamily.Monospace)
            }
        }
    }
    OutlinedTextField(
        value = pick.custom,
        onValueChange = {
            change(
                pick.copy(
                    custom = it.take(4000),
                    reason = "",
                    selected = if (q.multi) pick.selected else emptyList(),
                )
            )
        },
        shape = soft,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Свой вариант") },
    )
    Text("Обсудить с агентом", color = muted, fontSize = 13.sp)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(
            listOf(
                "unclear" to "Непонятно",
                "irrelevant" to "Неактуально",
                "context" to "Нужен контекст",
            )
        ) { (id, label) ->
            FilterChip(
                selected = pick.reason == id,
                shape = soft,
                label = { Text(label) },
                onClick = {
                    change(Pick(notes = pick.notes, reason = if (id == pick.reason) "" else id))
                },
            )
        }
    }
    OutlinedTextField(
        value = pick.notes,
        onValueChange = { change(pick.copy(notes = it.take(4000))) },
        shape = soft,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Комментарий") },
    )
}
