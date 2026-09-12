package com.interview.app.i18n

import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
// NSLocale 的语言相关 API 在 ObjC 里是 category 方法，Kotlin/Native 把 category
// 成员生成为【包级扩展属性】（receiver 是 NSLocaleMeta），不是 companion 成员，
// 所以必须显式 import 这个扩展名，否则 NSLocale.preferredLanguages 报 Unresolved
import platform.Foundation.preferredLanguages

private const val KEY_LANGUAGE = "language"

/** iOS actual：NSUserDefaults */
actual class LanguageStore {
    private val defaults get() = NSUserDefaults.standardUserDefaults

    actual fun getSavedCode(): String? = defaults.stringForKey(KEY_LANGUAGE)

    actual fun save(code: String) {
        defaults.setObject(code, forKey = KEY_LANGUAGE)
    }
}

actual fun systemLanguageCode(): String {
    val first = NSLocale.preferredLanguages.firstOrNull() as? String ?: return AppLanguage.ZH.code
    return if (first.startsWith("en")) AppLanguage.EN.code else AppLanguage.ZH.code
}
