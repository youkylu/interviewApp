package com.interview.app.domain

/**
 * 题目分类。注意：这是「题目分类」，不是构建 target —— 四端共用同一份分类定义。
 */
enum class Category(val id: String, val displayName: String, val emoji: String) {
    FRONTEND("frontend", "前端", "\uD83C\uDF10"),
    ANDROID("android", "Android", "\uD83E\uDD16"),
    IOS("ios", "iOS", "\uD83C\uDF4E"),
    HARMONY("harmony", "鸿蒙", "\uD83C\uDF43"),
    ;

    companion object {
        val all: List<Category> = entries.toList()

        fun fromId(id: String): Category = entries.firstOrNull { it.id == id } ?: FRONTEND
    }
}
