package com.interview.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.interview.app.data.QuestionRepository
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import org.koin.compose.koinInject
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppIcons
import com.interview.app.ui.components.MarkdownText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionDetailScreen(
    questionId: Long,
    category: Category,
    onBack: () -> Unit,
) {
    val repo = koinInject<QuestionRepository>()
    val s = LocalStrings.current
    val vm = remember { QuestionDetailViewModel(repo) }
    val scope = rememberCoroutineScope()

    val isNew = questionId < 0
    val observed by if (isNew) {
        remember { flowOf<Question?>(Question.empty(category)) }.collectAsState(initial = Question.empty(category))
    } else {
        vm.observe(questionId).collectAsState(initial = null)
    }
    val base = observed

    // ---- 中英对照：按 pairKey 找另一种语言的版本 ----
    val pairKey = base?.pairKey.orEmpty()
    val otherLang = when (base?.lang) {
        "zh" -> "en"
        "en" -> "zh"
        else -> null // 用户自建题（lang=''）没有配对
    }
    val counterpart by if (!isNew && pairKey.isNotBlank() && otherLang != null) {
        remember(pairKey) { vm.observeByPairKey(pairKey, otherLang) }.collectAsState(initial = null)
    } else {
        remember { flowOf<Question?>(null) }.collectAsState(initial = null)
    }

    // 查看语言：null = 跟随打开的那一行；点 Tab 切换
    var viewLang by remember(base?.id) { mutableStateOf<String?>(null) }
    val shown = if (viewLang != null && viewLang != base?.lang) (counterpart ?: base) else base

    var isEditing by remember { mutableStateOf(isNew) }
    var draft by remember(shown) { mutableStateOf(shown) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // 切回查看模式时，用最新数据刷新草稿
    LaunchedEffect(shown, isEditing) {
        if (!isEditing) draft = shown
    }

    fun save() {
        val current = draft ?: return
        scope.launch(Dispatchers.IO) {
            if (isNew) vm.insert(current) else vm.update(current)
            isEditing = false
        }
    }

    fun delete() {
        if (base == null) return
        scope.launch(Dispatchers.IO) {
            vm.deleteQuestion(base)
            onBack()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        if (isNew) s.newQuestion else (shown?.title ?: s.questionFallback),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = s.back)
                    }
                },
                actions = {
                    if (isEditing) {
                        IconButton(onClick = { save() }) {
                            Icon(AppIcons.Check, contentDescription = s.save)
                        }
                    } else if (!isNew) {
                        IconButton(onClick = { isEditing = true }) {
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
            // 查看模式且有配对时显示「中文 | English」对照切换（编辑模式不显示，避免草稿被切走）
            if (!isEditing && !isNew && counterpart != null && otherLang != null) {
                LanguageTabs(
                    selected = shown?.lang ?: base?.lang ?: "",
                    onSelect = { viewLang = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (isEditing) {
                EditContent(
                    draft = draft,
                    onTitleChange = { draft = draft?.copy(title = it) },
                    onSummaryChange = { draft = draft?.copy(summary = it) },
                    onContentChange = { draft = draft?.copy(content = it) },
                    onAnswerChange = { draft = draft?.copy(answer = it) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                ViewContent(question = shown, modifier = Modifier.fillMaxSize())
            }
        }
    }

    if (showDeleteConfirm) {
        val hasPair = base?.pairKey?.isNotBlank() == true
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(s.deleteTitle) },
            text = { Text(if (hasPair) s.deletePairMessage else s.deleteMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    delete()
                }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(s.cancel) }
            },
        )
    }
}

/** 中英对照切换 Tab：两个等宽药丸按钮，选中态填充主色 */
@Composable
private fun LanguageTabs(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf("zh" to s.langZh, "en" to s.langEn).forEach { (code, label) ->
            val isSelected = code == selected
            val borderColor =
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.background,
                    )
                    .border(1.dp, borderColor, RoundedCornerShape(20.dp))
                    .clickable { onSelect(code) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun ViewContent(question: Question?, modifier: Modifier) {
    val s = LocalStrings.current
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (question == null) {
            Text(s.notFound)
            return
        }
        Text(
            text = question.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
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
    // 扁平分区：描边卡片 + 顶部标签行
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = draft?.title ?: "",
            onValueChange = onTitleChange,
            label = { Text(s.fieldTitle) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )
        OutlinedTextField(
            value = draft?.summary ?: "",
            onValueChange = onSummaryChange,
            label = { Text(s.fieldSummary) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            shape = RoundedCornerShape(12.dp),
        )
        OutlinedTextField(
            value = draft?.content ?: "",
            onValueChange = onContentChange,
            label = { Text(s.fieldContent) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            shape = RoundedCornerShape(12.dp),
        )
        OutlinedTextField(
            value = draft?.answer ?: "",
            onValueChange = onAnswerChange,
            label = { Text(s.fieldAnswer) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 6,
            shape = RoundedCornerShape(12.dp),
        )
    }
}
