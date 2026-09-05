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
    // 解析结果按原文记忆：聊天流式输出时原文每变一次重解析一次，GFM 解析几 KB 文本 <1ms，可接受
    val ast = remember(text) { parser.buildMarkdownTreeFromString(text) }
    val colors = MdCodeColors(
        codeBackground = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        linkColor = MaterialTheme.colorScheme.primary,
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ast.children.forEach { RenderBlock(it, text, baseStyle, colors) }
    }
}

private val parser = MarkdownParser(GFMFlavourDescriptor())

private data class MdCodeColors(val codeBackground: Color, val linkColor: Color)

// ---------------- 块级元素 ----------------

@Composable
private fun RenderBlock(node: ASTNode, src: String, base: TextStyle, colors: MdCodeColors) {
    when (node.type) {
        MarkdownElementTypes.PARAGRAPH ->
            Text(inlineString(node, src, colors), style = base)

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
                    // 第一个子节点是列表标记（LIST_BULLET / LIST_NUMBER），跳过
                    item.children.drop(1).forEach { RenderBlock(it, src, base, colors) }
                }
            }
        }
    }
}

@Composable
private fun CodeFence(node: ASTNode, src: String) {
    // fenceCode 只是 substring + split，比解析便宜得多，不必 remember
    val code = fenceCode(node, src)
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
            // 跳过 '>' 标记符与空白，递归渲染引用里的块级内容
            node.children
                .filter { it.type != MarkdownTokenTypes.BLOCK_QUOTE }
                .forEach { RenderBlock(it, src, base, colors) }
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
