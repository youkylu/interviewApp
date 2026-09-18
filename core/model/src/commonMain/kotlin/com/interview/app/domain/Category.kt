package com.interview.app.domain

/**
 * 题目分类。注意：这是「题目分类」，不是构建 target —— 四端共用同一份分类定义。
 */
enum class Category(
    val id: String,
    val displayName: String,
    val displayNameEn: String,
    val emoji: String,
) {
    FRONTEND("frontend", "前端", "Frontend", "\uD83C\uDF10"),
    ANDROID("android", "Android", "Android", "\uD83E\uDD16"),
    IOS("ios", "iOS", "iOS", "\uD83C\uDF4E"),
    HARMONY("harmony", "鸿蒙", "HarmonyOS", "\uD83C\uDF43"),
    GIT("git", "Git", "Git", "\uD83C\uDF3F"),
    SYSTEM_DESIGN("system_design", "系统设计", "System Design", "\uD83C\uDFD7\uFE0F"),
    ;

    companion object {
        val all: List<Category> = entries.toList()

        fun fromId(id: String): Category = entries.firstOrNull { it.id == id } ?: FRONTEND
    }
}
