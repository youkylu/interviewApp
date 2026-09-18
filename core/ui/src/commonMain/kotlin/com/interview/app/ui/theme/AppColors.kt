package com.interview.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.interview.app.domain.Category

/**
 * 品牌色板。
 *
 * 取色原则（来自 ui-ux-design-system 的「先定品类，再定风格」）：
 * 这是一个**开发者工具 / 技术学习**类应用，不是消费品。所以
 * - 用冷色中性底（略带蓝的灰），而不是纯灰或暖白 —— 技术类应用冷底更「干净」；
 * - 主色用 indigo（靛蓝），它在蓝与紫之间，既有科技感又不至于像企业蓝那样呆板；
 * - **刻意避开「AI 紫粉渐变」**：那是这一品类的头号反模式，任何紫→粉的渐变都会让
 *   应用看起来像 2023 年的 AI 落地页模板。本项目的渐变只走 indigo → violet 的冷色区间。
 */
object AppColors {
    // ---- 品牌主色（indigo）----
    const val Primary = 0xFF4F46E5.toInt()
    const val PrimaryLight = 0xFF6366F1.toInt()
    const val Accent = 0xFF8B5CF6.toInt()

    /**
     * 品牌渐变：只在「需要强调的单一元素」上使用（FAB、空状态图标容器）。
     * 不要用于大面积背景 —— 渐变面积一大就廉价。
     */
    val brandGradient: List<Color> = listOf(Color(0xFF6366F1), Color(0xFF8B5CF6))
}

/**
 * 分类强调色。
 *
 * 改造前这 6 个色散在 `HomeScreen.styleOf()` 里，是随手挑的：蓝 #3B82F6、绿 #22C55E、
 * 石板灰 #64748B、青 #14B8A6、橙红 #F05032、琥珀 #F59E0B。
 * 问题不在难看，而在**不成套**：明度层次不齐（灰那一个明显偏暗），
 * 而且橙红与琥珀在色相环上只差 20°，六个格子摆在一起时「橙」和「琥珀」几乎分不出。
 *
 * 现在统一到 500 级明度、色相均匀铺开：
 * 蓝 217° → 青 173° → 绿 142° → 橙 25° → 粉 330° → 紫 258°。
 * 相邻色相至少差 30°，任意两个分类在网格里都能一眼区分。
 *
 * 需要说明的是：iOS 从石板灰改成了粉，纯属「补齐色相环」的取舍 —— 苹果品牌本身是
 * 中性单色，没有官方色可用，与其留一个无彩色的格子破坏阵列，不如给一个区分度高的色相。
 */
private val LightCategory = mapOf(
    Category.FRONTEND to Color(0xFF3B82F6),      // 蓝
    Category.ANDROID to Color(0xFF22C55E),       // 绿
    Category.IOS to Color(0xFFEC4899),           // 粉
    Category.HARMONY to Color(0xFF14B8A6),       // 青
    Category.GIT to Color(0xFFF97316),           // 橙
    Category.SYSTEM_DESIGN to Color(0xFF8B5CF6), // 紫
)

/** 深色模式下同色相提亮一档：600→400 级，避免在深底上发闷、失去识别度 */
private val DarkCategory = mapOf(
    Category.FRONTEND to Color(0xFF60A5FA),
    Category.ANDROID to Color(0xFF4ADE80),
    Category.IOS to Color(0xFFF472B6),
    Category.HARMONY to Color(0xFF2DD4BF),
    Category.GIT to Color(0xFFFB923C),
    Category.SYSTEM_DESIGN to Color(0xFFA78BFA),
)

/**
 * Material3 的 ColorScheme 装不下的东西（分类色、品牌渐变、当前是否深色）。
 *
 * 不塞进 ColorScheme 是因为它只有固定那几个槽位；分类色是**领域概念**（对应 Category
 * 枚举），硬塞进 tertiary/secondary 会立刻用光槽位，且语义完全对不上。
 * 通过 CompositionLocal 下发，读法与 MaterialTheme.colorScheme 一致。
 */
@Immutable
data class AppExtraColors(
    val isDark: Boolean,
    val category: Map<Category, Color>,
    val brandGradient: List<Color>,
    /** 成功态（模型已加载、下载完成）。M3 的 ColorScheme 没有 success 槽位，只能自带 */
    val success: Color,
    /** 警告态 */
    val warning: Color,
    /** 中性强调：连线的箭头、次要图标的「可见但安静」档 */
    val neutralEmphasis: Color,
) {
    fun of(category: Category): Color = this.category[category] ?: brandGradient.first()

    companion object {
        val LightDefault = AppExtraColors(
            isDark = false,
            category = LightCategory,
            brandGradient = AppColors.brandGradient,
            // 改造前设置页把状态点的绿色写死成 Color(0xFF34A853)（Google 绿）——
            // 与本应用的青绿辅色 #0D9488 不是一个色系，两个绿同时出现时很脏。
            success = Color(0xFF16A34A),
            warning = Color(0xFFD97706),
            neutralEmphasis = Color(0xFF8A90A2),
        )
        val DarkDefault = AppExtraColors(
            isDark = true,
            category = DarkCategory,
            brandGradient = AppColors.brandGradient,
            // 深色底上必须提亮，否则状态点在 #0E1016 上几乎看不见
            success = Color(0xFF4ADE80),
            warning = Color(0xFFFBBF24),
            neutralEmphasis = Color(0xFF7C8497),
        )
    }
}

val LocalAppColors = staticCompositionLocalOf { AppExtraColors.LightDefault }

/**
 * 浅色配色。
 *
 * 与改造前的差别，逐条说明为什么：
 * 1. `background` 由 #FAFAFC 压到 #F6F7FB。原因是卡片要用纯白 —— 白卡放在 #FAFAFC 上
 *    对比度只有 1.03，卡片边缘几乎看不见，整个页面糊成一片（这正是「扁平但没层次」
 *    的根源）。压深背景后白卡才浮得起来。
 * 2. 新增 `onSurface` / `onSurfaceVariant` / `outline` 的显式取值。M3 的默认值偏灰、
 *    在冷底上发暖，正文小字（题库摘要、设置项说明）会显得脏。
 * 3. `primary` 从 #3B5BDB 换成 #4F46E5：明度更接近 M3 的 tone 40 规范，
 *    深色模式下与 #A5B4FC 的配对更自然。
 */
private val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF312E81),
    secondary = Color(0xFF0D9488),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFF8B5CF6),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color(0xFF3C2E7A),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF14161C),
    surface = Color(0xFFF6F7FB),
    onSurface = Color(0xFF14161C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F3F9),
    surfaceContainerHighest = Color(0xFFEAEDF5),
    onSurfaceVariant = Color(0xFF5C6172),
    surfaceVariant = Color(0xFFEEF0F7),
    outline = Color(0xFFB7BCCB),
    outlineVariant = Color(0xFFE3E6EF),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

/**
 * 深色配色。深色不是把浅色反相 —— 反相会得到刺眼的纯黑配纯白，
 * 且所有语义色的对比度全部失效。这里保持「低明度冷灰底 + 降饱和的品牌色」：
 * - 底色 #0E1016 而非 #000：留一点光，卡片（#191C24）才有抬升空间；
 * - 主色用 #A5B4FC（indigo-300），品牌识别仍在不丢；
 * - `onSurface` 用 #E7E9F0 而不是纯白 —— 深底上的纯白字会「发光」发虚。
 */
private val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFA5B4FC),
    onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF115E59),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFFC4B5FD),
    onTertiary = Color(0xFF2E1065),
    tertiaryContainer = Color(0xFF5B21B6),
    onTertiaryContainer = Color(0xFFEDE9FE),
    background = Color(0xFF0E1016),
    onBackground = Color(0xFFE7E9F0),
    surface = Color(0xFF0E1016),
    onSurface = Color(0xFFE7E9F0),
    surfaceContainerLowest = Color(0xFF0A0C11),
    surfaceContainerLow = Color(0xFF14171E),
    surfaceContainer = Color(0xFF191C24),
    surfaceContainerHigh = Color(0xFF1F232C),
    surfaceContainerHighest = Color(0xFF262B36),
    onSurfaceVariant = Color(0xFF9AA0B0),
    surfaceVariant = Color(0xFF232733),
    outline = Color(0xFF6B7280),
    outlineVariant = Color(0xFF2E323E),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

internal fun colorSchemeFor(dark: Boolean): ColorScheme = if (dark) DarkColors else LightColors
