package com.interview.app.data.chat

import com.interview.app.core.platform.currentTimeMillis
import com.interview.app.data.db.ChatMessageDao
import com.interview.app.data.db.ChatMessageEntity
import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatRole
import com.interview.app.domain.repository.ChatRepository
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
 * [ChatRepository] 的 Room 实现：AI 对话历史的持久化读写。
 * 生成逻辑（远程流式 / 端侧推理）在 [ChatEngine]，由 ChatViewModel 编排，仓库只管落库。
 */
class ChatRepositoryImpl(private val dao: ChatMessageDao) : ChatRepository {

    override fun observeMessages(): Flow<List<ChatMessage>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun append(role: ChatRole, content: String, fromOnDevice: Boolean): ChatMessage {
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

    override suspend fun clear() = dao.clearAll()

    override suspend fun count(): Int = dao.count()
}
