package com.interview.app.domain.usecase

import com.interview.app.core.platform.currentTimeMillis
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import com.interview.app.domain.repository.QuestionRepository

/**
 * 把一轮 AI 问答（[question] = 用户的问题，[answer] = AI 回复）保存为一条自建题。
 *
 * 业务规则：
 * - lang 留空 = 通用题，中英文模式下都可见；
 * - isBuiltIn=false，不受题库种子更新影响；
 * - 列表卡片摘要 = 答案压成单行取前 60 字。
 *
 * @return 保存成功的题目标题；问题或答案为空时返回空串（视为未保存）
 */
class SaveChatToBankUseCase(private val repo: QuestionRepository) {

    suspend operator fun invoke(
        question: String,
        answer: String,
        categoryId: String,
        title: String,
    ): String {
        val q = question.trim()
        val a = answer.trim()
        if (q.isEmpty() || a.isEmpty()) return ""

        val now = currentTimeMillis()
        val cleanTitle = title.trim().ifEmpty { q }
        repo.insert(
            Question(
                category = Category.fromId(categoryId),
                title = cleanTitle,
                summary = a.replace(Regex("\\s+"), " ").take(60),
                content = q,
                answer = a,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return cleanTitle
    }
}
