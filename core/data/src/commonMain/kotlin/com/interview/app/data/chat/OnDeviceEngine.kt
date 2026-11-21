package com.interview.app.data.chat

import com.interview.app.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow

/**
 * 端侧大模型推理引擎（各端 actual 实现）。
 *
 * - Android：LiteRT-LM（`.litertlm`）
 * - 桌面 JVM：llama.cpp 的 Java 绑定（`.gguf`）
 * - iOS：暂未接入（需 cinterop + 真机验证），actual 会抛出明确提示，不影响其余功能。
 *
 * ## 为什么这里收的是「结构化历史」而不是拼好的 prompt 字符串
 *
 * 两端的模板能力不同，拼好的字符串只能在其中一端正确：
 * - **Android（LiteRT-LM）自带模型内的 chat template**：把 `<|im_start|>…` 当普通文本再发一遍，
 *   运行时会**再套一层模板**（`<|im_start|>user` 里嵌一层 `<|im_start|>system`），
 *   既浪费上下文又让 0.6B 这类小模型答非所问。正确做法是把 system 交给
 *   `ConversationConfig.systemInstruction`、历史交给 `initialMessages`，由它按模型自带模板渲染。
 * - **桌面（llama.cpp）没有模板层**：只有一段裸文本，必须自己拼 ChatML。
 *
 * 所以「本轮要发什么」上收到这里，由各端 actual 决定怎么渲染。
 */
expect class OnDeviceEngine() {
    /** 模型是否已加载（未加载时 generateStream 会直接报错） */
    val isLoaded: Boolean

    /** 当前已加载的模型路径，未加载为空串 */
    val loadedModelPath: String

    /**
     * 模型真实的上下文窗口（token 数），未知为 0。
     *
     * 对话层用它来裁剪历史：这是**硬上限**，prompt 一旦越界运行时会直接抛
     * `INVALID_ARGUMENT: Input token ids are too long`，一个 token 都不生成。
     * Android 从 `.litertlm` 的 `ModelInfo.maxContextTokens()` 读（不是设置里的 maxTokens，
     * 后者只是用户期望值，可能大于模型能力）。
     */
    val contextTokens: Int

    /**
     * 加载模型。耗时操作，必须在 IO 线程调用。
     * 失败会抛异常，由调用方转成错误提示。
     */
    suspend fun load(modelPath: String, temperature: Float, maxTokens: Int)

    fun unload()

    /** 中断当前生成（不卸载模型） */
    fun cancel()

    /**
     * 流式生成：`history` 是**含本轮用户消息**的完整对话（最后一条必须是 USER）。
     * 产出的是**增量**文本（只发新产生的那一段，不是累积全文）。
     * 生成结束或出错时流关闭；调用 [cancel] 也会让流尽快结束。
     */
    fun generateStream(history: List<ChatMessage>): Flow<String>
}

/**
 * 端侧系统提示词。两端共用同一份，避免"Android 走 systemInstruction、桌面拼进 ChatML"时两处文案漂移。
 */
internal const val ON_DEVICE_SYSTEM_PROMPT =
    "You are a helpful technical interview assistant. Answer concisely in the user's language."

/**
 * 端侧模型默认下载地址与文件后缀：
 * Android 用 LiteRT-LM 的 .litertlm，桌面 JVM 用 llama.cpp 的 .gguf。
 */
expect val onDeviceModelUrlDefault: String

expect val onDeviceModelExtension: String

/** 端侧模型默认存放目录（绝对路径），不存在时由下载器负责创建 */
expect fun modelDirectory(): String
