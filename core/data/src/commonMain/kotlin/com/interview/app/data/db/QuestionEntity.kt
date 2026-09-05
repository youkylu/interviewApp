package com.interview.app.data.db

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "questions",
    indices = [Index(value = ["category"]), Index(value = ["pairKey"])],
)
data class QuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 存 Category.id */
    val category: String,
    val title: String,
    val summary: String,
    val content: String,
    val answer: String,
    val isBuiltIn: Boolean = false,
    /**
     * 语言标记：zh / en。
     * 空字符串表示「通用」——用户自己新增的题目不绑定语言，中英文模式下都显示
     * （否则在英文模式下新建/编辑后切回中文就找不到自己的题了）。
     */
    val lang: String = "",
    /**
     * 中英配对键：同一道题的中文行和英文行共享同一个 key（如 "android-42"），
     * 详情页用它取另一种语言的版本做对照切换。
     * 用户自建题为空串（无配对）。
     */
    val pairKey: String = "",
    /** 用户是否手动改过这道内置题——改过的题不会被题库更新自动覆盖 */
    val userModified: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
