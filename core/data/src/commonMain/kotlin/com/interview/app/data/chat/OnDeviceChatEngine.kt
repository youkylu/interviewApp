package com.interview.app.data.chat

import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatSettings
import com.interview.app.domain.repository.ChatEngine
import com.interview.app.domain.repository.OnDeviceModelController
import com.interview.app.domain.repository.OnDeviceModelInfo
import kotlinx.coroutines.flow.Flow

/**
 * 端侧引擎的领域适配器：把平台 expect 类 [OnDeviceEngine] 包装成 domain 层的
 * [ChatEngine] + [OnDeviceModelController]。
 *
 * 这里只负责**裁剪历史**（控制上下文长度），不负责渲染成文本——
 * 各端模板能力不同（Android 有 chat template，桌面没有），渲染交给 [OnDeviceEngine] 的 actual。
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
        engine.generateStream(trimHistory(history, contextBudget(settings)))

    override fun close() = Unit // 端侧引擎无网络资源，卸载模型走 unload

    /**
     * 上下文预算是**硬上限**：prompt 的 token 数一旦 >= 模型的 maxContextTokens，LiteRT-LM 直接抛
     * `INVALID_ARGUMENT: Input token ids are too long`，一个 token 都不生成。
     *
     * 优先用模型自报的真实窗口（[OnDeviceEngine.contextTokens]），拿不到才退回用户的 maxTokens。
     * 两者语义不同：设置里的 maxTokens 是"期望值"（远程 API 的 max_tokens 也用它），
     * 可能远大于端侧模型的能力——例如静态 KV 的 `.litertlm` 只有 1280。
     */
    private fun contextBudget(settings: ChatSettings): Int {
        val real = engine.contextTokens
        return if (real > 0) real else settings.maxTokens
    }
}

/**
 * 按字符预算裁剪历史：从最新往回挑，装不下就停（保留最近上下文，丢最旧的）。
 *
 * 预算取上下文窗口的 60%（剩下 40% 留给输出，否则模型刚开口就触顶），
 * 并固定不计 tokenizer、用「1 字符 ≈ 1 token」的保守估计（中文成立，英文偏保守），
 * 宁可少留一轮历史，也不要整轮崩溃。
 */
private fun trimHistory(history: List<ChatMessage>, contextTokens: Int): List<ChatMessage> {
    if (history.isEmpty()) return history
    val budgetChars =
        (contextTokens.coerceAtLeast(MIN_CONTEXT_TOKENS) * CONTEXT_BUDGET_RATIO).toInt()
    // 每条消息的模板包装（<|im_start|>role\n … <|im_end|>\n）折算成字符的粗估开销
    val perMessageOverhead = 24
    var usedChars = ON_DEVICE_SYSTEM_PROMPT.length
    val kept = ArrayList<ChatMessage>(MAX_HISTORY_MESSAGES)
    for (msg in history.takeLast(MAX_HISTORY_MESSAGES).asReversed()) {
        val cost = msg.content.length + perMessageOverhead
        // 至少保留最近一条：它自己超预算时也照发，否则模型没有可回答的问题
        if (kept.isNotEmpty() && usedChars + cost > budgetChars) break
        usedChars += cost
        kept.add(msg)
    }
    return kept.asReversed()
}

/** 最多回看的历史条数（原来是 takeLast(10)，防止无限增长） */
private const val MAX_HISTORY_MESSAGES = 10

/** prompt 可占用的上下文比例，其余留给生成 */
private const val CONTEXT_BUDGET_RATIO = 0.6

/** 上下文被设得过小（如 1）时，至少按这个量给 budget，避免预算为 0 直接丢光历史 */
private const val MIN_CONTEXT_TOKENS = 512

/** [OnDeviceModelInfo] 的平台实现：转发各端 expect 常量，UI 不直接触碰 */
class PlatformOnDeviceModelInfo : OnDeviceModelInfo {
    override val defaultUrl: String get() = onDeviceModelUrlDefault
    override val fileExtension: String get() = onDeviceModelExtension
    override fun defaultDirectory(): String = modelDirectory()
}
