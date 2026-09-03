package com.interview.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.interview.app.di.AppContainer
import com.interview.app.domain.Category
import com.interview.app.domain.Question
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
    val repo = AppContainer.repository()
    val vm = remember { QuestionDetailViewModel(repo) }
    val scope = rememberCoroutineScope()

    val isNew = questionId < 0
    val observed by if (isNew) {
        remember { flowOf<Question?>(Question.empty(category)) }.collectAsState(initial = Question.empty(category))
    } else {
        vm.observe(questionId).collectAsState(initial = null)
    }
    val question = observed

    var isEditing by remember { mutableStateOf(isNew) }
    var draft by remember(question) { mutableStateOf(question) }

    // 切回查看模式时，用最新数据刷新草稿
    androidx.compose.runtime.LaunchedEffect(question, isEditing) {
        if (!isEditing) draft = question
    }

    fun save() {
        val current = draft ?: return
        scope.launch(Dispatchers.IO) {
            if (isNew) vm.insert(current) else vm.update(current)
            isEditing = false
        }
    }

    fun delete() {
        if (question == null) return
        scope.launch(Dispatchers.IO) {
            vm.delete(question.id)
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "新增题目" else (question?.title ?: "题目")) },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("返回")
                    }
                },
                actions = {
                    if (isEditing) {
                        TextButton(onClick = { save() }) {
                            Text("保存")
                        }
                    } else if (!isNew) {
                        TextButton(onClick = { isEditing = true }) {
                            Text("编辑")
                        }
                        TextButton(onClick = { delete() }) {
                            Text("删除")
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (isEditing) {
            EditContent(
                draft = draft,
                onTitleChange = { draft = draft?.copy(title = it) },
                onSummaryChange = { draft = draft?.copy(summary = it) },
                onContentChange = { draft = draft?.copy(content = it) },
                onAnswerChange = { draft = draft?.copy(answer = it) },
                modifier = Modifier.padding(padding),
            )
        } else {
            ViewContent(question = question, modifier = Modifier.padding(padding))
        }
    }
}

@Composable
private fun ViewContent(question: Question?, modifier: Modifier) {
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (question == null) {
            Text("题目不存在或已删除")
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
        Section(label = "问题", text = question.content)
        Section(label = "参考答案", text = question.answer)
    }
}

@Composable
private fun Section(label: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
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
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = draft?.title ?: "",
            onValueChange = onTitleChange,
            label = { Text("标题") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = draft?.summary ?: "",
            onValueChange = onSummaryChange,
            label = { Text("一句话描述") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        OutlinedTextField(
            value = draft?.content ?: "",
            onValueChange = onContentChange,
            label = { Text("问题内容") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
        )
        OutlinedTextField(
            value = draft?.answer ?: "",
            onValueChange = onAnswerChange,
            label = { Text("参考答案") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 6,
        )
    }
}
