package com.interview.app.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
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
import com.interview.app.ui.settings.formatMb

/** 「存入题库」弹窗的数据：question = 用户的问题，answer = AI 回复 */
private data class SaveDraft(val question: String, val answer: String)

/**
 * AI 对话页：豆包式 iOS 风格 ——
 * AI 回复无气泡（圆头像 + 正文直接排在页面上），用户消息主色圆角气泡靠右，
 * 底部悬浮胶囊输入栏 + 圆形发送键。
 * [vm] 由 App 根部创建并共享——设置页的「加载端侧模型」状态在这里同样可见。
 */
@Composable
fun ChatScreen(vm: ChatViewModel) {
    val s = LocalStrings.current
    val state by vm.state.collectAsState()
    var input by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // 每条 AI 回复往前对应的用户问题（「存入题库」用）。
    // 原来写在 item lambda 里是 `messages.take(i).lastOrNull { ... }` —— 每条消息都要复制
    // 一次前缀列表再做线性扫描，整表 O(n²)，而且 item lambda 每次重组都会重跑。
    // 这里一次前向扫描算好，只在 messages 变化时才重算。
    // （Kotlin/Native 没有 JIT，列表复制比 JVM 贵，这个改写对 iOS 的收益更明显）
    val userQuestionAt = remember(state.messages) {
        var lastUser: String? = null
        state.messages.map { m ->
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
        val base = if (input.isBlank()) "" else input + " "
        listening = true
        voice.start(
            onStatus = { voiceStatus = it },
            onPartial = { partial -> input = base + partial },
            onFinal = { text ->
                listening = false
                voiceStatus = null
                if (text.isNullOrBlank()) {
                    input = base.trimEnd()
                    voiceHint = true
                } else {
                    input = base + text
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

    // 新消息 / 流式增量到达时滚到底部（messages.size 变化 或 draft 增长都触发）。
    // - 用 scrollToItem 而不是 animateScrollToItem：流式期间 key 每几十毫秒变一次，
    //   每次都重启一次滚动动画，动画互相打断，看起来反而卡；直接定位到底部即可
    // - 用户正在往上翻阅读时不抢位置：只在「已在底部附近」或「刚发出消息」时跟随
    LaunchedEffect(state.messages.size, state.draft?.length) {
        val last = if (state.draft != null) state.messages.size else state.messages.lastIndex
        if (last < 0) return@LaunchedEffect
        val visibleLast = listState.layoutInfo.visibleItemsInfo.lastOrNull()
        val follow = pinToBottom ||
            visibleLast == null ||
            visibleLast.index >= listState.layoutInfo.totalItemsCount - 2
        if (follow) {
            pinToBottom = false
            listState.scrollToItem(last)
        }
    }

    // 存入题库弹窗：非空 = 打开（question->answer 的一轮问答）
    var saveDraft by remember { mutableStateOf<SaveDraft?>(null) }
    // 「已存入题库」瞬时提示，2.5 秒自动消失
    LaunchedEffect(state.savedToBank) {
        if (state.savedToBank != null) {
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
                    Text(s.chatTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
            if (state.messages.isEmpty() && state.draft == null) {
                EmptyChat(Modifier.weight(1f))
            } else {
                // 消息列表单独成组件：state 里 generating / savedToBank / error 等字段变化时
                // 本函数仍会重组，但这里的入参（messages / draft / userQuestionAt 的引用）没变
                // → 整个列表直接跳过，不再重跑 LazyColumn 的构建
                ChatMessageList(
                    messages = state.messages,
                    draft = state.draft,
                    userQuestionAt = userQuestionAt,
                    listState = listState,
                    onSaveToBank = { question, answer -> saveDraft = SaveDraft(question, answer) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }

            when (val st = voiceStatus) {
                is VoiceStatus.DownloadingModel -> {
                    val total = if (st.totalBytes > 0) " / ${formatMb(st.totalBytes)}" else ""
                    Text(
                        "${s.voiceDownloading} ${formatMb(st.bytesDownloaded)}$total",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    )
                }
                VoiceStatus.Preparing -> Text(
                    s.voicePreparing,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
                null -> Unit
            }
            if (voiceHint) {
                Text(
                    s.voiceNoMatch,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }
            state.savedToBank?.let {
                Text(
                    "${s.savedToBank}：$it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }

            InputRow(
                text = input,
                onTextChange = { input = it },
                generating = state.generating,
                voiceSupported = voice.isSupported,
                listening = listening,
                onMicTap = { tapMic() },
                onMicHoldStart = { holdStart() },
                onMicHoldEnd = { holdEnd() },
                onSend = {
                    vm.dispatch(ChatIntent.SendMessage(input))
                    input = ""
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

/**
 * 消息列表：正式消息 + 流式草稿。
 *
 * 单独成组件是为了收窄重组作用域 —— 它只依赖 messages / draft / 预计算好的
 * [userQuestionAt]，与 generating、savedToBank、语音状态、下载进度这些字段解耦：
 * 后者变化时本组件入参引用不变，直接跳过组合。
 */
@Composable
private fun ChatMessageList(
    messages: List<ChatMessage>,
    draft: String?,
    userQuestionAt: List<String?>,
    listState: LazyListState,
    onSaveToBank: (question: String, answer: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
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
        if (draft != null) {
            item(key = "draft") {
                MessageItem(
                    ChatMessage(id = -1, role = ChatRole.ASSISTANT, content = draft),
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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    s.saveBankCategory,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Category.all.forEach { c ->
                        val selected = c == category
                        Text(
                            "${c.emoji} ${c.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                )
                                .clickable { category = c }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(s.saveBankTitleLabel, style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                )
                Text(
                    draft.answer.replace(Regex("\\s+"), " ").take(60) + "…",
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

@Composable
private fun EmptyChat(modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Chat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(s.chatEmptyTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                s.chatEmptyHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}

/**
 * 单条消息：豆包式排版 ——
 * 用户消息：主色圆角气泡靠右，右下角收小；
 * AI 消息：左侧圆形头像 + 正文直接排在页面底色上（无气泡），更像阅读答案而非聊天贴纸。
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
                shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = 300.dp),
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Chat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(17.dp),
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
                        TypingDots(Modifier.padding(top = 8.dp))
                    }
                } else if (question != null && message.content.isNotBlank()) {
                    // 完成的 AI 回复且找得到对应问题：提供「存入题库」入口
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            AppIcons.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            s.saveToBank,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable(onClick = onSaveToBank),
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
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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

/** 悬浮胶囊输入栏：圆角输入框 + 麦克风键（短按免提 / 长按说话） + 圆形发送/停止键 */
@Composable
private fun InputRow(
    text: String,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            placeholder = { Text(if (listening) s.voiceListening else s.chatInputHint) },
            modifier = Modifier.weight(1f),
            maxLines = 5,
            shape = RoundedCornerShape(22.dp),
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
            val (micBg, micTint) = if (listening) {
                MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.outline
            }
            Box(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(micBg)
                    // 短按 = 免提开始/结束；长按 = 按住说话、松手结束（微信式）
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onMicTap() },
                            onLongPress = { onMicHoldStart() },
                            onPress = {
                                try {
                                    awaitRelease()
                                } catch (_: Exception) {
                                    // 手势被取消（如滚动手势接管）
                                }
                                onMicHoldEnd()
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Mic,
                    contentDescription = s.voiceStart,
                    tint = micTint,
                    modifier = Modifier
                        .size(19.dp)
                        .then(if (listening) Modifier.alpha(micAlpha) else Modifier),
                )
            }
        }
        // 圆形动作键：生成中是红色停止，否则是主色发送
        val canSend = text.isNotBlank() && !generating
        val (bg, tint) = when {
            generating -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
            canSend -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.outline
        }
        Box(
            modifier = Modifier
                .padding(bottom = 4.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable {
                    if (generating) onStop() else if (canSend) onSend()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (generating) AppIcons.Stop else AppIcons.Send,
                contentDescription = if (generating) s.chatStop else s.chatSend,
                tint = tint,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}
