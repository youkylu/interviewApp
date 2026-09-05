package com.interview.app.domain.repository

import com.interview.app.domain.Category
import com.interview.app.domain.Question
import kotlinx.coroutines.flow.Flow

/**
 * 题库仓库契约。UI / 用例只认这个接口，Room 实现藏在 core:data——
 * 未来换 SQLDelight / 远端同步 / 加缓存，只需替换实现并调整 DI 绑定。
 */
interface QuestionRepository {

    /** 增量分页（滚动加载）：取 [offset] 起的 [limit] 条数据 */
    fun observeChunk(
        category: Category,
        keyword: String,
        lang: String,
        limit: Int,
        offset: Int,
    ): Flow<List<Question>>

    fun observeCount(category: Category, keyword: String, lang: String): Flow<Int>

    fun observe(id: Long): Flow<Question?>

    /** 详情页中英对照：按配对键取另一种语言的版本 */
    fun observeByPairKey(pairKey: String, lang: String): Flow<Question?>

    suspend fun insert(question: Question): Long

    /** 用户编辑保存：实现层须置 userModified=1，题库内容更新不再覆盖这条 */
    suspend fun update(question: Question)

    /**
     * 删除一道题：内置题（有 pairKey）中英两行一起删，避免删掉一个语言版本后
     * 另一个版本变成孤儿数据继续出现在列表里；自建题（无 pairKey）只删自己。
     */
    suspend fun deleteQuestion(question: Question)

    /**
     * 实际使用的语言：该分类在 [langCode] 下没题时回退到另一种语言。
     * 用于英文题库尚未覆盖全部分类的过渡期——宁可显示中文，也不要空列表。
     */
    suspend fun resolveLang(category: Category, langCode: String): String

    /** 「恢复内置题库」：清掉内置题后按最新种子重新导入（种子读取是实现层细节） */
    suspend fun restoreBuiltIn()
}
