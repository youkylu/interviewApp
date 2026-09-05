package com.interview.app.data

import com.interview.app.data.db.AppDatabase
import com.interview.app.data.db.QuestionEntity
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class QuestionRepository(
    private val db: AppDatabase,
) {
    private val dao = db.questionDao()

    /** 增量分页（滚动加载）：取 [offset] 起的 [limit] 条数据 */
    fun observeChunk(
        category: Category,
        keyword: String,
        lang: String,
        limit: Int,
        offset: Int,
    ): Flow<List<Question>> =
        dao
            .page(category.id, keyword, lang, limit, offset)
            .map { list -> list.map { it.toDomain() } }

    fun observeCount(
        category: Category,
        keyword: String,
        lang: String,
    ): Flow<Int> = dao.count(category.id, keyword, lang)

    fun observe(id: Long): Flow<Question?> = dao.observe(id).map { it?.toDomain() }

    /** 详情页中英对照：按配对键取另一种语言的版本 */
    fun observeByPairKey(pairKey: String, lang: String): Flow<Question?> =
        dao.observeByPairKey(pairKey, lang).map { it?.toDomain() }

    suspend fun insert(question: Question): Long = dao.insert(question.toEntity())

    /** 用户编辑保存：置 userModified=1，题库内容更新不再覆盖这条 */
    suspend fun update(question: Question) =
        dao.updateUserEdited(
            id = question.id,
            title = question.title,
            summary = question.summary,
            content = question.content,
            answer = question.answer,
            updatedAt = question.updatedAt,
        )

    suspend fun delete(id: Long) = dao.delete(id)

    /**
     * 删除一道题：内置题（有 pairKey）中英两行一起删，避免删掉一个语言版本后
     * 另一个版本变成孤儿数据继续出现在列表里；自建题（无 pairKey）只删自己。
     */
    suspend fun deleteQuestion(question: Question) {
        if (question.pairKey.isBlank()) {
            dao.delete(question.id)
        } else {
            dao.deletePair(question.pairKey)
        }
    }

    /** 首启动判断是否需要导入内置题库 */
    suspend fun isEmpty(): Boolean = dao.countAll() == 0

    /** 已有内置题的 (title, lang) 集合（增量补录时用于去重） */
    suspend fun builtInKeys(): Set<Pair<String, String>> =
        dao.builtInKeys().map { it.title to it.lang }.toSet()

    /** 全量内置题快照（含 userModified / pairKey），seedIfNeeded 比对刷新用 */
    suspend fun builtInSnapshot(): List<QuestionEntity> = dao.builtInRows()

    /** 题库内容刷新（DAO 层保证只动 userModified=0 的内置题） */
    suspend fun refreshBuiltInContent(
        id: Long,
        title: String,
        summary: String,
        content: String,
        answer: String,
        pairKey: String,
    ) = dao.updateBuiltInContent(id, title, summary, content, answer, pairKey)

    /** 只回填配对键，不动内容（用户改过的题也能补上配对关系） */
    suspend fun backfillPairKey(id: Long, pairKey: String) = dao.updatePairKey(id, pairKey)

    /**
     * 实际使用的语言：该分类在 [langCode] 下没题时回退到另一种语言。
     * 用于英文题库尚未覆盖全部分类的过渡期——宁可显示中文，也不要空列表。
     */
    suspend fun resolveLang(category: Category, langCode: String): String {
        if (langCode.isBlank()) return langCode
        if (dao.countByLang(category.id, langCode) > 0) return langCode
        val alt = if (langCode == "en") "zh" else "en"
        return alt
    }

    /** 「恢复内置题库」：先清掉所有内置题，再重新导入 */
    suspend fun restoreBuiltIn(questions: List<Question>) {
        dao.deleteBuiltIn()
        dao.insertAll(questions.map { it.toEntity() })
    }

    suspend fun insertAll(questions: List<Question>) {
        dao.insertAll(questions.map { it.toEntity() })
    }
}
