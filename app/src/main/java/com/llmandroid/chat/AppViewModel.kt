package com.llmandroid.chat

import android.app.Application
import android.app.DownloadManager
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import com.arm.aichat.InferenceEngine.State
import com.arm.aichat.UnsupportedArchitectureException
import com.arm.aichat.gguf.GgufMetadata
import com.arm.aichat.gguf.GgufMetadataReader
import com.arm.aichat.isModelLoaded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

sealed interface ModelStatus {
    data object NotDownloaded : ModelStatus
    data object Ready : ModelStatus
    data class Downloading(
        val soFar: Long,
        val total: Long,
        val bytesPerSec: Double,
        val waiting: Boolean,
    ) : ModelStatus {
        val fraction: Float get() = if (total > 0) (soFar.toFloat() / total).coerceIn(0f, 1f) else 0f
        val etaSec: Double? get() = if (bytesPerSec > 1 && total > 0) (total - soFar) / bytesPerSec else null
    }
}

data class ModelItem(
    val key: String,
    val title: String,
    val owner: String,
    val quant: String,
    val note: String,
    val sizeBytes: Long,
    val catalog: CatalogModel?,
    val file: File?,
    val status: ModelStatus,
    val hf: HfInfo?,
)

enum class Screen { Home, Setup, Chat }

enum class ChatPhase { Loading, SystemPrompt, Ready, Prefill, Generating, Error }

data class GenStats(val ttftMs: Long, val decodeTps: Double, val durationMs: Long)

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val timeMs: Long,
    val tokens: Int = 0,
    val stats: GenStats? = null,
    val streaming: Boolean = false,
    val liveTps: Double = 0.0,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val engine: InferenceEngine = AiChat.getInferenceEngine(app)
    val store = ModelStore(app)

    val deviceStats: StateFlow<DeviceStats> = DeviceMonitor.flow(app)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DeviceMonitor.read(app))

    var screen by mutableStateOf(Screen.Home); private set
    var models by mutableStateOf<List<ModelItem>>(emptyList()); private set
    var message by mutableStateOf<String?>(null)
    var importProgress by mutableStateOf<Float?>(null); private set

    var selected by mutableStateOf<ModelItem?>(null); private set
    var phase by mutableStateOf(ChatPhase.Loading); private set
    var chatError by mutableStateOf<String?>(null); private set
    var loadTimeMs by mutableStateOf(0L); private set
    var systemPrompt by mutableStateOf(""); private set
    var modelCard by mutableStateOf<GgufMetadata?>(null); private set
    val messages = mutableStateListOf<ChatMessage>()

    private val hfInfo = mutableMapOf<String, HfInfo>()
    private val lastSample = mutableMapOf<String, Pair<Long, Long>>() // file -> (bytes, time ns)
    private val speedEma = mutableMapOf<String, Double>()
    private var downloading = mapOf<String, ModelStatus.Downloading>()
    private var pollJob: Job? = null
    private var loadJob: Job? = null
    private var genJob: Job? = null
    private var unloadJob: Job? = null
    private var maxTokens = 1024
    private var nextId = 0L

    init {
        refresh()
        ModelCatalog.models.map { it.repo }.distinct().forEach { repo ->
            viewModelScope.launch {
                store.fetchHfInfo(repo)?.let { hfInfo[repo] = it; rebuild() }
            }
        }
    }

    // ------------------------------------------------------------------ models

    fun refresh() {
        pollDownloads()
        rebuild()
        ensurePolling()
    }

    private fun rebuild() {
        val files = store.localFiles().associateBy { it.name.lowercase() }
        val fromCatalog = ModelCatalog.models.map { m ->
            val f = files[m.file.lowercase()]
            ModelItem(
                key = m.file, title = m.title, owner = m.owner, quant = m.quant, note = m.note,
                sizeBytes = f?.length() ?: m.sizeBytes, catalog = m, file = f,
                status = downloading[m.file] ?: if (f != null) ModelStatus.Ready else ModelStatus.NotDownloaded,
                hf = hfInfo[m.repo],
            )
        }
        val sideloaded = files.values.filter { ModelCatalog.byFile(it.name) == null }.map { f ->
            ModelItem(
                key = f.name, title = f.nameWithoutExtension, owner = "Tệp trên máy", quant = guessQuant(f.name),
                note = "", sizeBytes = f.length(), catalog = null, file = f, status = ModelStatus.Ready, hf = null,
            )
        }
        models = (fromCatalog + sideloaded).sortedBy { if (it.status == ModelStatus.Ready) 0 else 1 }
    }

    private fun pollDownloads() {
        val now = SystemClock.elapsedRealtimeNanos()
        val result = mutableMapOf<String, ModelStatus.Downloading>()
        for ((file, id) in store.pendingDownloads()) {
            val s = store.query(id)
            when (s?.status) {
                null -> store.cancelDownload(file) // removed from the system Downloads app
                DownloadManager.STATUS_SUCCESSFUL ->
                    message = if (store.finishDownload(file)) "Đã tải xong $file" else "Không lưu được $file"
                DownloadManager.STATUS_FAILED -> {
                    store.cancelDownload(file)
                    message = "Tải $file thất bại (mã lỗi ${s.reason})"
                }
                else -> {
                    lastSample[file]?.let { (bytes, t) ->
                        if (now > t && s.soFar >= bytes) {
                            val inst = (s.soFar - bytes) * 1e9 / (now - t)
                            speedEma[file] = speedEma[file]?.let { 0.85 * it + 0.15 * inst } ?: inst
                        }
                    }
                    lastSample[file] = s.soFar to now
                    val total = if (s.total > 0) s.total else ModelCatalog.byFile(file)?.sizeBytes ?: -1L
                    result[file] = ModelStatus.Downloading(
                        s.soFar, total, speedEma[file] ?: 0.0,
                        waiting = s.status == DownloadManager.STATUS_PENDING || s.status == DownloadManager.STATUS_PAUSED,
                    )
                }
            }
        }
        downloading = result
    }

    private fun ensurePolling() {
        if (pollJob?.isActive == true || store.pendingDownloads().isEmpty()) return
        pollJob = viewModelScope.launch {
            while (store.pendingDownloads().isNotEmpty()) {
                delay(1000)
                pollDownloads()
                rebuild()
            }
        }
    }

    fun download(item: ModelItem) {
        val m = item.catalog ?: return
        runCatching { store.startDownload(m) }
            .onFailure { message = "Không bắt đầu tải được: ${it.message}" }
        lastSample.remove(m.file); speedEma.remove(m.file)
        refresh()
    }

    fun cancelDownload(item: ModelItem) {
        store.cancelDownload(item.key)
        refresh()
    }

    fun delete(item: ModelItem) {
        item.file?.let { if (it.delete()) message = "Đã xoá ${it.name}" }
        refresh()
    }

    fun importModel(uri: Uri) {
        if (importProgress != null) return
        viewModelScope.launch {
            importProgress = -1f
            try {
                val f = store.import(uri) { done, total -> importProgress = if (total > 0) done.toFloat() / total else -1f }
                message = "Đã nhập ${f.name}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Nhập thất bại: ${e.message}"
            } finally {
                importProgress = null
                refresh()
            }
        }
    }

    // ------------------------------------------------------------------ navigation

    fun openSetup(item: ModelItem) {
        selected = item
        screen = Screen.Setup
    }

    fun back() {
        when (screen) {
            Screen.Setup -> screen = Screen.Home
            Screen.Chat -> leaveChat()
            Screen.Home -> Unit
        }
    }

    // ------------------------------------------------------------------ chat

    fun startChat(prompt: String, maxTokens: Int) {
        val file = selected?.file ?: return
        if (prompt.isNotBlank() && PromptPresets.all.none { it.text == prompt }) store.rememberPrompt(prompt)
        systemPrompt = prompt
        this.maxTokens = maxTokens
        messages.clear()
        chatError = null
        modelCard = null
        phase = ChatPhase.Loading
        screen = Screen.Chat

        loadJob = viewModelScope.launch {
            try {
                unloadJob?.join()
                withTimeoutOrNull(30_000) {
                    engine.state.first { it !is State.Uninitialized && it !is State.Initializing }
                } ?: error("Không khởi tạo được thư viện llama.cpp")
                withContext(Dispatchers.IO) {
                    val s = engine.state.value
                    if (s.isModelLoaded || s is State.Error) engine.cleanUp()
                }
                val t0 = SystemClock.elapsedRealtime()
                engine.loadModel(file.absolutePath)
                loadTimeMs = SystemClock.elapsedRealtime() - t0
                if (prompt.isNotBlank()) {
                    phase = ChatPhase.SystemPrompt
                    engine.setSystemPrompt(prompt)
                }
                phase = ChatPhase.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                chatError = when (e) {
                    is UnsupportedArchitectureException ->
                        "Không nạp được mô hình: kiến trúc chưa được hỗ trợ hoặc tệp bị hỏng."
                    else -> e.message ?: e.javaClass.simpleName
                }
                phase = ChatPhase.Error
            }
        }
    }

    fun send(text: String) {
        val prompt = text.trim()
        if (prompt.isEmpty() || phase != ChatPhase.Ready) return
        val now = System.currentTimeMillis()
        messages += ChatMessage(nextId++, fromUser = true, text = prompt, timeMs = now)
        val replyId = nextId++
        messages += ChatMessage(replyId, fromUser = false, text = "", timeMs = now, streaming = true)
        phase = ChatPhase.Prefill

        genJob = viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtimeNanos()
            var tFirst = 0L
            var tLast = 0L
            var n = 0
            val sb = StringBuilder()
            var failure: String? = null
            var stopped = false
            try {
                withTimeoutOrNull(15_000) { engine.state.first { it is State.ModelReady } }
                engine.sendUserPrompt(prompt, maxTokens).collect { piece ->
                    val t = SystemClock.elapsedRealtimeNanos()
                    if (n == 0) {
                        tFirst = t
                        phase = ChatPhase.Generating
                    }
                    n++
                    tLast = t
                    sb.append(piece)
                    val tps = if (n > 1 && t > tFirst) (n - 1) * 1e9 / (t - tFirst) else 0.0
                    update(replyId) { it.copy(text = sb.toString().trimStart(), tokens = n, liveTps = tps) }
                }
            } catch (e: CancellationException) {
                stopped = true
                throw e
            } catch (e: Throwable) {
                failure = e.message ?: e.javaClass.simpleName
            } finally {
                val stats = if (n > 0) GenStats(
                    ttftMs = (tFirst - t0) / 1_000_000,
                    decodeTps = if (n > 1 && tLast > tFirst) (n - 1) * 1e9 / (tLast - tFirst) else 0.0,
                    durationMs = (tLast - t0) / 1_000_000,
                ) else null
                val finalText = sb.toString().trim().ifEmpty {
                    failure?.let { "⚠ $it" } ?: if (stopped) "(đã dừng)" else "(mô hình không trả lời)"
                }
                update(replyId) { it.copy(text = finalText, tokens = n, stats = stats, streaming = false) }
                if (phase == ChatPhase.Prefill || phase == ChatPhase.Generating) {
                    if (engine.state.value is State.Error) {
                        chatError = failure ?: "Lỗi khi sinh câu trả lời"
                        phase = ChatPhase.Error
                    } else {
                        phase = ChatPhase.Ready
                    }
                }
            }
        }
    }

    fun stop() {
        genJob?.cancel()
    }

    private fun leaveChat() {
        screen = Screen.Home
        val gen = genJob
        val load = loadJob
        unloadJob = viewModelScope.launch(Dispatchers.IO) {
            gen?.cancelAndJoin()
            load?.cancelAndJoin()
            // cleanUp() runs on the engine's own thread, after any load or generation still in progress
            runCatching {
                val s = engine.state.value
                if (s !is State.Initialized && s !is State.Uninitialized) engine.cleanUp()
            }
        }
    }

    fun loadModelCard() {
        val f = selected?.file ?: return
        if (modelCard != null) return
        viewModelScope.launch {
            modelCard = runCatching {
                withContext(Dispatchers.IO) {
                    f.inputStream().buffered(1 shl 16).use { GgufMetadataReader.create().readStructuredMetadata(it) }
                }
            }.onFailure { message = "Không đọc được metadata: ${it.message}" }.getOrNull()
        }
    }

    private inline fun update(id: Long, f: (ChatMessage) -> ChatMessage) {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0) messages[i] = f(messages[i])
    }

    override fun onCleared() {
        genJob?.cancel()
        Thread {
            runCatching {
                val s = engine.state.value
                if (s !is State.Initialized && s !is State.Uninitialized) engine.cleanUp()
            }
        }.start()
    }

    companion object {
        private val QUANT = Regex("(?i)(?<![a-z0-9])(i?q\\d(_[a-z0-9]+)*|bf16|f16|fp16|f32)(?![a-z0-9])")
        fun guessQuant(name: String): String = QUANT.find(name.substringBeforeLast('.'))?.value?.uppercase() ?: "GGUF"
    }
}
