package com.interview.app.ui.detail

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.reflect.KClass
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import com.interview.app.domain.repository.ChatSettingsStore
import com.interview.app.domain.repository.QuestionRepository
import com.interview.app.domain.repository.TtsEngineFactory
import com.interview.app.domain.repository.TtsState
import com.interview.app.domain.usecase.DeleteQuestionUseCase
import com.interview.app.domain.usecase.SaveQuestionUseCase
import org.koin.compose.koinInject
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppCard
import com.interview.app.ui.components.AppIcons
import com.interview.app.ui.components.MarkdownText
import com.interview.app.ui.runtime.stateField
import com.interview.app.ui.theme.AppRadius
import com.interview.app.ui.theme.AppSizes
import com.interview.app.ui.theme.AppSpacing
import com.interview.app.ui.theme.pressScale

/** 进度对话框的防闪延迟：准备阶段短于这个时长就不弹框 */
private const val TTS_DIALOG_DELAY_MS = 300L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionDetailScreen(
    questionId: Long,
    category: Category,
    onBack: () -> Unit,
) {
    // 依赖从 Koin 解析；koinInject 是 @Composable 函数，先在组合作用域解析
    val repo = koinInject<QuestionRepository>()
    val save = koinInject<SaveQuestionUseCase>()
    val delete = koinInject<DeleteQuestionUseCase>()
    val ttsFactory = koinInject<TtsEngineFactory>()
    val settingsStore = koinInject<ChatSettingsStore>()
    val s = LocalStrings.current
    // VM 挂在返回栈条目上（和列表页同一套做法）：页面 pop 时 ViewModelStore 清空、
    // onCleared 才被调用，TTS 引擎因此能在离开页面时 shutdown。
    // 若用 remember 创建，ViewModel.onCleared 永远不会触发，朗读会一直念到完，
    // 引擎也随条目泄漏。key 带 questionId：同一条目内旋转/重组复用同一份草稿。
    val vm: QuestionDetailViewModel = viewModel(
        key = "detail_$questionId",
        factory = remember(repo, save, delete, ttsFactory, settingsStore, questionId, category) {
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                    @Suppress("UNCHECKED_CAST")
                    return QuestionDetailViewModel(
                        repo, save, delete, ttsFactory, settingsStore, questionId, category,
                    ) as T
                }
            }
        },
    )
    // MVI：单一状态源。刻意不用 `val state by vm.state.collectAsState()` —— 那样函数体里
    // 任何一句 `state.xxx` 都会把整个详情页登记成整份 UiState 的订阅者，而编辑态下
    // 每敲一个字都会改 draft，于是整页函数体（连同 Scaffold、顶栏）跟着重建一次。
    // 改为持 State 对象 + 按字段切订阅，draft 的读取下沉进 EditContent。
    // 实现与判定依据见 com.interview.app.ui.runtime.stateField 的注释。
    val uiState = vm.state.collectAsState()

    // 删除成功 → 返回上一页（一次性副作用）
    LaunchedEffect(Unit) {
        vm.effect.collect { effect ->
            if (effect == QuestionDetailEffect.Deleted) onBack()
        }
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    val isNew by stateField(uiState) { it.isNew }
    val isEditing by stateField(uiState) { it.isEditing }
    // shown / canSwitchLanguage / canPlay / isTtsBusy 都是 UiState 上的派生 getter。
    // 用 stateField 包住，等于「只订阅它们各自依赖的那几个字段」—— 例如编辑态下
    // draft 一直在变，但 shown 拿到的还是同一个 Question 引用，顶栏就不会跟着重组
    val shown by stateField(uiState) { it.shown }
    val canSwitchLanguage by stateField(uiState) { it.canSwitchLanguage }
    val canPlay by stateField(uiState) { it.canPlay }
    val isTtsBusy by stateField(uiState) { it.isTtsBusy }
    // 语言 Tab 的选中态：优先取当前展示的那条，回退到 base
    val selectedLang by stateField(uiState) { it.shown?.lang ?: it.base?.lang ?: "" }
    // 删除弹窗的文案要看这一行有没有配对
    val hasPair by stateField(uiState) { it.base?.pairKey?.isNotBlank() == true }

    // 进度框防闪：准备阶段短于 300ms 就不弹。第二次播放时引擎已热（模型已加载），
    // Preparing 可能只持续几十毫秒，无脑弹框就是屏幕上「闪一下」。
    // 注意 key 必须是「是否忙碌」这个布尔值而不是 ttsState 本身：用 ttsState 做 key 时，
    // 每 200ms 一次的下载进度都会重启 LaunchedEffect，delay 永远跑不完，框就再也不显示了
    // （收成 Boolean 的 derived 之后这一点由结构保证：下载进度变的是 ttsState 对象，
    //   而这里只在「忙碌 ⇄ 空闲」翻转时才通知）
    val ttsBusy by stateField(uiState) {
        it.ttsState is TtsState.Downloading || it.ttsState is TtsState.Preparing
    }
    var showTtsDialog by remember { mutableStateOf(false) }
    LaunchedEffect(ttsBusy) {
        if (!ttsBusy) {
            showTtsDialog = false
        } else {
            delay(TTS_DIALOG_DELAY_MS)
            showTtsDialog = true
        }
    }
    // 当前端是否支持 TTS：走工厂的纯查询，不创建引擎实例
    // （曾写成 create().isSupported，那个实例没人 shutdown，等于泄漏一个引擎）
    val ttsSupported = remember(ttsFactory) { ttsFactory.isSupported }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        if (isNew) s.newQuestion else (shown?.title ?: s.questionFallback),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = s.back)
                    }
                },
                actions = {
                    // TTS 播放/停止（仅查看态显示；桌面/不支持端由 canPlay + isSupported 共同决定）
                    if (canPlay && ttsSupported) {
                        IconButton(onClick = { vm.dispatch(QuestionDetailIntent.TogglePlayback) }) {
                            Icon(
                                if (isTtsBusy) AppIcons.Stop else AppIcons.Play,
                                contentDescription = if (isTtsBusy) s.stopPlaying else s.play,
                            )
                        }
                    }
                    if (isEditing) {
                        IconButton(onClick = { vm.dispatch(QuestionDetailIntent.Save) }) {
                            Icon(AppIcons.Check, contentDescription = s.save)
                        }
                    } else if (!isNew) {
                        IconButton(onClick = { vm.dispatch(QuestionDetailIntent.StartEdit) }) {
                            Icon(AppIcons.Edit, contentDescription = s.edit)
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(AppIcons.Delete, contentDescription = s.delete)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // 查看模式且有配对时显示「中文 | English」对照切换
            if (canSwitchLanguage) {
                LanguageTabs(
                    selected = selectedLang,
                    onSelect = { vm.dispatch(QuestionDetailIntent.SwitchLanguage(it)) },
                    modifier = Modifier.padding(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.sm,
                    ),
                )
            }
            if (isEditing) {
                EditContent(
                    uiState = uiState,
                    onTitleChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(title = it)) },
                    onSummaryChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(summary = it)) },
                    onContentChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(content = it)) },
                    onAnswerChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(answer = it)) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                ViewContent(question = shown, modifier = Modifier.fillMaxSize())
            }
        }
    }

    // TTS 进行中 / 出错的反馈：下载与准备共用同一个对话框（切换阶段不销毁重建），
    // 失败也要显式告知——否则对话框直接消失，用户只会以为「点一下又重来」
    val tts by stateField(uiState) { it.ttsState }
    // `tts` 是委托属性（`by`），Kotlin 不对委托属性做 smart cast —— 编译期就报
    // "Smart cast to 'TtsState.Error' is impossible"。先落成普通局部变量再用
    val ttsError = tts as? TtsState.Error
    if (ttsError != null) {
        AlertDialog(
            onDismissRequest = { vm.dispatch(QuestionDetailIntent.DismissTtsError) },
            title = { Text(s.ttsFailed) },
            text = { Text(ttsError.message) },
            confirmButton = {
                TextButton(onClick = { vm.dispatch(QuestionDetailIntent.DismissTtsError) }) {
                    Text(s.ok)
                }
            },
        )
    } else if (showTtsDialog && ttsBusy) {
        TtsProgressDialog(
            ttsState = tts,
            onCancel = { vm.dispatch(QuestionDetailIntent.StopPlayback) },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(s.deleteTitle) },
            text = { Text(if (hasPair) s.deletePairMessage else s.deleteMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    vm.dispatch(QuestionDetailIntent.ConfirmDelete)
                }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(s.cancel) }
            },
        )
    }
}

/**
 * 中英对照切换 Tab。
 *
 * 两处修正：
 * 1. 高度固定到 [AppSizes.minTouchTarget]（44dp）。原先是 `padding(vertical = 8.dp)`，
 *    实际高度约 36dp —— 不到触控热区下限，这是全 App 最常被点的一组控件之一。
 * 2. 加了按压反馈。原先只有涟漪，且因为背景是自绘的 `background()`，
 *    涟漪被圆角裁剪后几乎看不见，点下去基本没感觉。
 */
@Composable
private fun LanguageTabs(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        // 两个 Tab 直接展开，不用 listOf(...).forEach：
        // 后者每次重组都要分配一个 List、两个 Pair、一个迭代器和一个 lambda，
        // 而这段在切换语言、进出编辑态时都会重跑 —— 两个固定项不值得这些分配
        LanguageTab(
            code = "zh",
            label = s.langZh,
            isSelected = selected == "zh",
            onSelect = onSelect,
            modifier = Modifier.weight(1f),
        )
        LanguageTab(
            code = "en",
            label = s.langEn,
            isSelected = selected == "en",
            onSelect = onSelect,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 单个语言 Tab。抽出来是为了让选中态变化只重组自己那一个（而不是整排） */
@Composable
private fun LanguageTab(
    code: String,
    label: String,
    isSelected: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadius.pill)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(AppSizes.minTouchTarget)
            .pressScale(interaction)
            .clip(shape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .border(
                width = 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = { onSelect(code) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ViewContent(question: Question?, modifier: Modifier) {
    val s = LocalStrings.current
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .verticalScroll(scroll)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        if (question == null) {
            Text(s.notFound)
            return
        }
        // 字重由 AppTypography.headlineSmall（Bold）提供
        Text(
            text = question.title,
            style = MaterialTheme.typography.headlineSmall,
        )
        if (question.summary.isNotBlank()) {
            Text(
                text = question.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Section(label = s.sectionQuestion, text = question.content)
        Section(label = s.sectionAnswer, text = question.answer)
    }
}

@Composable
private fun Section(label: String, text: String) {
    // 静态卡片（不可点）：显式传 onClick = null，避免长段落被套上按压反馈
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.sm),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            // 富文本渲染：标题/列表/代码块/行内代码/粗体等，纯文本也能正常显示
            MarkdownText(text = text)
        }
    }
}

/**
 * 编辑态表单。**单独成组件是为了把「每次按键」引起的重组限制在表单内部。**
 *
 * 编辑时每敲一个字都会改 `draft`，而「改 draft」这件事与顶栏、语言 Tab、Scaffold 都无关。
 * 参数收 `State` 而不是 `Question?`：传值等于在调用方先把值读出来，订阅照样留在
 * [QuestionDetailScreen] 上，每次按键仍然重跑整页；传 State 对象本身，读取动作才发生在
 * 真正需要它的地方。四个输入框各自只在自己那段 `value` 变化时重组。
 */
@Composable
private fun EditContent(
    uiState: State<QuestionDetailUiState>,
    onTitleChange: (String) -> Unit,
    onSummaryChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onAnswerChange: (String) -> Unit,
    modifier: Modifier,
) {
    val s = LocalStrings.current
    // 草稿只在这里被读 —— 订阅落在本组件内部，不外溢到页面根
    val draft by stateField(uiState) { it.draft }
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .verticalScroll(scroll)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        OutlinedTextField(
            value = draft?.title ?: "",
            onValueChange = onTitleChange,
            label = { Text(s.fieldTitle) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
        )
        OutlinedTextField(
            value = draft?.summary ?: "",
            onValueChange = onSummaryChange,
            label = { Text(s.fieldSummary) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            shape = MaterialTheme.shapes.small,
        )
        OutlinedTextField(
            value = draft?.content ?: "",
            onValueChange = onContentChange,
            label = { Text(s.fieldContent) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            shape = MaterialTheme.shapes.small,
        )
        OutlinedTextField(
            value = draft?.answer ?: "",
            onValueChange = onAnswerChange,
            label = { Text(s.fieldAnswer) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 6,
            shape = MaterialTheme.shapes.small,
        )
    }
}
