package com.interview.app.ui.chat

import com.interview.app.core.mvi.MviViewModel
import com.interview.app.core.mvi.NoEffect
import com.interview.app.core.mvi.UiIntent
import com.interview.app.core.mvi.UiState
import com.interview.app.core.platform.currentTimeMillis
import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatRole
import com.interview.app.domain.model.ChatSettings
import com.interview.app.domain.model.ChatSource
import com.interview.app.domain.model.DownloadProgress
import com.interview.app.domain.repository.ChatEngine
import com.interview.app.domain.repository.ChatRepository
import com.interview.app.domain.repository.ChatSettingsStore
import com.interview.app.domain.repository.ModelDownloader
import com.interview.app.domain.repository.OnDeviceModelController
import com.interview.app.domain.usecase.SaveChatToBankUseCase
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** 对话页状态（唯一状态源）：消息历史、流式草稿、端侧模型生命周期、下载进度 */
data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    /** 正在流式生成、尚未落库的 assistant 回复；null = 没有正在生成的内容 */
    val draft: String? = null,
    val settings: ChatSettings = ChatSettings.DEFAULT,
    /** 正在流式生成中 */
    val generating: Boolean = false,
    /** 端侧模型是否已加载 */
    val onDeviceLoaded: Boolean = false,
    val onDeviceLoading: Boolean = false,
    /** 端侧模型下载进度（0..1），null = 没在下载 */
    val downloadProgress: Float? = null,
    /** 已下载字节 / 总字节（总量未知时 totalBytes=-1），供 UI 显示「xx MB / yy MB」 */
    val downloadBytes: Long = 0L,
    val downloadTotal: Long = -1L,
    val downloadDone: Boolean = false,
    /** 错误提示（snackbar / 消息条），null = 无 */
    val error: String? = null,
    /** 「已存入题库」瞬时提示（非空 = 刚保存成功，展示题目标题） */
    val savedToBank: String? = null,
) : UiState

/** 对话页意图 */
sealed interface ChatIntent : UiIntent {
    /** 发送一条消息（空串 / 生成中被忽略） */
    data class SendMessage(val text: String) : ChatIntent

    /** 停止当前生成（半截内容照样保留落库） */
    data object StopGenerating : ChatIntent

    /** 清空会话 */
    data object ClearHistory : ChatIntent

    /** 修改对话配置（即时持久化） */
    data class UpdateSettings(val transform: (ChatSettings) -> ChatSettings) : ChatIntent

    /** 把一轮问答存入题库 */
    data class SaveToBank(
        val question: String,
        val answer: String,
        val categoryId: String,
        val title: String,
    ) : ChatIntent

    data object LoadOnDeviceModel : ChatIntent
    data object UnloadOnDeviceModel : ChatIntent
    data class DownloadModel(val url: String, val targetPath: String) : ChatIntent
    data object CancelDownload : ChatIntent
    data object ConsumeError : ChatIntent
    data object ConsumeSavedToBank : ChatIntent
}

/**
 * 流式输出的 UI 上报间隔（毫秒）。token 的到达频率远高于屏幕刷新率，逐个 setState 会让
 * 整个对话页（含草稿那条 Markdown 的重新解析 + 重新排版）每个 token 重组一次。
 * 按时间片合并上报，流式结束时补一次 flush 保证内容完整。
 */
private const val DRAFT_FLUSH_INTERVAL_MS = 60L

/**
 * 模型下载进度的 UI 上报间隔（毫秒）。
 *
 * 下载器每积够 1MB 就报一次（见 ModelDownloader.NOTIFY_STEP）—— 一个 500MB 的模型就是
 * 500 次 `setState`，而每次状态变更都会让整个设置页重组一遍。屏幕上其实看不出差别：
 * 进度条按像素走，字节数也只显示到 0.1MB。按时间片合并后重组次数降一个数量级，
 * 尾部那次进度不必补发 —— 结束时状态直接切到「已完成」，进度行整体消失。
 *
 * 取 200ms 与详情页 TTS 的 `throttleDownloading(200L)` 保持一致：同一类「下载进度」
 * 在两处的刷新观感应当相同，两套节流参数没道理各自为政。
 */
private const val DOWNLOAD_FLUSH_INTERVAL_MS = 200L

/**
 * AI 对话页的编排层（MVI）：
 * - 远程：把最近历史 + 新问题交给 [ChatEngine]（named("remote")）流式输出，边收边刷新 UI，收完落库
 * - 端侧：交给 [ChatEngine]（named("on_device")）；生命周期控制经 [OnDeviceModelController]
 * - 主来源失败自动切换另一路兜底；两路都失败时把错误连同半截内容一起落库展示
 */
class ChatViewModel(
    private val chatRepo: ChatRepository,
    private val settingsStore: ChatSettingsStore,
    private val saveToBankUseCase: SaveChatToBankUseCase,
    private val remoteEngine: ChatEngine,
    private val onDeviceEngine: ChatEngine,
    private val onDeviceController: OnDeviceModelController,
    private val downloader: ModelDownloader,
) : MviViewModel<ChatUiState, ChatIntent, NoEffect>(ChatUiState()) {

    private var generateJob: Job? = null
    private var downloadJob: Job? = null

    init {
        setState { copy(settings = settingsStore.load()) }
        viewModelScope.launch {
            chatRepo.observeMessages().collect { list ->
                setState { copy(messages = list) }
            }
        }
    }

    override suspend fun handleIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.SendMessage -> sendMessage(intent.text)
            ChatIntent.StopGenerating -> stopGenerating()
            ChatIntent.ClearHistory -> chatRepo.clear()
            is ChatIntent.UpdateSettings -> updateSettings(intent.transform)
            is ChatIntent.SaveToBank -> saveToQuestionBank(intent)
            ChatIntent.LoadOnDeviceModel -> loadOnDeviceModel()
            ChatIntent.UnloadOnDeviceModel -> {
                onDeviceController.unload()
                setState { copy(onDeviceLoaded = false) }
            }

            is ChatIntent.DownloadModel -> downloadModel(intent.url, intent.targetPath)
            ChatIntent.CancelDownload -> cancelDownload()
            ChatIntent.ConsumeError -> setState { copy(error = null) }
            ChatIntent.ConsumeSavedToBank -> setState { copy(savedToBank = null) }
        }
    }

    private fun updateSettings(transform: (ChatSettings) -> ChatSettings) {
        val next = transform(currentState.settings)
        settingsStore.save(next)
        setState { copy(settings = next) }
    }

    private fun sendMessage(text: String) {
        val content = text.trim()
        if (content.isEmpty() || currentState.generating) return

        val userMsg = ChatMessage(role = ChatRole.USER, content = content)
        // 历史里先垫上这条新问题（落库交给 send 内部统一做，避免重复插入）
        val history = currentState.messages + userMsg
        setState { copy(generating = true, error = null) }

        generateJob = viewModelScope.launch {
            // 用户消息先落库（Room 流会把它刷回 state.messages）
            chatRepo.append(ChatRole.USER, content)
            // 用 StringBuilder 累积，而不是 `draft += delta`。
            // `+=` 是 String.plus：每个 token 都要把「已累积的全部内容」复制一遍再拼上新片段，
            // 一条 1500 字的回复按 ~500 个 token 算，光这一项就产生几十万字符的临时垃圾
            // （O(n²) 的分配量），在 Kotlin/Native 上没有 JIT 更明显。
            // 改成 append 后每个 token 只拷贝增量本身，只有 flush 时才 toString 出快照。
            val draft = StringBuilder()
            var usedOnDevice = currentState.settings.source == ChatSource.ON_DEVICE
            setState { copy(draft = "") }

            // 流式增量按时间片合并上报。原来每个 token 一次 setState，会连带「草稿那条
            // Markdown 重新解析 + 重新排版」每 token 各跑一遍；节流后 UI 侧频率降到
            // ~16 次/秒。结束时由下面的 flushDraft() 补一次，保证尾部内容不丢。
            var lastFlushAt = currentTimeMillis()
            val flushDraft: () -> Unit = { setState { copy(draft = draft.toString()) } }
            val onDelta: (String) -> Unit = { delta ->
                draft.append(delta)
                val now = currentTimeMillis()
                if (now - lastFlushAt >= DRAFT_FLUSH_INTERVAL_MS) {
                    lastFlushAt = now
                    flushDraft()
                }
            }

            try {
                try {
                    streamFrom(if (usedOnDevice) onDeviceEngine else remoteEngine, history, onDelta)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (primaryError: Throwable) {
                    // 主来源失败：另一路配置过就自动切换重试一次（远程 ⇄ 端侧）
                    val fallback = fallbackSource(usedOnDevice) ?: throw primaryError
                    if (draft.isNotBlank()) draft.append("\n\n")
                    usedOnDevice = fallback == ChatSource.ON_DEVICE
                    setState {
                        copy(
                            error = if (usedOnDevice) "远程请求失败，已自动切换端侧模型"
                            else "端侧生成失败，已自动切换远程模型",
                        )
                    }
                    if (usedOnDevice && !onDeviceController.isLoaded) {
                        val s = currentState.settings
                        onDeviceController.load(s.onDeviceModelPath, s.temperature, s.maxTokens)
                        setState { copy(onDeviceLoaded = true) }
                    }
                    streamFrom(if (usedOnDevice) onDeviceEngine else remoteEngine, history, onDelta)
                }
                flushDraft()
                finishDraft(draft.toString(), fromOnDevice = usedOnDevice)
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 用户点了停止：已生成的半截内容照样保留落库
                finishDraft(draft.toString(), fromOnDevice = false)
                throw e
            } catch (e: Throwable) {
                // 两路都失败：把错误显示成一条 assistant 消息（半截内容也带上）
                val msg = buildString {
                    if (draft.isNotEmpty()) append(draft).append("\n\n")
                    append(e.message ?: e.toString())
                }
                finishDraft(msg, fromOnDevice = false)
                setState { copy(error = e.message) }
            } finally {
                setState { copy(generating = false, draft = null) }
            }
        }
    }

    /** 从指定引擎流式收集增量文本 */
    private suspend fun streamFrom(
        engine: ChatEngine,
        history: List<ChatMessage>,
        onDelta: (String) -> Unit,
    ) {
        engine.stream(currentState.settings, history).collect { delta -> onDelta(delta) }
    }

    /** 用户点「停止」 */
    private fun stopGenerating() {
        generateJob?.cancel()
        generateJob = null
        onDeviceController.cancel()
    }

    // ---------------- 存入题库 ----------------

    private fun saveToQuestionBank(intent: ChatIntent.SaveToBank) {
        viewModelScope.launch {
            val title = saveToBankUseCase(
                question = intent.question,
                answer = intent.answer,
                categoryId = intent.categoryId,
                title = intent.title,
            )
            if (title.isNotEmpty()) {
                setState { copy(savedToBank = title) }
            }
        }
    }

    // ---------------- 端侧模型 ----------------

    private fun loadOnDeviceModel() {
        val path = currentState.settings.onDeviceModelPath
        if (path.isBlank()) {
            setState { copy(error = "尚未选择端侧模型文件") }
            return
        }
        setState { copy(onDeviceLoading = true, error = null) }
        viewModelScope.launch {
            try {
                onDeviceController.load(
                    path,
                    currentState.settings.temperature,
                    currentState.settings.maxTokens,
                )
                setState { copy(onDeviceLoaded = true, onDeviceLoading = false) }
            } catch (e: Throwable) {
                setState {
                    copy(onDeviceLoading = false, onDeviceLoaded = false, error = e.message)
                }
            }
        }
    }

    private fun downloadModel(url: String, targetPath: String) {
        if (downloadJob?.isActive == true) return
        setState {
            copy(downloadProgress = 0f, downloadBytes = 0L, downloadTotal = -1L, downloadDone = false, error = null)
        }
        downloadJob = viewModelScope.launch {
            try {
                // 进度按时间片合并上报（理由见 DOWNLOAD_FLUSH_INTERVAL_MS）。
                // lastFlushAt 从 0 起：首次回调一定满足条件，用户立刻能看到进度条出现
                var lastFlushAt = 0L
                downloader.download(url, targetPath).collect { p ->
                    val now = currentTimeMillis()
                    if (now - lastFlushAt < DOWNLOAD_FLUSH_INTERVAL_MS) return@collect
                    lastFlushAt = now
                    publishDownloadProgress(p)
                }
                updateSettings { it.copy(onDeviceModelPath = targetPath) }
                setState { copy(downloadProgress = null, downloadDone = true) }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                setState { copy(downloadProgress = null, error = e.message) }
            }
        }
    }

    /** 把一次下载进度写进 UI 状态；字段映射集中一处，节流分支只管频率 */
    private fun publishDownloadProgress(p: DownloadProgress) {
        setState {
            copy(
                // fraction < 0 表示服务端没给 Content-Length：保留上一次的进度，别把进度条打回 0
                downloadProgress = if (p.fraction >= 0f) p.fraction else downloadProgress,
                downloadBytes = p.bytesDownloaded,
                downloadTotal = p.totalBytes,
                downloadDone = p.totalBytes > 0 && p.bytesDownloaded >= p.totalBytes,
            )
        }
    }

    private fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        setState { copy(downloadProgress = null) }
    }

    // ---------------- 内部 ----------------

    /**
     * 主来源失败后的兜底来源：当前用远程且配置了端侧模型 → 切端侧；
     * 当前用端侧且配置了远程 API → 切远程；另一路没配置则返回 null（直接报错）。
     */
    private fun fallbackSource(currentlyOnDevice: Boolean): ChatSource? {
        val s = currentState.settings
        return if (currentlyOnDevice) {
            if (s.remoteBaseUrl.isNotBlank() && s.remoteApiKey.isNotBlank() && s.remoteModel.isNotBlank()) {
                ChatSource.REMOTE
            } else null
        } else {
            if (s.onDeviceModelPath.isNotBlank()) ChatSource.ON_DEVICE else null
        }
    }

    /** 把生成完成的内容落库，Room 流会把正式消息带回来（draft 由调用方清空） */
    private suspend fun finishDraft(content: String, fromOnDevice: Boolean) {
        if (content.isBlank()) return
        chatRepo.append(ChatRole.ASSISTANT, content, fromOnDevice)
    }

    override fun onCleared() {
        generateJob?.cancel()
        downloadJob?.cancel()
        // 注意：**不要**在这里 remoteEngine.close()。
        // 远程引擎是 Koin 注册的进程级 single，而本 VM 是 Activity / 窗口级——
        // 拿页面级生命周期去 close 进程级单例本身就是错配：RemoteChatEngine 的
        // HttpClient 是 `by lazy`，close() 之后不会重建，Activity 结束再开一次，
        // 本进程内的远程对话就会一直失败。单例随进程存活，不需要（也不该）由页面来关。
        //
        // onDeviceController 不同：它就是「加载了要还回去」的模型句柄，unload() 幂等且可逆，
        // 页面结束把几百 MB 的模型还掉是正确的。注意 VM 现在挂在 Activity 上，
        // 旋转屏幕不会走到这里（配置变更时 VMStore 保留），只有真正离开才 unload。
        onDeviceController.unload()
        super.onCleared()
    }
}
