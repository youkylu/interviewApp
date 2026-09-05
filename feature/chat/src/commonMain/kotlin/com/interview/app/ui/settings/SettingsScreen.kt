package com.interview.app.ui.settings

import com.interview.app.ui.chat.ChatIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.interview.app.domain.model.ChatSource
import com.interview.app.domain.repository.OnDeviceModelInfo
import org.koin.compose.koinInject
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.chat.ChatViewModel
import com.interview.app.ui.components.AppIcons

/**
 * 设置页：豆包式 iOS 风格 —— 灰底 + 白色圆角分组卡片 + 行内紧凑控件。
 * 所有修改即时保存（ChatViewModel.updateSettings 落偏好存储）。
 */
@Composable
fun SettingsScreen(vm: ChatViewModel) {
    val s = LocalStrings.current
    val state by vm.state.collectAsState()
    // 端侧模型平台元信息（默认下载地址 / 后缀 / 存放目录），由数据层提供
    val modelInfo = koinInject<OnDeviceModelInfo>()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(s.settingsTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // ---- 错误提示条：下载 / 加载失败必须可见（否则点了没反应）----
            state.error?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        IconButton(onClick = { vm.dispatch(ChatIntent.ConsumeError) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                AppIcons.Close,
                                contentDescription = s.cancel,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // ---- 大模型配置：推理来源分段控件 ----
            GroupHeader(s.sectionModel)
            GroupCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SegmentedControl(
                        options = listOf(
                            AppIcons.Cloud to s.segRemote,
                            AppIcons.Chip to s.segOnDevice,
                        ),
                        selectedIndex = if (state.settings.source == ChatSource.REMOTE) 0 else 1,
                        onSelect = { i ->
                            vm.dispatch(
                                ChatIntent.UpdateSettings { it.copy(source = if (i == 0) ChatSource.REMOTE else ChatSource.ON_DEVICE) },
                            )
                        },
                    )
                    Text(
                        text = if (state.settings.source == ChatSource.REMOTE) s.sourceRemote else s.sourceOnDevice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ---- 远程 API 参数（仅远程模式下显示）----
            if (state.settings.source == ChatSource.REMOTE) {
                GroupCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledField(
                            label = s.labelBaseUrl,
                            value = state.settings.remoteBaseUrl,
                            onValueChange = { v -> vm.dispatch(ChatIntent.UpdateSettings { it.copy(remoteBaseUrl = v.trim()) }) },
                        )
                        FilledField(
                            label = s.labelApiKey,
                            value = state.settings.remoteApiKey,
                            onValueChange = { v -> vm.dispatch(ChatIntent.UpdateSettings { it.copy(remoteApiKey = v.trim()) }) },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        FilledField(
                            label = s.labelRemoteModel,
                            value = state.settings.remoteModel,
                            onValueChange = { v -> vm.dispatch(ChatIntent.UpdateSettings { it.copy(remoteModel = v.trim()) }) },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumericField(
                                label = s.labelTemperature,
                                value = state.settings.temperature,
                                parse = { it.toFloatOrNull() },
                                onCommit = { v -> vm.dispatch(ChatIntent.UpdateSettings { it.copy(temperature = v) }) },
                                modifier = Modifier.weight(1f),
                            )
                            NumericField(
                                label = s.labelMaxTokens,
                                value = state.settings.maxTokens,
                                parse = { it.toIntOrNull() },
                                onCommit = { v -> vm.dispatch(ChatIntent.UpdateSettings { it.copy(maxTokens = v) }) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ---- 端侧模型（仅端侧模式下显示，与上方远程 API 参数区块的显隐逻辑对称）----
            if (state.settings.source == ChatSource.ON_DEVICE) {
                GroupHeader(s.sectionOnDevice)
                GroupCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 状态行：彩色圆点 + 描述
                        val (dotColor, statusText) = when {
                            state.onDeviceLoading -> MaterialTheme.colorScheme.tertiary to s.hintModelLoading
                            state.onDeviceLoaded -> Color(0xFF34A853) to s.hintModelLoaded
                            else -> MaterialTheme.colorScheme.outline to s.hintModelNotLoaded
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // 加载 / 卸载：行内紧凑按钮（不再各占一整行）
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { vm.dispatch(ChatIntent.LoadOnDeviceModel) },
                                enabled = !state.onDeviceLoading,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Text(s.btnLoadModel, style = MaterialTheme.typography.labelLarge)
                            }
                            if (state.onDeviceLoaded) {
                                TextButton(
                                    onClick = { vm.dispatch(ChatIntent.UnloadOnDeviceModel) },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Text(s.btnUnloadModel, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        FilledField(
                            label = s.labelModelPath + "（" + modelInfo.fileExtension + "）",
                            value = state.settings.onDeviceModelPath,
                            onValueChange = { v -> vm.dispatch(ChatIntent.UpdateSettings { it.copy(onDeviceModelPath = v.trim()) }) },
                        )

                        // 默认模型下载：左标签右紧凑按钮；下载中变进度条 + 实时字节数
                        if (state.downloadProgress != null) {
                            val p = state.downloadProgress ?: 0f
                            val bytesText = if (state.downloadTotal > 0) {
                                "${formatMb(state.downloadBytes)} / ${formatMb(state.downloadTotal)}"
                            } else {
                                formatMb(state.downloadBytes)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    LinearProgressIndicator(
                                        progress = { p },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                    )
                                    Text(
                                        "${(p * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    bytesText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(onClick = { vm.dispatch(ChatIntent.CancelDownload) }) {
                                        Text(s.chatStop, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.defaultModel, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = modelInfo.defaultUrl.substringAfterLast('/'),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val name = modelInfo.defaultUrl.substringAfterLast('/')
                                        val dir = modelInfo.defaultDirectory()
                                        vm.dispatch(ChatIntent.DownloadModel(modelInfo.defaultUrl, "$dir/$name"))
                                    },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        AppIcons.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(s.download, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- iOS 风格基础组件 ----------

/** 分组小节标题（卡片上方的灰色小字） */
@Composable
private fun GroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp),
    )
}

/** iOS 内嵌分组卡片：白底（surfaceContainer）+ 大圆角、无边框 */
@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** iOS 分段控件：灰色滑轨 + 白色选中块 */
@Composable
private fun SegmentedControl(
    options: List<Pair<ImageVector, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(3.dp)) {
            options.forEachIndexed { i, (icon, label) ->
                val selected = i == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** 填充式输入框：浅灰底无边框（iOS 表单风格），替代原来的描边输入框 */
@Composable
private fun FilledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        visualTransformation = visualTransformation,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
        ),
    )
}

/**
 * 数值输入（泛型：Float/Int 各由 [parse] 决定）。
 * 本地维护文本状态，合法时才回调提交——直接绑定 value.toString() 会导致
 * 输入中间态（如「0.」）被立刻重置、光标跳走。
 */
@Composable
private fun <T : Number> NumericField(
    label: String,
    value: T,
    parse: (String) -> T?,
    onCommit: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            parse(t)?.let(onCommit)
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
        ),
    )
}

/** 字节数 → "xx.x MB" 文本（一位小数；不依赖平台 Locale 的 format） */
internal fun formatMb(bytes: Long): String {
    val mbTenths = bytes * 10 / (1024L * 1024L)
    return "${mbTenths / 10}.${mbTenths % 10} MB"
}
