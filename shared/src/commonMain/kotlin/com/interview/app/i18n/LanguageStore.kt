package com.interview.app.i18n

/**
 * 语言选择的本地持久化（各端 actual 实现）。
 *
 * 用平台原生轻量存储而不是 Room：
 * 语言是「设置项」而非业务数据，且要在数据库打开之前就能读到（首启动即决定导入哪套题库）。
 */
expect class LanguageStore() {
    /** 已保存的语言 code（system / zh / en），未保存过返回 null */
    fun getSavedCode(): String?

    fun save(code: String)
}

/** 系统语言代码，归一化为 zh / en */
expect fun systemLanguageCode(): String
