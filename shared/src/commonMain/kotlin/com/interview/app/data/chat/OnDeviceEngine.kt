package com.interview.app.data.chat

import kotlinx.coroutines.flow.Flow

/**
 * 端侧大模型推理引擎（各端 actual 实现）。
 *
 * - Android：MediaPipe LLM Inference API（Gemma 等 .task 模型）
 * - 桌面 JVM：llama.cpp 的 Java 绑定（GGUF 模型）
 * - iOS：暂未接入（MediaPipe 需要 CocoaPod + cinterop，本机无 Xcode 无法验证），
 *   actual 会给出明确提示，不影响其余功能。
 *
 * 多轮对话在这里统一退化成「拼好的 prompt 文本」：端侧引擎只负责续写，
 * 上下文拼接由 [com.interview.app.ui.chat.ChatViewModel] 负责。
 */
expect class OnDeviceEngine() {
    /** 模型是否已加载（未加载时 generateStream 会直接报错） */
    val isLoaded: Boolean

    /** 当前已加载的模型路径，未加载为空串 */
    val loadedModelPath: String

    /**
     * 加载模型。耗时操作，必须在 IO 线程调用。
     * 失败会抛异常，由调用方转成错误提示。
     */
    suspend fun load(modelPath: String, temperature: Float, maxTokens: Int)

    fun unload()

    /** 中断当前生成（不卸载模型） */
    fun cancel()

    /**
     * 流式生成：产出**增量**文本（只发新产生的那一段，不是累积全文）。
     * 生成结束或出错时流关闭；调用 [cancel] 也会让流尽快结束。
     */
    fun generateStream(prompt: String): Flow<String>
}

/**
 * 端侧模型默认下载地址与文件后缀：
 * Android 用 MediaPipe 的 .task 格式，桌面 JVM 用 llama.cpp 的 .gguf 格式。
 */
expect val onDeviceModelUrlDefault: String

expect val onDeviceModelExtension: String

/** 端侧模型默认存放目录（绝对路径），不存在时由下载器负责创建 */
expect fun modelDirectory(): String
