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
    // 语言变化时重建 VM，列表数据随语言切换（仓库从 Koin 取，VM 生命周期仍由 remember 管）
    val repo = koinInject<QuestionRepository>()
    val vm = remember(category, language) {
        QuestionListViewModel(repo, category, language)
    }
    // MVI：单一状态源
    val state by vm.state.collectAsState()
    val questions = state.items
    val isLoading = state.isLoading
    val endReached = state.endReached
    val usingFallback = state.usingFallback
    val keyword = state.keywordInput
    val listState = rememberLazyListState()

    // 滚动到「距底部还剩 PREFETCH_COUNT 条」时预加载下一页
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= questions.size - PREFETCH_COUNT
        }
    }
    LaunchedEffect(shouldLoadMore, questions.size, endReached) {
        if (shouldLoadMore) vm.dispatch(QuestionListIntent.LoadMore)
    }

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
