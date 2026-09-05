package com.interview.app.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.interview.app.data.chat.ChatMessage
import com.interview.app.data.chat.ChatRole
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppIcons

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

    // 新消息 / 流式增量到达时滚到底部（messages.size 变化 或 draft 增长都触发）
    LaunchedEffect(state.messages.size, state.draft?.length) {
        val last = if (state.draft != null) state.messages.size else state.messages.lastIndex
        if (last >= 0) listState.animateScrollToItem(last)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
                .imePadding(),
        ) {
            if (state.messages.isEmpty() && state.draft == null) {
                EmptyChat(Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.messages, key = { "m${it.id}" }) { msg ->
                        MessageItem(msg, generating = false)
                    }
                    if (state.draft != null) {
                        item(key = "draft") {
                            MessageItem(
                                ChatMessage(id = -1, role = ChatRole.ASSISTANT, content = state.draft.orEmpty()),
                                generating = true,
                            )
                        }
                    }
                }
            }

            InputRow(
                text = input,
                onTextChange = { input = it },
                generating = state.generating,
                onSend = {
                    vm.sendMessage(input)
                    input = ""
                },
                onStop = { vm.stopGenerating() },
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
                    vm.clearHistory()
                }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(s.cancel) }
            },
        )
    }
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
private fun MessageItem(message: ChatMessage, generating: Boolean) {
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
                // 正文直接排在底色上，长答案阅读体验更好
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (generating) {
                    if (message.content.isEmpty()) {
                        TypingDots(Modifier.padding(top = 8.dp))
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

/** 悬浮胶囊输入栏：圆角输入框 + 圆形发送/停止键 */
@Composable
private fun InputRow(
    text: String,
    onTextChange: (String) -> Unit,
    generating: Boolean,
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
            placeholder = { Text(s.chatInputHint) },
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
