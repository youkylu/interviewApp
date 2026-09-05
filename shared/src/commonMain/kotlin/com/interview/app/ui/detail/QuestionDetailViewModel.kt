package com.interview.app.ui.detail

import com.interview.app.data.QuestionRepository
import com.interview.app.domain.Question
import kotlinx.coroutines.flow.Flow

class QuestionDetailViewModel(private val repo: QuestionRepository) {
    fun observe(id: Long): Flow<Question?> = repo.observe(id)

    /** 详情页中英对照：按配对键取另一种语言的版本 */
    fun observeByPairKey(pairKey: String, lang: String): Flow<Question?> = repo.observeByPairKey(pairKey, lang)

    suspend fun insert(question: Question): Long = repo.insert(question)
    suspend fun update(question: Question) = repo.update(question)
    suspend fun delete(id: Long) = repo.delete(id)

    /** 删除一道题：有配对的内置题中英两行一起删 */
    suspend fun deleteQuestion(question: Question) = repo.deleteQuestion(question)
}
