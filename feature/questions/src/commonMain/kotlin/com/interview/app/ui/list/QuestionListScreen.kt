package com.interview.app.ui.list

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.reflect.KClass
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.interview.app.domain.repository.QuestionRepository
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import org.koin.compose.koinInject
import com.interview.app.i18n.AppLanguage
import com.interview.app.i18n.LocalLanguage
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppIcons

/** 距离底部还剩多少条时就开始预加载下一页 */
private const val PREFETCH_COUNT = 3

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
    // MVI：单一状态源
    val state by vm.state.collectAsState()
    val questions = state.items
    val isLoading = state.isLoading
    val endReached = state.endReached
    val usingFallback = state.usingFallback
    val keyword = state.keywordInput
    val listState = rememberLazyListState()

    // 滚动到「距底部还剩 PREFETCH_COUNT 条」时预加载下一页。
    //
    // ⚠️ derived 块里读的必须是 state.items（一次 State 读），不能读上面那个局部 val questions：
    // remember{} 没有 key、只求值一次，会把「首帧的 questions」永久捕获进 lambda ——
    // 而首帧时 VM 刚创建、items 还是空表，size 就冻结在 0，条件恒真，于是每加载完一页
    // 立刻又派发一次 LoadMore，打开任意分类都会把该分类全部题目串行拉完，
    // 无限滚动直接退化成全量加载。读 State 则每次求值都取最新值，并自动成为依赖。
    val shouldLoadMore by remember {
        derivedStateOf {
            // 首帧 / 空列表时 visibleItemsInfo 为空，直接不触发，避免开局就误发一次
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
                ?: return@derivedStateOf false
            lastVisible >= state.items.size - PREFETCH_COUNT
        }
    }
    LaunchedEffect(shouldLoadMore, state.items.size, endReached) {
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
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = s.back)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(AppIcons.Add, contentDescription = s.addQuestion)
            }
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
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }

            OutlinedTextField(
                value = keyword,
                onValueChange = { vm.dispatch(QuestionListIntent.SetKeyword(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(s.searchHint) },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )

            if (questions.isEmpty() && isLoading) {
                // 首屏加载中
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (questions.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            AppIcons.Inbox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(56.dp),
                        )
                        Text(
                            s.emptyResult,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionCard(question: Question, onClick: () -> Unit) {
    // 扁平风格：描边卡片，无阴影
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = question.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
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
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Icon(
                AppIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outlineVariant,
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
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoading -> CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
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
