package com.interview.app.data.chat

import com.interview.app.domain.model.ChatSettings

/**
 * 对话配置的持久化（各端 actual）。
 * 配置整体序列化成 JSON 存一个 key，结构演进时向后兼容（缺字段用默认值）。
 */
expect class ChatSettingsStore() {
    fun load(): ChatSettings
    fun save(settings: ChatSettings)
}
