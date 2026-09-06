package com.interview.app.domain.model

import kotlinx.serialization.Serializable

/** 对话消息角色 */
enum class ChatRole { USER, ASSISTANT }

/**
 * 对话消息（domain 层）。
 * 持久化到 Room 的 chat_messages 表，App 重启后对话还在。
 */
data class ChatMessage(
    val id: Long = 0,
    val role: ChatRole,
    val content: String,
    val createdAt: Long = 0,
    /** 这条回复来自端侧模型还是远程大模型（只对 ASSISTANT 有意义） */
    val fromOnDevice: Boolean = false,
)

/** 大模型来源：远程 OpenAI 兼容 API，或端侧本地模型 */
enum class ChatSource { REMOTE, ON_DEVICE }

/**
 * 对话配置。整个 App 一份，持久化到各端偏好存储。
 *
 * - 远程：任意 OpenAI 兼容服务（官方 API / Ollama / vLLM / 各种中转），填 baseUrl + key + 模型名即可
 * - 端侧：Android 用 MediaPipe（.task），桌面 JVM 用 llama.cpp（.gguf），模型文件路径可下载也可手动填
 */
@Serializable
data class ChatSettings(
    /** 当前使用的推理来源 */
    val source: ChatSource = ChatSource.REMOTE,
    // ---- 远程大模型 ----
    /** OpenAI 兼容 base url，如 https://api.openai.com/v1 或 http://localhost:11434/v1 */
    val remoteBaseUrl: String = "",
    val remoteApiKey: String = "",
    val remoteModel: String = "",
    // ---- 通用生成参数（远程 / 端侧共用语义）----
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    // ---- 端侧模型 ----
    /** 已下载/手动指定的本地模型文件绝对路径，空串表示还没有 */
    val onDeviceModelPath: String = "",
    // ---- TTS 语音播放 ----
    /** 朗读语速倍率：1.0 = 正常速度 */
    val ttsSpeed: Float = 1.0f,
) {
    companion object {
        val DEFAULT = ChatSettings()
    }
}
