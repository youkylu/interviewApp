package com.interview.app.data.chat

import com.interview.app.data.db.ChatMessageDao
import com.interview.app.data.db.ChatMessageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 消息表到 domain 的映射（放同文件，避免为两个字段单开 Mappers 文件） */
private fun ChatMessageEntity.toDomain(): ChatMessage =
    ChatMessage(
        id = id,
        role = ChatRole.valueOf(role.uppercase()),
        content = content,
        createdAt = createdAt,
        fromOnDevice = fromOnDevice,
    )

/**
 * AI 对话仓库：消息历史的持久化读写。
 * 生成逻辑（远程流式 / 端侧推理）不在这里——由 ChatViewModel 编排，仓库只管落库。
 */
class ChatRepository(private val dao: ChatMessageDao) {

    fun observeMessages(): Flow<List<ChatMessage>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    /** 追加一条消息（立即落库），返回带 id 与时间戳的完整对象 */
    suspend fun append(role: ChatRole, content: String, fromOnDevice: Boolean = false): ChatMessage {
        val now = currentTimeMillis()
        val id = dao.insert(
            ChatMessageEntity(
                role = role.name.lowercase(),
                content = content,
                createdAt = now,
                fromOnDevice = fromOnDevice,
            ),
        )
        return ChatMessage(id = id, role = role, content = content, createdAt = now, fromOnDevice = fromOnDevice)
    }

    /** 清空整个会话 */
    suspend fun clear() = dao.clearAll()

    suspend fun count(): Int = dao.count()
}

/** 各端 actual：epoch 毫秒时间戳（commonMain 没有统一时钟 API） */
expect fun currentTimeMillis(): Long
