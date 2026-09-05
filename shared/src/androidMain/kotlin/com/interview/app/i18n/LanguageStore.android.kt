package com.interview.app.i18n

import android.content.Context
import com.interview.app.data.db.appContext
import java.util.Locale

private const val PREFS_NAME = "interview_settings"
private const val KEY_LANGUAGE = "language"

/**
 * Android actual：SharedPreferences。
 * Context 由 Application.onCreate 里的 setAppContext() 注入（与 Room 的 DatabaseBuilder 同源）。
 */
actual class LanguageStore {
    private val prefs get() = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    actual fun getSavedCode(): String? = prefs.getString(KEY_LANGUAGE, null)

    actual fun save(code: String) {
        prefs.edit().putString(KEY_LANGUAGE, code).apply()
    }
}

actual fun systemLanguageCode(): String =
    if (Locale.getDefault().language.startsWith("en")) AppLanguage.EN.code else AppLanguage.ZH.code
