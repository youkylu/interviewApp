package com.interview.app.ui.detail

import com.interview.app.domain.Question

/**
 * 题目 → TTS 朗读段队列：标题 / 概要 / 题目 / 答案各一段（空段剔除）。
 * 朗读的是当前展示语言版本（跟随详情页「中文 | English」Tab）。
 *
 * Markdown 清洗规则（技术面试题正文代码占比高，代码念出来没法听）：
 * - 围栏代码块（```...```）、表格行、图片/链接 URL：整段剔除；
 * - 标题井号、引用符、粗斜体星号、行内反引号等标记：只去标记、保留文字。
 */
fun Question.toSpeechSegments(): List<String> = listOf(
    title,
    summary,
    content,
    answer,
).map(::speechFriendly).filter { it.isNotBlank() }

/** 把一段 markdown 文本转成适合朗读的纯文本 */
private fun speechFriendly(raw: String): String = buildString {
    var inCodeFence = false
    raw.lines().forEach { line ->
        val trimmed = line.trim()
        when {
            // 围栏代码块：开合行之间整体跳过
            trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                inCodeFence = !inCodeFence
                return@forEach
            }
            inCodeFence -> return@forEach
            // 表格行 / 水平线 / HTML 注释：跳过
            trimmed.startsWith("|") || trimmed.matches(Regex("[-*_]{3,}.*")) -> return@forEach
            // 图片 / 纯链接行：跳过（URL 不可读）
            trimmed.startsWith("![") -> return@forEach
            trimmed.matches(Regex("\\[.*]\\(.*\\)")) -> return@forEach
        }
        val cleaned = cleanInline(trimmed)
        if (cleaned.isNotBlank()) {
            append(cleaned)
            append('\n')
        }
    }
}.trim()

/** 清理行内标记：保留文字、去掉装饰符号 */
private fun cleanInline(line: String): String = line
    .replace(Regex("^#{1,6}\\s+"), "")          // 标题井号
    .replace(Regex("^>\\s?"), "")               // 引用符
    .replace(Regex("^[-*+]\\s+"), "• ")         // 列表符 → 朗读友好的停顿点
    .replace(Regex("^\\d+\\.\\s+")) { m -> m.value + " " } // 有序列表保留
    .replace(Regex("`([^`]*)`"), "$1")          // 行内代码：保留文字
    .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1") // 粗体
    .replace(Regex("\\*([^*]+)\\*"), "$1")      // 斜体
    .replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1") // 行内图片：留 alt 文字
    .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1") // 行内链接：只留链接文字
    .trim()
