package com.interview.app.data.chat

import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatRole
import com.interview.app.domain.model.ChatSettings
import com.interview.app.domain.repository.ChatEngine
import com.interview.app.domain.repository.OnDeviceModelController
import com.interview.app.domain.repository.OnDeviceModelInfo
import kotlinx.coroutines.flow.Flow

/**
 * 端侧引擎的领域适配器：把平台 expect 类 [OnDeviceEngine]（只做裸续写）
 * 包装成 domain 层的 [ChatEngine] + [OnDeviceModelController]。
 *
 * 多轮对话在这里统一退化成「拼好的 prompt 文本」：端侧引擎只负责续写，
 * 上下文拼接（ChatML 格式）是数据层细节，ViewModel 不需要知道。
 */
class OnDeviceChatEngine(
    private val engine: OnDeviceEngine = OnDeviceEngine(),
) : ChatEngine, OnDeviceModelController {

    override val isLoaded: Boolean get() = engine.isLoaded

    override suspend fun load(modelPath: String, temperature: Float, maxTokens: Int) =
        engine.load(modelPath, temperature, maxTokens)

    override fun unload() = engine.unload()

    override fun cancel() = engine.cancel()

    override fun stream(settings: ChatSettings, history: List<ChatMessage>): Flow<String> =
        engine.generateStream(buildPrompt(history))

    override fun close() = Unit // 端侧引擎无网络资源，卸载模型走 unload

    /**
     * 端侧引擎没有会话概念，多轮历史在这里拼成一段 prompt。
     * 用 ChatML（Qwen2.5 训练时的格式），停止词已在引擎里配好。
     */
    private fun buildPrompt(history: List<ChatMessage>): String = buildString {
        append("<|im_start|>system\n")
        append("You are a helpful technical interview assistant. Answer concisely in the user's language.")
        append("<|im_end|>\n")
        history.takeLast(10).forEach { msg ->
            val role = if (msg.role == ChatRole.USER) "user" else "assistant"
            append("<|im_start|>$role\n${msg.content}<|im_end|>\n")
        }
        append("<|im_start|>assistant\n")
    }
}

/** [OnDeviceModelInfo] 的平台实现：转发各端 expect 常量，UI 不直接触碰 */
class PlatformOnDeviceModelInfo : OnDeviceModelInfo {
    override val defaultUrl: String get() = onDeviceModelUrlDefault
    override val fileExtension: String get() = onDeviceModelExtension
    override fun defaultDirectory(): String = modelDirectory()
}
