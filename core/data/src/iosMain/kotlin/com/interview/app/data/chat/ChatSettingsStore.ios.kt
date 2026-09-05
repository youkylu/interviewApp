package com.interview.app.data.chat

import com.interview.app.domain.model.ChatSettings
import kotlinx.serialization.json.Json
import platform.Foundation.NSUserDefaults

private const val KEY_SETTINGS = "chat_settings_json"

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** iOS actual：NSUserDefaults */
actual class ChatSettingsStore {
    private val defaults get() = NSUserDefaults.standardUserDefaults

    actual fun load(): ChatSettings =
        defaults.stringForKey(KEY_SETTINGS)
            ?.let { runCatching { json.decodeFromString<ChatSettings>(it) }.getOrNull() }
            ?: ChatSettings.DEFAULT

    actual fun save(settings: ChatSettings) {
        defaults.setObject(json.encodeToString(settings), forKey = KEY_SETTINGS)
    }
}

    (platform.Foundation.NSDate().timeIntervalSince1970 * 1000).toLong()
