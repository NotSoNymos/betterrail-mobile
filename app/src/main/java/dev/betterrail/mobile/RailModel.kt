package dev.betterrail.mobile

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import android.os.SystemClock

import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject

internal fun obj(vararg fields: Pair<String, Any?>) =
    JSONObject().apply { fields.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }

internal fun JSONArray.rows() = List(length()) { getJSONObject(it) }

internal data class Project(val id: String, val name: String, val loose: Boolean)

internal data class Space(val id: String, val name: String, val loose: Boolean)

internal data class Chat(
    val id: String,
    val space: Space,
    val title: String,
    val updated: Long = 0,
    val running: Boolean = false,
    val paused: Boolean = false,
    val run: String? = null,
    val queue: Int = 0,
    val question: Boolean = false,
    val callId: String? = null,
    val model: String = "",
) {
    val active get() = running || paused || question || queue > 0

    fun params() = obj("sessionId" to id, "workspaceId" to space.id)

    fun state(s: JSONObject?) =
        if (s == null) this
        else
            copy(
                running = s.optString("execution") == "running",
                paused = s.optBoolean("modelPaused") || s.optBoolean("loopPaused"),
                run = if (s.isNull("runId")) null else s.optString("runId"),
                queue = s.optInt("queuedCount"),
                question = !s.isNull("needsInput"),
                callId = s.optJSONObject("needsInput")?.optString("toolCallId")?.takeIf { it.isNotBlank() },
            )
}

internal data class Line(
    val label: String,
    val text: String,
    val mine: Boolean = false,
    val done: Boolean = false,
    val tool: Boolean = false,
    val agent: Boolean = false,
    val peer: String = "",
    val planIndex: Int = 0,
    val inProgress: Boolean = false,
    val at: Long = 0,
    val messageId: String = "",
    val replyTo: String = "",
    val historyIndex: Int = -1,
    val block: String = "",
    val stepTotal: Int = 0,
)

internal fun summary(s: JSONObject, w: Space): Chat {
    val id = s.getString("sessionId")
    return Chat(
            id,
            w,
            s.optString("title").ifBlank {
                s.optString("firstPrompt").ifBlank { "Чат · " + id.takeLast(6) }
            },
            s.optLong("updatedAt"),
            s.optBoolean("isStreaming"),
            model = s.optJSONObject("model")?.optString("name").orEmpty(),
        )
        .state(s.optJSONObject("state"))
}

internal fun plan(p: JSONObject): List<Line> = buildList {
    fun items(group: JSONObject, name: String, index: Int) {
        group.optJSONArray("todos")?.rows()?.forEach {
            val state = it.optString("status")
            add(
                Line(
                    name,
                    it.optString("title"),
                    done = state == "done", planIndex = index, inProgress = state == "in_progress",
                )
            )
        }
    }
    items(p, "Без группы", 0)
    p.optJSONArray("groups")?.rows()?.forEachIndexed { i, group -> items(group, group.optString("title").ifBlank { "План ${i+1}" },i+1) }
}

internal fun patchMessages(items: List<Line>, r: JSONObject): List<Line> {
    val keep = r.optInt("keep", 0)
    require(keep in 0..items.size)
    val start = r.optInt("first", -1)
    val messages = r.getJSONArray("messages")
    if (keep == items.size && messages.length() == 0) return items
    return items.take(keep) + messages.rows().mapIndexed { index, it ->
        val role = it.optString("role")
        val label =
            when (role) {
                "user" -> "Вы"
                "assistant" -> "Агент"
                "toolResult" -> it.optString("toolName", "Инструмент")
                else -> "Система"
            }
        Line(label, it.optString("content"), role == "user",
            tool = role == "toolResult", agent = role == "assistant",
            block = if (role == "steps") it.getString("block") else "",
            stepTotal = if (role == "steps") it.getInt("count") else 0,
            historyIndex = if (start < 0) -1 else start + keep + index)
    }
}

internal fun prependMessages(items: List<Line>, page: JSONObject): List<Line> {
    val end = page.getInt("before")
    val first = page.getInt("first")
    require(end == items.firstOrNull()?.historyIndex && first in 0 until end)
    val rows = patchMessages(emptyList(), page)
    require(rows.size == end - first && rows.size <= 50)
    return rows + items
}

internal fun projectRows(rows: JSONArray) = rows.rows().map {
    val loose = it.optString("kind") == "chats"
    Project(it.getString("id"), if (loose) "Личные чаты"
        else it.optString("name").ifBlank { it.getString("id") }, loose)
}

internal fun hasDirectPrompts(caps: JSONObject): Boolean =
    checkedRole(caps) == "developer" && caps.opt("directPrompts") == true

internal fun checkedRole(caps: JSONObject): String {
    require(caps.opt("security") == 2 && caps.opt("allProjects") is Boolean)
    return caps.optString("role").also { require(it in listOf("viewer", "operator", "developer")) }
}

internal class RailModel(app: Application) : AndroidViewModel(app) {
    var authenticated by mutableStateOf(false)
    var previewTitle by mutableStateOf("")
        private set
    var previewLoading by mutableStateOf(false)
        private set
    var mockup by mutableStateOf<Mockup?>(null)
        private set
    var pageFailed by mutableStateOf(false)
        private set
    private var previewJob: Job? = null
    private val recovery = PageRecovery()

    fun closeMockup() {
        previewJob?.cancel()
        previewJob = null
        mockup = null
        previewLoading = false
    }

    fun openMockup() {
        val chat = current ?: return
        if (!online || previewTitle.isEmpty() || previewLoading) return
        val version = pageRevision
        previewLoading = true
        previewJob = viewModelScope.launch {
            try {
                val r = call("mobile.preview", chat.params().put("token", version)) as JSONObject
                ensureActive()
                if (version == pageRevision && current?.id == chat.id)
                    mockup = Mockup(r.getString("title"), r.getString("content"), r.optBoolean("svg"))
            } catch (e: Exception) {
                report(e)
            } finally {
                if (previewJob == coroutineContext[Job]) previewLoading = false
            }
        }
    }

    fun retryPage() {
        recovery.reset()
        pageFailed = false
        loadPage()
    }

    private val device = Device(app)
    private val groups = app.getSharedPreferences("groups", Context.MODE_PRIVATE)
    private val http =
        OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    private var connection: Job? = null
    private var tunnel: Tunnel? = null
    private var seq = 0L
    private val pending = mutableMapOf<String, CompletableDeferred<JSONObject>>()
    private val writer = kotlinx.coroutines.sync.Mutex()
    private val slots = kotlinx.coroutines.sync.Semaphore(8)
    private val prefs = app.getSharedPreferences("navigation", Context.MODE_PRIVATE)
    var projects by mutableStateOf(emptyList<Project>())
        private set
    var project by mutableStateOf<Project?>(null)
        private set
    var revision by mutableStateOf("")
        private set
    val canEditTabs get() = online && role == "developer" && revision.isNotEmpty()
    var desktop by mutableStateOf<List<DesktopTab>?>(null)
        private set
    var showAll by mutableStateOf(false)
        private set
    var allLoaded by mutableStateOf(false)
        private set
    private var fastDirectory = false
    private val previews = linkedMapOf<String, Pair<List<Space>, List<Chat>>>()

    fun showChats(all: Boolean) {
        showAll = all
        if (all && !allLoaded) fetch(false)
    }

    private var listing: Job? = null
    private var delayedDetail: Job? = null
    private var ready = false
    private var live = false
    private var restore = false
    private var dirty = false
    private val fetched = mutableMapOf<Pair<String, Int>, Long>()
    private var pageRevision = 0L
    private var detail: Job? = null
    private var refreshJob: Job? = null
    val history = ReadingCache { id ->
        fetched.keys.removeAll { it.first == id }
        expanded.keys.removeAll { it.first == id }
    }
    val expanded = mutableStateMapOf<Pair<String, String>, Boolean>()
    fun toggle(chat: String, key: String) {
        val id = chat to key
        if (expanded.remove(id) == null) expanded[id] = true
    }
    val group = mutableStateMapOf<String, String>()
    val drafts = mutableStateMapOf<String, String>()
    var profile by mutableStateOf(device.profile())
        private set

    var online by mutableStateOf(false)
        private set

    var connectionHint by mutableStateOf("Подключение…")
        private set

    var pairing by mutableStateOf(false)
        private set

    var pairFailure by mutableStateOf<String?>(null)
        private set

    var pin by mutableStateOf("")
        private set

    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
        private set

    var busy by mutableStateOf(false)
        private set

    var spaces by mutableStateOf(listOf<Space>())
        private set

    var chats by mutableStateOf(listOf<Chat>())
        private set

    var current by mutableStateOf<Chat?>(null)
        private set

    var tab by mutableIntStateOf(0)
        private set

    var items by mutableStateOf(listOf<Line>())
        private set

    var partial by mutableStateOf("")
        private set

    var olderLoading by mutableStateOf(false)
        private set
    var olderFailed by mutableStateOf(false)
        private set
    var firstMessage by mutableIntStateOf(0)
        private set
    private var olderJob: Job? = null

    // Resolve only the chunks visible inside an expanded group. Cache by content, not position.
    private val stepCache = mutableStateMapOf<Triple<String,String,Int>, List<Line>>()
    private val stepOrder = ArrayDeque<Triple<String,String,Int>>()
    private val inFlight = mutableSetOf<Pair<Long, Triple<String,String,Int>>>()
    private val failed = mutableStateMapOf<Triple<String,String,Int>, Boolean>()

    private fun chunk(chat: Chat, group: Line, index: Int) =
        Triple(chat.id, group.block, index / 100 * 100)

    fun step(chat: Chat, group: Line, index: Int) =
        stepCache[chunk(chat, group, index)]?.getOrNull(index % 100)

    fun stepFailed(chat: Chat, group: Line, index: Int) =
        failed[chunk(chat, group, index)] == true

    fun loadSteps(chat: Chat, group: Line, index: Int) {
        if (!online || !ready || !live || tab != 0 || current?.id != chat.id || detailLoading) return
        val key = chunk(chat, group, index)
        val version = pageRevision
        val request = version to key
        if (key in stepCache || !inFlight.add(request)) return
        failed.remove(key)
        viewModelScope.launch {
            try {
                val response = call("mobile.steps", chat.params().put("token",version)
                    .put("index",group.historyIndex).put("block",group.block).put("offset",key.third)
                ) as JSONObject
                if (version != pageRevision) return@launch
                val lines = patchMessages(emptyList(), response)
                require(lines.size == minOf(100, group.stepTotal - key.third))
                stepCache[key] = lines
                stepOrder.addLast(key)
                while (stepOrder.size > 64) stepCache.remove(stepOrder.removeFirst())
            } catch (e: Exception) {
                if (version == pageRevision) failed[key] = true
            } finally {
                inFlight.remove(request)
            }
        }
    }

    private fun resetPaging() {
        failed.clear()
        olderJob?.cancel()
        olderLoading = false
        olderFailed = false
        firstMessage = 0
    }

    fun older() {
        val chat = current ?: return
        if (!online || !ready || detailLoading || tab != 0 || !live || firstMessage <= 0 || olderLoading) return
        val version = pageRevision
        val end = firstMessage
        olderLoading = true
        olderFailed = false
        olderJob = viewModelScope.launch {
            try {
                call("mobile.older", chat.params().put("token", version).put("before", end))
            } catch (e: Exception) {
                if (version == pageRevision && firstMessage == end && online) olderFailed = true
            } finally {
                if (version == pageRevision) olderLoading = false
            }
        }
    }

    var detailLoading by mutableStateOf(false)
        private set

    init {
        groups.all.forEach { (k, v) -> if (v is String) group[k] = v }
    }

    var role by mutableStateOf("viewer")
        private set

    var directPrompts by mutableStateOf(false)
        private set

    var allProjects by mutableStateOf(false)
        private set

    private var generation = 0

    fun unlock() {
        if (connection?.isActive != true) profile?.let { connect(it) }
    }

    private var lastChat: String? = null
    private var lastSteps = emptyList<String>()
    var ask by mutableStateOf<Ask?>(null)
        private set
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set

    private fun clearActions() {
        ask = null
        suggestions = emptyList()
    }

    private fun reset(clear: Boolean = true) {
        online = false
        live = false
        fastDirectory = false
        previews.clear()
        pageRevision++
        resetPaging()
        detailLoading = false
        role = "viewer"
        clearActions()
        directPrompts = false
        allProjects = false
        revision = ""
        ready = false
        listing?.cancel()
        refreshJob?.cancel()
        delayedDetail?.cancel()
        detail?.cancel()
        lastChat = null
        lastSteps = emptyList()
        fetched.clear()
        pending.values.toList().forEach { it.completeExceptionally(IOException()) }
        pending.clear()
        if (!clear) {
            restore = current != null && !pageFailed && recovery.allow(SystemClock.elapsedRealtime())
            if (current != null && !restore) pageFailed = true
            return
        }
        restore = false
        project = null
        projects = emptyList()
        desktop = null
        showAll = false
        allLoaded = false
        history.clear()
        stepCache.clear()
        stepOrder.clear()
        expanded.clear()
        drafts.clear()
        chats = emptyList()
        spaces = emptyList()
        select(null)
        error = null
    }

    fun lock() {
        authenticated = false
        closeMockup()
        generation++
        cancelPair()
        connection?.cancel()
        tunnel?.close()
        tunnel = null
        connection = null
        pairing = false
        pin = ""
        reset()
    }

    fun assign(chat: Chat, label: String) {
        val value = label.trim().take(40)
        group[chat.id] = value
        groups.edit().putString(chat.id, value).apply()
    }

    private var invitation: Invitation? = null
    var confirmRelay by mutableStateOf<String?>(null)
        private set

    fun cancelPair() {
        invitation = null
        confirmRelay = null
    }

    fun preview(raw: String) {
        if (pairing || profile != null) return
        val inv = runCatching { Invitation.parse(raw.trim()) }.getOrNull()
        if (inv == null) {
            error = "Код недействителен. Создайте новый на ПК."
            return
        }
        invitation = inv
        confirmRelay = inv.profile.relay
    }

    fun confirmPair() {
        val inv = invitation ?: return
        cancelPair()
        if (inv.expires <= System.currentTimeMillis()) {
            error = "Срок действия QR истёк"
            return
        }
        val epoch = generation
        pairFailure = null
        pairing = true
        connection =
            viewModelScope.launch {
                var stage = "Android Keystore"
                var active: Tunnel? = null
                try {
                    val id = withContext(Dispatchers.IO) { device.identity(true) }
                    stage = "Локальный канал"
                    val link = withContext(Dispatchers.IO) { Tunnel(http, id) }
                    tunnel = link
                    try {
                        active = link
                        withContext(Dispatchers.IO) {
                            link.connect(inv.profile, inv) {
                                viewModelScope.launch {
                                    if (generation == epoch && tunnel === link && pairing) pin = id.code
                                }
                            }
                        }
                        active = null
                        stage = "Сохранение профиля"
                    } finally {
                        link.close()
                        if (tunnel === link) tunnel = null
                    }
                    device.save(inv.profile)
                    profile = inv.profile
                    connect(inv.profile)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (epoch == generation) pairFailure = active?.failure(e)
                        ?: "$stage · ${e.javaClass.simpleName}"
                } finally {
                    if (epoch == generation) {
                        pairing = false
                        pin = ""
                    }
                }
            }
    }

    fun disconnect() {
        lock()
        if (profile != null) {
            device.clear()
            prefs.edit().clear().apply()
            profile = null
            groups.edit().clear().apply()
            group.clear()
            drafts.clear()
            history.clear()
            expanded.clear()
            chats = emptyList()
            spaces = emptyList()
            select(null)
        }
    }

    private fun connect(p: Profile) {
        val epoch = generation
        connection =
            viewModelScope.launch {
                var retry = 1000L
                while (isActive) {
                    try {
                        val link =
                            withContext(Dispatchers.IO) { Tunnel(http, device.identity(false)) }
                        tunnel = link
                        withContext(Dispatchers.IO) { link.connect(p) }
                        val welcome =
                            withTimeout(15000) { withContext(Dispatchers.IO) { link.receive() } }
                        check(
                            welcome.optString("channel") == "server.welcome" &&
                                welcome.getJSONObject("data").getInt("protocolVersion") >= 151
                        )
                        val caps = welcome.getJSONObject("data")
                        role = checkedRole(caps)
                        directPrompts = hasDirectPrompts(caps)
                        allProjects = caps.getBoolean("allProjects")
                        live = caps.optInt("livePages") == 1
                        fastDirectory = live && caps.optBoolean("fastDirectory")
                        link.live = live
                        retry = 1000L
                        online = true
                        connectionHint = "Переподключение…"
                        refresh()

                        while (isActive) {
                            val msg = withContext(Dispatchers.IO) { link.receive() }
                            if (msg.has("id")) pending.remove(msg.optString("id"))?.complete(msg)
                            else
                                event(
                                    msg.optString("channel"),
                                    msg.optJSONObject("data") ?: continue,
                                )
                        }
                    } catch (e: CancellationException) {
                        if (!isActive) throw e
                    } catch (e: Exception) {
                        connectionHint =
                            when (e) {
                                is javax.net.ssl.SSLException -> "Проверьте сертификат и ключ ПК"
                                else -> "Нет связи · повторяем подключение"
                            }
                    } finally {
                        if (epoch == generation) {
                            tunnel?.close()
                            tunnel = null
                            reset(clear = false)
                        }
                    }
                    delay(retry)
                    retry = minOf(15000, retry * 2)
                }
            }
    }

    private fun update(chat: Chat) {
        if (current?.id == chat.id) current = chat
        chats = chats.map { if (it.id == chat.id) chat else it }
    }

    private fun event(channel: String, data: JSONObject) {
        val id = data.optString("sessionId")
        when (channel) {
            "live.older" -> {
                if (live && tab == 0 && current?.id == id && data.optLong("token") == pageRevision) {
                    items = prependMessages(items, data)
                    firstMessage = data.getInt("first")
                    olderFailed = false
                    history.save(current ?: return, 0, items)
                }
            }
            "live.error" -> {
                if (current?.id == id && data.optLong("token") == pageRevision) {
                    pageFailed = true
                    detailLoading = false
                }
            }
            "live.page" -> {
                val chat = current ?: return
                if (live && id == chat.id && data.optLong("token") == pageRevision) {
                    try {
                        applyPage(chat, tab, data.get("result"), data.optBoolean("commit"))
                        pageFailed = false
                    } catch (_: IllegalArgumentException) {
                        pageFailed = true
                    } catch (_: org.json.JSONException) {
                        pageFailed = true
                    }
                    detailLoading = false
                }
            }
            "mobile.projects" -> projects = projectRows(data.getJSONArray("projects"))
            "desktop.tabs" -> {
                val previous = desktop.orEmpty().map { it.workspaceId to it.sessionId }.toSet()
                revision = data.optString("revision")
                data.optJSONArray("tabs")?.let { desktop = desktopTabs(it) }
                if (fastDirectory && !allLoaded && (data.optBoolean("unlisted") ||
                    (ready && !loading && desktop.orEmpty().any { row ->
                        spaces.any { it.id == row.workspaceId } &&
                            (row.workspaceId to row.sessionId) !in previous &&
                            chats.none { it.id == row.sessionId }
                    }))) fetch(false)
            }
            "session.state" -> {
                val old = chats.find { it.id == id } ?: current?.takeIf { it.id == id } ?: return
                val next = old.state(data.optJSONObject("state"))
                update(next)
                if (id == lastChat && (next.active || old.active != next.active)) {
                    lastSteps = emptyList()
                    fetched.remove(id to 0)
                }
                if (current?.id == id) {
                    if (next.active) suggestions = emptyList()
                    if (ask?.id != next.callId) ask = null
                    if (old.running && !next.running || old.callId != next.callId ||
                        next.callId != null && ask == null || old.queue > 0 && next.queue == 0) schedulePage()
                }
            }
            "pi.event" ->
                if (id == current?.id && (!live || data.optLong("token") == pageRevision))
                    when (data.optString("type")) {
                        "text_delta" ->
                            if (tab == 0)
                                partial = (partial + data.optString("delta")).takeLast(48000)
                        "message_end",
                        "agent_settled",
                        "agent_end" -> schedulePage()
                    }
            "session.created",
            "session.deleted",
            "workspace.created",
            "workspace.removed",
            "project.updated" -> {
                if (channel == "session.deleted") {
                    if (id == current?.id) select(null)
                    chats = chats.filterNot { it.id == id }
                    history.remove(id)
                    previews.clear()
                    stepCache.keys.removeAll { it.first == id }
                    stepOrder.removeAll { it.first == id }
                    drafts.remove(id)
                    return
                }
                previews.clear()
                refreshJob?.cancel()
                refreshJob =
                    viewModelScope.launch {
                        delay(130)
                        refresh()
                    }
            }
        }
    }

    private suspend fun call(method: String, params: JSONObject = JSONObject()): Any {
        val link = tunnel ?: throw IOException()
        val key = "m${++seq}"
        val reply = CompletableDeferred<JSONObject>()
        slots.acquire()
        try {
            check(link === tunnel && online)
            pending[key] = reply
            writer.lock()
            try {
                withContext(Dispatchers.IO) {
                    link.send(obj("id" to key, "method" to method, "params" to params))
                }
            } finally {
                writer.unlock()
            }
            val result = withTimeout(40000) { reply.await() }
            check(link === tunnel && online)
            if (!result.optBoolean("ok"))
                throw RemoteError(result.optString("error", "Запрос отклонён").take(260))
            return result.opt("result") ?: JSONObject.NULL
        } finally {
            pending.remove(key)
            slots.release()
        }
    }

    private class RemoteError(message: String) : Exception(message)

    private fun report(e: Exception) {
        if (e is CancellationException && e !is TimeoutCancellationException) throw e
        if (online)
            error = if (e is RemoteError) e.message else "Нет ответа от ПК. Проверьте подключение."
    }

    fun choose(next: Project) {
        if (next.id == project?.id) return
        listing?.cancel()
        val previous = project
        if (previous != null && ready) {
            previews.remove(previous.id)
            val open = desktop.orEmpty().mapTo(hashSetOf()) { it.sessionId }
            previews[previous.id] = spaces to chats.filter { it.id in open }
            while (previews.size > 8) previews.remove(previews.keys.first())
        }
        select(null)
        ready = false
        restore = false
        showAll = false
        allLoaded = false
        val preview = previews[next.id]
        spaces = preview?.first.orEmpty()
        chats = preview?.second.orEmpty()
        project = next
        prefs.edit().putString("project", next.id).apply()
        fetch(false)
    }

    fun refresh() = fetch(true)

    private fun refreshRows() = fetch(false)

    private fun fetch(directory: Boolean) {
        if (!online) return
        if (listing?.isActive == true) {
            dirty = true
            return
        }
        listing = viewModelScope.launch {
            loading = true
            try {
                do {
                    dirty = false
                    val wanted = project?.id ?: prefs.getString("project", null)
                    val snapshot = if (live) call("mobile.start",obj(
                        "projectId" to wanted,
                        "early" to (fastDirectory && projects.isEmpty()),
                        "reuse" to (fastDirectory && !directory),
                        "openOnly" to (fastDirectory && !showAll),
                        "active" to current?.params(),
                    )) as JSONObject else null
                    ensureActive()
                    if (snapshot != null || directory || projects.isEmpty() || !ready && project == null) {
                        projects = projectRows(snapshot?.getJSONArray("projects") ?: call("project.list") as JSONArray)
                    }
                    allLoaded = snapshot?.optBoolean("openOnly") != true
                    val selected = projects.find { it.id == wanted } ?: projects.firstOrNull()
                    if (project?.id != selected?.id) {
                        select(null)
                        spaces = emptyList()
                        chats = emptyList()
                        ready = false
                    }
                    project = selected
                    if (selected == null) { ready = false; chats = emptyList(); spaces = emptyList(); return@launch }
                    val work = if (snapshot == null && !directory && ready && spaces.isNotEmpty()) spaces else
                        (snapshot?.getJSONArray("spaces") ?: call("workspace.list", obj("projectId" to selected.id)) as JSONArray).rows().map {
                            Space(it.getString("id"), if (selected.loose) selected.name
                                else it.optString("name").ifBlank { selected.name }, selected.loose)
                        }
                    val rows = if (snapshot != null) {
                        val index = work.associateBy { it.id }
                        snapshot.getJSONArray("rows").rows().mapNotNull { row ->
                            index[row.optString("workspaceId")]?.let { summary(row, it) }
                        }.sortedByDescending { it.updated }
                    } else coroutineScope {
                        work.map { w -> async {
                            (call("session.list", obj("workspaceId" to w.id)) as JSONArray)
                                .rows().map { summary(it, w) }
                        } }.awaitAll().flatten().sortedByDescending { it.updated }
                    }
                    ensureActive()
                    spaces = work
                    chats = rows
                    ready = true
                    current?.let { old ->
                        val found = rows.find { it.id == old.id }
                        if (found == null) select(null)
                        else {
                            current = found
                            if (restore) { partial = ""; loadPage() }
                        }
                    }
                    restore = false
                    if (snapshot != null) continue
                    val states = (call("session.stateList") as JSONArray).rows()
                        .associateBy { it.optString("sessionId") }
                    chats = chats.map { it.state(states[it.id]?.optJSONObject("state")) }
                    current?.let { old -> chats.find { it.id == old.id }?.let { current = it } }
                } while (dirty)
            } catch (e: Exception) {
                report(e)
            } finally {
                if (listing === coroutineContext[Job] || !online) loading = false
            }
        }
    }

    private fun schedulePage() {
        if (live || !online || current == null) return
        delayedDetail?.cancel()
        delayedDetail = viewModelScope.launch {
            delay(700)
            detail?.join()
            loadPage()
        }
    }

    fun select(chat: Chat?, page: Int = 0) {
        closeMockup()
        previewTitle = ""
        recovery.reset()
        pageFailed = false
        if (online && live && chat == null && current != null) viewModelScope.launch {
            try { call("mobile.leave") } catch (e: Exception) { report(e) }
        }
        delayedDetail?.cancel()
        pageRevision++
        resetPaging()
        clearActions()
        current = chat
        tab = page
        partial = ""
        items = if (chat == null) emptyList() else history.page(chat, page)
        if (page == 0) firstMessage = items.firstOrNull()?.historyIndex?.coerceAtLeast(0) ?: 0
        detail?.cancel()
        detailLoading = false
        restore = chat != null && !ready
        if (chat == null || !ready) return
        val time = fetched[chat.id to page]
        if (live || time == null || SystemClock.elapsedRealtime() - time > 10000 ||
            (page == 0 && (lastChat != chat.id || chat.active))) loadPage()
        else if (page == 0) suggestions = lastSteps
    }

    fun loadPage() {
        val chat = current ?: return
        if (!online || !ready || pageFailed || detail?.isActive == true) return
        val page = tab
        val version = ++pageRevision
        if (page == 0 && lastChat != chat.id) {
            lastChat = null
            lastSteps = emptyList()
        }

        detail =
            viewModelScope.launch {
                detailLoading = true
                try {
                    val response =
                        call(
                            listOf("session.getMessages", "todo.list", "session.intercom")[page],
                            chat.params().apply {
                                if (live) put("token",version)
                                if (live && page == 0) {
                                    put("paged", true)
                                    put("stamped", true)
                                    history.resume(chat)?.let { put("resume", it) }
                                }
                            },
                        )
                    ensureActive()
                    if (!live && version == pageRevision) applyPage(chat, page, response, true)
                } catch (e: Exception) {
                    if (online && version == pageRevision && (e !is CancellationException || e is TimeoutCancellationException)) pageFailed = true
                    report(e)
                } finally {
                    if (version == pageRevision) detailLoading = false
                }
            }
    }

    private fun applyPage(chat: Chat, page: Int, response: Any, commit: Boolean) {
        val result =
            when (page) {
                0 -> {
                    val r = response as JSONObject
                    previewTitle = r.optString("mockup")
                    val updated = summary(r.getJSONObject("summary"), chat.space)
                    update(updated)
                    ask = if (directPrompts) readAsk(r, updated.callId) else null
                    val steps = r.optJSONArray("suggestions")
                    suggestions = if (!updated.active && steps != null && role == "developer")
                        List(steps.length()) { steps.getString(it) } else emptyList()
                    lastChat = chat.id
                    lastSteps = suggestions
                    firstMessage = r.optInt("first", 0)
                    patchMessages(items, r)
                }
                1 -> plan(response as JSONObject)
                else -> (response as JSONArray).rows().map(::intercomLine)
            }
        if (page == 0 && commit) partial = ""
        items = result
        fetched[chat.id to page] = SystemClock.elapsedRealtime()
        history.save(chat, page, result, (response as? JSONObject)?.optString("stamp").orEmpty())
    }

    private fun action(block: suspend () -> Unit) {
        if (!online || busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                report(e)
            } finally {
                busy = false
            }
        }
    }

    fun editTab(chat: Chat, op: String, target: String? = null, title: String? = null,
        color: Int? = null, folded: Boolean? = null) = action {
        if (!canEditTabs) return@action
        val params = chat.params().put("revision", revision).put("op", op)
        target?.let { params.put("target", it) }
        title?.let { params.put("title", it) }
        color?.let { params.put("color", it) }
        folded?.let { params.put("folded", it) }
        call("desktop.edit", params)
    }

    fun create(space: Space?) = action {
        val res =
            (if (space == null) call("chat.create")
            else call("session.create", obj("workspaceId" to space.id)))
                as JSONObject
        val where =
            space ?: Space(res.getJSONObject("workspace").getString("id"), "Личные чаты", true)
        val created = Chat(res.getString("sessionId"), where, "Новый чат")
        chats = listOf(created) + chats.filterNot { it.id == created.id }
        select(created)
        if (canEditTabs) call("desktop.edit",created.params().put("revision",revision).put("op","open"))
        refreshJob?.cancel()
        refreshRows()
    }

    fun answer(chat: Chat, form: Ask, picks: List<Pick>, skip: Boolean) = action {
        if (!directPrompts || current?.id != chat.id || ask != form || current?.callId != form.id) return@action
        val answers = JSONArray()
        if (!skip) {
            if (picks.size != form.questions.size || picks.indices.any { !picks[it].valid(form.questions[it]) }) return@action
            picks.forEach { answers.put(it.json()) }
        }
        try {
            call("ask.answer", chat.params().put("toolCallId", form.id)
                .put("answers", answers).put("cancelled", skip))
            if (current?.id == chat.id && ask == form) ask = null
        } finally {
            if (current?.id == chat.id) schedulePage()
        }
    }

    fun send(chat: Chat, suggestion: String? = null) = action {
        if (current?.id != chat.id || current?.question == true) return@action
        if (suggestion != null && suggestion !in suggestions) return@action
        val text = suggestion ?: drafts[chat.id].orEmpty()
        if (text.isBlank()) return@action
        val result = call("session.nudge", chat.params().put("text", text)) as JSONObject
        if (result.optString("disposition") == "needs_input") error = "Агент ждёт ответа на вопрос."
        else {
            if (suggestion == null && drafts[chat.id] == text) drafts.remove(chat.id)
            if (lastChat == chat.id) lastSteps = emptyList()
            if (current?.id == chat.id) suggestions = emptyList()
            if (current?.id == chat.id) schedulePage()
        }
    }

    fun control(chat: Chat, stop: Boolean) = action {
        val p = obj("sessionId" to chat.id)
        if (stop) call("session.abort", p)
        else
            call(
                "session.toggleModelPause",
                p.put("runId", chat.run ?: JSONObject.NULL).put("paused", !chat.paused),
            )
        schedulePage()
    }

    override fun onCleared() {
        tunnel?.close()
        http.connectionPool.evictAll()
    }
}
