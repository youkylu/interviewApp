package com.interview.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

/**
 * 轻量 Markdown 渲染组件（题库答案 / AI 回复用）。
 *
 * 解析用 JetBrains 的 org.intellij.markdown（纯 Kotlin 多平台，GFM 方言支持表格/删除线），
 * 渲染是自写的 Compose 递归 —— 引入 mikepenz 之类的完整渲染库会跟 CMP 1.12 的 material3
 * alpha 版本对不上，自写只覆盖面试答案实际用到的子集：标题、段落、无序/有序列表、
 * 围栏代码块、行内代码、粗体/斜体/删除线、引用、分割线、链接（纯文本展示）。
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    // 解析结果按原文记忆：聊天流式输出时原文每变一次重解析一次，GFM 解析几 KB 文本 <1ms，可接受。
    // 传参处显式取 CharSequence 视图：0.7.x 起 buildMarkdownTreeFromString(String) 已弃用
    // （只作 ABI 兼容保留，官方重载收 CharSequence）。这里不是多余转换 —— 重载决议看静态类型，
    // 直接传 String 仍会选中那个弃用重载。String 转 CharSequence 无拷贝。
    val source: CharSequence = text
    val ast = remember(text) { parser.buildMarkdownTreeFromString(source) }
    // 配色同理记忆化：它会被传进每个块 / 每个行内节点，作为参数参与跳过判断。
    // 不记忆的话每帧新建一个实例（虽然 data class 的 equals 仍相等，但白分配）
    val codeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val linkColor = MaterialTheme.colorScheme.primary
    val colors = remember(codeBg, linkColor) {
        MdCodeColors(codeBackground = codeBg, linkColor = linkColor)
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ast.children.forEach { RenderBlock(it, text, baseStyle, colors) }
    }
}

// 0.7.x 的 MarkdownParser 主构造是 (flavour, assertionsEnabled, cancellationToken)，
// 单参 / 双参构造都已弃用（源码注释写明 "Use constructor with CancellationToken"，
// 老签名只为 ABI 兼容保留）。用具名参数命中主构造，语义与旧写法完全一致：
// assertionsEnabled 保持默认 true（解析异常照旧抛出），NonCancellable 表示不可中断 ——
// 解析几 KB 文本 <1ms，且发生在 remember 里，没必要为此引入取消机制。
private val parser = MarkdownParser(
    GFMFlavourDescriptor(),
    cancellationToken = CancellationToken.NonCancellable,
)

private data class MdCodeColors(val codeBackground: Color, val linkColor: Color)

// ---------------- 块级元素 ----------------

@Composable
private fun RenderBlock(node: ASTNode, src: String, base: TextStyle, colors: MdCodeColors) {
    when (node.type) {
        MarkdownElementTypes.PARAGRAPH ->
            Paragraph(node, src, base, colors)

        MarkdownElementTypes.ATX_1 ->
            Text(headingText(node, src), style = base.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize, fontWeight = FontWeight.Bold))

        MarkdownElementTypes.ATX_2 ->
            Text(headingText(node, src), style = base.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.SemiBold))

        MarkdownElementTypes.ATX_3 ->
            Text(headingText(node, src), style = base.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.SemiBold))

        MarkdownElementTypes.ATX_4, MarkdownElementTypes.ATX_5, MarkdownElementTypes.ATX_6 ->
            Text(headingText(node, src), style = base.copy(fontWeight = FontWeight.SemiBold))

        MarkdownElementTypes.UNORDERED_LIST ->
            ListBlock(node, src, base, colors, ordered = false)

        MarkdownElementTypes.ORDERED_LIST ->
            ListBlock(node, src, base, colors, ordered = true)

        MarkdownElementTypes.CODE_FENCE -> CodeFence(node, src)

        MarkdownElementTypes.BLOCK_QUOTE -> QuoteBlock(node, src, base, colors)

        MarkdownTokenTypes.HORIZONTAL_RULE ->
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

        MarkdownTokenTypes.EOL, MarkdownTokenTypes.WHITE_SPACE -> Unit

        else -> {
            // 未知容器（如 GFM 表格 / 多行段落片段）：有子节点递归渲染，否则按原文展示
            if (node.children.isEmpty()) {
                Text(node.textIn(src).trim(), style = base)
            } else {
                node.children.forEach { RenderBlock(it, src, base, colors) }
            }
        }
    }
}

/**
 * 段落。单独成一个 composable 是为了**把 AnnotatedString 的记忆化关在自己的作用域里**。
 *
 * 这里是流式输出的性能关口。整条 AI 回复是一个 [MarkdownText]，流式期间每 60ms 变一次，
 * 于是 [RenderBlock] 对所有块都会重跑（`src` 变了，入参必然不等）。如果段落每帧重建
 * AnnotatedString，`Text` 的入参就每帧不等 → **整条消息（含早已定型的前十几段）
 * 每 60ms 全量重新排版一次**，越到后面越卡。
 *
 * 关键是把 `remember` 的 key 设成**本段自己的子串**而不是整篇 `src`：只有正在增长的
 * 那一段重建，前面各段的 AnnotatedString 原样复用 → `Text` 因入参相等而跳过
 * （[AnnotatedString] 是 `@Immutable` 且重写了 equals）→ 不触发重新排版。
 *
 * 这么做是等价的：`inlineString` 对 `src` 的唯一读法是 `src.substring(startOffset, endOffset)`，
 * 且每个节点都是传入 node 的后代 —— 读取范围全部落在本段子串之内，
 * 所以结果由「本段子串」唯一决定（链接也只取标签文本，不查引用定义表）。
 */
@Composable
private fun Paragraph(node: ASTNode, src: String, base: TextStyle, colors: MdCodeColors) {
    val own = node.textIn(src)
    val annotated = remember(own, colors) { inlineString(node, src, colors) }
    Text(annotated, style = base)
}

@Composable
private fun ListBlock(node: ASTNode, src: String, base: TextStyle, colors: MdCodeColors, ordered: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var index = 1
        node.children.forEach { item ->
            if (item.type != MarkdownElementTypes.LIST_ITEM) return@forEach
            val marker = if (ordered) "${index++}." else "•"
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    marker,
                    style = base,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // 第一个子节点是列表标记（LIST_BULLET / LIST_NUMBER），跳过。
                    // 用下标遍历而不是 drop(1)：drop 会复制一份子节点列表，
                    // 而这段每帧都会重跑，没必要为「少看一个元素」付一次列表分配
                    for (i in 1..item.children.lastIndex) {
                        RenderBlock(item.children[i], src, base, colors)
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeFence(node: ASTNode, src: String) {
    // fenceCode 只是 substring + split + join，比解析便宜得多；但这段每帧都会重跑，
    // 已定型的代码块没必要每帧重切一遍字符串，所以同样按「本节点子串」记忆化
    val raw = node.textIn(src)
    val code = remember(raw) { fenceCode(node, src) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            code,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun QuoteBlock(node: ASTNode, src: String, base: TextStyle, colors: MdCodeColors) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        )
        Spacer(Modifier.width(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // 跳过 '>' 标记符与空白，递归渲染引用里的块级内容。
            // 用条件遍历而不是 filter{}.forEach{}：后者每帧都要过一遍中间列表
            node.children.forEach { child ->
                if (child.type != MarkdownTokenTypes.BLOCK_QUOTE) {
                    RenderBlock(child, src, base, colors)
                }
            }
        }
    }
}

// ---------------- 行内元素 ----------------

private fun inlineString(node: ASTNode, src: String, colors: MdCodeColors): AnnotatedString =
    buildAnnotatedString { appendInline(node, src, colors) }

private fun AnnotatedString.Builder.appendInline(node: ASTNode, src: String, colors: MdCodeColors) {
    when (node.type) {
        MarkdownElementTypes.STRONG -> {
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            node.children.forEach { appendInline(it, src, colors) }
            pop()
        }

        MarkdownElementTypes.EMPH -> {
            pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
            node.children.forEach { appendInline(it, src, colors) }
            pop()
        }

        GFMElementTypes.STRIKETHROUGH -> {
            pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
            node.children.forEach { appendInline(it, src, colors) }
            pop()
        }

        MarkdownElementTypes.CODE_SPAN -> {
            pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = colors.codeBackground))
            append(node.textIn(src).removeSurrounding("`").replace("\n", " "))
            pop()
        }

        MarkdownElementTypes.INLINE_LINK, MarkdownElementTypes.FULL_REFERENCE_LINK,
            MarkdownElementTypes.SHORT_REFERENCE_LINK, MarkdownElementTypes.AUTOLINK, MarkdownElementTypes.IMAGE -> {
            val label = linkLabel(node, src) ?: return
            pushStyle(SpanStyle(color = colors.linkColor, textDecoration = TextDecoration.Underline))
            if (node.type == MarkdownElementTypes.IMAGE) append("🖼️ ")
            append(label)
            pop()
        }

        else -> {
            if (node.children.isEmpty()) {
                append(node.textIn(src))
            } else {
                node.children.forEach { appendInline(it, src, colors) }
            }
        }
    }
}

// ---------------- 文本提取辅助 ----------------

/** 标题文本：去掉行首的 # 与行尾的闭合 # */
private fun headingText(node: ASTNode, src: String): String =
    node.textIn(src).trim().trimStart('#').trim().trimEnd('#').trim()

/** 围栏代码内容：去掉开栏 ```lang 行与闭合 ``` 行 */
private fun fenceCode(node: ASTNode, src: String): String {
    val lines = node.textIn(src).lines().toMutableList()
    if (lines.isNotEmpty()) lines.removeAt(0)
    if (lines.isNotEmpty() && lines.last().trimStart().startsWith("```")) {
        lines.removeAt(lines.lastIndex)
    }
    return lines.joinToString("\n").trim('\n')
}

/** 链接 / 图片的展示文本：取 LINK_TEXT 内容去掉方括号，取不到就用原文 */
private fun linkLabel(node: ASTNode, src: String): String? {
    val raw = node.textIn(src)
    if (node.type == MarkdownElementTypes.AUTOLINK) return raw.removeSurrounding("<", ">")
    val textNode = node.children.firstOrNull { it.type == MarkdownElementTypes.LINK_TEXT }
        ?: node.children.firstOrNull { it.type == MarkdownElementTypes.INLINE_LINK }?.children?.firstOrNull { it.type == MarkdownElementTypes.LINK_TEXT }
    val label = textNode
        ?.textIn(src)
        ?.removeSurrounding("[")
        ?.removeSuffix("]")
        ?.trim()
    return if (label.isNullOrBlank()) raw.substringBefore("](").removePrefix("!").removeSurrounding("[") else label
}

/** 0.7.x 移除了 getTextInDocument，用 offset 截取原文 */
private fun ASTNode.textIn(src: String): String = src.substring(startOffset, endOffset)
