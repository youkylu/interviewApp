package com.interview.app.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** 对话消息。当前只保留一个全局会话（面试题 App 的 AI 助手场景足够） */
@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** user / assistant */
    val role: String,
    val content: String,
    val createdAt: Long,
    /** 该条 assistant 回复是否来自端侧模型 */
    val fromOnDevice: Boolean = false,
)
