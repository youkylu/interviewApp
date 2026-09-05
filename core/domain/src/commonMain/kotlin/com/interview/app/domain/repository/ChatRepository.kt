package com.interview.app.domain.repository

import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatRole
import kotlinx.coroutines.flow.Flow

/**
 * AI 对话历史仓库契约：只管消息的持久化读写。
 * 生成逻辑（远程流式 / 端侧推理）在 [ChatEngine]，由 ChatViewModel 编排。
 */
interface ChatRepository {

    fun observeMessages(): Flow<List<ChatMessage>>

    /** 追加一条消息（立即落库），返回带 id 与时间戳的完整对象 */
    suspend fun append(role: ChatRole, content: String, fromOnDevice: Boolean = false): ChatMessage

    /** 清空整个会话 */
    suspend fun clear()

    suspend fun count(): Int
}
