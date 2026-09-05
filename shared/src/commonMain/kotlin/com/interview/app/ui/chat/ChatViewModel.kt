package com.interview.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.interview.app.data.QuestionRepository
import com.interview.app.data.chat.ChatMessage
import com.interview.app.data.chat.ChatRepository
import com.interview.app.data.chat.ChatRole
import com.interview.app.data.chat.ChatSettings
import com.interview.app.data.chat.ChatSettingsStore
import com.interview.app.data.chat.ChatSource
import com.interview.app.data.chat.ModelDownloader
import com.interview.app.data.chat.OnDeviceEngine
import com.interview.app.data.chat.RemoteChatEngine
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 对话页的一次性状态（加载端侧模型 / 下载进度） */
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
)

/**
 * AI 对话页的编排层：
 * - 远程：把最近历史 + 新问题交给 [RemoteChatEngine] 流式输出，边收边刷新 UI，收完落库
 * - 端侧：把多轮历史拼成一段 prompt 喂给 [OnDeviceEngine]（引擎只做续写，不管理上下文）
 */
class ChatViewModel(
    private val repo: ChatRepository,
    private val settingsStore: ChatSettingsStore,
    private val questionRepo: QuestionRepository,
    private val remoteEngine: RemoteChatEngine = RemoteChatEngine(),
    private val onDeviceEngine: OnDeviceEngine = OnDeviceEngine(),
    private val downloader: ModelDownloader = ModelDownloader(),
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var generateJob: Job? = null
    private var downloadJob: Job? = null

    init {
        _state.update { it.copy(settings = settingsStore.load()) }
        viewModelScope.launch {
            repo.observeMessages().collect { list ->
                _state.update { s -> s.copy(messages = list) }
            }
        }
    }

    fun updateSettings(transform: (ChatSettings) -> ChatSettings) {
        val next = transform(_state.value.settings)
        settingsStore.save(next)
        _state.update { it.copy(settings = next) }
    }

    fun sendMessage(text: String) {
        val content = text.trim()
        if (content.isEmpty() || _state.value.generating) return

        val userMsg = ChatMessage(role = ChatRole.USER, content = content)
        // 历史里先垫上这条新问题（落库交给 send 内部统一做，避免重复插入）
        val history = _state.value.messages + userMsg
        _state.update { it.copy(generating = true, error = null) }

        generateJob = viewModelScope.launch {
            // 用户消息先落库（Room 流会把它刷回 state.messages）
            repo.append(ChatRole.USER, content)
            var draft = ""
            var usedOnDevice = _state.value.settings.source == ChatSource.ON_DEVICE
            _state.update { it.copy(draft = "") }
            try {
                try {
                    if (usedOnDevice) {
                        onDeviceEngine.generateStream(buildPrompt(history)).collect { delta ->
                            draft += delta
                            _state.update { it.copy(draft = draft) }
                        }
                    } else {
                        remoteEngine.stream(_state.value.settings, history).collect { delta ->
                            draft += delta
                            _state.update { it.copy(draft = draft) }
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (primaryError: Throwable) {
                    // 主来源失败：另一路配置过就自动切换重试一次（远程 ⇄ 端侧）
                    val fallback = fallbackSource(usedOnDevice) ?: throw primaryError
                    if (draft.isNotBlank()) draft += "\n\n"
                    usedOnDevice = fallback == ChatSource.ON_DEVICE
                    _state.update {
                        it.copy(
                            error = if (usedOnDevice) "远程请求失败，已自动切换端侧模型"
                            else "端侧生成失败，已自动切换远程模型",
                        )
                    }
                    if (usedOnDevice && !onDeviceEngine.isLoaded) {
                        val s = _state.value.settings
                        onDeviceEngine.load(s.onDeviceModelPath, s.temperature, s.maxTokens)
                        _state.update { it.copy(onDeviceLoaded = true) }
                    }
                    if (usedOnDevice) {
                        onDeviceEngine.generateStream(buildPrompt(history)).collect { delta ->
                            draft += delta
                            _state.update { it.copy(draft = draft) }
                        }
                    } else {
                        remoteEngine.stream(_state.value.settings, history).collect { delta ->
                            draft += delta
                            _state.update { it.copy(draft = draft) }
                        }
                    }
                }
                finishDraft(draft, fromOnDevice = usedOnDevice)
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 用户点了停止：已生成的半截内容照样保留落库
                finishDraft(draft, fromOnDevice = false)
                throw e
            } catch (e: Throwable) {
                // 两路都失败：把错误显示成一条 assistant 消息（半截内容也带上）
                val msg = buildString {
                    if (draft.isNotEmpty()) append(draft).append("\n\n")
                    append(e.message ?: e.toString())
                }
                finishDraft(msg, fromOnDevice = false)
                _state.update { it.copy(error = e.message) }
            } finally {
                _state.update { it.copy(generating = false, draft = null) }
            }
        }
    }

    /** 用户点「停止」 */
    fun stopGenerating() {
        generateJob?.cancel()
        generateJob = null
        onDeviceEngine.cancel()
    }

    fun clearHistory() {
        viewModelScope.launch { repo.clear() }
    }

    // ---------------- 存入题库 ----------------

    /**
     * 把一轮问答（[question] = 用户的问题，[answer] = AI 回复）保存为一条自建题。
     * lang 留空 = 通用题，中英文模式下都可见；isBuiltIn=false 不受题库更新影响。
     */
    fun saveToQuestionBank(question: String, answer: String, categoryId: String, title: String) {
        val q = question.trim()
        val a = answer.trim()
        if (q.isEmpty() || a.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val cleanTitle = title.trim().ifEmpty { q }
            questionRepo.insert(
                Question(
                    category = Category.fromId(categoryId),
                    title = cleanTitle,
                    // 列表卡片摘要：答案压成单行取前 60 字
                    summary = a.replace(Regex("\\s+"), " ").take(60),
                    content = q,
                    answer = a,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            _state.update { it.copy(savedToBank = cleanTitle) }
        }
    }

    fun consumeSavedToBank() {
        _state.update { it.copy(savedToBank = null) }
    }

    // ---------------- 端侧模型 ----------------

    fun loadOnDeviceModel() {
        val path = _state.value.settings.onDeviceModelPath
        if (path.isBlank()) {
            _state.update { it.copy(error = "尚未选择端侧模型文件") }
            return
        }
        _state.update { it.copy(onDeviceLoading = true, error = null) }
        viewModelScope.launch {
            try {
                onDeviceEngine.load(path, _state.value.settings.temperature, _state.value.settings.maxTokens)
                _state.update { it.copy(onDeviceLoaded = true, onDeviceLoading = false) }
            } catch (e: Throwable) {
                _state.update {
                    it.copy(onDeviceLoading = false, onDeviceLoaded = false, error = e.message)
                }
            }
        }
    }

    fun unloadOnDeviceModel() {
        onDeviceEngine.unload()
        _state.update { it.copy(onDeviceLoaded = false) }
    }

    fun downloadModel(url: String, targetPath: String) {
        if (downloadJob?.isActive == true) return
        _state.update { it.copy(downloadProgress = 0f, downloadBytes = 0L, downloadTotal = -1L, downloadDone = false, error = null) }
        downloadJob = viewModelScope.launch {
            try {
                downloader.download(url, targetPath).collect { p ->
                    _state.update { s ->
                        s.copy(
                            downloadProgress = if (p.fraction >= 0f) p.fraction else s.downloadProgress,
                            downloadBytes = p.bytesDownloaded,
                            downloadTotal = p.totalBytes,
                            downloadDone = p.totalBytes > 0 && p.bytesDownloaded >= p.totalBytes,
                        )
                    }
                }
                updateSettings { it.copy(onDeviceModelPath = targetPath) }
                _state.update { it.copy(downloadProgress = null, downloadDone = true) }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(downloadProgress = null, error = e.message) }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.update { it.copy(downloadProgress = null) }
    }

    fun consumeError() {
        _state.update { it.copy(error = null) }
    }

    // ---------------- 内部 ----------------

    /**
     * 主来源失败后的兜底来源：当前用远程且配置了端侧模型 → 切端侧；
     * 当前用端侧且配置了远程 API → 切远程；另一路没配置则返回 null（直接报错）。
     */
    private fun fallbackSource(currentlyOnDevice: Boolean): ChatSource? {
        val s = _state.value.settings
        return if (currentlyOnDevice) {
            if (s.remoteBaseUrl.isNotBlank() && s.remoteApiKey.isNotBlank() && s.remoteModel.isNotBlank()) {
                ChatSource.REMOTE
            } else null
        } else {
            if (s.onDeviceModelPath.isNotBlank()) ChatSource.ON_DEVICE else null
        }
    }

    /**
     * 端侧引擎没有会话概念，多轮历史在这里拼成一段 prompt。
     * 用 ChatML（Qwen2.5 训练时的格式），停止词已在引擎里配好。
     */
    private fun buildPrompt(history: List<ChatMessage>): String = buildString {
        append("<|im_start|>system\n")
        append("You are a helpful technical interview assistant. Answer concisely in the user's language.")
        append("<|im_end|>\n")
        history.takeLast(10).forEach { msg ->
            val role = if (msg.role == ChatRole.USER) "user" else "assistant"
            append("<|im_start|>$role\n${msg.content}<|im_end|>\n")
        }
        append("<|im_start|>assistant\n")
    }

    /** 把生成完成的内容落库，Room 流会把正式消息带回来（draft 由调用方清空） */
    private suspend fun finishDraft(content: String, fromOnDevice: Boolean) {
        if (content.isBlank()) return
        repo.append(ChatRole.ASSISTANT, content, fromOnDevice)
    }

    override fun onCleared() {
        generateJob?.cancel()
        downloadJob?.cancel()
        remoteEngine.close()
        onDeviceEngine.unload()
    }
}
