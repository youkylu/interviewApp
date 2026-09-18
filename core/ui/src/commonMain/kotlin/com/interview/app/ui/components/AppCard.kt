package com.interview.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.interview.app.ui.theme.AppElevation
import com.interview.app.ui.theme.LocalAppColors
import com.interview.app.ui.theme.pressScale

/**
 * 应用统一的卡片容器。
 *
 * 改造前每个页面各自用 `OutlinedCard` 并手写圆角（16 / 14 / 14 / 14 / 10 五种），
 * 交互反馈只有 Material 涟漪。现在收敛成一个组件，四件事一次到位：
 *
 * 1. **圆角**取 `MaterialTheme.shapes.medium`（即 [com.interview.app.ui.theme.AppShapes]），
 *    要特例（比如首屏分类卡）显式传 shape。
 * 2. **层次**用 1px 描边 + 极小阴影。两者分工不同：描边负责「与背景分开」，
 *    阴影负责「浮在上面」。改造前只有描边，卡片和白底背景几乎糊在一起。
 * 3. **按压反馈**用 0.96 缩放弹簧，替代/叠加涟漪 —— 按下的那一帧就有反应，
 *    符合 WWDC「响应发生在按下，不在抬起」。
 * 4. **深色模式**自动去掉阴影：深底上的阴影不可见，只会留一圈脏边，
 *    层次交给 `surfaceContainer*` 的明度阶梯表达。
 *
 * [onClick] 传 null 得到静态卡片（详情页分区、设置分组、空状态容器都用这个）。
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = MaterialTheme.shapes.medium,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation: Dp = AppElevation.card,
    content: @Composable () -> Unit,
) {
    val dark = LocalAppColors.current.isDark
    val interaction = remember { MutableInteractionSource() }

    val interactionModifier = if (onClick == null) {
        modifier
    } else {
        // 顺序有讲究：pressScale 在前，缩放图层包住 clickable ——
        // 涟漪与卡片一起缩放，视觉上是一整块被按下去，而不是「卡片缩小、涟漪不动」。
        // （代价是按下期间热区也跟着缩 4%，但此时手指已经落下，松手前不受影响）
        modifier
            .pressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
    }

    Surface(
        modifier = interactionModifier,
        shape = shape,
        color = color,
        border = border,
        shadowElevation = if (dark) AppElevation.pressed else shadowElevation,
        content = content,
    )
}
