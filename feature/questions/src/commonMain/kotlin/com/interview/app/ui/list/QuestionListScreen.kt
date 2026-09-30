package com.interview.app.ui.list

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.reflect.KClass
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.interview.app.domain.repository.QuestionRepository
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import org.koin.compose.koinInject
import com.interview.app.i18n.AppLanguage
import com.interview.app.i18n.LocalLanguage
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppCard
import com.interview.app.ui.components.AppIcons
import com.interview.app.ui.runtime.stateField
import com.interview.app.ui.theme.AppElevation
import com.interview.app.ui.theme.AppSizes
import com.interview.app.ui.theme.AppSpacing
import com.interview.app.ui.theme.LocalAppColors
import com.interview.app.ui.theme.pressScale

/** 距离底部还剩多少条时就开始预加载下一页 */
private const val PREFETCH_COUNT = 3

/** FAB 的直径。56dp 是 M3 的标准值，热区远大于 44dp 下限 */
private val FabSize = 56.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionListScreen(
    category: Category,
    onBack: () -> Unit,
    onQuestionClick: (Long) -> Unit,
    onAddClick: () -> Unit,
) {
    val s = LocalStrings.current
    val language = LocalLanguage.current
    val repo = koinInject<QuestionRepository>()
    // VM 必须挂在「返回栈条目」上而不是 remember：
    // 进入详情时列表页组合会被销毁，remember 的值随之丢失 → 返回后 items 只剩第一页、
    // 滚动位置也恢复不了。viewModel() 的作用域是 NavBackStackEntry，详情页压栈期间
    // 条目仍在返回栈里，VM 与其积累的分页数据就都还在（回到首页 pop 掉时才真正释放）。
    // key 带上语言：切换语言要换一份数据，但条目本身不重建
    val vm: QuestionListViewModel = viewModel(
        key = "list_${category.id}_${language.code}",
        // factory 的 remember key 必须覆盖它捕获的全部入参：否则切换语言时
        // key 变了、拿到的却还是缓存里捕获了旧 language 的 factory
        factory = remember(repo, category, language) {
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                    @Suppress("UNCHECKED_CAST")
                    return QuestionListViewModel(repo, category, language) as T
                }
            }
        },
    )
    // MVI：单一状态源。
    //
    // 这里刻意**不用** `val state by vm.state.collectAsState()`：`by` 取值之后，函数体里
    // 任何一句 `state.xxx` 都会把「整个 QuestionListScreen 函数体」登记成整份 UiState
    // 的订阅者 —— 搜索框每敲一个字（keywordInput 变化）都会重跑函数体、重建 Scaffold
    // 和顶栏，而列表数据在那一刻根本没变。
    //
    // 改成持有 State 对象本身、按字段切订阅：只有对应字段的**值**真的变了才重跑本函数。
    // 实现与判定依据见 com.interview.app.ui.runtime.stateField 的注释。
    val uiState = vm.state.collectAsState()
    val questions by stateField(uiState) { it.items }
    val isLoading by stateField(uiState) { it.isLoading }
    val endReached by stateField(uiState) { it.endReached }
    val usingFallback by stateField(uiState) { it.usingFallback }
    // keywordInput 刻意不在这里读 —— 它下沉进了 SearchField，原因见那个组件的注释
    val listState = rememberLazyListState()

    // 滚动到「距底部还剩 PREFETCH_COUNT 条」时预加载下一页。
    //
    // ⚠️ derived 块里读的必须是 State 本身（`uiState.value`），不能读上面那些 `by` 出来的
    // 局部名 —— 那些是在组合作用域里读，会把订阅登记到 QuestionListScreen 自己身上。
    // 在 calculation **内部**读则不会外溢：订阅落在 derived 上，只有 items 真的换了引用
    // 才会波及下面这个 Boolean。
    // 另外 `remember {}` 没有 key、只求值一次，所以这里绝不能捕获「首帧的 items 值」——
    // 首帧 VM 刚创建、items 还是空表，size 冻结在 0 会让条件恒真，每加载完一页立刻又派发
    // 一次 LoadMore，打开任意分类都会把该分类全部题目串行拉完，无限滚动退化成全量加载。
    val shouldLoadMore by remember {
        derivedStateOf(structuralEqualityPolicy()) {
            // 首帧 / 空列表时 visibleItemsInfo 为空，直接不触发，避免开局就误发一次
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
                ?: return@derivedStateOf false
            lastVisible >= uiState.value.items.size - PREFETCH_COUNT
        }
    }
    // key 里必须用 questions（上面那条已收窄的 derived），不能用 `uiState.value.items.size`：
    // 后者等于「读整份 UiState」，会让敲字时的 keywordInput 变化也重跑本函数，收窄就白做了
    LaunchedEffect(shouldLoadMore, questions.size, endReached) {
        if (shouldLoadMore) vm.dispatch(QuestionListIntent.LoadMore)
    }

    // 从详情页返回时组合会重建、但 VM 还在 → 原地刷新已加载的数据
    // （详情页可能改了标题 / 删了条目）。首屏 offset=0，VM 内部直接跳过
    LaunchedEffect(vm) { vm.dispatch(QuestionListIntent.Refresh) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        if (language == AppLanguage.EN) category.displayNameEn else category.displayName,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = s.back)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            GradientFab(onClick = onAddClick, contentDescription = s.addQuestion)
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // 英文题库尚未覆盖该分类时的提示（此时显示的是回退语言的内容）
            if (usingFallback && questions.isNotEmpty()) {
                Text(
                    text = s.fallbackHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        start = AppSpacing.xl,
                        end = AppSpacing.xl,
                        top = AppSpacing.xs,
                    ),
                )
            }

            SearchField(
                uiState = uiState,
                onKeywordChange = { vm.dispatch(QuestionListIntent.SetKeyword(it)) },
            )

            if (questions.isEmpty() && isLoading) {
                // 首屏加载中
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (questions.isEmpty()) {
                EmptyState(text = s.emptyResult)
            } else {
                QuestionListBody(
                    questions = questions,
                    isLoading = isLoading,
                    endReached = endReached,
                    listState = listState,
                    onQuestionClick = onQuestionClick,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * 搜索框。**单独成组件是为了把「每次按键」引起的重组限制在这个输入框内部。**
 *
 * 搜索链路是「每次按键发一个意图 → VM 改 `state.keywordInput` → 防抖到期后才真正查库」，
 * 所以敲字过程中页面上其它部分的数据一点没变。但只要 `keywordInput` 是在
 * [QuestionListScreen] 的函数体里读出来的，订阅就落在整个页面上 —— 每敲一个字，
 * 函数体连同 Scaffold、顶栏、FAB 都要重建一次。把「读」下沉到这里之后，
 * 敲字只让本组件重组。
 *
 * 参数收 `State` 而不是 `String`：传值等于在调用方先把值读出来，订阅照样留在调用方；
 * 传 State 对象本身，读取动作才发生在真正需要它的地方。这与聊天页把输入文本
 * 下沉进 `InputRow`、把流式草稿下沉进 `ChatMessageList` 是同一个手法。
 *
 * 视觉：填充式输入框。原先用描边输入框，在描边卡片列表上方再压一个描边框，
 * 页面里出现三种「框」互相打架；填充式无边框与设置页表单、聊天输入栏统一。
 */
@Composable
private fun SearchField(
    uiState: State<QuestionListUiState>,
    onKeywordChange: (String) -> Unit,
) {
    val s = LocalStrings.current
    // keywordInput 只在这里被读 —— 订阅落在本组件内部，不外溢到页面根
    val keyword by stateField(uiState) { it.keywordInput }
    OutlinedTextField(
        value = keyword,
        onValueChange = onKeywordChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = AppSpacing.lg,
                vertical = AppSpacing.sm,
            ),
        placeholder = { Text(s.searchHint) },
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
        ),
    )
}

/**
 * 题目列表本体。**单独成组件是为了把「搜索框输入」引起的重组挡在列表之外。**
 *
 * 搜索的流程是「每次按键发一个意图 → VM 改 `state.keywordInput` → 防抖到期后才真正查库」，
 * 也就是敲字的过程中**列表数据根本没变**。
 *
 * 注意这层隔离和「页面函数体是否重跑」是两件事：上层已经用 `stateField` 把
 * `keywordInput` 的读取下沉进了 `SearchField`，敲字不再重跑页面函数体；但列表仍然单独
 * 成组件 —— 只要列表内容 lambda 写在页面函数体里，任何引起函数体重跑的变化
 * （items 换页、isLoading 翻转、从详情页返回后的原地刷新）都会重建 item provider，
 * 当前可见的每一张卡片都要跟着重组一遍。
 *
 * 拆出来之后，这里的入参（questions / isLoading / endReached / listState）在敲字期间
 * 全都不变 → 整个列表直接跳过，只有那个输入框自己重组。
 * 与聊天页的 `ChatMessageList` 是同一个手法。
 */
@Composable
private fun QuestionListBody(
    questions: List<Question>,
    isLoading: Boolean,
    endReached: Boolean,
    listState: LazyListState,
    onQuestionClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(
            start = AppSpacing.lg,
            end = AppSpacing.lg,
            top = AppSpacing.xs,
            bottom = AppSpacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        items(questions, key = { it.id }) { question ->
            QuestionCard(question = question, onClick = { onQuestionClick(question.id) })
        }
        // 列表尾部：加载中指示器 / 到底提示
        item {
            ListFooter(
                isLoading = isLoading,
                endReached = endReached,
                allLoadedText = s.allLoaded(questions.size),
            )
        }
    }
}

/**
 * 品牌渐变悬浮按钮。
 *
 * 为什么不用 `FloatingActionButton`：它只接受纯色 `containerColor`，拿不到渐变。
 * 这里是全 App 唯一使用品牌渐变的两处之一（另一处是聊天页空状态的图标容器）——
 * 渐变**只给需要被一眼看到的单一元素**，大面积使用会立刻廉价。
 *
 * 阴影在深色模式下自动去掉，与 [AppCard] 的处理一致。
 */
@Composable
private fun GradientFab(onClick: () -> Unit, contentDescription: String) {
    val dark = LocalAppColors.current.isDark
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressScale(interaction)
            .size(FabSize)
            // shadow 要在 clip 之前：它只是按给定形状画一层投影，不裁剪；
            // 放在 clip 之后则会被同形状的裁剪吃掉一半。深色模式给 0。
            .shadow(
                elevation = if (dark) 0.dp else AppElevation.overlay,
                shape = MaterialTheme.shapes.large,
            )
            .clip(MaterialTheme.shapes.large)
            .background(
                brush = Brush.linearGradient(LocalAppColors.current.brandGradient),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.Add,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(AppSizes.iconLg),
        )
    }
}

/**
 * 题目卡。
 *
 * 三处针对性修正：
 * 1. 右侧箭头的颜色原是 `outlineVariant`（浅色 #E3E6EF）—— 白卡上对比度约 1.1:1，
 *    基本等于看不见。指示「可点」的箭头必须用 `outline`。
 * 2. 内边距原是 `start 16 / top 14 / bottom 14 / end 6`，`end=6` 是为了给箭头腾地方 ——
 *    结果箭头离卡片边缘只有 6dp，视觉上像贴边。改为四周统一 [AppSpacing.lg]。
 * 3. 卡片圆角改由 `MaterialTheme.shapes.medium` 提供，不再写 `RoundedCornerShape(14.dp)`。
 */
@Composable
private fun QuestionCard(question: Question, onClick: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = question.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (question.summary.isNotBlank()) {
                    Text(
                        text = question.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = AppSpacing.xs),
                    )
                }
            }
            Icon(
                AppIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(AppSizes.iconMd),
            )
        }
    }
}

/** 空状态：图标 + 提示文字，上下留白用 tokens 统一 */
@Composable
private fun EmptyState(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                AppIcons.Inbox,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(AppSizes.emptyStateIcon),
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = AppSpacing.md),
            )
        }
    }
}

/** 列表尾部：加载中显示进度条，全部加载完显示到底提示 */
@Composable
private fun ListFooter(
    isLoading: Boolean,
    endReached: Boolean,
    allLoadedText: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoading -> CircularProgressIndicator(
                modifier = Modifier.size(AppSizes.iconLg),
                strokeWidth = 2.dp,
            )
            endReached -> Text(
                text = allLoadedText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
