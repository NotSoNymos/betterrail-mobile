package dev.betterrail.mobile

import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Inbox(vm: RailModel, listState: LazyListState = rememberLazyListState()) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var newChat by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Chat?>(null) }
    val desktop = vm.desktop.orEmpty()
    val blocks =
        remember(vm.chats, vm.desktop, vm.showAll) {
            tabBlocks(vm.chats, vm.desktop.orEmpty(), vm.showAll)
        }
    val count =
        remember(vm.chats, vm.desktop) {
            tabBlocks(vm.chats, desktop, false).sumOf { it.chats.size }
        }
    val overrides = remember(vm.project?.id, vm.desktop) { mutableStateMapOf<String, Boolean>() }
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(
                drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
                drawerContainerColor = panel,
                windowInsets = WindowInsets(0),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    BrandMark(40)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(
                            "BetterRail",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Проекты · ${vm.projects.size}",
                            color = muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(bottom = 12.dp))
                LazyColumn(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    items(vm.projects, key = { it.id }) { project ->
                        NavigationDrawerItem(
                            shape = soft,
                            icon = {
                                BadgeLetter(
                                    project.name.take(1).uppercase(),
                                    if (vm.project?.id == project.id) mint else muted,
                                )
                            },
                            label = {
                                Text(project.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            selected = vm.project?.id == project.id,
                            onClick = {
                                if (vm.online && vm.project?.id != project.id) vm.choose(project)
                                scope.launch { drawer.close() }
                            },
                        )
                    }
                }
                TextButton(
                    shape = soft,
                    onClick = {
                        settings = true
                        scope.launch { drawer.close() }
                    },
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                ) {
                    Icon(Icons.Default.Settings, null)
                    Text("Подключение", Modifier.padding(start = 10.dp))
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth()
                    .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { scope.launch { drawer.open() } }) {
                    Icon(Icons.Default.Menu, "Проекты")
                }
                Column(
                    Modifier.weight(1f)
                        .clickable { scope.launch { drawer.open() } }
                        .heightIn(min = 48.dp)
                        .padding(start = 4.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        vm.project?.name ?: "Проекты",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(if (vm.online) mint else gold)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (vm.online) "На связи" else vm.connectionHint,
                            color = if (vm.online) mint else gold,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            lineHeight = 16.sp,
                        )
                    }
                }
                IconButton(onClick = vm::refresh, enabled = vm.online && !vm.loading) {
                    Icon(Icons.Default.Refresh, "Обновить")
                }
                if (vm.role == "developer")
                    FilledIconButton(
                        shape = soft,
                        onClick = {
                            if (vm.project?.loose == true && vm.allProjects) vm.create(null)
                            else if (vm.spaces.size == 1) vm.create(vm.spaces.single())
                            else newChat = true
                        },
                        enabled = vm.online && !vm.busy && !vm.loading,
                    ) {
                        Icon(Icons.Default.Add, "Новый чат")
                    }
            }
            RailTabs(
                listOf("Вкладки ПК  $count", if (vm.allLoaded) "Все чаты  ${vm.chats.size}" else "Все чаты"),
                if (vm.showAll) 1 else 0,
            ) {
                vm.showChats(it == 1)
            }
            Box(Modifier.fillMaxWidth().height(2.dp)) {
                if (vm.loading && blocks.isEmpty()) LinearProgressIndicator(Modifier.fillMaxSize())
            }
            if (blocks.isEmpty()) {
                if (vm.loading) EmptyPane("Загружаем чаты", "Ожидаем ответ ПК", Modifier.weight(1f))
                else
                    EmptyPane(
                        when {
                            !vm.online -> "Нет связи с ПК"
                            vm.projects.isEmpty() -> "Нет доступных проектов"
                            vm.allLoaded && vm.chats.isEmpty() -> "Здесь пока нет чатов"
                            vm.revision.isBlank() -> "Окно ПК не подключено"
                            else -> "Нет открытых вкладок"
                        },
                        when {
                            !vm.online -> "Проверьте подключение и службу Remote Host."
                            vm.projects.isEmpty() -> "Проверьте права устройства в BetterRail."
                            vm.allLoaded && vm.chats.isEmpty() && vm.role == "developer" ->
                                "Нажмите + вверху, чтобы начать диалог."
                            vm.chats.isEmpty() -> "Выберите другой проект через меню."
                            else ->
                                "Откройте BetterRail на компьютере или перейдите в раздел «Все чаты»."
                        },
                        Modifier.weight(1f),
                    )
            } else
                LazyColumn(
                    state = listState,
                    contentPadding =
                        PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                ) {
                    blocks.forEach { block ->
                        val group = block.group
                        val folded =
                            group != null && !vm.showAll && (overrides[group.id] ?: group.folded)
                        if (group != null)
                            item(key = "header:" + block.chats.first().id, contentType = "group") {
                                Column(
                                    Modifier.animateItem()
                                        .padding(top = 8.dp)
                                        .clip(
                                            if (folded) tile
                                            else
                                                RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
                                        )
                                        .background(panel)
                                ) {
                                    GroupHeading(
                                        group,
                                        block.chats,
                                        folded,
                                        !vm.busy,
                                        !vm.showAll,
                                    ) {
                                        if (vm.canEditTabs)
                                            vm.editTab(
                                                block.chats.first(),
                                                "fold",
                                                folded = !folded,
                                            )
                                        else overrides[group.id] = !folded
                                    }
                                }
                            }
                        if (!folded)
                            itemsIndexed(
                                block.chats,
                                key = { _, chat -> chat.id },
                                contentType = { _, _ -> "chat" },
                            ) { n, c ->
                                val local =
                                    if (vm.revision.isBlank() && vm.showAll)
                                        vm.group[c.id].orEmpty()
                                    else ""
                                val start = n == 0 && group == null
                                val end = n == block.chats.lastIndex
                                val top = if (start) 14.dp else 0.dp
                                val bottom = if (end) 14.dp else 0.dp
                                val meta =
                                    listOf(
                                            local,
                                            c.space.name.takeIf { vm.spaces.size > 1 }.orEmpty(),
                                            c.model,
                                        )
                                        .filter(String::isNotBlank)
                                        .distinct()
                                        .joinToString("  ·  ")
                                Column(
                                    Modifier.animateItem()
                                        .padding(top = if (start) 8.dp else 0.dp)
                                        .clip(RoundedCornerShape(top, top, bottom, bottom))
                                        .background(panel)
                                ) {
                                    ChatRow(
                                        c,
                                        group?.let { tones[it.color] },
                                        meta,
                                        vm.current?.id == c.id,
                                        vm.busy,
                                        { vm.select(c) },
                                        if (vm.canEditTabs) ({ target = c }) else null,
                                    )
                                    if (!end)
                                        HorizontalDivider(
                                            Modifier.padding(start = 50.dp),
                                            color = hairline,
                                            thickness = Dp.Hairline,
                                        )
                                }
                            }
                    }
                }
        }
    }
    if (newChat)
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { newChat = false },
            title = { Text("Где начать чат?") },
            text = {
                LazyColumn {
                    if (vm.allProjects && vm.project?.loose == true)
                        item {
                            TextButton(
                                shape = soft,
                                onClick = {
                                    newChat = false
                                    vm.create(null)
                                },
                            ) {
                                Text("Без проекта")
                            }
                        }
                    items(vm.spaces) { w ->
                        TextButton(
                            shape = soft,
                            onClick = {
                                newChat = false
                                vm.create(w)
                            },
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BadgeLetter(w.name.take(1).uppercase(), blue)
                                Text(w.name, Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = soft, onClick = { newChat = false }) { Text("Закрыть") }
            },
        )
    if (settings)
        ModalBottomSheet(
            shape = sheet,
            onDismissRequest = { settings = false },
            containerColor = panel,
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Banner("Подключение", if (vm.online) "На связи" else vm.connectionHint)
                Text(
                    if (vm.revision.isBlank()) "Вкладки · нет подключения к окну ПК"
                    else if (vm.canEditTabs) "Вкладки · двусторонняя синхронизация"
                    else "Вкладки · только просмотр",
                    color = if (vm.revision.isBlank()) gold else mint,
                )
                HorizontalDivider()
                Text("Сервер Relay", color = muted, fontSize = 13.sp)
                SelectionContainer { Text(vm.profile?.relay.orEmpty()) }
                Text("Режим доступа", color = muted, fontSize = 13.sp)
                Text(
                    when (vm.role) {
                        "developer" -> "Разработчик"
                        "viewer" -> "Только просмотр"
                        "operator" -> "Оператор"
                        else -> vm.role
                    }
                )
                Text("Отпечаток ключа ПК", color = muted, fontSize = 13.sp)
                SelectionContainer {
                    Text(
                        vm.profile?.pin.orEmpty().chunked(8).joinToString(" "),
                        Modifier.fillMaxWidth().background(bg, soft).padding(14.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = blue,
                    )
                }
                HorizontalDivider()
                TextButton(
                    shape = soft,
                    onClick = { forget = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Забыть ПК", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    if (forget)
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { forget = false },
            title = { Text("Забыть компьютер?") },
            text = {
                Text(
                    "С телефона удалятся ключ подключения и локальные группы. Отзовите доступ устройства и на ПК."
                )
            },
            confirmButton = {
                TextButton(
                    shape = soft,
                    onClick = {
                        forget = false
                        settings = false
                        vm.disconnect()
                    },
                ) {
                    Text("Забыть ПК", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(shape = soft, onClick = { forget = false }) { Text("Отмена") }
            },
        )
    target?.let { chat ->
        val tabs = desktop.filter { it.workspaceId == chat.space.id }
        val index = tabs.indexOfFirst { it.sessionId == chat.id }
        val own = tabs.getOrNull(index)?.group
        val groups = tabs.mapNotNull { it.group }.distinctBy { it.id }
        var mode by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var color by remember { mutableIntStateOf(0) }
        ModalBottomSheet(
            shape = sheet,
            onDismissRequest = { target = null },
            containerColor = panel,
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(16.dp)
            ) {
                Text(
                    chat.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                if (mode.isNotBlank()) {
                    OutlinedTextField(
                        name,
                        { name = it.take(80) },
                        singleLine = true,
                        label = { Text("Название группы") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 12.dp)
                    ) {
                        tones.forEachIndexed { i, tint ->
                            Box(
                                Modifier.size(48.dp)
                                    .semantics { contentDescription = toneNames[i] }
                                    .selectable(color == i, role = Role.RadioButton) { color = i }
                                    .padding(5.dp)
                                    .background(tint.copy(alpha = .18f), soft)
                                    .border(
                                        1.dp,
                                        if (color == i) tint else Color.Transparent,
                                        soft,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (i == color) Icon(Icons.Default.Check, null, tint = tint)
                                else
                                    Box(
                                        Modifier.size(16.dp)
                                            .background(tint, RoundedCornerShape(5.dp))
                                    )
                            }
                        }
                    }
                    Row {
                        Button(
                            shape = soft,
                            enabled = name.isNotBlank() && vm.canEditTabs && !vm.busy,
                            onClick = {
                                vm.editTab(chat, mode, title = name.trim(), color = color)
                                target = null
                            },
                        ) {
                            Text("Сохранить")
                        }
                        TextButton(shape = soft, onClick = { mode = "" }) { Text("Назад") }
                    }
                } else if (index < 0) {
                    MenuRow("Открыть вкладку на ПК") {
                        vm.editTab(chat, "open")
                        target = null
                    }
                } else {
                    val peers =
                        if (own == null) emptyList() else tabs.filter { it.group?.id == own.id }
                    val start =
                        if (own == null) index else tabs.indexOfFirst { it.group?.id == own.id }
                    val end =
                        if (own == null) index else tabs.indexOfLast { it.group?.id == own.id }
                    val subject = if (own == null) "Вкладку" else "Группу"
                    tabs.getOrNull(start - 1)?.let { prev ->
                        MenuRow("$subject выше") {
                            vm.editTab(chat, "blockBefore", prev.sessionId)
                            target = null
                        }
                    }
                    tabs.getOrNull(end + 1)?.let { next ->
                        MenuRow("$subject ниже") {
                            vm.editTab(chat, "blockAfter", next.sessionId)
                            target = null
                        }
                    }
                    val n = peers.indexOfFirst { it.sessionId == chat.id }
                    peers.getOrNull(n - 1)?.let { prev ->
                        MenuRow("Выше в группе") {
                            vm.editTab(chat, "before", prev.sessionId)
                            target = null
                        }
                    }
                    peers.getOrNull(n + 1)?.let { next ->
                        MenuRow("Ниже в группе") {
                            vm.editTab(chat, "after", next.sessionId)
                            target = null
                        }
                    }
                    if (own != null) {
                        MenuRow("Изменить группу «${own.title}»", tones[own.color]) {
                            name = own.title
                            color = own.color
                            mode = "edit"
                        }
                        MenuRow("Исключить из группы") {
                            vm.editTab(chat, "leave")
                            target = null
                        }
                    }
                    MenuRow("Создать группу") {
                        name = ""
                        color = groups.size % 6
                        mode = "create"
                    }
                    groups
                        .filter { it.id != own?.id }
                        .forEach { g ->
                            MenuRow("В группу «${g.title}»", tones[g.color]) {
                                vm.editTab(chat, "join", g.id)
                                target = null
                            }
                        }
                    MenuRow("Закрыть вкладку на ПК", MaterialTheme.colorScheme.error) {
                        vm.editTab(chat, "close")
                        target = null
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, color: Color = mint, onClick: () -> Unit) {
    HorizontalDivider(color = Color(0xFF293444))
    Text(
        label,
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 14.dp),
        color = color,
    )
}
