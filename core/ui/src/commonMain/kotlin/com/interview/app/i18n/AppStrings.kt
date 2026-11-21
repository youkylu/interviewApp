package com.interview.app.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 全 App 文案。用类型安全的数据类而不是 key-value map：
 * 漏翻、拼错 key 在编译期就会报错，重构时也能 IDE 全量替换。
 */
data class AppStrings(
    /** 当前实际生效的语言（已把「跟随系统」解析成 zh / en） */
    val lang: AppLanguage,
    /**
     * 用户在设置里选的那一项（可能是 SYSTEM）。
     * 与 [lang] 区分开，否则语言菜单里「跟随系统」永远显示未选中。
     */
    val selection: AppLanguage = AppLanguage.SYSTEM,
    // 首页
    val appTitle: String,
    val pickTopic: String,
    val restoreBank: String,
    val restoreTitle: String,
    val restoreMessage: String,
    val restoreConfirm: String,
    // 语言切换
    val languageTitle: String,
    val langSystem: String,
    val langZh: String,
    val langEn: String,
    // 列表页
    val back: String,
    val addQuestion: String,
    val searchHint: String,
    val emptyResult: String,
    val fallbackHint: String,
    val loading: String,
    val allLoaded: (Int) -> String,
    // 详情页
    val newQuestion: String,
    val questionFallback: String,
    val save: String,
    val edit: String,
    val delete: String,
    val deleteTitle: String,
    val deleteMessage: String,
    /** 删除带中英配对的题时，提示会连带删掉另一个语言版本 */
    val deletePairMessage: String,
    val notFound: String,
    val sectionQuestion: String,
    val sectionAnswer: String,
    val fieldTitle: String,
    val fieldSummary: String,
    val fieldContent: String,
    val fieldAnswer: String,
    val cancel: String,
    // 底部 Tab
    val tabBank: String,
    val tabChat: String,
    val tabSettings: String,
    // 对话页
    val chatTitle: String,
    val chatInputHint: String,
    val chatSend: String,
    val chatStop: String,
    val chatClear: String,
    val chatClearTitle: String,
    val chatClearMessage: String,
    val chatEmptyTitle: String,
    val chatEmptyHint: String,
    val chatDraftPrefix: String,
    // 语音输入
    val voiceStart: String,
    val voiceListening: String,
    val voiceNoMatch: String,
    // 存入题库
    val saveToBank: String,
    val savedToBank: String,
    val saveBankTitle: String,
    val saveBankCategory: String,
    val saveBankTitleLabel: String,
    val voicePreparing: String,
    val voiceDownloading: String,
    // 设置页
    val settingsTitle: String,
    val sectionModel: String,
    val labelSource: String,
    val sourceRemote: String,
    val sourceOnDevice: String,
    val labelBaseUrl: String,
    val labelApiKey: String,
    val labelRemoteModel: String,
    val labelTemperature: String,
    val labelMaxTokens: String,
    val sectionOnDevice: String,
    val labelModelPath: String,
    val labelModelUrl: String,
    val btnDownloadModel: String,
    val btnLoadModel: String,
    val btnUnloadModel: String,
    val hintModelLoaded: String,
    val hintModelLoading: String,
    val hintModelNotLoaded: String,
    // 设置页 iOS 分段控件 / 紧凑按钮的短文案
    val segRemote: String,
    val segOnDevice: String,
    val defaultModel: String,
    val download: String,
    // TTS 语音播放（详情页）
    val play: String,
    val stopPlaying: String,
    val ttsPreparing: String,
    /** 下载对话框标题：固定文案，百分比放进度条旁，避免标题宽度随数字跳动 */
    val ttsDownloadTitle: String,
    /** 已下载 / 总量，单位 MB */
    val ttsDownloadSize: (Int, Int) -> String,
    /** 首次下载说明（对话框副标题） */
    val ttsDownloadHint: String,
    /** 朗读失败对话框标题 */
    val ttsFailed: String,
    /** 通用确认按钮 */
    val ok: String,
)

private val ZH = AppStrings(
    lang = AppLanguage.ZH,
    appTitle = "面试题库",
    pickTopic = "选择一个方向开始练习",
    restoreBank = "恢复题库",
    restoreTitle = "恢复内置题库",
    restoreMessage = "将删除所有内置题目并重新导入（你新增的题目不受影响）。确定继续？",
    restoreConfirm = "恢复",
    languageTitle = "语言",
    langSystem = "跟随系统",
    langZh = "中文",
    langEn = "English",
    back = "返回",
    addQuestion = "新增题目",
    searchHint = "搜索标题 / 描述 / 内容 / 答案",
    emptyResult = "没有匹配的题目",
    fallbackHint = "该分类暂无中文题库，当前显示英文版。",
    loading = "加载中…",
    allLoaded = { "已加载全部 $it 道题" },
    newQuestion = "新增题目",
    questionFallback = "题目",
    save = "保存",
    edit = "编辑",
    delete = "删除",
    deleteTitle = "删除题目",
    deleteMessage = "删除后无法恢复，确定删除这道题吗？",
    deletePairMessage = "删除后无法恢复。该题有中英两个版本，将一并删除。确定删除吗？",
    notFound = "题目不存在或已删除",
    sectionQuestion = "问题",
    sectionAnswer = "参考答案",
    fieldTitle = "标题",
    fieldSummary = "一句话描述",
    fieldContent = "问题内容",
    fieldAnswer = "参考答案",
    cancel = "取消",
    tabBank = "题库",
    tabChat = "AI 对话",
    tabSettings = "设置",
    chatTitle = "AI 对话",
    chatInputHint = "输入消息…",
    chatSend = "发送",
    chatStop = "停止",
    voiceStart = "语音输入",
    voiceListening = "正在聆听：松开或再点一次麦克风结束",
    voiceNoMatch = "未识别到语音，请重试；若多次失败说明设备缺少语音识别服务",
    saveToBank = "存入题库",
    savedToBank = "已存入题库",
    saveBankTitle = "存入题库",
    saveBankCategory = "分类",
    saveBankTitleLabel = "题目标题",
    voicePreparing = "正在准备离线语音识别…",
    voiceDownloading = "首次使用，正在下载离线语音模型",
    chatClear = "清空对话",
    chatClearTitle = "清空对话记录",
    chatClearMessage = "将删除所有对话消息，无法恢复。确定清空？",
    chatEmptyTitle = "和 AI 助手聊聊吧",
    chatEmptyHint = "可以问面试题的思路，也可以让它给你出题模拟面试。先在「设置」里配置大模型（远程 API 或端侧模型）。",
    chatDraftPrefix = "（生成中）",
    settingsTitle = "设置",
    sectionModel = "大模型配置",
    labelSource = "推理来源",
    sourceRemote = "远程大模型（OpenAI 兼容 API）",
    sourceOnDevice = "端侧模型（离线运行）",
    labelBaseUrl = "API 地址（如 https://api.deepseek.com/v1）",
    labelApiKey = "API Key",
    labelRemoteModel = "模型名称（如 deepseek-chat）",
    labelTemperature = "温度（0 ~ 2）",
    labelMaxTokens = "最大生成长度（tokens）",
    sectionOnDevice = "端侧模型",
    labelModelPath = "模型文件路径",
    labelModelUrl = "模型下载地址",
    btnDownloadModel = "下载默认模型",
    btnLoadModel = "加载模型",
    btnUnloadModel = "卸载模型",
    hintModelLoaded = "端侧模型已加载，可在对话页选择「端侧模型」离线使用。",
    hintModelLoading = "正在加载模型…",
    hintModelNotLoaded = "尚未加载端侧模型。",
    segRemote = "远程 API",
    segOnDevice = "端侧模型",
    defaultModel = "默认模型",
    download = "下载",
    play = "朗读本题",
    stopPlaying = "停止朗读",
    ttsPreparing = "正在准备语音引擎…",
    ttsDownloadTitle = "正在下载语音模型",
    ttsDownloadSize = { done, total -> "已下载 $done MB / $total MB" },
    ttsDownloadHint = "首次朗读需要下载语音模型，建议连接 Wi-Fi",
    ttsFailed = "朗读失败",
    ok = "确定",
)

private val EN = AppStrings(
    lang = AppLanguage.EN,
    appTitle = "Interview Questions",
    pickTopic = "Pick a topic to start practicing",
    restoreBank = "Restore",
    restoreTitle = "Restore built-in questions",
    restoreMessage = "This deletes all built-in questions and re-imports them. Your own questions are kept. Continue?",
    restoreConfirm = "Restore",
    languageTitle = "Language",
    langSystem = "Follow system",
    langZh = "中文",
    langEn = "English",
    back = "Back",
    addQuestion = "Add question",
    searchHint = "Search title / summary / content / answer",
    emptyResult = "No matching questions",
    fallbackHint = "No Chinese questions for this topic yet — showing the English version.",
    loading = "Loading…",
    allLoaded = { "All $it questions loaded" },
    newQuestion = "New Question",
    questionFallback = "Question",
    save = "Save",
    edit = "Edit",
    delete = "Delete",
    deleteTitle = "Delete question",
    deleteMessage = "This cannot be undone. Delete this question?",
    deletePairMessage = "This cannot be undone. This question has both Chinese and English versions — both will be deleted. Continue?",
    notFound = "Question not found or already deleted",
    sectionQuestion = "Question",
    sectionAnswer = "Reference Answer",
    fieldTitle = "Title",
    fieldSummary = "One-line summary",
    fieldContent = "Question",
    fieldAnswer = "Answer",
    cancel = "Cancel",
    tabBank = "Questions",
    tabChat = "AI Chat",
    tabSettings = "Settings",
    chatTitle = "AI Chat",
    chatInputHint = "Type a message…",
    chatSend = "Send",
    chatStop = "Stop",
    voiceStart = "Voice input",
    voiceListening = "Listening… release or tap the mic to finish",
    voiceNoMatch = "Nothing recognized. If this keeps failing, the device lacks a speech service",
    saveToBank = "Save to bank",
    savedToBank = "Saved to question bank",
    saveBankTitle = "Save to question bank",
    saveBankCategory = "Category",
    saveBankTitleLabel = "Question title",
    voicePreparing = "Preparing offline speech recognition…",
    voiceDownloading = "First use: downloading offline speech model",
    chatClear = "Clear chat",
    chatClearTitle = "Clear conversation",
    chatClearMessage = "This deletes all messages. Cannot be undone. Continue?",
    chatEmptyTitle = "Chat with the AI assistant",
    chatEmptyHint = "Ask about interview questions or let it run a mock interview. Configure a model in Settings first (remote API or on-device).",
    chatDraftPrefix = " (generating)",
    settingsTitle = "Settings",
    sectionModel = "Model configuration",
    labelSource = "Inference source",
    sourceRemote = "Remote model (OpenAI-compatible API)",
    sourceOnDevice = "On-device model (offline)",
    labelBaseUrl = "API base URL (e.g. https://api.deepseek.com/v1)",
    labelApiKey = "API Key",
    labelRemoteModel = "Model name (e.g. deepseek-chat)",
    labelTemperature = "Temperature (0 – 2)",
    labelMaxTokens = "Max generated tokens",
    sectionOnDevice = "On-device model",
    labelModelPath = "Model file path",
    labelModelUrl = "Model download URL",
    btnDownloadModel = "Download default model",
    btnLoadModel = "Load model",
    btnUnloadModel = "Unload model",
    hintModelLoaded = "On-device model loaded — pick \"On-device\" in chat to go offline.",
    hintModelLoading = "Loading model…",
    hintModelNotLoaded = "No on-device model loaded yet.",
    segRemote = "Cloud API",
    segOnDevice = "On-device",
    defaultModel = "Default model",
    download = "Download",
    play = "Read aloud",
    stopPlaying = "Stop reading",
    ttsPreparing = "Preparing voice engine…",
    ttsDownloadTitle = "Downloading voice model",
    ttsDownloadSize = { done, total -> "$done / $total MB" },
    ttsDownloadHint = "First read-aloud needs a one-time voice model download; Wi-Fi recommended",
    ttsFailed = "Playback failed",
    ok = "OK",
)

fun stringsFor(lang: AppLanguage): AppStrings = when (lang) {
    AppLanguage.EN -> EN
    else -> ZH
}

/**
 * 当前生效的文案。用 compositionLocalOf（而非 static）保证语言切换时
 * 所有读取它的 Composable 都会重组。
 */
val LocalStrings = compositionLocalOf { ZH }

/** 当前生效语言（已把「跟随系统」解析成 zh / en） */
val LocalLanguage = compositionLocalOf { AppLanguage.ZH }

/**
 * 提供语言状态与文案。切换语言时写入本地存储，下次启动保持。
 */
@Composable
fun ProvideStrings(
    store: LanguageStore = remember { LanguageStore() },
    content: @Composable (
        strings: AppStrings,
        language: AppLanguage,
        onChangeLanguage: (AppLanguage) -> Unit,
    ) -> Unit,
) {
    var savedCode by remember { mutableStateOf(store.getSavedCode()) }
    val selection = AppLanguage.fromCode(savedCode)
    val language = AppLanguage.resolve(selection.code)
    val strings = stringsFor(language).copy(selection = selection)

    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalLanguage provides language,
    ) {
        content(strings, language) { target ->
            store.save(target.code)
            savedCode = target.code
        }
    }
}
