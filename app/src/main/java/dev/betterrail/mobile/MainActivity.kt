package dev.betterrail.mobile

import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

private val bg = Color(0xFF0C1118)
private val panel = Color(0xFF171F2A)
private val mint = Color(0xFF74E1BF)
private val muted = Color(0xFFA4B3C5)
private val gold = Color(0xFFEAC489)
private val palette = listOf(mint, Color(0xFF98C6EB), Color(0xFFCAB2F0), gold, Color(0xFFE9A7AD))
private val soft = RoundedCornerShape(3.dp)
private val gutter = Modifier.padding(horizontal = 18.dp)

class SecureScanner : com.journeyapps.barcodescanner.CaptureActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        super.onCreate(savedInstanceState)
    }
}

class MainActivity : ComponentActivity() {
    private val vm by viewModels<RailModel>()
    private var unlocked by mutableStateOf(false)
    private var reason by mutableStateOf("")
    private var auth: CancellationSignal? = null
    private var invitation: String? = null
    private val scanner = registerForActivityResult(ScanContract()) { invitation = it.contents }

    fun scan(options: ScanOptions) {
        scanner.launch(options.setCaptureActivity(SecureScanner::class.java))
    }

    private val credentials =
        registerForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
        ) {
            auth = null
            if (it.resultCode == RESULT_OK) unlockNow() else invitation = null
        }

    private fun unlockNow() {
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        unlocked = true
        reason = ""
        window.decorView.removeCallbacks(timeout)
        window.decorView.postDelayed(timeout, 240000)
        consumeInvitation()
    }

    private val timeout = Runnable { lock() }

    private fun lock() {
        window.decorView.removeCallbacks(timeout)
        unlocked = false
        vm.lock()
    }

    override fun onStop() {
        lock()
        super.onStop()
    }

    override fun onDestroy() {
        auth?.cancel()
        auth = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (invitation != null && !unlocked) authenticate()
        if (unlocked) consumeInvitation()
    }

    private fun consumeInvitation() {
        val raw = invitation
        invitation = null
        if (raw != null) vm.preview(raw) else vm.unlock()
    }

    @Suppress("DEPRECATION")
    private fun authenticate() {
        if (auth != null) return
        val signal = CancellationSignal()
        auth = signal
        if (Build.VERSION.SDK_INT < 30) {
            val intent =
                getSystemService(android.app.KeyguardManager::class.java)
                    .createConfirmDeviceCredentialIntent(
                        "BetterRail",
                        "Подтвердите блокировку экрана",
                    )
            if (intent != null) credentials.launch(intent)
            else {
                auth = null
                reason = "Настройте PIN или пароль блокировки экрана"
            }
            return
        }
        val prompt =
            BiometricPrompt.Builder(this)
                .setTitle("Открыть BetterRail")
                .setAllowedAuthenticators(
                    Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL
                )
        prompt
            .build()
            .authenticate(
                signal,
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationError(code: Int, message: CharSequence) {
                        if (auth !== signal) return
                        auth = null
                        reason = message.toString()
                        invitation = null
                    }

                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) {
                        if (auth !== signal) return
                        auth = null
                        unlockNow()
                    }
                },
            )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        window.decorView.filterTouchesWhenObscured = true
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                shapes = Shapes(soft, soft, soft, soft, soft),
                colorScheme =
                    darkColorScheme(
                        primary = mint,
                        background = bg,
                        surface = panel,
                        onPrimary = Color(0xFF06271F),
                        onBackground = Color(0xFFF0F4EF),
                        surfaceVariant = panel,
                        secondary = blue,
                        secondaryContainer = Color(0xFF21413F),
                        onSecondaryContainer = mint,
                        surfaceContainerHigh = panel,
                        onSurface = Color(0xFFE9EFF7),
                        onSurfaceVariant = muted,
                        outline = Color(0xFF425064),
                    )
            ) {
                Surface(Modifier.fillMaxSize(), color = bg) {
                    if (unlocked) App(vm)
                    else Column(
                        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(26.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Banner("BetterRail", "Доступ заблокирован")
                        Spacer(Modifier.height(24.dp))
                        Text(reason, color = muted)
                        Spacer(Modifier.height(24.dp))
                        Button(shape = soft, onClick = ::authenticate, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                            Icon(Icons.Default.Lock, null)
                            Spacer(Modifier.width(10.dp))
                            Text("Разблокировать")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun App(vm: RailModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.error) {
        vm.error?.let {
            snack.showSnackbar(it)
            vm.error = null
        }
    }
    BackHandler(vm.current != null) { vm.select(null) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        val wide = maxWidth >= 760.dp
        val chat = vm.current
        if (vm.profile == null) Pairing(vm)
        else
            Row(Modifier.fillMaxSize()) {
                if (wide || chat == null)
                    Box(if (wide) Modifier.width(342.dp) else Modifier.fillMaxWidth()) { Inbox(vm) }
                if (wide) VerticalDivider(color = panel)
                if (chat != null) key(chat.id) { Conversation(vm, chat) }
                else if (wide)
                    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.widthIn(max = 420.dp)) { Banner("Выберите чат", "Сессии доступны слева") }
                    }
            }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Pairing(vm: RailModel) {
    val activity = LocalContext.current as MainActivity
    vm.confirmRelay?.let { domain ->
        AlertDialog(shape = soft,
            onDismissRequest = { vm.cancelPair() },
            title = { Text("Доверяете этому серверу?") },
            text = { Text("Сверьте адрес с настройками своего Relay.\n\n$domain") },
            confirmButton = { TextButton(shape = soft, onClick = vm::confirmPair) { Text("Подключиться") } },
            dismissButton = { TextButton(shape = soft, onClick = vm::cancelPair) { Text("Отмена") } },
        )
    }
    var manual by remember { mutableStateOf(false) }
    var raw by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp)) {
        Banner("BetterRail", if (vm.pairing) "Сопряжение" else "Удалённый доступ")
        Spacer(Modifier.height(28.dp))
        Text(when {
            !vm.pairing -> "Подключите компьютер"
            vm.pin.isBlank() -> "Подключение…"
            else -> "Подтвердите подключение"
        }, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(18.dp))
        if (vm.pairing) {
            Text(
                if (vm.pin.isBlank()) "Устанавливаем защищённое соединение…"
                else "Введите код в панели удалённого доступа на ПК.",
                color = muted,
            )
            Text(
                vm.pin.chunked(4).joinToString("  "),
                fontSize = 30.sp,
                color = mint,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(shape = soft, onClick = vm::disconnect) { Text("Отменить") }
        } else {
            vm.pairFailure?.let { failure ->
                SelectionContainer {
                    Text("Сопряжение прервано\n$failure", color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf("Откройте настройки BetterRail на ПК и выберите «Удалённый доступ».",
                    "Нажмите «Подключить телефон». Отсканируйте QR-код в течение минуты.",
                    "Введите на ПК код с телефона.").forEachIndexed { i, label ->
                    Row {
                        BadgeLetter((i + 1).toString(), mint)
                        Text(label, Modifier.padding(start = 12.dp), color = muted, lineHeight = 22.sp)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(shape = soft,
                onClick = {
                    activity.scan(
                        ScanOptions()
                            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            .setPrompt("Наведите камеру на QR-код BetterRail")
                            .setOrientationLocked(false)
                            .setBeepEnabled(false)
                    )
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Text("Сканировать QR-код")
            }
            TextButton(shape = soft, onClick = { manual = !manual }) { Text("Ввести приглашение вручную") }
            if (manual) {
                OutlinedTextField(
                    raw,
                    { raw = it.take(2048) },
                    label = { Text("br9:…") },
                    maxLines = 3,
                )
                TextButton(shape = soft,
                    onClick = {
                        vm.preview(raw)
                        raw = ""
                    }
                ) {
                    Text("Подключиться")
                }
            }
            Spacer(Modifier.height(38.dp))
            Text(
                "Подключайте только свой компьютер. Команды агента выполняются на нём.",
                color = muted,
                fontSize = 13.sp,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Inbox(vm: RailModel) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var newChat by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Chat?>(null) }
    val desktop = vm.desktop.orEmpty()
    val blocks = remember(vm.chats, vm.desktop, vm.showAll) {
        tabBlocks(vm.chats, vm.desktop.orEmpty(), vm.showAll)
    }
    val count = blocks.sumOf { it.chats.size }
    val overrides = remember(vm.project?.id, vm.desktop) { mutableStateMapOf<String, Boolean>() }
    val tones = listOf(blue, Color(0xFFCAB2F0), mint, gold, Color(0xFFE9A7AD), Color(0xFF75D9E7))
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerShape = soft, drawerContainerColor = panel, windowInsets = WindowInsets(0)) {
                Text("Проекты", Modifier.padding(20.dp), fontSize = 23.sp, fontWeight = FontWeight.Bold)
                LazyColumn(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    items(vm.projects, key = { it.id }) { project ->
                        NavigationDrawerItem(shape = soft,
                            label = { Text(project.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            selected = vm.project?.id == project.id,
                            onClick = {
                                if (vm.online) vm.choose(project)
                                scope.launch { drawer.close() }
                            },
                        )
                    }
                }
                TextButton(shape = soft, onClick = { settings = true; scope.launch { drawer.close() } },
                    modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Icon(Icons.Default.Settings, null)
                    Text("Подключение", Modifier.padding(start = 10.dp))
                }
            }
        },
    ) {
    Column(Modifier.fillMaxHeight().padding(horizontal = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { scope.launch { drawer.open() } }) {
                Icon(Icons.Default.Menu, "Проекты")
            }
            Column(Modifier.weight(1f).clickable { scope.launch { drawer.open() } }) {
                Text(vm.project?.name ?: "Проекты", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (vm.online) "На связи" else vm.connectionHint,
                    color = if (vm.online) mint else gold, fontSize = 12.sp, maxLines = 1)
            }
            IconButton(onClick = vm::refresh, enabled = vm.online && !vm.loading) {
                Icon(Icons.Default.Refresh, "Обновить")
            }
            if (vm.role == "developer")
                FilledIconButton(shape = soft, onClick = {
                    if (vm.project?.loose == true && vm.allProjects) vm.create(null)
                    else if (vm.spaces.size == 1) vm.create(vm.spaces.single())
                    else newChat = true
                }, enabled = vm.online && !vm.busy && !vm.loading) {
                    Icon(Icons.Default.Add, "Новый чат")
                }
        }
        Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text((if (vm.showAll) "Все чаты" else "Вкладки ПК") + " · " + count,
                Modifier.weight(1f), color = muted, fontSize = 14.sp)
            TextButton(shape = soft, onClick = { vm.showAll = !vm.showAll }) {
                Text(if (vm.showAll) "Вкладки ПК" else "Показать все (${vm.chats.size})")
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxSize())
        }
        if (blocks.isEmpty() && !vm.loading)
            Text(
                if (!vm.online) "Ожидаем компьютер. Проверьте, что Remote запущен."
                else if (vm.projects.isEmpty()) "Нет доступных проектов"
                else if (vm.chats.isEmpty()) "В проекте пока нет чатов."
                else if (vm.revision.isBlank()) "Откройте BetterRail на ПК для синхронизации или нажмите «Показать все»."
                else "В этом проекте нет открытых вкладок ПК.",
                color = muted,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        LazyColumn {
            blocks.forEach { block ->
                val desktopGroup = block.group
                val folded = desktopGroup != null && !vm.showAll &&
                    (overrides[desktopGroup.id] ?: desktopGroup.folded)
                if (desktopGroup != null) {
                    item(key = "header:" + block.chats.first().id) {
                        val tint = tones[desktopGroup.color]
                        val pending = block.chats.count { it.question }
                        Row(Modifier.fillMaxWidth().clip(soft).background(tint.copy(alpha = .16f))
                            .clickable(enabled = !vm.showAll && !vm.busy) {
                                if (vm.canEditTabs) vm.editTab(block.chats.first(), "fold", folded = !folded)
                                else overrides[desktopGroup.id] = !folded
                            }
                            .heightIn(min = 44.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (!vm.showAll) Icon(if (folded) Icons.Default.KeyboardArrowDown
                                else Icons.Default.KeyboardArrowUp, if (folded) "Развернуть" else "Свернуть",
                                tint = tint)
                            Text(desktopGroup.title, Modifier.weight(1f).padding(horizontal = 8.dp),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint,
                                fontWeight = FontWeight.SemiBold)
                            if (pending > 0) Text("Ждут: $pending  ", color = blue, fontSize = 12.sp)
                            Text(block.chats.size.toString(), color = tint)
                        }
                    }
                }
                if (!folded) items(block.chats, key = { it.id }) { c ->
                val g = if (vm.revision.isBlank() && vm.showAll) vm.group[c.id].orEmpty() else ""
                val tint = desktopGroup?.let { tones[it.color] }
                    ?: palette[Math.floorMod(g.ifBlank { c.space.name }.hashCode(), palette.size)]
                Column {
                Row(
                    Modifier.fillMaxWidth()
                        .drawBehind {
                            if (desktopGroup != null) drawRect(tint, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height))
                        }
                        .background(
                            when {
                                vm.current?.id == c.id -> tint.copy(alpha = .18f)
                                c.question -> Color(0xFF172A42)
                                desktopGroup != null -> tint.copy(alpha = .08f)
                                else -> Color.Transparent
                            }
                        )
                        .clickable { vm.select(c) }
                        .heightIn(min = 48.dp).padding(start = 10.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val accent = when {
                        c.question -> blue
                        c.paused -> gold
                        c.running || c.queue > 0 -> mint
                        else -> muted.copy(alpha = .4f)
                    }
                    Dot(accent)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.title, fontWeight = FontWeight.Medium, fontSize = 15.sp,
                            lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val status = when {
                            c.question -> "Ждёт ответа"
                            c.paused -> "Пауза"
                            c.running -> "В работе"
                            c.queue > 0 -> "Очередь · ${c.queue}"
                            else -> ""
                        }
                        val meta = listOf(status, g, c.space.name.takeIf { vm.spaces.size > 1 }.orEmpty(), c.model)
                            .filter(String::isNotBlank).distinct().joinToString(" · ")
                        if (meta.isNotEmpty()) Text(meta, color = if (c.active) accent else if (g.isNotBlank()) tint else muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    if (vm.canEditTabs) IconButton(onClick = { target = c }, enabled = !vm.busy) {
                        Icon(Icons.Default.MoreVert, "Вкладка и группа", tint = muted)
                    } else Spacer(Modifier.width(10.dp))
                }
                HorizontalDivider(color = Color(0xFF222D39))
                }
                }
            }
        }
    }
    }
    if (newChat)
        AlertDialog(shape = soft,
            onDismissRequest = { newChat = false },
            title = { Text("Где начать чат?") },
            text = {
                LazyColumn {
                    if (vm.allProjects && vm.project?.loose == true)
                        item {
                            TextButton(shape = soft,
                                onClick = {
                                    newChat = false
                                    vm.create(null)
                                }
                            ) {
                                Text("Без проекта")
                            }
                        }
                    items(vm.spaces) { w ->
                        TextButton(shape = soft,
                            onClick = {
                                newChat = false
                                vm.create(w)
                            }
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    BadgeLetter(w.name.take(1).uppercase(), blue)
                                    Text(w.name, Modifier.padding(start = 12.dp))
                                }
                        }
                    }
                }
            },
            confirmButton = { TextButton(shape = soft, onClick = { newChat = false }) { Text("Закрыть") } },
        )
    if (settings) ModalBottomSheet(shape = soft, onDismissRequest = { settings = false }, containerColor = panel) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Banner("Подключение", if (vm.online) "На связи" else vm.connectionHint)
            Text(if (vm.revision.isBlank()) "Вкладки · нет подключения к окну ПК"
                else if (vm.canEditTabs) "Вкладки · двусторонняя синхронизация"
                else "Вкладки · только просмотр", color = if (vm.revision.isBlank()) gold else mint)
            Text("Сервер Relay", color = muted, fontSize = 13.sp)
            SelectionContainer { Text(vm.profile?.relay.orEmpty()) }
            Text("Режим доступа", color = muted, fontSize = 13.sp)
            Text(when(vm.role) {
                "developer" -> "Разработчик"
                "viewer" -> "Только просмотр"
                else -> vm.role
            })
            Text("Отпечаток ключа ПК", color = muted, fontSize = 13.sp)
            SelectionContainer {
                Text(vm.profile?.pin.orEmpty().chunked(8).joinToString(" "),
                    Modifier.fillMaxWidth().background(bg, soft).padding(14.dp),
                    fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = blue)
            }
            TextButton(shape = soft, onClick = { forget = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Забыть ПК", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (forget) AlertDialog(shape = soft,
        onDismissRequest = { forget = false },
        title = { Text("Забыть компьютер?") },
        text = { Text("С телефона удалятся ключ подключения и локальные группы. Отзовите доступ устройства и на ПК.") },
        confirmButton = { TextButton(shape = soft, onClick = { forget = false; settings = false; vm.disconnect() }) {
            Text("Забыть ПК", color = MaterialTheme.colorScheme.error)
        } },
        dismissButton = { TextButton(shape = soft, onClick = { forget = false }) { Text("Отмена") } },
    )
    target?.let { chat ->
        val tabs = desktop.filter { it.workspaceId == chat.space.id }
        val index = tabs.indexOfFirst { it.sessionId == chat.id }
        val own = tabs.getOrNull(index)?.group
        val groups = tabs.mapNotNull { it.group }.distinctBy { it.id }
        var mode by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var color by remember { mutableIntStateOf(0) }
        ModalBottomSheet(shape = soft, onDismissRequest = { target = null }, containerColor = panel) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(16.dp)) {
                Text(chat.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                if (mode.isNotBlank()) {
                    OutlinedTextField(name, { name = it.take(80) }, singleLine = true,
                        label = { Text("Название группы") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        tones.forEachIndexed { i, tint ->
                            Box(Modifier.weight(1f).height(44.dp).padding(2.dp)
                                .background(tint.copy(alpha = .3f)).clickable { color = i },
                                contentAlignment = Alignment.Center) {
                                if (i == color) Icon(Icons.Default.Check, "Выбран цвет", tint = tint)
                                else Box(Modifier.size(16.dp).background(tint))
                            }
                        }
                    }
                    Row {
                        Button(shape = soft, enabled = name.isNotBlank() && vm.canEditTabs && !vm.busy,
                            onClick = {
                                vm.editTab(chat, mode, title = name.trim(), color = color)
                                target = null
                            }) { Text("Сохранить") }
                        TextButton(shape = soft, onClick = { mode = "" }) { Text("Назад") }
                    }
                } else if (index < 0) {
                    MenuRow("Открыть вкладку на ПК") { vm.editTab(chat, "open"); target = null }
                } else {
                    val peers = if (own == null) emptyList() else tabs.filter { it.group?.id == own.id }
                    val start = if (own == null) index else tabs.indexOfFirst { it.group?.id == own.id }
                    val end = if (own == null) index else tabs.indexOfLast { it.group?.id == own.id }
                    val subject = if (own == null) "Вкладку" else "Группу"
                    tabs.getOrNull(start - 1)?.let { prev ->
                        MenuRow("$subject выше") { vm.editTab(chat,"blockBefore",prev.sessionId); target = null }
                    }
                    tabs.getOrNull(end + 1)?.let { next ->
                        MenuRow("$subject ниже") { vm.editTab(chat,"blockAfter",next.sessionId); target = null }
                    }
                    val n = peers.indexOfFirst { it.sessionId == chat.id }
                    peers.getOrNull(n - 1)?.let { prev ->
                        MenuRow("Выше в группе") { vm.editTab(chat,"before",prev.sessionId); target = null }
                    }
                    peers.getOrNull(n + 1)?.let { next ->
                        MenuRow("Ниже в группе") { vm.editTab(chat,"after",next.sessionId); target = null }
                    }
                    if (own != null) {
                        MenuRow("Изменить группу «${own.title}»", tones[own.color]) {
                            name = own.title; color = own.color; mode = "edit"
                        }
                        MenuRow("Исключить из группы") { vm.editTab(chat, "leave"); target = null }
                    }
                    MenuRow("Создать группу") { name = ""; color = groups.size % 6; mode = "create" }
                    groups.filter { it.id != own?.id }.forEach { g ->
                        MenuRow("В группу «${g.title}»", tones[g.color]) {
                            vm.editTab(chat,"join",g.id); target = null
                        }
                    }
                    MenuRow("Закрыть вкладку на ПК", MaterialTheme.colorScheme.error) {
                        vm.editTab(chat,"close"); target = null
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, color: Color = mint, onClick: () -> Unit) {
    HorizontalDivider(color = Color(0xFF293444))
    Text(label, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp), color = color)
}

@Composable
private fun Conversation(vm: RailModel, chat: Chat) {
    var stop by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(end = 8.dp, top = 6.dp, bottom = 6.dp),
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
                        chat.question -> if (vm.ask != null) "Ожидает ответа" else "Ожидает ответа на ПК"
                        chat.paused -> "На паузе"
                        chat.running -> "Агент работает"
                        else -> chat.space.name
                    }
                Text(
                    listOf(status, chat.model).filter { it.isNotBlank() }.joinToString(" · "),
                    color = if (!vm.online) gold else if (chat.question) blue else if (chat.paused) gold else mint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp,
                )
            }
            IconButton(onClick = vm::loadPage, enabled = vm.online && !vm.detailLoading) {
                Icon(Icons.Default.Refresh, "Обновить")
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 14.dp)
                .background(panel, soft)
                .padding(4.dp)
        ) {
            listOf("Чат", "Задачи", "Intercom").forEachIndexed { i, title ->
                Box(
                    Modifier.weight(1f)
                        .clip(soft)
                        .background(if (i == vm.tab) Color(0xFF264740) else panel)
                        .clickable { if (vm.tab != i) vm.select(chat, i) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(title, color = if (i == vm.tab) mint else muted, fontSize = 14.sp)
                }
            }
        }
        val all = vm.items
        var peer by remember { mutableStateOf("") }
        val peers = remember(all, vm.tab) {
            if (vm.tab == 2) all.map { it.peer }.distinct().filter { it.isNotBlank() } else emptyList()
        }
        val activePeer = peer.takeIf { it in peers }.orEmpty()
        if (peers.isNotEmpty()) LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(listOf("") + peers) { name ->
                FilterChip(selected = name == activePeer, onClick = { peer = name },
                    shape = soft, label = {
                        Text(if (name.isEmpty()) "Все сессии" else name,
                            Modifier.widthIn(max = 200.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    })
            }
        }
        val lines = remember(all, activePeer) {
            if (activePeer.isEmpty()) all else all.filter { it.peer == activePeer }
        }
        val partial = vm.partial
        val state = key(vm.tab, activePeer) { rememberLazyListState() }
        val reverse = vm.tab != 1
        val display = remember(lines, reverse) {
            val rows = timeline(lines)
            if (reverse) rows.asReversed() else rows
        }
        val scope = rememberCoroutineScope()
        if (vm.tab == 1 && lines.isNotEmpty()) {
            val done = lines.count { it.done }
            Column(Modifier.fillMaxWidth().padding(18.dp, 12.dp)) {
                Text("Выполнено $done из ${lines.size}", color = mint, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { done.toFloat() / lines.size },
                    modifier = Modifier.fillMaxWidth().clip(soft), trackColor = panel)
            }
        }
        if (lines.isEmpty() && partial.isBlank())
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (vm.detailLoading) CircularProgressIndicator()
                else
                    Text(
                        listOf(
                            "Напишите первое сообщение",
                            "План пока пуст",
                            "Сообщений между сессиями нет",
                        )[vm.tab],
                        color = muted,
                    )
            }
        else Box(Modifier.weight(1f).fillMaxWidth()) {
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
                        if (open && entry.steps.size > 4) item(key = entry.key + "/end") {
                            TextButton(shape = soft, onClick = { vm.toggle(chat.id, entry.key) }) {
                                Icon(Icons.Default.KeyboardArrowUp, null)
                                Text("Свернуть шаги")
                            }
                        }
                        if (open) items(entry.steps.size, key = { "${entry.key}/${entry.steps.lastIndex - it}" }) { index ->
                            val n = entry.steps.lastIndex - index
                            val id = "${entry.key}/$n"
                            val line = entry.steps[n]
                            val show = vm.expanded[chat.id to id] == true
                            Column(Modifier.fillMaxWidth().padding(start = 12.dp)
                                .background(panel, soft)) {
                                Fold("${n + 1}.  " + line.label, show, blue) { vm.toggle(chat.id, id) }
                                if (show) SelectionContainer {
                                    Text(line.text, Modifier.padding(14.dp, 0.dp, 14.dp, 14.dp),
                                        fontSize = 13.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                        item(key = entry.key) {
                            val names = entry.steps.groupingBy { it.label }.eachCount().map { (name, count) ->
                                if (count > 1) "$name ×$count" else name
                            }
                            val label = stepCount(entry.steps.size) + "  ·  " + names.joinToString(", ", limit = 3)
                            Fold(label, open, mint) { vm.toggle(chat.id, entry.key) }
                        }
                    }
                }
                if (vm.tab == 0 && lines.size >= 500)
                    item { Text("Последние 500 сообщений", color = muted, fontSize = 12.sp) }
            }
            val scrolled by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 250 } }
            if (reverse && scrolled) FilledTonalIconButton(shape = soft,
                onClick = { scope.launch { state.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)) {
                Icon(Icons.Default.KeyboardArrowDown, "К последнему сообщению")
            }
        }
        if (chat.running || chat.paused)
            Row(
                Modifier.fillMaxWidth().then(gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (chat.queue > 0) "Очередь · " + chat.queue
                    else if (chat.paused) "Пауза" else "В работе",
                    color = muted,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(shape = soft,
                    onClick = { vm.control(chat, false) },
                    enabled = vm.online && vm.role != "viewer" && !vm.busy,
                ) {
                    Text(if (chat.paused) "Продолжить" else "Пауза")
                }
                TextButton(shape = soft,
                    onClick = { stop = true },
                    enabled = vm.role != "viewer" && vm.online && !vm.busy,
                ) {
                    Text("Стоп", color = MaterialTheme.colorScheme.error)
                }
            }
        if (vm.tab == 0 && vm.role == "developer" && !vm.directPrompts)
            Text(
                if (vm.busy) "Подтвердите на ПК · brremote approve ID"
                else
                    "Старый доступ · для прямой отправки обновите Remote и выдайте developer заново",
                color = muted,
                modifier = gutter,
            )
        if (vm.tab == 0 && vm.role == "developer") ChatActions(vm, chat)
        if (vm.tab == 0 && vm.role == "developer" && !chat.question)
            Row(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                    .fillMaxWidth()
                    .background(panel, soft)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val draft = vm.drafts[chat.id].orEmpty()
                TextField(
                    value = draft,
                    onValueChange = { vm.drafts[chat.id] = it.take(32000) },
                    maxLines = 6,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (chat.running) "Добавить в очередь…" else "Написать агенту…") },
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                )
                FilledIconButton(shape = soft,
                    onClick = { vm.send(chat) },
                    enabled = vm.online && !vm.busy && draft.isNotBlank(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Отправить")
                }
            }
    }
    if (stop)
        AlertDialog(shape = soft,
            onDismissRequest = { stop = false },
            title = { Text("Остановить агента?") },
            text = { Text("Текущий ответ прервётся. Изменения файлов останутся.") },
            confirmButton = {
                TextButton(shape = soft,
                    onClick = {
                        stop = false
                        vm.control(chat, true)
                    }
                ) {
                    Text("Остановить")
                }
            },
            dismissButton = { TextButton(shape = soft, onClick = { stop = false }) { Text("Отмена") } },
        )
}

@Composable
private fun Message(line: Line) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start,
    ) {
        if (!line.mine || line.label != "Вы") Row(verticalAlignment = Alignment.CenterVertically) {
            if (line.agent || line.label == "Агент") BrandMark(22)
            Text(line.label, Modifier.padding(horizontal = 6.dp), color = if (line.mine) mint else blue,
                fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(4.dp))
        SelectionContainer {
            val shape =
                if (line.mine)
                    Modifier.padding(start = 24.dp)
                        .background(
                            Color(0xFF193D39),
                            soft,
                        )
                        .padding(12.dp)
                else if (line.agent || line.label == "Агент") Modifier
                else Modifier.background(panel, soft).padding(12.dp)
            if (line.agent || line.label == "Агент") AgentMarkdown(line.text) else Text(
                line.text,
                shape,
                lineHeight = 23.sp,
                color = if (line.done) muted else MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

private val blue = Color(0xFF90BFFF)

@Composable
private fun Dot(tint: Color) {
    Box(Modifier.size(7.dp).background(tint, CircleShape))
}

@Composable
private fun BadgeLetter(label: String, tint: Color) {
    Box(Modifier.size(38.dp).background(tint.copy(alpha = .12f), soft),
        contentAlignment = Alignment.Center) {
        Text(label, color = tint, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun BrandMark(side: Int = 36) {
    Image(androidx.compose.ui.res.painterResource(R.drawable.rail), null,
        Modifier.size(side.dp).clip(soft))
}

@Composable
private fun Banner(title: String, sub: String) {
    Box(Modifier.fillMaxWidth().clip(soft)
        .background(Brush.linearGradient(listOf(Color(0xFF203347), Color(0xFF123831))))) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            for (i in 0..2) {
                val y = h * (.22f + i * .17f)
                val route = Path().apply {
                    moveTo(.54f*w, h+5)
                    cubicTo(.72f*w, h, .67f*w, y, .87f*w, y)
                    lineTo(w, y)
                }
                drawPath(route, if (i == 1) mint else blue.copy(alpha=.45f),
                    style = Stroke(1.5.dp.toPx()))
                drawCircle(if (i == 1) mint else blue, 4.dp.toPx(), Offset(.87f*w, y))
            }
        }
        Column(Modifier.padding(20.dp)) {
            BrandMark()
            Spacer(Modifier.height(16.dp))
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = mint, fontSize = 14.sp)
        }
    }
}

@Composable
private fun Fold(label: String, open: Boolean, tint: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(soft).background(tint.copy(alpha = .07f))
        .semantics { stateDescription = if (open) "Развёрнуто" else "Свёрнуто" }
        .clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Dot(tint)
        Text(label, Modifier.weight(1f).padding(horizontal = 10.dp), color = tint, fontSize = 13.sp,
            lineHeight = 19.sp, maxLines = if (open) 5 else 1, overflow = TextOverflow.Ellipsis)
        Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = tint)
    }
}

@Composable
private fun Task(line: Line) {
    val tint = if (line.done) mint else if (line.label.endsWith("· В работе")) gold else muted
    Row(Modifier.fillMaxWidth().background(panel, soft).padding(14.dp)) {
        Box(Modifier.size(22.dp).border(1.dp, tint, soft), contentAlignment = Alignment.Center) {
            if (line.done) Icon(Icons.Default.Check, "Завершено", Modifier.size(16.dp), tint = mint)
            else if (tint == gold) Dot(gold)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(line.label, color = tint, fontSize = 12.sp)
            SelectionContainer { Text(line.text, color = if (line.done) muted else MaterialTheme.colorScheme.onSurface) }
        }
    }
}

@Composable
private fun Exchange(line: Line) {
    val tint = if (line.mine) mint else blue
    Column(Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(tint)
            Text(line.label, Modifier.padding(start = 7.dp), color = tint,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        SelectionContainer {
            Text(line.text, Modifier.fillMaxWidth(.93f)
                .background(tint.copy(alpha = .11f),
                    soft)
                .padding(14.dp), lineHeight = 23.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatActions(vm: RailModel, chat: Chat) {
    val form = vm.ask
    val enabled = vm.online && !vm.busy
    if (form != null && form.id == chat.callId) key(chat.id, form) {
        var open by remember { mutableStateOf(false) }
        val picks = remember { form.questions.map { Pick() }.toMutableStateList() }
        TextButton(shape = soft, enabled = enabled, onClick = { open = true },
            modifier = Modifier.fillMaxWidth().then(gutter).background(panel, soft)) {
            Icon(Icons.Default.Info, null, tint = blue)
            Spacer(Modifier.width(10.dp))
            Text(form.questions.first().text, Modifier.weight(1f), color = blue, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Text("Ответить")
        }
        if (open) androidx.compose.ui.window.Dialog(
            onDismissRequest = { open = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false,
                securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
        ) {
            var skip by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxSize().background(bg).safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().background(panel).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { open = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                    Text("Вопросы агента", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${picks.indices.count { picks[it].valid(form.questions[it]) }} / ${picks.size}", color = mint)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    form.questions.forEachIndexed { index, q ->
                        QuestionEditor(index, q, picks[index]) { picks[index] = it }
                        HorizontalDivider()
                    }
                }
                vm.error?.let { Text(it, gutter, color = gold) }
                Row(Modifier.fillMaxWidth().background(panel).padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(shape = soft, onClick = { skip = !skip }, enabled = enabled) {
                        Text(if (skip) "Назад" else "Пропустить")
                    }
                    Button(shape = soft, enabled = enabled && (skip || picks.indices.all { picks[it].valid(form.questions[it]) }),
                        onClick = { vm.answer(chat, form, picks.toList(), skip) }) {
                        Text(if (skip) "Пропустить всё?" else "Отправить")
                    }
                }
            }
        }
    }
    if (!chat.active && vm.suggestions.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Следующие шаги · удерживайте для правки", color = muted, fontSize = 12.sp)
            vm.suggestions.forEach { step ->
                Row(Modifier.fillMaxWidth().background(panel, soft).combinedClickable(
                    enabled = enabled, onClick = { vm.send(chat, step) },
                    onLongClickLabel = "Добавить в черновик",
                    onLongClick = {
                        val draft = vm.drafts[chat.id].orEmpty()
                        val merged = if (draft.isBlank()) step else draft + "\n" + step
                        if (merged.length <= 32000) vm.drafts[chat.id] = merged
                        else vm.error = "Черновик слишком длинный"
                    }).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(step, Modifier.weight(1f), color = mint)
                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = mint, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun QuestionEditor(index: Int, q: Question, pick: Pick, change: (Pick) -> Unit) {
    Text(listOf("${index + 1}", q.header, if (q.multi) "Несколько вариантов" else "Один вариант")
        .filter { it.isNotBlank() }.joinToString(" · "), color = blue, fontSize = 13.sp)
    Text(q.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    if (q.preview.isNotBlank()) SelectionContainer { Text(q.preview, color = muted) }
    q.options.forEachIndexed { i, option ->
        val checked = i in pick.selected
        Row(Modifier.fillMaxWidth().background(if (checked) Color(0xFF264740) else panel, soft)
            .clickable {
                val choices = when {
                    checked -> pick.selected - i
                    q.multi -> pick.selected + i
                    else -> listOf(i)
                }
                change(pick.copy(selected = choices, reason = "", custom = if (q.multi) pick.custom else ""))
            }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (q.multi) Checkbox(checked, null) else RadioButton(checked, null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(option.label, fontWeight = FontWeight.SemiBold)
                if (option.description.isNotBlank()) Text(option.description, color = muted, fontSize = 14.sp)
                if (option.recommendation.isNotBlank()) Text(option.recommendation, color = mint)
                if (option.preview.isNotBlank()) Text(option.preview, fontFamily = FontFamily.Monospace)
            }
        }
    }
    OutlinedTextField(value = pick.custom, onValueChange = {
        change(pick.copy(custom = it.take(4000), reason = "",
            selected = if (q.multi) pick.selected else emptyList()))
    }, shape = soft, modifier = Modifier.fillMaxWidth(), label = { Text("Свой вариант") })
    Text("Обсудить с агентом", color = muted, fontSize = 13.sp)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf("unclear" to "Непонятно", "irrelevant" to "Неактуально", "context" to "Нужен контекст")) { (id, label) ->
            FilterChip(selected = pick.reason == id, shape = soft, label = { Text(label) },
                onClick = { change(Pick(notes = pick.notes, reason = if (id == pick.reason) "" else id)) })
        }
    }
    OutlinedTextField(value = pick.notes, onValueChange = { change(pick.copy(notes = it.take(4000))) },
        shape = soft, modifier = Modifier.fillMaxWidth(), label = { Text("Комментарий") })
}
