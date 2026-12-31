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
    val preview = vm.mockup
    if (preview != null) {
        MockupScreen(preview, vm::closeMockup)
        return
    }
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
            if (vm.tab == 0 && vm.previewTitle.isNotEmpty()) {
                TextButton(onClick = vm::openMockup, enabled = vm.online && !vm.previewLoading, shape = soft) {
                    Text(if (vm.previewLoading) "Открываю…" else "Макет")
                }
            }
        }
        if (vm.pageFailed) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Не удалось обновить чат", Modifier.weight(1f), color = gold, fontSize = 13.sp)
                TextButton(onClick = vm::retryPage, enabled = vm.online && !vm.detailLoading, shape = soft) {
                    Text("Повторить")
                }
            }
        }
        if (!typing)
            RailTabs(listOf("Чат", "Задачи", "Intercom"), vm.tab) {
                focus.clearFocus()
                vm.select(chat, it)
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
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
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
        val page = vm.tab
        val state = remember(chat.id, page) {
            val position = vm.history.position(chat, page)
            LazyListState(position.index, position.offset)
        }
        DisposableEffect(chat.id, page, state) {
            onDispose {
                vm.history.rememberPosition(chat, page,
                    Viewport(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset))
            }
        }
        var previousPeer by remember { mutableStateOf(peer) }
        LaunchedEffect(peer) {
            if (page == 2 && previousPeer != peer) state.scrollToItem(0)
            previousPeer = peer
        }
        // The list is reversed. Older rows are at the high-index end.
        LaunchedEffect(chat.id, state, vm.tab) {
            if (vm.tab != 0) return@LaunchedEffect
            var moved = false
            snapshotFlow {
                val layout = state.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                val nearTop = last >= 0 && last >= layout.totalItemsCount - 5
                if (nearTop && !vm.olderFailed && !vm.olderLoading && !vm.detailLoading &&
                    (state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0))
                    vm.firstMessage to state.isScrollInProgress else 0 to state.isScrollInProgress
            }.collect { (before, scrolling) ->
                if (scrolling) moved = true
                if (moved && before > 0) vm.older()
            }
        }
        val reverse = vm.tab != 1
        val display =
            remember(lines, vm.tab) {
                if (vm.tab == 0) timeline(lines).asReversed() else emptyList()
            }
        val sections =
            remember(lines, vm.tab) {
                if (vm.tab == 1) lines.groupBy { it.planIndex } else emptyMap()
            }
        val thread = remember(lines, vm.tab) { if (vm.tab == 2) threadRows(lines) else emptyList() }
        val scope = rememberCoroutineScope()
        if (vm.tab == 1 && lines.isNotEmpty()) PlanSummary(lines)
        if (lines.isEmpty() && partial.isBlank())
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (vm.detailLoading) Spacer(Modifier.size(1.dp))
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(if (vm.tab == 0) 10.dp else 0.dp),
                ) {
                    if (vm.tab == 1) {
                        sections.forEach { (id, tasks) ->
                            val name = tasks.first().label
                            val key = "plan:$id:$name"
                            val closed = vm.expanded[chat.id to key] == true
                            item(key = key) {
                                PlanTitle(name, tasks, closed) { vm.toggle(chat.id, key) }
                            }
                            if (!closed)
                                itemsIndexed(tasks, key = { i, _ -> "$key/$i" }) { i, line ->
                                    TaskItem(line, i == tasks.lastIndex)
                                }
                        }
                    }
                    if (vm.tab == 2)
                        itemsIndexed(thread, key = { _, row -> row.key }) { _, row ->
                            Bubble(row, activePeer.isEmpty()) {
                                row.target?.let { scope.launch { state.animateScrollToItem(it) } }
                            }
                        }
                    if (partial.isNotBlank()) item { Message(Line("Агент", partial)) }
                    display.forEach { entry ->
                        val group = entry.line
                        val total = if (group.block.isEmpty()) entry.steps.size else group.stepTotal
                        if (total == 0) {
                            item(key = entry.key) { Message(entry.line) }
                        } else {
                            val open = vm.expanded[chat.id to entry.key] == true
                            // Reverse layout places the first item at the bottom.
                            if (open && total > 4)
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
                                    total,
                                    key = { "${entry.key}/${total - 1 - it}" },
                                ) { index ->
                                    val n = total - 1 - index
                                    val id = "${entry.key}/$n"
                                    val line = if (group.block.isEmpty()) entry.steps[n]
                                        else vm.step(chat, group, n)
                                    if (line == null) {
                                        val error = vm.stepFailed(chat, group, n)
                                        LaunchedEffect(group.block, n, vm.online, vm.detailLoading, error) {
                                            if (!error) vm.loadSteps(chat, group, n)
                                        }
                                        TextButton(enabled = error, onClick = { vm.loadSteps(chat, group, n) }) {
                                            Text("${n + 1}. " + if (error) "Повторить загрузку" else "…", color = muted)
                                        }
                                        return@items
                                    }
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
                                    stepCount(total) +
                                        "  ·  " +
                                        (if (group.block.isEmpty()) names.joinToString(", ", limit = 3) else group.text)
                                Fold(label, open, mint) { vm.toggle(chat.id, entry.key) }
                            }
                        }
                    }
                    if (vm.tab == 0 && vm.firstMessage > 0)
                        item(key = "history-start") {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = vm::older, enabled = !vm.olderLoading) {
                                    Text(when {
                                        vm.olderFailed -> "Повторить загрузку"
                                        vm.olderLoading -> "Загружаем историю…"
                                        else -> "Ранние сообщения"
                                    }, color = muted, fontSize = 12.sp)
                                }
                            }
                        }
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
        if (!line.mine) Spacer(Modifier.height(4.dp))
        SelectionContainer {
            val shape =
                if (line.mine)
                    Modifier.padding(start = 32.dp)
                        .background(
                            Color(0xFF1B3B35),
                            RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp),
                        )
                        .padding(horizontal = 11.dp, vertical = 8.dp)
                else if (line.agent || line.label == "Агент") Modifier
                else Modifier.background(panel, soft).padding(horizontal = 11.dp, vertical = 8.dp)
            if (line.agent || line.label == "Агент") AgentMarkdown(line.text)
            else
                Text(
                    line.text,
                    shape,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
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
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
