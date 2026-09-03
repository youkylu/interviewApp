package com.interview.app.data

import com.interview.app.data.db.AppDatabase
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class QuestionRepository(
    private val db: AppDatabase,
) {
    private val dao = db.questionDao()

    /** 一页数据。page 从 0 开始 */
    fun observePage(
        category: Category,
        keyword: String,
        page: Int,
        pageSize: Int,
    ): Flow<List<Question>> =
        dao
            .page(category.id, keyword, pageSize, page * pageSize)
            .map { list -> list.map { it.toDomain() } }

    fun observeCount(
        category: Category,
        keyword: String,
    ): Flow<Int> = dao.count(category.id, keyword)

    fun observe(id: Long): Flow<Question?> = dao.observe(id).map { it?.toDomain() }

    suspend fun insert(question: Question): Long = dao.insert(question.toEntity())

    suspend fun update(question: Question) = dao.update(question.toEntity())

    suspend fun delete(id: Long) = dao.delete(id)

    /** 首启动判断是否需要导入内置题库 */
    suspend fun isEmpty(): Boolean = dao.countAll() == 0

    /** 「恢复内置题库」：先清掉所有内置题，再重新导入 */
    suspend fun restoreBuiltIn(questions: List<Question>) {
        dao.deleteBuiltIn()
        dao.insertAll(questions.map { it.toEntity() })
    }

    suspend fun insertAll(questions: List<Question>) {
        dao.insertAll(questions.map { it.toEntity() })
    }
}
