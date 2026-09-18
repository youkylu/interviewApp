package com.interview.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * 视觉层的「尺寸与节奏」单一真源。
 *
 * 为什么要有这个文件：改造前这些值散落在 5 个 Screen 里各写各的
 * ——圆角出现过 10 / 12 / 14 / 16 / 18 / 20 / 22dp 七种，间距有 4 / 6 / 8 / 10 / 12 /
 * 14 / 16 / 18 / 20 / 32dp，同一个「卡片」在两个页面圆角不同。集中之后改一处即全局生效，
 * 也让「同心圆角」这类规则有统一的数可以算。
 *
 * 命名按 Tailwind 的节奏（xs 起），避免 `small` / `small2` 这种无意义的追加。
 */
object AppSpacing {
    /** 2dp —— 紧贴的两个视觉元素（文字与其下标） */
    val xxs = 2.dp

    /** 4dp —— 行内元素之间的最小间隙 */
    val xs = 4.dp

    /** 8dp —— 图标与文字、列表内的次要间隔 */
    val sm = 8.dp

    /** 12dp —— 卡片内部行间距、列表项之间 */
    val md = 12.dp

    /** 16dp —— 页面左右安全边距（全 App 统一） */
    val lg = 16.dp

    /** 20dp —— 卡片内边距（分类卡的常规档） */
    val xl = 20.dp

    /** 24dp —— 区块之间的分隔 */
    val xxl = 24.dp

    /** 32dp —— 空状态上下留白 */
    val xxxl = 32.dp
}

/**
 * 圆角体系。三个语义档 + 两个特例，不再随手写 dp。
 *
 * [card] / [cardLarge] / [sheet] 是外轮廓；[nested] 是「嵌在外轮廓里、四周有 padding」
 * 的内层容器 —— 内层必须满足 `外 = 内 + padding`，见 [concentric]。
 */
object AppRadius {
    /** 6dp —— 极小的标记（进度条、引用条） */
    val tiny = 6.dp

    /** 10dp —— 输入框、内嵌小块 */
    val small = 10.dp

    /** 14dp —— 列表卡片、分组卡片（最常用） */
    val card = 14.dp

    /** 18dp —— 首屏分类卡这类「大卡」 */
    val cardLarge = 18.dp

    /** 24dp —— 底部弹层、对话框、FAB */
    val sheet = 24.dp

    val pill = 999.dp

    /**
     * 同心圆角：嵌在圆角容器里、四周留 [padding] 的内层，其圆角应等于 `outer - padding`。
     *
     * 两个圆角不满足这个关系时，视觉上内外弧线会在角落「互相挤」——间距小的时候尤其明显。
     * 注意 padding 很大时不要硬套公式：那两层已经是各自独立的表面，按 [card] 之类的
     * 常规档取值反而更稳（本项目的分类卡就是这种情况：外 18dp、内层四周 20dp，
     * 差值是负数，说明它们本就该当作两个独立表面处理）。
     */
    fun concentric(outer: androidx.compose.ui.unit.Dp, padding: androidx.compose.ui.unit.Dp) =
        (outer - padding).coerceAtLeast(0.dp)
}

/**
 * 触控热区与图标尺寸。
 *
 * [minTouchTarget] 取 44dp 而不是 40dp：40dp 是可用下限，44dp 才是舒适值，
 * 本项目最低支持 Android 手机与 iOS，两者的人机指南都指向 44。
 */
object AppSizes {
    /** 44dp —— 任何可点元素的热区下限（视觉尺寸可以更小，用 padding 补足） */
    val minTouchTarget = 44.dp

    /**
     * 40dp —— 紧凑场景的硬下限。
     *
     * 界面质感技能给的区间是「至少 40×40，理想 44×44」。行内次要动作
     * （比如 AI 回复下方的「存入题库」）用 44dp 会把消息间距撑得过松，
     * 取 40dp 既守住硬下限又不破坏阅读节奏。
     */
    val minTouchTargetCompact = 40.dp

    /** 38dp —— 输入栏里的圆形按钮（麦克风 / 发送）的视觉尺寸 */
    val inputActionButton = 38.dp

    /** 32dp —— 消息头像 */
    val avatar = 32.dp

    /** 44dp —— 分类卡的图标容器 */
    val categoryIcon = 44.dp

    /** 64dp —— 空状态的主图标容器 */
    val emptyStateIcon = 64.dp

    val iconSm = 16.dp
    val iconMd = 20.dp
    val iconLg = 26.dp
}

/**
 * 动效参数。数值来自 Apple WWDC「Designing Fluid Interfaces」的官方参数表，
 * 映射到 Compose 的弹簧模型（详见 apple-design 技能的 spring-param-ref）。
 *
 * 关键概念差异：Apple 用「阻尼比 + 响应(response)」，Compose 用「阻尼比 + 刚度(stiffness)」。
 * 响应是趋近目标的速度而非时长，两者不一一对应，这里是按 `stiffness ≈ (2π/response)²`
 * 量级做的工程近似——重点是保持「阻尼比决定弹不弹、刚度决定快不快」这个正确关系。
 *
 * 阻尼比取值（官方表）：
 * - 1.0 临界阻尼，无过冲 —— 移动、画中画等普通位移
 * - 0.8 轻微过冲 —— 抽屉 / 底部弹窗（sheet）
 *
 * 为什么全用弹簧而不是 `tween(固定时长)`：固定时长的过渡在半途被新状态打断时，
 * 会从「理论起点的百分比」重新插值，视觉上跳一下；弹簧则从**当前实际值**接着走。
 */
object AppMotion {
    /** 通用位移 / 尺寸过渡：对应 WWDC「移动」1.0 / 0.4s，无过冲 */
    val standard: SpringSpec<Float> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)

    /** 浮层、抽屉、分段控件滑块：对应 WWDC「sheet」0.8 / 0.3s，允许极轻微回弹 */
    val sheet: SpringSpec<Float> =
        spring(dampingRatio = 0.8f, stiffness = 900f)

    /**
     * 按压缩放。刚度刻意给得很高（≈100ms 完成）：
     * WWDC 第一条规则是「响应发生在按下，不在抬起」，慢吞吞的缩放会让人觉得界面迟钝。
     */
    val press: SpringSpec<Float> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 2200f)

    /** 按下的缩放系数。0.96 是「有触感但不夸张」的取值（更大就变成橡皮糖了） */
    const val pressScale = 0.96f

    /** 入场：比出场慢，让出现显得有分量 */
    const val enterMillis = 220

    /** 出场：更快更安静，WWDC 与界面质感技能都建议 ~150ms */
    const val exitMillis = 150

    /**
     * [standard] / [sheet] 的泛型版本。
     *
     * 上面两个是 `SpringSpec<Float>`，只能喂给位移/缩放类动画；
     * 颜色、Dp、Offset 这类也要弹簧过渡时（比如分段控件的选中底色淡入），
     * 用这两个工厂让类型推出来。参数与上面保持一致，避免同一套动效出现两种手感。
     */
    fun <T> standardAs(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)

    fun <T> sheetAs(): SpringSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = 900f)
}
