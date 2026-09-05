package com.interview.app.data

import com.interview.app.data.db.AppDatabase
import com.interview.app.data.db.QuestionEntity
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import com.interview.app.domain.repository.QuestionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * [QuestionRepository] 的 Room 实现。
 *
 * 除接口方法外，还暴露内置题库同步所需的内部方法（快照 / 刷新 / 回填），
 * 供同模块的 [seedIfNeeded] 使用——这些方法不进接口，UI 层永远看不到。
 */
class QuestionRepositoryImpl(
    db: AppDatabase,
) : QuestionRepository {

    private val dao = db.questionDao()

    override fun observeChunk(
        category: Category,
        keyword: String,
        lang: String,
        limit: Int,
        offset: Int,
    ): Flow<List<Question>> =
        dao
            .page(category.id, keyword, lang, limit, offset)
            .map { list -> list.map { it.toDomain() } }

    override fun observeCount(
        category: Category,
        keyword: String,
        lang: String,
    ): Flow<Int> = dao.count(category.id, keyword, lang)

    override fun observe(id: Long): Flow<Question?> = dao.observe(id).map { it?.toDomain() }

    override fun observeByPairKey(pairKey: String, lang: String): Flow<Question?> =
        dao.observeByPairKey(pairKey, lang).map { it?.toDomain() }

    override suspend fun insert(question: Question): Long = dao.insert(question.toEntity())

    /** 用户编辑保存：置 userModified=1，题库内容更新不再覆盖这条 */
    override suspend fun update(question: Question) =
        dao.updateUserEdited(
            id = question.id,
            title = question.title,
            summary = question.summary,
            content = question.content,
            answer = question.answer,
            updatedAt = question.updatedAt,
        )

    override suspend fun deleteQuestion(question: Question) {
        if (question.pairKey.isBlank()) {
            dao.delete(question.id)
        } else {
            dao.deletePair(question.pairKey)
        }
    }

    override suspend fun resolveLang(category: Category, langCode: String): String {
        if (langCode.isBlank()) return langCode
        if (dao.countByLang(category.id, langCode) > 0) return langCode
        val alt = if (langCode == "en") "zh" else "en"
        return alt
    }

    /** 「恢复内置题库」：先清掉所有内置题，再按最新种子重新导入 */
    override suspend fun restoreBuiltIn() {
        restoreBuiltInRows(loadAllSeedQuestions())
    }

    // ---------------- 以下为种子同步内部方法（不进 domain 接口） ----------------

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

    suspend fun insertAll(questions: List<Question>) {
        dao.insertAll(questions.map { it.toEntity() })
    }

    private suspend fun restoreBuiltInRows(questions: List<Question>) {
        dao.deleteBuiltIn()
        dao.insertAll(questions.map { it.toEntity() })
    }
}
