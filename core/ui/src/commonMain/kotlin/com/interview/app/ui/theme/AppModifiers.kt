package com.interview.app.ui.theme

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState

/**
 * 全局圆角。挂到 MaterialTheme.shapes 上之后，所有 M3 组件
 * （Card / Dialog / TextField / BottomSheet / FAB）取的都是同一套值。
 *
 * 改造前 `MaterialTheme.shapes` 是 M3 默认的（extraSmall 4 / small 8 / medium 12 /
 * large 16 / extraLarge 28），但页面里几乎没人用它 —— 全是手写
 * `RoundedCornerShape(16.dp)`，于是同一个「卡片」在首页是 16、列表是 14、详情分区是 14、
 * 设置分组卡是 14、分段控件外框是 10，彼此看不出体系。
 */
val AppShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(AppRadius.tiny),
    small = RoundedCornerShape(AppRadius.small),
    medium = RoundedCornerShape(AppRadius.card),
    large = RoundedCornerShape(AppRadius.cardLarge),
    extraLarge = RoundedCornerShape(AppRadius.sheet),
)

/**
 * 阴影档位。
 *
 * 「边框」与「阴影」分工（界面质感技能的规则：borders separate, shadows add depth）：
 * - **边框**用于「同层但需要分开」的东西 —— 列表项之间、分区之间；
 * - **阴影**用于「明显浮在另一层之上」的东西 —— 卡片、对话框、FAB。
 *
 * 两者不要同时用来表达同一件事，否则既脏又俗。
 */
object AppElevation {
    /** 卡片在背景上的抬升。刻意很小：0.5 看不见，3 以上就是 2014 年的 Material 了 */
    val card = 1.5.dp

    /** 浮层（对话框、下拉菜单、底部弹层） */
    val overlay = 8.dp

    /** 按下态：抬升归零，视觉上「被按下去」 */
    val pressed = 0.dp
}

/**
 * 卡片阴影。深色模式下返回 0 —— 深底上的阴影几乎不可见，只会产生一圈脏边，
 * 深色模式的层次应该由 `surfaceContainer*` 的明度阶梯来表达（见 AppColors.DarkColors），
 * 这也是 Material3 自己的做法。
 */
@Composable
fun Modifier.cardShadow(shape: Shape, elevation: Dp = AppElevation.card): Modifier =
    if (LocalAppColors.current.isDark) {
        this
    } else {
        this.shadow(elevation = elevation, shape = shape, clip = false)
    }

/**
 * 按压缩放反馈。
 *
 * 为什么需要它：改造前所有可点元素的反馈**只有 Material 的涟漪**。涟漪是 Android 的
 * 交互语言，在这个「豆包式 iOS 风格」的应用里其实是外来物 —— 而且它只在按下之后
 * 一小段时间才扩散开，用户真正需要的「按下去有反应」发生在更早。
 * 缩放在按下的**那一帧**就开始变化（弹簧刚度 2200，≈100ms 完成），符合 WWDC 的第一条规则。
 *
 * 实现要点：读 `scale` 的动作放在 `graphicsLayer` 的 lambda 里。
 * 这个 lambda 是延迟执行的（只在绘制阶段跑），状态变化时**只重绘图层、不触发重组**
 * —— 按压反馈每秒可能变几十次，若写在 lambda 外就是全组件重组。
 *
 * 用法：`interactionSource` 必须同时交给触发点击的那个组件，否则收不到按下事件：
 * ```
 * val interaction = remember { MutableInteractionSource() }
 * Modifier
 *     .pressScale(interaction)
 *     .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
 * ```
 */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    return pressScale(pressed = pressed && enabled)
}

/**
 * [pressScale] 的布尔版本。
 *
 * 给那些**不用 `clickable` 而是自己写手势**的控件用 —— 典型是聊天页的麦克风键
 * （`pointerInput` + `detectTapGestures` 同时处理短按与长按）。
 * 这种控件不会向 InteractionSource 发布按下事件，所以拿不到 [InteractionSource] 版本的效果，
 * 只能由它自己把手势状态传进来。
 */
@Composable
fun Modifier.pressScale(pressed: Boolean): Modifier {
    val scale by animateFloatAsState(
        targetValue = if (pressed) AppMotion.pressScale else 1f,
        animationSpec = AppMotion.press,
        label = "pressScale",
    )
    // 读 scale 必须在 lambda 内 —— 见上方注释
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
