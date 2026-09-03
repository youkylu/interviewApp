package com.interview.app.ui.detail

import com.interview.app.data.QuestionRepository
import com.interview.app.domain.Question
import kotlinx.coroutines.flow.Flow

class QuestionDetailViewModel(private val repo: QuestionRepository) {
    fun observe(id: Long): Flow<Question?> = repo.observe(id)
    suspend fun insert(question: Question): Long = repo.insert(question)
    suspend fun update(question: Question) = repo.update(question)
    suspend fun delete(id: Long) = repo.delete(id)
}
