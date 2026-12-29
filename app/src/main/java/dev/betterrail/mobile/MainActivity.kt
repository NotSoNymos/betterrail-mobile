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
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch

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
            RailTheme {
                Surface(Modifier.fillMaxSize(), color = bg) {
                    if (unlocked) App(vm)
                    else
                        Column(
                            Modifier.fillMaxSize()
                                .safeDrawingPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(26.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Banner("BetterRail", "Доступ заблокирован")
                            Spacer(Modifier.height(24.dp))
                            Text(reason, color = muted)
                            Spacer(Modifier.height(24.dp))
                            Button(
                                shape = soft,
                                onClick = ::authenticate,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                            ) {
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
        val wide = maxWidth >= 840.dp && maxHeight >= 420.dp
        val chat = vm.current
        val inboxScroll = key(vm.project?.id, vm.showAll) { rememberLazyListState() }
        if (vm.profile == null) Pairing(vm)
        else
            Row(Modifier.fillMaxSize()) {
                if (wide || chat == null)
                    Box(
                        if (wide)
                            Modifier.width(
                                (this@BoxWithConstraints.maxWidth * .38f).coerceIn(336.dp, 420.dp)
                            )
                        else Modifier.fillMaxWidth()
                    ) {
                        Inbox(vm, inboxScroll)
                    }
                if (wide) VerticalDivider(color = panel)
                if (chat != null)
                    key(chat.id) {
                        var entered by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { entered = true }
                        val progress by
                            animateFloatAsState(
                                if (entered) 1f else 0f,
                                tween(180),
                                label = "Переход к чату",
                            )
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                translationX = (1f - progress) * 18.dp.toPx()
                                alpha = .6f + .4f * progress
                            }
                        ) {
                            Conversation(vm, chat)
                        }
                    }
                else if (wide)
                    Box(
                        Modifier.fillMaxSize().padding(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyPane(
                            "Выберите чат",
                            "Откройте вкладку в панели слева, чтобы продолжить работу.",
                        )
                    }
            }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun Pairing(vm: RailModel) {
    val activity = LocalContext.current as? MainActivity
    vm.confirmRelay?.let { domain ->
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { vm.cancelPair() },
            title = { Text("Доверяете этому серверу?") },
            text = { Text("Сверьте адрес с настройками своего Relay.\n\n$domain") },
            confirmButton = {
                TextButton(shape = soft, onClick = vm::confirmPair) { Text("Подключиться") }
            },
            dismissButton = {
                TextButton(shape = soft, onClick = vm::cancelPair) { Text("Отмена") }
            },
        )
    }
    var manual by remember { mutableStateOf(false) }
    var raw by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth()
            .wrapContentWidth()
            .widthIn(max = 520.dp)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Banner("BetterRail", if (vm.pairing) "Сопряжение" else "Удалённый доступ")
        Spacer(Modifier.height(24.dp))
        Text(
            when {
                !vm.pairing -> "Подключите компьютер"
                vm.pin.isBlank() -> "Подключение…"
                else -> "Подтвердите подключение"
            },
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.SemiBold,
        )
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
                    Text(
                        "Сопряжение прервано\n$failure",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf(
                        "Откройте настройки BetterRail на ПК и выберите «Удалённый доступ».",
                        "Нажмите «Подключить телефон». Отсканируйте QR-код в течение минуты.",
                        "Введите на ПК код с телефона.",
                    )
                    .forEachIndexed { i, label ->
                        Row {
                            BadgeLetter((i + 1).toString(), mint)
                            Text(
                                label,
                                Modifier.padding(start = 12.dp),
                                color = muted,
                                lineHeight = 22.sp,
                            )
                        }
                    }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                shape = soft,
                onClick = {
                    activity?.scan(
                        ScanOptions()
                            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            .setPrompt("Наведите камеру на QR-код BetterRail")
                            .setOrientationLocked(false)
                            .setBeepEnabled(false)
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            ) {
                Text("Сканировать QR-код")
            }
            TextButton(
                shape = soft,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                onClick = { manual = !manual },
            ) {
                Text(if (manual) "Скрыть ручной ввод" else "Ввести приглашение вручную")
            }
            AnimatedVisibility(visible = manual) {
                Column {
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = raw,
                        onValueChange = { raw = it.take(2048) },
                        label = { Text("br9:…") },
                        maxLines = 3,
                    )
                    TextButton(
                        shape = soft,
                        onClick = {
                            vm.preview(raw)
                            raw = ""
                        },
                    ) {
                        Text("Подключиться")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Подключайте только свой компьютер. Команды агента выполняются на нём.",
                color = muted,
                fontSize = 13.sp,
            )
        }
    }
}
