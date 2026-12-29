package dev.betterrail.mobile

import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun Conversation(vm: RailModel, chat: Chat) {
    var stop by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val compact = typing || LocalConfiguration.current.screenHeightDp < 480
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.select(null) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "К чатам")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    chat.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                )
                val status =
                    when {
                        !vm.online -> "Переподключение…"
                        chat.question ->
                            if (vm.ask != null) "Ожидает ответа" else "Ожидает ответа на ПК"
                        chat.paused -> "На паузе"
                        chat.running -> "Агент работает"
                        else -> chat.space.name
                    }
                Text(
                    listOf(status, chat.model).filter { it.isNotBlank() }.joinToString(" · "),
                    color =
                        if (!vm.online) gold
                        else if (chat.question) blue else if (chat.paused) gold else mint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp,
                )
            }
            IconButton(onClick = vm::loadPage, enabled = vm.online && !vm.detailLoading) {
                Icon(Icons.Default.Refresh, "Обновить")
            }
        }
        if (!typing)
            RailTabs(listOf("Чат", "Задачи", "Intercom"), vm.tab) {
                focus.clearFocus()
                vm.select(chat, it)
            }
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (vm.detailLoading && vm.items.isNotEmpty())
                LinearProgressIndicator(Modifier.fillMaxSize())
        }
        val all = vm.items
        var peer by remember { mutableStateOf("") }
        val peers =
            remember(all, vm.tab) {
                if (vm.tab == 2) all.map { it.peer }.distinct().filter { it.isNotBlank() }
                else emptyList()
            }
        val activePeer = peer.takeIf { it in peers }.orEmpty()
        if (peers.isNotEmpty())
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(listOf("") + peers) { name ->
                    FilterChip(
                        selected = name == activePeer,
                        onClick = { peer = name },
                        shape = soft,
                        label = {
                            Text(
                                if (name.isEmpty()) "Все сессии" else name,
                                Modifier.widthIn(max = 200.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        val lines =
            remember(all, activePeer) {
                if (activePeer.isEmpty()) all else all.filter { it.peer == activePeer }
            }
        val partial = vm.partial
        val pageStates = remember { List(3) { LazyListState() } }
        val state = pageStates[vm.tab]
        LaunchedEffect(peer) { if (vm.tab == 2) state.scrollToItem(0) }
        val reverse = vm.tab != 1
        val display =
            remember(lines, reverse) {
                val rows = timeline(lines)
                if (reverse) rows.asReversed() else rows
            }
        val scope = rememberCoroutineScope()
        if (vm.tab == 1 && lines.isNotEmpty()) {
            val done = lines.count { it.done }
            val progress by
                animateFloatAsState(done.toFloat() / lines.size, tween(260), label = "Задачи")
            Column(Modifier.fillMaxWidth().padding(18.dp, 12.dp)) {
                Text("Выполнено $done из ${lines.size}", color = mint, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().clip(soft),
                    trackColor = panel,
                )
            }
        }
        if (lines.isEmpty() && partial.isBlank())
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (vm.detailLoading) CircularProgressIndicator()
                else
                    EmptyPane(
                        listOf("Начните диалог", "План пока пуст", "Переписки пока нет")[vm.tab],
                        listOf(
                            if (vm.role == "developer") "Напишите агенту, что нужно сделать."
                            else "Здесь появятся сообщения агента.",
                            "Здесь появятся задачи и ход их выполнения.",
                            "Сообщения между агентами появятся здесь.",
                        )[vm.tab],
                    )
            }
        else
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = state,
                    reverseLayout = reverse,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (partial.isNotBlank()) item { Message(Line("Агент", partial)) }
                    display.forEach { entry ->
                        if (entry.steps.isEmpty()) {
                            item(key = entry.key) {
                                when (vm.tab) {
                                    1 -> Task(entry.line)
                                    2 -> Exchange(entry.line)
                                    else -> Message(entry.line)
                                }
                            }
                        } else {
                            val open = vm.expanded[chat.id to entry.key] == true
                            // Reverse layout places the first item at the bottom.
                            if (open && entry.steps.size > 4)
                                item(key = entry.key + "/end") {
                                    TextButton(
                                        shape = soft,
                                        onClick = { vm.toggle(chat.id, entry.key) },
                                    ) {
                                        Icon(Icons.Default.KeyboardArrowUp, null)
                                        Text("Свернуть шаги")
                                    }
                                }
                            if (open)
                                items(
                                    entry.steps.size,
                                    key = { "${entry.key}/${entry.steps.lastIndex - it}" },
                                ) { index ->
                                    val n = entry.steps.lastIndex - index
                                    val id = "${entry.key}/$n"
                                    val line = entry.steps[n]
                                    val show = vm.expanded[chat.id to id] == true
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .padding(start = 12.dp)
                                            .background(panel, soft)
                                    ) {
                                        Fold("${n + 1}.  " + line.label, show, blue) {
                                            vm.toggle(chat.id, id)
                                        }
                                        if (show)
                                            SelectionContainer {
                                                Text(
                                                    line.text,
                                                    Modifier.padding(14.dp, 0.dp, 14.dp, 14.dp),
                                                    fontSize = 13.sp,
                                                    lineHeight = 19.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                )
                                            }
                                    }
                                }
                            item(key = entry.key) {
                                val names =
                                    entry.steps
                                        .groupingBy { it.label }
                                        .eachCount()
                                        .map { (name, count) ->
                                            if (count > 1) "$name ×$count" else name
                                        }
                                val label =
                                    stepCount(entry.steps.size) +
                                        "  ·  " +
                                        names.joinToString(", ", limit = 3)
                                Fold(label, open, mint) { vm.toggle(chat.id, entry.key) }
                            }
                        }
                    }
                    if (vm.tab == 0 && lines.size >= 500)
                        item { Text("Последние 500 сообщений", color = muted, fontSize = 12.sp) }
                }
                val scrolled by
                    remember(state) {
                        derivedStateOf {
                            state.firstVisibleItemIndex > 0 ||
                                state.firstVisibleItemScrollOffset > 250
                        }
                    }
                if (reverse && scrolled)
                    FilledTonalIconButton(
                        shape = soft,
                        onClick = { scope.launch { state.animateScrollToItem(0) } },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, "К последнему сообщению")
                    }
            }
        if ((chat.running || chat.paused) && !typing)
            Row(
                Modifier.fillMaxWidth().background(panel).then(gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (chat.queue > 0) "Очередь · " + chat.queue
                    else if (chat.paused) "Пауза" else "В работе",
                    color = muted,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    shape = soft,
                    onClick = { vm.control(chat, false) },
                    enabled = vm.online && vm.role != "viewer" && !vm.busy,
                ) {
                    Text(if (chat.paused) "Продолжить" else "Пауза")
                }
                TextButton(
                    shape = soft,
                    onClick = { stop = true },
                    enabled = vm.role != "viewer" && vm.online && !vm.busy,
                ) {
                    Text("Стоп", color = MaterialTheme.colorScheme.error)
                }
            }
        if (vm.tab == 0 && vm.role == "developer" && !vm.directPrompts && !typing)
            Text(
                if (vm.busy) "Подтвердите на ПК · brremote approve ID"
                else
                    "Старый доступ · для прямой отправки обновите Remote и выдайте developer заново",
                color = muted,
                modifier = gutter,
            )
        if (vm.tab == 0 && vm.role == "developer" && (chat.question || !typing))
            ChatActions(vm, chat)
        if (vm.tab == 0 && chat.question && vm.ask == null && !vm.detailLoading) {
            Text(
                "Откройте вопрос на ПК, чтобы продолжить.",
                Modifier.fillMaxWidth().background(panel).padding(16.dp),
                color = blue,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        var focused by remember { mutableStateOf(false) }
        val outline by
            animateColorAsState(
                if (focused) mint.copy(alpha = .75f) else hairline,
                tween(160),
                label = "Фокус",
            )
        if (vm.tab == 0 && vm.role == "developer" && !chat.question)
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .background(panel, tile)
                    .border(1.dp, outline, tile)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val draft = vm.drafts[chat.id].orEmpty()
                TextField(
                    value = draft,
                    onValueChange = { vm.drafts[chat.id] = it.take(32000) },
                    maxLines = if (compact || LocalDensity.current.fontScale > 1.25f) 2 else 4,
                    modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
                    placeholder = {
                        Text(if (chat.running) "Добавить в очередь…" else "Написать агенту…")
                    },
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                )
                FilledIconButton(
                    shape = soft,
                    onClick = {
                        vm.send(chat)
                        focus.clearFocus()
                    },
                    enabled = vm.online && !vm.busy && draft.isNotBlank(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Отправить")
                }
            }
    }
    if (stop)
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { stop = false },
            title = { Text("Остановить агента?") },
            text = { Text("Текущий ответ прервётся. Изменения файлов останутся.") },
            confirmButton = {
                TextButton(
                    shape = soft,
                    onClick = {
                        stop = false
                        vm.control(chat, true)
                    },
                ) {
                    Text("Остановить")
                }
            },
            dismissButton = {
                TextButton(shape = soft, onClick = { stop = false }) { Text("Отмена") }
            },
        )
}

@Composable
private fun Message(line: Line) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start,
    ) {
        if (!line.mine)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (line.agent || line.label == "Агент") BrandMark(22)
                Text(
                    line.label,
                    Modifier.padding(horizontal = 6.dp),
                    color = if (line.mine) mint else blue,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
        if (!line.mine) Spacer(Modifier.height(8.dp))
        SelectionContainer {
            val shape =
                if (line.mine)
                    Modifier.padding(start = 32.dp)
                        .background(
                            Color(0xFF1B3B35),
                            RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp),
                        )
                        .padding(12.dp)
                else if (line.agent || line.label == "Агент") Modifier
                else Modifier.background(panel, soft).padding(12.dp)
            if (line.agent || line.label == "Агент") AgentMarkdown(line.text)
            else
                Text(
                    line.text,
                    shape,
                    lineHeight = 23.sp,
                    color = if (line.done) muted else MaterialTheme.colorScheme.onBackground,
                )
        }
    }
}

@Composable
private fun Fold(label: String, open: Boolean, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(soft)
            .background(tint.copy(alpha = .07f))
            .semantics { stateDescription = if (open) "Развёрнуто" else "Свёрнуто" }
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(tint)
        Text(
            label,
            Modifier.weight(1f).padding(horizontal = 10.dp),
            color = tint,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            maxLines = if (open) 5 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        val angle by animateFloatAsState(if (open) 180f else 0f, tween(180), label = "Шаги")
        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.rotate(angle), tint = tint)
    }
}

@Composable
private fun Task(line: Line) {
    val tint = if (line.done) mint else if (line.label.endsWith("· В работе")) gold else muted
    Row(Modifier.fillMaxWidth().background(panel, tile).padding(16.dp)) {
        Box(Modifier.size(22.dp).border(1.dp, tint, soft), contentAlignment = Alignment.Center) {
            if (line.done) Icon(Icons.Default.Check, "Завершено", Modifier.size(16.dp), tint = mint)
            else if (tint == gold) Dot(gold)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(line.label, color = tint, fontSize = 12.sp)
            SelectionContainer {
                Text(
                    line.text,
                    color = if (line.done) muted else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun Exchange(line: Line) {
    val tint = if (line.mine) mint else blue
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(tint)
            Text(
                line.label,
                Modifier.padding(start = 7.dp),
                color = tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(6.dp))
        SelectionContainer {
            Text(
                line.text,
                Modifier.fillMaxWidth(.93f)
                    .background(tint.copy(alpha = .11f), soft)
                    .padding(14.dp),
                lineHeight = 23.sp,
            )
        }
    }
}
