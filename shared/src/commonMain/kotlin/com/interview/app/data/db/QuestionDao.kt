package com.interview.app.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

private const val KEYWORD_MATCH =
    "(:keyword = '' OR title LIKE '%' || :keyword || '%' " +
        "OR summary LIKE '%' || :keyword || '%' " +
        "OR content LIKE '%' || :keyword || '%' " +
        "OR answer LIKE '%' || :keyword || '%')"

@Dao
interface QuestionDao {
    /** 分页查询：SQL 层 LIMIT/OFFSET */
    @Query(
        """
        SELECT * FROM questions
        WHERE category = :category AND $KEYWORD_MATCH
        ORDER BY id
        LIMIT :limit OFFSET :offset
        """,
    )
    fun page(
        category: String,
        keyword: String,
        limit: Int,
        offset: Int,
    ): Flow<List<QuestionEntity>>

    /** 与 page 保持完全相同的 WHERE，用于算总页数 */
    @Query(
        """
        SELECT COUNT(*) FROM questions
        WHERE category = :category AND $KEYWORD_MATCH
        """,
    )
    fun count(
        category: String,
        keyword: String,
    ): Flow<Int>

    @Query("SELECT * FROM questions WHERE id = :id")
    fun observe(id: Long): Flow<QuestionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: QuestionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<QuestionEntity>)

    @Update
    suspend fun update(entity: QuestionEntity)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun delete(id: Long)

    /** 首启动判断是否需要导入内置题库 */
    @Query("SELECT COUNT(*) FROM questions")
    suspend fun countAll(): Int

    /** 「恢复内置题库」时先清掉内置题 */
    @Query("DELETE FROM questions WHERE isBuiltIn = 1")
    suspend fun deleteBuiltIn()
}
