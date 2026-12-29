package dev.betterrail.mobile

import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

private val bg = Color(0xFF101313)
private val panel = Color(0xFF1A1F1E)
private val mint = Color(0xFFAFE0AC)
private val muted = Color(0xFFA3AFAA)
private val gold = Color(0xFFEAC489)
private val palette = listOf(mint, Color(0xFF98C6EB), Color(0xFFCAB2F0), gold, Color(0xFFE9A7AD))
private val soft = RoundedCornerShape(18.dp)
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
                colorScheme =
                    darkColorScheme(
                        primary = mint,
                        background = bg,
                        surface = panel,
                        onPrimary = Color(0xFF102210),
                        onBackground = Color(0xFFF0F4EF),
                        surfaceVariant = panel,
                    )
            ) {
                Surface(Modifier.fillMaxSize(), color = bg) {
                    if (unlocked) App(vm)
                    else
                        Column(
                            Modifier.fillMaxSize().padding(28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("BetterRail", fontSize = 30.sp, color = mint)
                            Text(
                                reason,
                                modifier = Modifier.padding(vertical = 18.dp),
                                color = muted,
                            )
                            Button(onClick = ::authenticate) { Text("Разблокировать") }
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
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Выберите чат", color = muted)
                    }
            }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Pairing(vm: RailModel) {
    val activity = LocalContext.current as MainActivity
    vm.confirmRelay?.let { domain ->
        AlertDialog(
            onDismissRequest = { vm.cancelPair() },
            title = { Text("Доверяете этому серверу?") },
            text = { Text("Сверьте адрес с настройками своего Relay.\n\n$domain") },
            confirmButton = { TextButton(onClick = vm::confirmPair) { Text("Подключиться") } },
            dismissButton = { TextButton(onClick = vm::cancelPair) { Text("Отмена") } },
        )
    }
    var manual by remember { mutableStateOf(false) }
    var raw by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp)) {
        Spacer(Modifier.height(38.dp))
        Text("BetterRail", color = mint, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(52.dp))
        Text(
            when {
                !vm.pairing -> "Ваши чаты\nна телефоне"
                vm.pin.isBlank() -> "Подключение…"
                else -> "Подтвердите\nподключение"
            },
            fontSize = 37.sp,
            lineHeight = 42.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(24.dp))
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
            TextButton(onClick = vm::disconnect) { Text("Отменить") }
        } else {
            vm.pairFailure?.let { failure ->
                SelectionContainer {
                    Text("Сопряжение прервано\n$failure", color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
                }
            }
            Text(
                "На ПК откройте Настройки → Удалённый доступ → Подключить телефон. QR-код действует минуту.",
                color = muted,
                lineHeight = 24.sp,
            )
            Spacer(Modifier.height(20.dp))
            Button(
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
            TextButton(onClick = { manual = !manual }) { Text("Ввести приглашение вручную") }
            if (manual) {
                OutlinedTextField(
                    raw,
                    { raw = it.take(2048) },
                    label = { Text("br9:…") },
                    maxLines = 3,
                )
                TextButton(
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

@Composable
private fun Inbox(vm: RailModel) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    var newChat by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Chat?>(null) }
    val groups = vm.chats.mapNotNull { vm.group[it.id]?.takeIf(String::isNotBlank) }.distinct()
    val shown =
        vm.chats.filter { c ->
            val group = vm.group[c.id].orEmpty()
            (filter.isEmpty() || filter == group || (filter == "\u0001" && c.running)) &&
                listOf(c.title, c.space.name, group).any { it.contains(query, true) }
        }
    Column(Modifier.fillMaxHeight().then(gutter)) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable { settings = true }) {
                Text("Чаты", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (vm.online) "●  " + vm.profile?.relay?.removePrefix("wss://")
                    else vm.connectionHint,
                    color = if (vm.online) mint else gold,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
            IconButton(onClick = vm::refresh, enabled = vm.online && !vm.loading) {
                Icon(Icons.Default.Refresh, "Обновить")
            }
            IconButton(onClick = { settings = true }) {
                Icon(Icons.Default.Settings, "Подключение")
            }
            if (vm.role == "developer")
                FilledIconButton(onClick = { newChat = true }, enabled = vm.online && !vm.busy) {
                    Icon(Icons.Default.Add, "Новый чат")
                }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            query,
            { query = it },
            placeholder = { Text("Чат, группа или проект") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            modifier = Modifier.fillMaxWidth(),
            shape = soft,
            colors =
                OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = Color.Transparent,
                    unfocusedContainerColor = panel,
                ),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 8.dp),
        ) {
            items(listOf("", "\u0001") + groups) { g ->
                FilterChip(
                    filter == g,
                    { filter = g },
                    label = {
                        Text(
                            when (g) {
                                "" -> "Все"
                                "\u0001" -> "В работе"
                                else -> g
                            }
                        )
                    },
                )
            }
        }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (shown.isEmpty() && !vm.loading)
            Text(
                if (!vm.online) "Ожидаем компьютер. Проверьте, что Remote запущен."
                else if (vm.chats.isEmpty()) "Начните новый чат кнопкой +." else "Чаты не найдены",
                color = muted,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown, key = { it.id }) { c ->
                val g = vm.group[c.id].orEmpty()
                val tint =
                    if (g.isEmpty()) muted else palette[Math.floorMod(g.hashCode(), palette.size)]
                Row(
                    Modifier.fillMaxWidth()
                        .clip(soft)
                        .background(
                            when {
                                vm.current?.id == c.id -> tint.copy(alpha = .18f)
                                g.isNotBlank() -> tint.copy(alpha = .065f)
                                else -> Color.Transparent
                            }
                        )
                        .clickable { vm.select(c) }
                        .padding(start = 12.dp, top = 13.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(9.dp)
                            .background(
                                if (c.paused || c.question) gold
                                else if (c.running) mint else Color(0xFF444E4A),
                                CircleShape,
                            )
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            c.title,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(
                                    g,
                                    c.space.name,
                                    when {
                                        c.paused -> "Пауза"
                                        c.question -> "Ждёт ответа"
                                        c.running -> "В работе"
                                        else -> ""
                                    },
                                )
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(onClick = { target = c }) {
                        Icon(Icons.Default.MoreVert, "Группа чата", tint = muted)
                    }
                }
            }
        }
    }
    if (newChat)
        AlertDialog(
            onDismissRequest = { newChat = false },
            title = { Text("Где начать чат?") },
            text = {
                LazyColumn {
                    if (vm.allProjects)
                        item {
                            TextButton(
                                onClick = {
                                    newChat = false
                                    vm.create(null)
                                }
                            ) {
                                Text("Без проекта")
                            }
                        }
                    items(vm.spaces.filterNot { it.loose }) { w ->
                        TextButton(
                            onClick = {
                                newChat = false
                                vm.create(w)
                            }
                        ) {
                            Text(w.name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { newChat = false }) { Text("Закрыть") } },
        )
    if (settings)
        AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text("Подключение") },
            text = {
                Text(
                    vm.profile?.relay.orEmpty() +
                        "\n\nКлюч ПК\n" +
                        vm.profile?.pin?.chunked(8)?.joinToString(" ") +
                        "\n\nОтключение удалит ключ телефона и локальные группы. На ПК отзовите доступ командой revoke."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        settings = false
                        vm.disconnect()
                    }
                ) {
                    Text("Забыть ПК", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { settings = false }) { Text("Закрыть") } },
        )
    target?.let { c ->
        var label by remember { mutableStateOf(vm.group[c.id].orEmpty()) }
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text("Группа на телефоне") },
            text = {
                Column {
                    OutlinedTextField(
                        label,
                        { label = it.take(40) },
                        placeholder = { Text("Название группы") },
                        singleLine = true,
                    )
                    LazyColumn {
                        items(groups) { g -> TextButton(onClick = { label = g }) { Text(g) } }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.assign(c, label)
                        target = null
                        filter = ""
                    }
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        vm.assign(c, "")
                        target = null
                        filter = ""
                    }
                ) {
                    Text("Без группы")
                }
            },
        )
    }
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
                        chat.question -> "Ожидает ответа на ПК"
                        chat.paused -> "На паузе"
                        chat.running -> "Агент работает"
                        else -> chat.space.name
                    }
                Text(
                    listOf(status, chat.model).filter { it.isNotBlank() }.joinToString(" · "),
                    color = if (!vm.online || chat.paused) gold else mint,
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
            listOf("Чат", "TODO", "Intercom").forEachIndexed { i, title ->
                Box(
                    Modifier.weight(1f)
                        .clip(soft)
                        .background(if (i == vm.tab) mint.copy(alpha = .14f) else panel)
                        .clickable { if (vm.tab != i) vm.select(chat, i) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(title, color = if (i == vm.tab) mint else muted, fontSize = 14.sp)
                }
            }
        }
        val lines = vm.items
        val partial = vm.partial
        val state = key(vm.tab) { rememberLazyListState() }
        val reverse = vm.tab != 1
        val display = remember(lines, reverse) { if (reverse) lines.asReversed() else lines }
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
        else
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = state,
                reverseLayout = reverse,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (partial.isNotBlank()) item { Message(Line("Агент", partial)) }
                items(display) { line -> Message(line) }
                if (vm.tab == 0 && lines.size >= 500)
                    item { Text("Последние 500 сообщений", color = muted, fontSize = 12.sp) }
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
                TextButton(
                    onClick = { vm.control(chat, false) },
                    enabled = vm.online && vm.role != "viewer" && !vm.busy,
                ) {
                    Text(if (chat.paused) "Продолжить" else "Пауза")
                }
                TextButton(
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
        if (vm.tab == 0 && vm.role == "developer")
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
                    placeholder = { Text(if (chat.running) "В очередь…" else "Сообщение…") },
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                )
                FilledIconButton(
                    onClick = { vm.send(chat) },
                    enabled = vm.online && !vm.busy && draft.isNotBlank(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Отправить")
                }
            }
    }
    if (stop)
        AlertDialog(
            onDismissRequest = { stop = false },
            title = { Text("Остановить агента?") },
            text = { Text("Текущий ответ прервётся. Изменения файлов останутся.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        stop = false
                        vm.control(chat, true)
                    }
                ) {
                    Text("Остановить")
                }
            },
            dismissButton = { TextButton(onClick = { stop = false }) { Text("Отмена") } },
        )
}

@Composable
private fun Message(line: Line) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start,
    ) {
        Text(
            if (line.done) "✓  " + line.label else line.label,
            color = if (line.mine || line.done) mint else muted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(4.dp))
        SelectionContainer {
            val shape =
                if (line.mine)
                    Modifier.padding(start = 24.dp)
                        .background(
                            Color(0xFF223829),
                            RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp),
                        )
                        .padding(12.dp)
                else Modifier
            Text(
                line.text,
                shape,
                lineHeight = 23.sp,
                color = if (line.done) muted else MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
