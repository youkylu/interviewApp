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
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.interview.app.core.common.koinGet
import com.interview.app.domain.Category
import com.interview.app.domain.usecase.RestoreQuestionBankUseCase
import com.interview.app.i18n.AppLanguage
import com.interview.app.i18n.LocalLanguage
import com.interview.app.i18n.LocalStrings
import com.interview.app.ui.components.AppIcons
import kotlinx.coroutines.launch

private data class CategoryStyle(
    val color: Color,
    val icon: ImageVector,
    val subtitleZh: String,
    val subtitleEn: String,
)

private fun styleOf(category: Category): CategoryStyle = when (category) {
    Category.FRONTEND -> CategoryStyle(
        Color(0xFF3B82F6), AppIcons.Code,
        "Web / HTML / CSS / JS", "Web / HTML / CSS / JS",
    )
    Category.ANDROID -> CategoryStyle(
        Color(0xFF22C55E), AppIcons.AndroidRobot,
        "Jetpack / Compose / KMP", "Jetpack / Compose / KMP",
    )
    Category.IOS -> CategoryStyle(
        Color(0xFF64748B), AppIcons.Smartphone,
        "SwiftUI / UIKit / Swift", "SwiftUI / UIKit / Swift",
    )
    Category.HARMONY -> CategoryStyle(
        Color(0xFF14B8A6), AppIcons.Chip,
        "ArkTS / Stage / 分布式", "ArkTS / Stage / Distributed",
    )
    Category.GIT -> CategoryStyle(
        Color(0xFFF05032), AppIcons.GitBranch,
        "分支 / 合并 / 协作", "Branching / Merging",
    )
    Category.SYSTEM_DESIGN -> CategoryStyle(
        Color(0xFFF59E0B), AppIcons.Hub,
        "架构 / 缓存 / 分布式", "Architecture / Caching / Distributed",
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        s.appTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    TextButton(onClick = { showRestore = true }) {
                        Icon(
                            AppIcons.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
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
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                // 分类两列排布；总数为奇数时最后一个占满整行，避免末行留下空格。
                // 原先固定把「系统设计」当整行卡片，是因为当时刚好 5 个分类——
                // 改成按奇偶判断后，以后增删分类都不必再回来改这里。
                val categories = Category.all
                val hasOddTail = categories.size % 2 == 1
                items(categories.dropLast(if (hasOddTail) 1 else 0)) { category ->
                    CategoryCard(
                        category = category,
                        isEnglish = language == AppLanguage.EN,
                        onClick = { onCategoryClick(category) },
                    )
                }
                if (hasOddTail) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CategoryCard(
                            category = categories.last(),
                            isEnglish = language == AppLanguage.EN,
                            wide = true,
                            onClick = { onCategoryClick(categories.last()) },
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
                modifier = Modifier.size(20.dp),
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
                        { Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryCard(
    category: Category,
    isEnglish: Boolean,
    onClick: () -> Unit,
    wide: Boolean = false,
) {
    val style = styleOf(category)
    // 扁平风格：描边卡片 + 浅色底图标容器，无阴影
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
    ) {
        // 整行卡片用横向布局（图表在左、文字在右），普通卡片用纵向布局
        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CategoryIcon(style = style, category = category, isEnglish = isEnglish)
                CategoryTexts(category = category, style = style, isEnglish = isEnglish)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CategoryIcon(style = style, category = category, isEnglish = isEnglish)
                CategoryTexts(category = category, style = style, isEnglish = isEnglish)
            }
        }
    }
}

@Composable
private fun CategoryIcon(style: CategoryStyle, category: Category, isEnglish: Boolean) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .background(
                color = style.color.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = if (isEnglish) category.displayNameEn else category.displayName,
            tint = style.color,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun CategoryTexts(category: Category, style: CategoryStyle, isEnglish: Boolean) {
    Column {
        Text(
            text = if (isEnglish) category.displayNameEn else category.displayName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = if (isEnglish) style.subtitleEn else style.subtitleZh,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
