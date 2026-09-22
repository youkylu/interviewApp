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
    val state by vm.state.collectAsState()

    // 删除成功 → 返回上一页（一次性副作用）
    LaunchedEffect(Unit) {
        vm.effect.collect { effect ->
            if (effect == QuestionDetailEffect.Deleted) onBack()
        }
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    val isNew = state.isNew

    // 进度框防闪：准备阶段短于 300ms 就不弹。第二次播放时引擎已热（模型已加载），
    // Preparing 可能只持续几十毫秒，无脑弹框就是屏幕上「闪一下」。
    // 注意 key 必须是「是否忙碌」这个布尔值而不是 ttsState 本身：用 ttsState 做 key 时，
    // 每 200ms 一次的下载进度都会重启 LaunchedEffect，delay 永远跑不完，框就再也不显示了
    val ttsBusy = state.ttsState is TtsState.Downloading || state.ttsState is TtsState.Preparing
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
                        if (isNew) s.newQuestion else (state.shown?.title ?: s.questionFallback),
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
                    if (state.canPlay && ttsSupported) {
                        IconButton(onClick = { vm.dispatch(QuestionDetailIntent.TogglePlayback) }) {
                            Icon(
                                if (state.isTtsBusy) AppIcons.Stop else AppIcons.Play,
                                contentDescription = if (state.isTtsBusy) s.stopPlaying else s.play,
                            )
                        }
                    }
                    if (state.isEditing) {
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
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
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
            if (state.canSwitchLanguage) {
                LanguageTabs(
                    selected = state.shown?.lang ?: state.base?.lang ?: "",
                    onSelect = { vm.dispatch(QuestionDetailIntent.SwitchLanguage(it)) },
                    modifier = Modifier.padding(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.sm,
                    ),
                )
            }
            if (state.isEditing) {
                EditContent(
                    draft = state.draft,
                    onTitleChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(title = it)) },
                    onSummaryChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(summary = it)) },
                    onContentChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(content = it)) },
                    onAnswerChange = { vm.dispatch(QuestionDetailIntent.UpdateDraft(answer = it)) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                ViewContent(question = state.shown, modifier = Modifier.fillMaxSize())
            }
        }
    }

    // TTS 进行中 / 出错的反馈：下载与准备共用同一个对话框（切换阶段不销毁重建），
    // 失败也要显式告知——否则对话框直接消失，用户只会以为「点一下又重来」
    val tts = state.ttsState
    if (tts is TtsState.Error) {
        AlertDialog(
            onDismissRequest = { vm.dispatch(QuestionDetailIntent.DismissTtsError) },
            title = { Text(s.ttsFailed) },
            text = { Text(tts.message) },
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
        val hasPair = state.base?.pairKey?.isNotBlank() == true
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

@Composable
private fun EditContent(
    draft: Question?,
    onTitleChange: (String) -> Unit,
    onSummaryChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onAnswerChange: (String) -> Unit,
    modifier: Modifier,
) {
    val s = LocalStrings.current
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
