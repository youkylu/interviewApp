package com.interview.app.data.chat

import kotlinx.serialization.json.Json
import java.util.prefs.Preferences

private const val NODE = "com/interview/app/chat"
private const val KEY_SETTINGS = "settings_json"

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** 桌面 JVM actual：java.util.prefs（与 LanguageStore 同套路，免文件权限问题） */
actual class ChatSettingsStore {
    private val prefs get() = Preferences.userRoot().node(NODE)

    actual fun load(): ChatSettings =
        prefs.get(KEY_SETTINGS, null)
            ?.let { runCatching { json.decodeFromString<ChatSettings>(it) }.getOrNull() }
            ?: ChatSettings.DEFAULT

    actual fun save(settings: ChatSettings) {
        prefs.put(KEY_SETTINGS, json.encodeToString(settings))
        prefs.flush()
    }
}

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
