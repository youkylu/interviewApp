package com.interview.app.i18n

import java.util.Locale
import java.util.prefs.Preferences

private const val NODE = "com/interview/app"
private const val KEY_LANGUAGE = "language"

/** 桌面端（Windows / macOS / Linux）actual：java.util.prefs，存在用户目录下，免文件权限问题 */
actual class LanguageStore {
    private val prefs get() = Preferences.userRoot().node(NODE)

    actual fun getSavedCode(): String? = prefs.get(KEY_LANGUAGE, null)

    actual fun save(code: String) {
        prefs.put(KEY_LANGUAGE, code)
        prefs.flush()
    }
}

actual fun systemLanguageCode(): String =
    if (Locale.getDefault().language.startsWith("en")) AppLanguage.EN.code else AppLanguage.ZH.code
