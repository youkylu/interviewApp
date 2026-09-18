package com.interview.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

/**
 * 字号台阶。
 *
 * 改造前只用了 Material3 的默认 `Typography()`，而 M3 的默认台阶是为**通用应用**调的：
 * `titleLarge` 是 22sp/Regular、`bodyLarge` 是 16sp/24。放到这个 App 上有两个具体问题：
 *
 * 1. **页面标题没有分量**。首页/列表/详情三个顶栏都是标题，但默认字重是 Regular ——
 *    代码里于是到处写 `fontWeight = FontWeight.SemiBold` / `Bold` 去手动补，
 *    同一个「页面标题」在 5 个文件里补了 5 次，还有两处漏了。现在固化进 `titleLarge`。
 * 2. **答案正文行高不够**。答案动辄几百字，含列表与代码块，16sp/24 读久了发挤。
 *    `bodyLarge` 提到 16sp/26。
 *
 * 行尾换行策略（来自界面质感技能的「文本换行」一节）：
 * - 标题类用 `LineBreak.Heading` —— 相当于 CSS 的 `text-wrap: balance`，
 *   让 `Android 内存泄漏的常见成因` 这类标题断成两行时长度均衡，而不是「第一行挤满、
 *   第二行两个孤字」。
 * - 短正文与标签用 `LineBreak.Paragraph` —— 相当于 `text-wrap: pretty`。
 * - **`bodyLarge` 刻意不设**：它承载的是长答案正文，技能明确说长文不要做换行优化，
 *   硬套会让排版显得被摆布过。
 */
private val HeadingBreak = LineBreak.Heading
private val ParagraphBreak = LineBreak.Paragraph

val AppTypography: Typography = Typography(
    // ---- 展示级：详情页题目 ----
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        lineBreak = HeadingBreak,
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        lineBreak = HeadingBreak,
    ),

    // ---- 页面标题（顶栏）----
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
        lineBreak = HeadingBreak,
    ),
    // ---- 卡片标题 ----
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        lineBreak = HeadingBreak,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        lineBreak = HeadingBreak,
    ),

    // ---- 正文 ----
    // 长答案正文：不设 lineBreak（长文不做换行摆布），只把行高拉开
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Normal,
    ),
    // 摘要、列表项：中等长度，适合 pretty
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        lineBreak = ParagraphBreak,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        lineBreak = ParagraphBreak,
    ),

    // ---- 标签 / 按钮 ----
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        lineBreak = ParagraphBreak,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        lineBreak = ParagraphBreak,
    ),
    // 下载字节数、百分比这类小字
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        lineBreak = ParagraphBreak,
    ),
)

/**
 * 等宽数字。
 *
 * 用在**会变化的数字**上：下载进度 `12.3 MB / 334.0 MB`、百分比、题目数量。
 * 不开启时，数字位数一变（9.9 MB → 10.0 MB）整串文字宽度就跳一下；
 * 开了 `tnum`（tabular numerals）后每个数字占固定宽度，界面在刷新时不会左右抖。
 *
 * 这对应界面质感技能里的 `font-variant-numeric: tabular-nums`。
 * 只在承载动态数字的文本上用 —— 正文用等宽数字会显得像表单。
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
