package com.interview.app.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatRole
import com.interview.app.domain.model.VoiceStatus
import com.interview.app.domain.repository.VoiceInputFactory
import com.interview.app.domain.repository.VoiceInputEngine
import com.interview.app.domain.Category
import org.koin.compose.koinInject
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppIcons
import com.interview.app.ui.components.MarkdownText
import com.interview.app.ui.runtime.stateField
import com.interview.app.ui.settings.formatMb
import com.interview.app.ui.theme.AppRadius
import com.interview.app.ui.theme.AppSizes
import com.interview.app.ui.theme.AppSpacing
import com.interview.app.ui.theme.LocalAppColors
import com.interview.app.ui.theme.pressScale

/** 「存入题库」弹窗的数据：question = 用户的问题，answer = AI 回复 */
private data class SaveDraft(val question: String, val answer: String)

/**
 * 折叠空白用的正则，提到文件级常量。
 *
 * 原先是写在 `SaveToBankDialog` 的 Text 参数里的 `Regex("\\s+")` —— 那是**组合期求值**，
 * 输入标题每敲一个字就编译一次正则（Pattern.compile + 一次对象分配）。
 * 正则本身与输入无关，编一次复用即可。
 */
private val WhitespaceRun = Regex("\\s+")

/** 用户气泡的「小尾巴」圆角：右下角收小，指向发送者 */
private val UserBubbleShape = RoundedCornerShape(
    topStart = AppRadius.cardLarge,
    topEnd = AppRadius.cardLarge,
    bottomEnd = AppRadius.tiny,
    bottomStart = AppRadius.cardLarge,
)

/**
 * AI 对话页：豆包式 iOS 风格 ——
 * AI 回复无气泡（圆头像 + 正文直接排在页面上），用户消息主色圆角气泡靠右，
 * 底部悬浮胶囊输入栏 + 圆形发送键。
 * [vm] 由 App 根部创建并共享——设置页的「加载端侧模型」状态在这里同样可见。
 */
@Composable
fun ChatScreen(vm: ChatViewModel) {
    val s = LocalStrings.current
    // MVI：单一状态源，但按字段切订阅（见 com.interview.app.ui.runtime.stateField）。
    // 流式输出时 draft 每 200ms 增长一次：若整个函数体订阅整份 UiState，每次 flush 都要
    // 重跑页面函数体、重建 Scaffold —— 而 Scaffold 里的东西（顶栏、清空按钮、输入栏）
    // 跟草稿内容无关。
    val uiState = vm.state.collectAsState()
    val messages by stateField(uiState) { it.messages }
    val savedToBank by stateField(uiState) { it.savedToBank }
    val generating by stateField(uiState) { it.generating }
    // 草稿「有没有」单独订阅：只在 null ⇄ 非 null 时翻转一次，决定显示空状态还是列表。
    // 草稿的「长度」与「内容」都不在这里读 —— 它们下沉进了 ChatMessageList，
    // 一个用来触发跟随滚动、一个用来渲染流式正文。
    val hasDraft by stateField(uiState) { it.draft != null }
    // 输入文本改为持有 MutableState 对象（而不是它的值）再交给 InputRow：
    // 敲字只让输入栏重组，不再重跑整个聊天页。下面的事件回调里读它用 input.value
    val input = remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // 每条 AI 回复往前对应的用户问题（「存入题库」用）。
    // 原来写在 item lambda 里是 `messages.take(i).lastOrNull { ... }` —— 每条消息都要复制
    // 一次前缀列表再做线性扫描，整表 O(n²)，而且 item lambda 每次重组都会重跑。
    // 这里一次前向扫描算好，只在 messages 变化时才重算。
    // （Kotlin/Native 没有 JIT，列表复制比 JVM 贵，这个改写对 iOS 的收益更明显）
    val userQuestionAt = remember(messages) {
        var lastUser: String? = null
        messages.map { m ->
            if (m.role == ChatRole.USER) {
                lastUser = m.content
                null
            } else {
                lastUser
            }
        }
    }

    // 语音转文字：引擎实例从数据层工厂创建（会话级生命周期，用完 destroy）。
    // Android 有系统语音服务走系统识别；没有则走 sherpa-onnx 离线识别
    // （首次自动从 ModelScope 下载模型，需麦克风权限）；桌面 / iOS isSupported=false，
    // 输入栏会自动隐藏麦克风按钮
    val voiceFactory = koinInject<VoiceInputFactory>()
    val voice = remember { voiceFactory.create() }
    var listening by remember { mutableStateOf(false) }
    // 识别失败/未听到内容/设备无语音服务时的瞬时提示
    var voiceHint by remember { mutableStateOf(false) }
    // 离线识别的准备工作状态（模型下载进度等）
    var voiceStatus by remember { mutableStateOf<VoiceStatus?>(null) }
    // 麦克风权限：申请通过后接着启动刚才被打断的那次语音输入
    var pendingVoiceStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    // 长按说话会话中：松手即结束（区别于短按的免提模式，再点一次才结束）
    var holdSession by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { voice.destroy() }
    }
    val micPermissionRequest = rememberMicPermissionRequest { granted ->
        if (granted) pendingVoiceStart?.invoke()
        pendingVoiceStart = null
    }

    LaunchedEffect(voiceHint) {
        if (voiceHint) {
            kotlinx.coroutines.delay(3000)
            voiceHint = false
        }
    }

    fun beginVoice() {
        // 保留已输入的文字，识别结果追加在后面
        val base = if (input.value.isBlank()) "" else input.value + " "
        listening = true
        voice.start(
            onStatus = { voiceStatus = it },
            onPartial = { partial -> input.value = base + partial },
            onFinal = { text ->
                listening = false
                voiceStatus = null
                if (text.isNullOrBlank()) {
                    input.value = base.trimEnd()
                    voiceHint = true
                } else {
                    input.value = base + text
                }
            },
        )
    }

    fun startVoiceSession() {
        when {
            // 兜底路径需要麦克风权限：先申请，通过后自动继续
            voice.needsMicPermission && !voice.hasMicPermission() -> {
                pendingVoiceStart = { beginVoice() }
                micPermissionRequest()
            }
            else -> beginVoice()
        }
    }

    /** 短按麦克风：免提模式——开始/结束各点一次，识别结果照常进输入框 */
    fun tapMic() {
        when {
            listening || voiceStatus != null -> voice.stop()
            else -> startVoiceSession()
        }
    }

    /** 长按麦克风开始：按住说话（微信式） */
    fun holdStart() {
        if (listening || voiceStatus != null) return // 已在聆听中，长按不重复开始
        holdSession = true
        startVoiceSession()
    }

    /** 长按结束：松手即收尾，识别文字留在输入框里，点发送即可 */
    fun holdEnd() {
        if (!holdSession) return
        holdSession = false
        if (listening || voiceStatus != null) voice.stop()
    }

    // 用户刚发出消息：这一轮无论如何都跟到底部（否则用户往上翻了历史、发出消息，
    // 却看不到自己刚发的那条，会以为发送失败）
    var pinToBottom by remember { mutableStateOf(false) }

    // 「新消息 / 流式增量到达时滚到底部」的跟随逻辑已下沉进 ChatMessageList：
    // 它只依赖 messages / draft / listState，而 draft 每 200ms 变一次 ——
    // 写在页面函数体里，等于让「跟随滚动」把整页连同 Scaffold 一起拖着重跑。
    // 页面这边只负责在用户主动发送时把 pinToBottom 置 true（见下面的 onSend）。

    // 存入题库弹窗：非空 = 打开（question->answer 的一轮问答）
    var saveDraft by remember { mutableStateOf<SaveDraft?>(null) }
    // 「已存入题库」瞬时提示，2.5 秒自动消失
    LaunchedEffect(savedToBank) {
        if (savedToBank != null) {
            kotlinx.coroutines.delay(2500)
            vm.dispatch(ChatIntent.ConsumeSavedToBank)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // inset 全部交给下面 Column 里的 safeDrawing 统一处理，
        // 避免 Scaffold 自带的导航栏内边距再和 imePadding 叠加
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(s.chatTitle, style = MaterialTheme.typography.titleLarge)
                },
                actions = {
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(AppIcons.Delete, contentDescription = s.chatClear)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // 先吃掉 Scaffold 已应用的内边距（顶栏高度），再用 safeDrawing 补齐剩余的
                // 底部安全区：键盘弹出时 = 键盘高度（输入栏贴住键盘），收起时 = 导航栏高度。
                // 之前 .imePadding() 与外层底栏/Scaffold 的 inset 各算各的，叠加出大段空白
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            if (messages.isEmpty() && !hasDraft) {
                EmptyChat(Modifier.weight(1f))
            } else {
                // 消息列表单独成组件：它自己去 uiState 里读 draft（草稿每 200ms 变一次），
                // 并把「跟随滚动」一并接管。这样流式期间本函数不被 draft 拖着重组，
                // 只有列表自身跟着草稿走。
                ChatMessageList(
                    uiState = uiState,
                    messages = messages,
                    userQuestionAt = userQuestionAt,
                    listState = listState,
                    pinToBottom = pinToBottom,
                    onPinConsumed = { pinToBottom = false },
                    onSaveToBank = { question, answer -> saveDraft = SaveDraft(question, answer) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }

            when (val st = voiceStatus) {
                is VoiceStatus.DownloadingModel -> {
                    val total = if (st.totalBytes > 0) " / ${formatMb(st.totalBytes)}" else ""
                    StatusHint("${s.voiceDownloading} ${formatMb(st.bytesDownloaded)}$total")
                }
                VoiceStatus.Preparing -> StatusHint(s.voicePreparing)
                null -> Unit
            }
            if (voiceHint) {
                StatusHint(s.voiceNoMatch, color = MaterialTheme.colorScheme.error)
            }
            savedToBank?.let {
                StatusHint("${s.savedToBank}：$it", color = MaterialTheme.colorScheme.primary, maxLines = 1)
            }

            InputRow(
                text = input,
                onTextChange = { input.value = it },
                generating = generating,
                voiceSupported = voice.isSupported,
                listening = listening,
                onMicTap = { tapMic() },
                onMicHoldStart = { holdStart() },
                onMicHoldEnd = { holdEnd() },
                onSend = {
                    vm.dispatch(ChatIntent.SendMessage(input.value))
                    input.value = ""
                    // 自己发的消息一定要看到：即使此前往上翻过历史，这一轮也跟到底部
                    pinToBottom = true
                },
                onStop = { vm.dispatch(ChatIntent.StopGenerating) },
            )
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(s.chatClearTitle) },
            text = { Text(s.chatClearMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    vm.dispatch(ChatIntent.ClearHistory)
                }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(s.cancel) }
            },
        )
    }

    saveDraft?.let { draft ->
        SaveToBankDialog(
            draft = draft,
            onConfirm = { category, title ->
                vm.dispatch(
                    ChatIntent.SaveToBank(
                        question = draft.question,
                        answer = draft.answer,
                        categoryId = category,
                        title = title,
                    ),
                )
                saveDraft = null
            },
            onDismiss = { saveDraft = null },
        )
    }
}

/** 输入栏上方的一行状态提示（语音下载 / 未识别 / 已存入题库），统一样式与边距 */
@Composable
private fun StatusHint(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = maxLines,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg),
    )
}

/**
 * 消息列表：正式消息 + 流式草稿，并负责「新内容到达时跟随滚动」。
 *
 * 单独成组件是为了收窄重组作用域。注意这里不只是「入参没变就跳过」——**流式草稿是主动
 * 在本组件里读的**：`draft` 每 200ms 增长一次，如果它在页面函数体里被读出来再传进来，
 * 页面函数体（连同 Scaffold、顶栏、输入栏）也要跟着每 200ms 重跑一次。
 * 参数收 `State` 而不是 `String?`，读取动作才会落在这里，订阅也就落在这里。
 *
 * 滚动跟随一并放进来是同一个理由：它只需要 messages / draft / listState 三样东西，
 * 与 generating、savedToBank、语音状态、下载进度这些字段无关。
 */
@Composable
private fun ChatMessageList(
    uiState: State<ChatUiState>,
    messages: List<ChatMessage>,
    userQuestionAt: List<String?>,
    listState: LazyListState,
    pinToBottom: Boolean,
    onPinConsumed: () -> Unit,
    onSaveToBank: (question: String, answer: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 草稿只在这里被读 —— 订阅落在本组件内部，不外溢到页面根
    val draft by stateField(uiState) { it.draft }
    // 委托属性不能 smart cast（`draft != null` 之后在 item lambda 里用不了），
    // 而草稿要跨 item lambda 使用，这里先落成普通局部变量
    val draftText = draft

    // 新消息 / 流式增量到达时滚到底部（messages.size 变化 或 draft 增长都触发）。
    // - 用 scrollToItem 而不是 animateScrollToItem：流式期间 key 每几十毫秒变一次，
    //   每次都重启一次滚动动画，动画互相打断，看起来反而卡；直接定位到底部即可
    // - 用户正在往上翻阅读时不抢位置：只在「已在底部附近」或「刚发出消息」时跟随
    //   （pinToBottom 由页面在「用户发出消息」时置 true，跟随一次后回调清掉）
    LaunchedEffect(messages.size, draftText?.length) {
        val last = if (draftText != null) messages.size else messages.lastIndex
        if (last < 0) return@LaunchedEffect
        val visibleLast = listState.layoutInfo.visibleItemsInfo.lastOrNull()
        val follow = pinToBottom ||
            visibleLast == null ||
            visibleLast.index >= listState.layoutInfo.totalItemsCount - 2
        if (follow) {
            onPinConsumed()
            listState.scrollToItem(last)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(
            horizontal = AppSpacing.lg,
            vertical = AppSpacing.md,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
    ) {
        itemsIndexed(messages, key = { _, m -> "m${m.id}" }) { i, msg ->
            // 对应的用户问题在外面一次扫描算好（原来是 take(i) + 线性扫描，整表 O(n²)）
            val question = userQuestionAt.getOrNull(i)
            MessageItem(
                msg,
                generating = false,
                question = question,
                onSaveToBank = { if (question != null) onSaveToBank(question, msg.content) },
            )
        }
        if (draftText != null) {
            item(key = "draft") {
                MessageItem(
                    ChatMessage(id = -1, role = ChatRole.ASSISTANT, content = draftText),
                    generating = true,
                )
            }
        }
    }
}

/**
 * 存入题库弹窗：选分类 + 可编辑标题（默认取用户问题），答案正文原样入库。
 */
@Composable
private fun SaveToBankDialog(
    draft: SaveDraft,
    onConfirm: (categoryId: String, title: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalStrings.current
    var category by remember { mutableStateOf(Category.ANDROID) }
    var title by remember { mutableStateOf(draft.question.take(50)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.saveBankTitle, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                Text(
                    s.saveBankCategory,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // 分类选择条。**这里用扁平色块而不是 AppCard** —— 它是紧贴的一排选项，
                // 每个都加描边+阴影会变成六个小卡片，视觉噪音太大。
                // 但圆角与热区仍走体系：形状用 pill，高度固定到 44dp 下限。
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Category.all.forEach { c ->
                        val selected = c == category
                        // 选中态用该分类自己的强调色，而不是统一的主色 ——
                        // 与首页分类卡的颜色形成呼应，用户能把「这个色 = 这个分类」带过来
                        val accent = LocalAppColors.current.of(c)
                        Text(
                            "${c.emoji} ${c.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .defaultMinSize(minHeight = AppSizes.minTouchTargetCompact)
                                .clip(RoundedCornerShape(AppRadius.pill))
                                .background(
                                    if (selected) accent else MaterialTheme.colorScheme.surfaceVariant,
                                )
                                .clickable { category = c }
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(s.saveBankTitleLabel, style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                )
                Text(
                    draft.answer.replace(WhitespaceRun, " ").take(60) + "…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(category.id, title) },
                enabled = title.isNotBlank(),
            ) { Text(s.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        },
    )
}

/**
 * 空状态。
 *
 * 图标容器改用**品牌渐变**（另一处是列表页的 FAB）—— 渐变只给「需要被一眼看到的
 * 单一元素」，这里正是聊天页唯一的主视觉。尺寸也由 64dp 收进 [AppSizes.emptyStateIcon]，
 * 与列表页空状态共用同一个值。
 */
@Composable
private fun EmptyChat(modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .size(AppSizes.emptyStateIcon)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(LocalAppColors.current.brandGradient)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Chat,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(AppSizes.iconLg),
                )
            }
            Text(s.chatEmptyTitle, style = MaterialTheme.typography.titleMedium)
            Text(
                s.chatEmptyHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = AppSpacing.xxxl),
            )
        }
    }
}

/**
 * 单条消息：豆包式排版 ——
 * 用户消息：主色圆角气泡靠右，右下角收小；
 * AI 消息：左侧渐变圆形头像 + 正文直接排在页面底色上（无气泡），更像阅读答案而非聊天贴纸。
 */
@Composable
private fun MessageItem(
    message: ChatMessage,
    generating: Boolean,
    question: String? = null,
    onSaveToBank: () -> Unit = {},
) {
    val s = LocalStrings.current
    val isUser = message.role == ChatRole.USER
    if (isUser) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(
                shape = UserBubbleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = 300.dp),
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.md,
                        vertical = AppSpacing.sm,
                    ),
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            // AI 头像同样用品牌渐变：它是「AI」这个身份的视觉锚点，
            // 与空状态的大图标是同一个符号，用户能认出「这是同一个人」。
            // 尺寸收进 AppSizes.avatar，不再写 32.dp。
            Box(
                modifier = Modifier
                    .size(AppSizes.avatar)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(LocalAppColors.current.brandGradient)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Chat,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(AppSizes.iconSm),
                )
            }
            Column(Modifier.weight(1f, fill = false)) {
                // 正文直接排在底色上（Markdown 渲染：列表/代码块/行内代码等），长答案阅读体验更好
                MarkdownText(
                    text = message.content,
                    baseStyle = MaterialTheme.typography.bodyLarge,
                )
                if (generating) {
                    if (message.content.isEmpty()) {
                        TypingDots(Modifier.padding(top = AppSpacing.sm))
                    }
                } else if (question != null && message.content.isNotBlank()) {
                    // 完成的 AI 回复且找得到对应问题：提供「存入题库」入口。
                    // 热区补到 40dp 硬下限（原来只有一行 14dp 高的文字，非常难点）；
                    // 用 minHeight 而不是固定 height，避免多语言下文字变大被裁。
                    Row(
                        modifier = Modifier
                            .padding(top = AppSpacing.xs)
                            .defaultMinSize(minHeight = AppSizes.minTouchTargetCompact)
                            .clickable(onClick = onSaveToBank),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            AppIcons.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppSizes.iconSm),
                        )
                        Text(
                            s.saveToBank,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** 生成中的打字动画：三个小圆点依次明暗 */
@Composable
private fun TypingDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 500),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(i * 170),
                ),
                label = "dot$i",
            )
            Box(
                Modifier
                    .size(6.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
    }
}

/**
 * 圆形动作键（麦克风 / 发送）。
 *
 * **视觉尺寸与热区分离**：圆看起来是 38dp（[AppSizes.inputActionButton]），
 * 但外层容器是 44dp（[AppSizes.minTouchTarget]）—— 手指要够得着，
 * 眼睛看到的又不必那么笨重。原来两者都是 38dp，`size(38.dp)` 直接把热区锁死在 38。
 *
 * [pressed] 与 [onClick] 二选一：
 * - [onClick] —— 普通点击键（发送），内部用 `clickable` + 共享的 InteractionSource
 * - [pressed] —— 自己写手势的键（麦克风，要同时处理短按与长按），
 *   由调用方把「是否按住」传进来；这类控件不会发布 InteractionSource 事件
 */
@Composable
private fun CircleActionButton(
    containerColor: Color,
    modifier: Modifier = Modifier,
    pressed: Boolean? = null,
    onClick: (() -> Unit)? = null,
    gestureModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scaleModifier = if (pressed != null) Modifier.pressScale(pressed) else Modifier.pressScale(interaction)
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(AppSizes.minTouchTarget)
            .then(scaleModifier)
            .then(clickModifier)
            .then(gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(AppSizes.inputActionButton)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/**
 * 悬浮胶囊输入栏：圆角输入框 + 麦克风键（短按免提 / 长按说话） + 圆形发送/停止键。
 *
 * `text` 收 `State<String>` 而不是 `String`：传值等于在页面函数体里先把文本读出来，
 * 于是**每敲一个字都要重跑整个聊天页**（连同 Scaffold）。传 State 对象本身，
 * 读取发生在下面那一行，订阅也就只落在条输入栏上。
 */
@Composable
private fun InputRow(
    text: State<String>,
    onTextChange: (String) -> Unit,
    generating: Boolean,
    voiceSupported: Boolean,
    listening: Boolean,
    onMicTap: () -> Unit,
    onMicHoldStart: () -> Unit,
    onMicHoldEnd: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val s = LocalStrings.current
    // 输入文本的唯一读取入口：整条输入栏（含发送键可用态）只订阅这一处
    val value by text
    // 麦克风是自绘手势，不发布 InteractionSource 事件，按住状态只能自己记
    var micPressed by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onTextChange,
            placeholder = { Text(if (listening) s.voiceListening else s.chatInputHint) },
            modifier = Modifier.weight(1f),
            maxLines = 5,
            // 输入框圆角与 AI 消息正文的排布对齐：取 shapes.large(18dp)。
            // 原来写死 22dp，在 maxLines=5 撑高之后会变成一根「管子」，18dp 更像 iOS 的输入区
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
            ),
        )
        // 麦克风键：仅支持的平台上显示；聆听中红色脉冲提示
        if (voiceSupported) {
            val pulse = rememberInfiniteTransition(label = "mic")
            val micAlpha by pulse.animateFloat(
                initialValue = 1f,
                targetValue = 0.4f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 600),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "micAlpha",
            )
            val micBg = if (listening) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
            val micTint = if (listening) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.outline
            }
            CircleActionButton(
                containerColor = micBg,
                modifier = Modifier.padding(bottom = AppSpacing.xs),
                pressed = micPressed,
                gestureModifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onMicTap() },
                        onLongPress = { onMicHoldStart() },
                        onPress = {
                            // 按下即反馈（WWDC 第一条规则）：这里手动记按住状态，
                            // 因为 detectTapGestures 不像 clickable 那样发布 InteractionSource 事件
                            micPressed = true
                            try {
                                awaitRelease()
                            } catch (_: Exception) {
                                // 手势被取消（如滚动手势接管）
                            }
                            micPressed = false
                            onMicHoldEnd()
                        },
                    )
                },
            ) {
                Icon(
                    AppIcons.Mic,
                    contentDescription = s.voiceStart,
                    tint = micTint,
                    modifier = Modifier
                        .size(AppSizes.iconMd)
                        .then(if (listening) Modifier.alpha(micAlpha) else Modifier),
                )
            }
        }
        // 圆形动作键：生成中是红色停止，否则是主色发送
        val canSend = value.isNotBlank() && !generating
        val bg = when {
            generating -> MaterialTheme.colorScheme.errorContainer
            canSend -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant
        }
        val tint = when {
            generating -> MaterialTheme.colorScheme.error
            canSend -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.outline
        }
        CircleActionButton(
            containerColor = bg,
            modifier = Modifier.padding(bottom = AppSpacing.xs),
            // 不可发送时不给点击回调 —— 原来即使条件不满足也绑着 clickable，
            // 会照常显示涟漪，让人以为「点了但没反应」
            onClick = when {
                generating -> onStop
                canSend -> onSend
                else -> null
            },
        ) {
            Icon(
                if (generating) AppIcons.Stop else AppIcons.Send,
                contentDescription = if (generating) s.chatStop else s.chatSend,
                tint = tint,
                modifier = Modifier.size(AppSizes.iconMd),
            )
        }
    }
}
