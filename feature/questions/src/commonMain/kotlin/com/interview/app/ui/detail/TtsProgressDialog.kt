package com.interview.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.interview.app.domain.repository.TtsState
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.theme.AppSpacing
import com.interview.app.ui.theme.tabular

private const val BYTES_PER_MB = 1024 * 1024

/**
 * TTS 准备进度对话框：**下载与准备两个阶段共用一个对话框**。
 *
 * 之前按状态拆成两个 AlertDialog，Downloading → Preparing 切换时旧框销毁、新框创建，
 * 视觉上就是「闪一下」；这里两个阶段只是内容变化，对话框实例始终存活。
 *
 * 另外两处防抖细节：
 * - 标题是固定文案，百分比只出现在进度条右侧（数字变化不再引起标题宽度跳动）；
 * - 百分比文本给最小宽度并右对齐，「9% → 10% → 100%」不会推动进度条左右伸缩。
 */
@Composable
internal fun TtsProgressDialog(
    ttsState: TtsState,
    onCancel: () -> Unit,
) {
    val s = LocalStrings.current
    val downloading = ttsState as? TtsState.Downloading
    // 总量未知（响应头还没到）时为 null，走不确定进度条
    val fraction = downloading?.fraction?.takeIf { it >= 0f }?.coerceIn(0f, 1f)

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                if (downloading != null) s.ttsDownloadTitle else s.ttsPreparing,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    if (fraction != null) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(percent = 50)),
                        )
                        Text(
                            text = "${(fraction * 100).toInt()}%",
                            modifier = Modifier.widthIn(min = 40.dp),
                            textAlign = TextAlign.End,
                            // 等宽数字：右侧百分比从小到大变化时宽度不再变，
                            // 进度条也就不会被推着左右伸缩（原来靠 min = 40.dp 硬撑，超过 3 位数还是会抖）
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(percent = 50)),
                        )
                    }
                }
                DetailText(downloading)
            }
        },
        // Material3 的 AlertDialog 要求 confirmButton 必填；这里只有一个「取消」动作，
        // 就放 confirmButton（放 dismissButton 的话它必须搭配 confirmButton 一起出现）
        confirmButton = {
            TextButton(onClick = onCancel) { Text(s.cancel) }
        },
    )
}

@Composable
private fun DetailText(downloading: TtsState.Downloading?) {
    val s = LocalStrings.current
    val text = when {
        downloading == null -> null // 准备阶段：进度条本身已足够表达
        downloading.totalBytes > 0 -> s.ttsDownloadSize(
            (downloading.bytesDownloaded / BYTES_PER_MB).toInt(),
            (downloading.totalBytes / BYTES_PER_MB).toInt(),
        )
        else -> s.ttsDownloadHint // 还没拿到 Content-Length：先说清楚在干什么
    }
    if (text != null) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
