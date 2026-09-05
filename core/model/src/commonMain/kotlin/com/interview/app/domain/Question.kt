package com.interview.app.domain

/**
 * 领域模型。UI 层只认这个类型，不直接接触 Room 的 Entity。
 */
data class Question(
    val id: Long = 0,
    val category: Category,
    val title: String = "",
    /** 列表卡片上显示的一句话描述 */
    val summary: String = "",
    /** 问题正文 */
    val content: String = "",
    /** 参考答案 */
    val answer: String = "",
    val isBuiltIn: Boolean = false,
    /** 语言标记：zh / en，空串表示通用（用户自建题目） */
    val lang: String = "",
    /** 中英配对键：同一道题两种语言的两行共享，空串 = 无配对（用户自建题） */
    val pairKey: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    companion object {
        /**
         * 新建题目时的空壳，id 由数据库生成。
         * lang 留空 = 通用，中英文模式下都能看到。
         */
        fun empty(category: Category): Question = Question(category = category)
    }
}
