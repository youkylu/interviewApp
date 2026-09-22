package com.interview.app.ui.settings

import com.interview.app.ui.chat.ChatIntent
import androidx.compose.animation.animateColorAsState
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
import com.interview.app.ui.components.AppCard
import com.interview.app.ui.components.AppIcons
import com.interview.app.ui.theme.AppMotion
import com.interview.app.ui.theme.AppRadius
import com.interview.app.ui.theme.AppSizes
import com.interview.app.ui.theme.AppSpacing
import com.interview.app.ui.theme.LocalAppColors
import com.interview.app.ui.theme.tabular

/**
 * 设置页：豆包式 iOS 风格 —— 灰底 + 圆角分组卡片 + 行内紧凑控件。
 * 所有修改即时保存（ChatViewModel.updateSettings 落偏好存储）。
 */
@Composable
fun SettingsScreen(vm: ChatViewModel) {
    val s = LocalStrings.current
    val state by vm.state.collectAsState()
    // 端侧模型平台元信息（默认下载地址 / 后缀 / 存放目录），由数据层提供
    val modelInfo = koinInject<OnDeviceModelInfo>()

    // ⚠️ 必须 remember：`options` 的类型是 `List<Pair<…>>`，`List` 不是稳定类型，
    // 强跳过模式下这类参数按**引用**比较。写成内联的 `listOf(...)` 每次重组都是新实例，
    // 于是 SegmentedControl 永远判不出「入参没变」，每次父级重组都整个重跑
    // （含两个 animateColorAsState）。设置页在下载模型时每几百毫秒就要重组一次，
    // 这里等于白跑。key 只取文案：图标是常量，语言变了才需要重建。
    val sourceOptions = remember(s.segRemote, s.segOnDevice) {
        listOf(AppIcons.Cloud to s.segRemote, AppIcons.Chip to s.segOnDevice)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(s.settingsTitle, style = MaterialTheme.typography.titleLarge)
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxl),
        ) {
            // ---- 错误提示条：下载 / 加载失败必须可见（否则点了没反应）----
            state.error?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.lg),
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = AppSpacing.md,
                            end = AppSpacing.xs,
                            top = AppSpacing.xs,
                            bottom = AppSpacing.xs,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        // 图标视觉尺寸仍是小的，但热区补到 44dp ——
                        // 原先 `.size(32.dp)` 把热区压到 32dp，且这是「关闭错误提示」
                        // 唯一的出口，太难点等于错误消不掉
                        IconButton(
                            onClick = { vm.dispatch(ChatIntent.ConsumeError) },
                            modifier = Modifier.size(AppSizes.minTouchTarget),
                        ) {
                            Icon(
                                AppIcons.Close,
                                contentDescription = s.cancel,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(AppSizes.iconSm),
                            )
                        }
                    }
                }
            }

            // ---- 大模型配置：推理来源分段控件 ----
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                GroupHeader(s.sectionModel)
                GroupCard {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        SegmentedControl(
                            options = sourceOptions,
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
            }

            // ---- 远程 API 参数（仅远程模式下显示）----
            if (state.settings.source == ChatSource.REMOTE) {
                GroupCard {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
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
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    GroupHeader(s.sectionOnDevice)
                    GroupCard {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                            // 状态行：彩色圆点 + 描述
                            val extra = LocalAppColors.current
                            val (dotColor, statusText) = when {
                                state.onDeviceLoading -> MaterialTheme.colorScheme.tertiary to s.hintModelLoading
                                state.onDeviceLoaded -> extra.success to s.hintModelLoaded
                                else -> extra.neutralEmphasis to s.hintModelNotLoaded
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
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
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                FilledTonalButton(
                                    onClick = { vm.dispatch(ChatIntent.LoadOnDeviceModel) },
                                    enabled = !state.onDeviceLoading,
                                    contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                                ) {
                                    Text(s.btnLoadModel, style = MaterialTheme.typography.labelLarge)
                                }
                                if (state.onDeviceLoaded) {
                                    TextButton(
                                        onClick = { vm.dispatch(ChatIntent.UnloadOnDeviceModel) },
                                        contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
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
                                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                    ) {
                                        LinearProgressIndicator(
                                            progress = { p },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(AppRadius.pill)),
                                        )
                                        // 等宽数字：百分比从 9% 跳到 10% 时宽度不变，进度条旁不会左右抖
                                        Text(
                                            "${(p * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    // 字节数每 200ms 变一次，是最需要 tabular 的地方
                                    Text(
                                        bytesText,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(
                                            onClick = { vm.dispatch(ChatIntent.CancelDownload) },
                                            // 取消下载是个「止损」动作，热区给足
                                            modifier = Modifier.height(AppSizes.minTouchTarget),
                                        ) {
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
                                        contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                                    ) {
                                        Icon(
                                            AppIcons.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(AppSizes.iconSm),
                                        )
                                        Spacer(Modifier.width(AppSpacing.xs))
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
}

// ---------- iOS 风格基础组件 ----------

/** 分组小节标题（卡片上方的灰色小字） */
@Composable
private fun GroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = AppSpacing.sm),
    )
}

/**
 * 分组卡片。改造后与题库列表卡、详情分区卡**共用同一个 [AppCard]** ——
 * 原先这里是无边框的纯色 Surface（iOS 分组列表的做法），
 * 但它和题库卡片同屏出现时（ChatScreen 的存题库弹窗里能看到两套风格变体）风格不一致，
 * 现在统一成「白底 + 1px 描边 + 极轻阴影」，全 App 只认一种卡片。
 */
@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            content = content,
        )
    }
}

/**
 * iOS 分段控件：灰色滑轨 + 白色选中块。
 *
 * 三处修正：
 * 1. **同心圆角**：外框圆角与内块圆角、内边距三者必须满足 `外 = 内 + padding`。
 *    原来是外 10 / padding 3 / 内 8 —— 10 ≠ 8 + 3，角落两条弧线会互相挤。
 *    现在外取 `shapes.small`(10)，内用 [AppRadius.concentric] 算出 7，公式成立。
 * 2. **热区**：高度 40dp → [AppSizes.minTouchTarget]（44dp）。分段控件是设置页
 *    最主要的操作，40dp 差一点点就是「偶尔点不中」。
 * 3. **选中态过渡**改为弹簧动画（`AppMotion.sheetAs()`）。原来是瞬间切换；
 *    弹簧的好处是快速连点时能从当前颜色接着走，不会闪。
 */
@Composable
private fun SegmentedControl(
    options: List<Pair<ImageVector, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val trackShape = MaterialTheme.shapes.small
    val padding = 3.dp
    val thumbShape = RoundedCornerShape(AppRadius.concentric(AppRadius.small, padding))
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = trackShape,
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSizes.minTouchTarget),
    ) {
        Row(Modifier.fillMaxSize().padding(padding)) {
            options.forEachIndexed { i, (icon, label) ->
                val selected = i == selectedIndex
                val thumbColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent,
                    animationSpec = AppMotion.sheetAs(),
                    label = "segmentThumb",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .background(thumbColor)
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconSm),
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

/**
 * 填充式输入框：浅灰底无边框（iOS 表单风格）。
 * 圆角改取 `shapes.small`，与题库搜索框、详情页编辑框统一 ——
 * 原先这里是 10dp、搜索框 12dp、详情编辑框 12dp，三个「长得一样」的输入框三个圆角。
 */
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
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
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
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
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
