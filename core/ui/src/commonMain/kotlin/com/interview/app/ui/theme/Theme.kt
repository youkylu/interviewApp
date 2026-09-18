package com.interview.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember

/**
 * 应用的视觉层入口。**全 App 唯一的主题装配点**。
 *
 * 改造前这里只喂了一个 `colorScheme`，`typography` 与 `shapes` 都留空走 M3 默认 ——
 * 结果就是各页面绕过 MaterialTheme 自己写死颜色和圆角，视觉上自然不成体系。
 * 现在三件套一起装配：
 *
 * - `colorScheme` ← [AppColors]（含深浅两套，冷色中性底）
 * - `typography`  ← [AppTypography]（字重与行高按本 App 的内容密度重调）
 * - `shapes`      ← [AppShapes]（统一圆角）
 *
 * 另有 ColorScheme 装不下的部分（6 个分类强调色、品牌渐变、当前是否深色）通过
 * [LocalAppColors] 下发，读法与 `MaterialTheme.colorScheme` 一致。
 *
 * 页面里**不应该再出现** `Color(0xFF...)` 和 `RoundedCornerShape(12.dp)` 这类字面量 ——
 * 需要新值时加到对应的 token 对象里，而不是就地写一个。
 */
@Composable
fun InterviewTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val extra = remember(darkTheme) {
        if (darkTheme) AppExtraColors.DarkDefault else AppExtraColors.LightDefault
    }
    CompositionLocalProvider(LocalAppColors provides extra) {
        MaterialTheme(
            colorScheme = colorSchemeFor(darkTheme),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
