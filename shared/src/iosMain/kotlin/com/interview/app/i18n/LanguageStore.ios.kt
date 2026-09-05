package com.interview.app.i18n

import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults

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
