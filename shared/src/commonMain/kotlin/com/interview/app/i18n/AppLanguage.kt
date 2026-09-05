package com.interview.app.i18n

/**
 * App 支持的语言。
 *
 * - [SYSTEM]：跟随系统语言（系统为中文/英文以外的一律回退中文）
 * - [ZH] / [EN]：用户在 App 内手动指定，优先级高于系统
 */
enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    ZH("zh"),
    EN("en"),
    ;

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: SYSTEM

        /** 把「跟随系统」解析成实际使用的语言（zh / en） */
        fun resolve(code: String): AppLanguage =
            when (fromCode(code)) {
                SYSTEM -> fromCode(systemLanguageCode())
                else -> fromCode(code)
            }
    }
}
