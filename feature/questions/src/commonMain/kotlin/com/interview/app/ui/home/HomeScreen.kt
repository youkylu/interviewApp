package com.interview.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import com.interview.app.core.common.koinGet
import com.interview.app.domain.Category
import com.interview.app.domain.usecase.RestoreQuestionBankUseCase
import com.interview.app.i18n.AppLanguage
import com.interview.app.i18n.LocalLanguage
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppCard
import com.interview.app.ui.components.AppIcons
import com.interview.app.ui.theme.AppRadius
import com.interview.app.ui.theme.AppSizes
import com.interview.app.ui.theme.AppSpacing
import com.interview.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * 分类卡上「图标 + 副标题」这两样只有本页面用，留在本地。
 *
 * 强调色**不在这里** —— 它已上移到 `AppColors`（视觉层），
 * 因为「分类 → 颜色」是领域概念，而且详情页、聊天页的存题库弹窗都要用同一个色。
 * 改造前它硬编码在这个文件的 `styleOf()` 里，共 6 个 hex 字面量。
 */
private data class CategoryVisuals(
    val icon: ImageVector,
    val subtitleZh: String,
    val subtitleEn: String,
)

private fun visualsOf(category: Category): CategoryVisuals = when (category) {
    Category.FRONTEND -> CategoryVisuals(
        AppIcons.Code, "Web / HTML / CSS / JS", "Web / HTML / CSS / JS",
    )
    Category.ANDROID -> CategoryVisuals(
        AppIcons.AndroidRobot, "Jetpack / Compose / KMP", "Jetpack / Compose / KMP",
    )
    Category.IOS -> CategoryVisuals(
        AppIcons.Smartphone, "SwiftUI / UIKit / Swift", "SwiftUI / UIKit / Swift",
    )
    Category.HARMONY -> CategoryVisuals(
        AppIcons.Chip, "ArkTS / Stage / 分布式", "ArkTS / Stage / Distributed",
    )
    Category.GIT -> CategoryVisuals(
        AppIcons.GitBranch, "分支 / 合并 / 协作", "Branching / Merging",
    )
    Category.SYSTEM_DESIGN -> CategoryVisuals(
        AppIcons.Hub, "架构 / 缓存 / 分布式", "Architecture / Caching / Distributed",
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onCategoryClick: (Category) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val s = LocalStrings.current
    val language = LocalLanguage.current
    val scope = rememberCoroutineScope()
    var showRestore by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }

    // 分类网格的静态切分：算一次就够，**不要留在 LazyVerticalGrid 的 content lambda 里**。
    // 原来写在 lambda 内，`categories.dropLast(...)` 每执行一次就复制一个列表，
    // 而 content lambda 在页面重组时会重跑；顺带把「传给 items 的列表」变成稳定实例，
    // 避免列表内容没变却因为实例变了而重建 item provider。
    // 分类两列排布；总数为奇数时最后一个占满整行，避免末行留下空格。
    val gridCategories = remember {
        Category.all.dropLast(if (Category.all.size % 2 == 1) 1 else 0)
    }
    val wideTail = remember {
        if (Category.all.size % 2 == 1) Category.all.last() else null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    // 字重由 AppTypography.titleLarge 提供（SemiBold），不再逐处手写
                    Text(s.appTitle, style = MaterialTheme.typography.titleLarge)
                },
                actions = {
                    TextButton(onClick = { showRestore = true }) {
                        Icon(
                            AppIcons.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconSm),
                        )
                        Text(" ${s.restoreBank}", style = MaterialTheme.typography.labelLarge)
                    }
                    LanguageMenuButton(
                        expanded = showLanguageMenu,
                        onExpandChange = { showLanguageMenu = it },
                        onLanguageChange = onLanguageChange,
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Text(
                text = s.pickTopic,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = AppSpacing.xl,
                    end = AppSpacing.xl,
                    top = AppSpacing.md,
                    bottom = AppSpacing.sm,
                ),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                contentPadding = PaddingValues(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.xl,
                ),
            ) {
                // 切分在组合体里算好（见上方 gridCategories），这里只负责铺格子
                items(gridCategories) { category ->
                    CategoryCard(
                        category = category,
                        isEnglish = language == AppLanguage.EN,
                        onClick = { onCategoryClick(category) },
                    )
                }
                if (wideTail != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CategoryCard(
                            category = wideTail,
                            isEnglish = language == AppLanguage.EN,
                            wide = true,
                            onClick = { onCategoryClick(wideTail) },
                        )
                    }
                }
            }
        }
    }

    if (showRestore) {
        AlertDialog(
            onDismissRequest = { showRestore = false },
            title = { Text(s.restoreTitle) },
            text = { Text(s.restoreMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showRestore = false
                    scope.launch {
                        // 用例层执行恢复：种子读取与清库导入都是数据层细节
                        koinGet<RestoreQuestionBankUseCase>()()
                    }
                }) { Text(s.restoreConfirm) }
            },
            dismissButton = {
                TextButton(onClick = { showRestore = false }) { Text(s.cancel) }
            },
        )
    }
}

/** 顶栏的语言切换入口：跟随系统 / 中文 / English */
@Composable
private fun LanguageMenuButton(
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val s = LocalStrings.current
    Box {
        IconButton(onClick = { onExpandChange(true) }) {
            Icon(
                AppIcons.Translate,
                contentDescription = s.languageTitle,
                modifier = Modifier.size(AppSizes.iconMd),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandChange(false) }) {
            AppLanguage.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = when (option) {
                                AppLanguage.SYSTEM -> s.langSystem
                                AppLanguage.ZH -> s.langZh
                                AppLanguage.EN -> s.langEn
                            },
                            fontWeight = if (option == s.selection) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        onExpandChange(false)
                        onLanguageChange(option)
                    },
                    trailingIcon = if (option == s.selection) {
                        {
                            Icon(
                                AppIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(AppSizes.iconSm),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: Category,
    isEnglish: Boolean,
    onClick: () -> Unit,
    wide: Boolean = false,
) {
    val visuals = visualsOf(category)
    val accent = LocalAppColors.current.of(category)
    // 大卡用 shapes.large（18dp），不再就地写 RoundedCornerShape(16.dp)
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        onClick = onClick,
    ) {
        if (wide) {
            // 整行卡片用横向布局（图标在左、文字在右）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.xl),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            ) {
                CategoryIcon(category = category, visuals = visuals, accent = accent, isEnglish = isEnglish)
                CategoryTexts(category = category, visuals = visuals, isEnglish = isEnglish)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                CategoryIcon(category = category, visuals = visuals, accent = accent, isEnglish = isEnglish)
                CategoryTexts(category = category, visuals = visuals, isEnglish = isEnglish)
            }
        }
    }
}

/**
 * 图标容器。
 *
 * 圆角不套同心公式 —— 外层卡片 18dp、这里四周留了 20dp，`18 - 20` 是负数，
 * 说明这两层本来就该当作**两个独立表面**看待（界面质感技能的规则：
 * padding 大时不要硬算同心，否则会把弧线压平）。
 * 所以这里按小尺寸容器的常规档取 [AppRadius.card]。
 *
 * 底色由「纯色 + 14% 透明」改成**同色相的两级渐变**（20% → 10%）：面积只有 44dp，
 * 用渐变能让色块显得有厚度而不脏；纯色在大色相之间会显得像贴纸。
 */
@Composable
private fun CategoryIcon(
    category: Category,
    visuals: CategoryVisuals,
    accent: Color,
    isEnglish: Boolean,
) {
    Box(
        modifier = Modifier
            .size(AppSizes.categoryIcon)
            .background(
                brush = Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.09f)),
                ),
                shape = RoundedCornerShape(AppRadius.card),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = visuals.icon,
            contentDescription = if (isEnglish) category.displayNameEn else category.displayName,
            tint = accent,
            modifier = Modifier.size(AppSizes.iconLg),
        )
    }
}

@Composable
private fun CategoryTexts(category: Category, visuals: CategoryVisuals, isEnglish: Boolean) {
    Column {
        Text(
            text = if (isEnglish) category.displayNameEn else category.displayName,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = if (isEnglish) visuals.subtitleEn else visuals.subtitleZh,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = AppSpacing.xxs),
        )
    }
}
