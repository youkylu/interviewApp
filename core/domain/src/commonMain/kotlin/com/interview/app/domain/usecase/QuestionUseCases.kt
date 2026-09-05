package com.interview.app.domain.usecase

import com.interview.app.domain.Category
import com.interview.app.domain.Question
import com.interview.app.domain.repository.QuestionRepository

/**
 * 用例层：把「一条业务规则」收敛成可复用、可单测的独立对象。
 * ViewModel 只做编排，业务规则（如 id==0 是新建、否则是编辑）写在这里而不是散落在 UI。
 */

/** 解析某分类实际应使用的题库语言（含英文缺题回退中文的过渡规则） */
class ResolveQuestionLanguageUseCase(private val repo: QuestionRepository) {
    suspend operator fun invoke(category: Category, langCode: String): String =
        repo.resolveLang(category, langCode)
}

/** 保存题目：id==0 走新建，否则走编辑（编辑会保留 userModified 标记） */
class SaveQuestionUseCase(private val repo: QuestionRepository) {
    suspend operator fun invoke(question: Question) {
        if (question.id == 0L) {
            repo.insert(question)
        } else {
            repo.update(question)
        }
    }
}

/** 删除题目（含内置题中英配对的联动删除规则） */
class DeleteQuestionUseCase(private val repo: QuestionRepository) {
    suspend operator fun invoke(question: Question) = repo.deleteQuestion(question)
}

/** 恢复内置题库 */
class RestoreQuestionBankUseCase(private val repo: QuestionRepository) {
    suspend operator fun invoke() = repo.restoreBuiltIn()
}
