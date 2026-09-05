package com.interview.app.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

private const val KEYWORD_MATCH =
    "(:keyword = '' OR title LIKE '%' || :keyword || '%' " +
        "OR summary LIKE '%' || :keyword || '%' " +
        "OR content LIKE '%' || :keyword || '%' " +
        "OR answer LIKE '%' || :keyword || '%')"

/**
 * 语言过滤：
 * - lang = :lang → 当前语言的题目
 * - lang = ''    → 用户自建题目（不绑定语言，中英文下都可见）
 */
private const val LANG_MATCH = "(lang = :lang OR lang = '')"

/** 内置题的唯一键：同一道题中英文各一行，按 (title, lang) 去重 */
data class BuiltInKey(val title: String, val lang: String)

@Dao
interface QuestionDao {
    /** 分页查询：SQL 层 LIMIT/OFFSET，配合滚动加载 */
    @Query(
        """
        SELECT * FROM questions
        WHERE category = :category AND $LANG_MATCH AND $KEYWORD_MATCH
        ORDER BY id
        LIMIT :limit OFFSET :offset
        """,
    )
    fun page(
        category: String,
        keyword: String,
        lang: String,
        limit: Int,
        offset: Int,
    ): Flow<List<QuestionEntity>>

    /** 与 page 保持完全相同的 WHERE，用于判断「还有没有更多」 */
    @Query(
        """
        SELECT COUNT(*) FROM questions
        WHERE category = :category AND $LANG_MATCH AND $KEYWORD_MATCH
        """,
    )
    fun count(
        category: String,
        keyword: String,
        lang: String,
    ): Flow<Int>

    /** 该分类在指定语言下是否有题（用于决定是否需要回退到另一种语言） */
    @Query(
        """
        SELECT COUNT(*) FROM questions
        WHERE category = :category AND $LANG_MATCH
        """,
    )
    suspend fun countByLang(category: String, lang: String): Int

    @Query("SELECT * FROM questions WHERE id = :id")
    fun observe(id: Long): Flow<QuestionEntity?>

    /** 按配对键取另一种语言的版本（详情页中英对照切换用） */
    @Query("SELECT * FROM questions WHERE pairKey = :pairKey AND lang = :lang LIMIT 1")
    fun observeByPairKey(pairKey: String, lang: String): Flow<QuestionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: QuestionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<QuestionEntity>)

    /**
     * 用户编辑保存：显式 SQL 而非 @Update——把 userModified 置 1，
     * 这样后续内置题库内容更新不会覆盖用户的修改。
     */
    @Query(
        """
        UPDATE questions SET
            title = :title, summary = :summary, content = :content, answer = :answer,
            updatedAt = :updatedAt, userModified = 1
        WHERE id = :id
        """,
    )
    suspend fun updateUserEdited(
        id: Long,
        title: String,
        summary: String,
        content: String,
        answer: String,
        updatedAt: Long,
    )

    /** 题库内容刷新：只更新用户没改过的内置题（配对键始终允许回填） */
    @Query(
        """
        UPDATE questions SET
            title = :title, summary = :summary, content = :content, answer = :answer, pairKey = :pairKey
        WHERE id = :id AND isBuiltIn = 1 AND userModified = 0
        """,
    )
    suspend fun updateBuiltInContent(
        id: Long,
        title: String,
        summary: String,
        content: String,
        answer: String,
        pairKey: String,
    )

    /** 只回填配对键（不动用户改过的内容） */
    @Query("UPDATE questions SET pairKey = :pairKey WHERE id = :id")
    suspend fun updatePairKey(id: Long, pairKey: String)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun delete(id: Long)

    /** 成对删除：同一道题的中英两行一起删（pairKey='' 的自建题不会命中，带 != '' 兜底） */
    @Query("DELETE FROM questions WHERE pairKey = :pairKey AND pairKey != ''")
    suspend fun deletePair(pairKey: String)

    /** 首启动判断是否需要导入内置题库 */
    @Query("SELECT COUNT(*) FROM questions")
    suspend fun countAll(): Int

    /** 已有内置题的 (title, lang) 集合，用于增量补录新增的内置题 */
    @Query("SELECT title, lang FROM questions WHERE isBuiltIn = 1")
    suspend fun builtInKeys(): List<BuiltInKey>

    /** 全量内置题快照（含 userModified / pairKey），启动时比对种子内容刷新用 */
    @Query("SELECT * FROM questions WHERE isBuiltIn = 1")
    suspend fun builtInRows(): List<QuestionEntity>

    /** 「恢复内置题库」时先清掉内置题 */
    @Query("DELETE FROM questions WHERE isBuiltIn = 1")
    suspend fun deleteBuiltIn()
}
