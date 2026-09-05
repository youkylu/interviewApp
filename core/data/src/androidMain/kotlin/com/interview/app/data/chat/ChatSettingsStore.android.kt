package com.interview.app.data.chat

import com.interview.app.core.platform.AppContextHolder
import com.interview.app.domain.model.ChatSettings
import kotlinx.serialization.json.Json

private const val PREFS_NAME = "chat_settings"
private const val KEY_SETTINGS = "settings_json"

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Android actual：SharedPreferences 存序列化 JSON */
actual class ChatSettingsStore {
    private val prefs
        get() = AppContextHolder.require().getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)

    actual fun load(): ChatSettings =
        prefs.getString(KEY_SETTINGS, null)
            ?.let { runCatching { json.decodeFromString<ChatSettings>(it) }.getOrNull() }
            ?: ChatSettings.DEFAULT

    actual fun save(settings: ChatSettings) {
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(settings)).apply()
    }
}
