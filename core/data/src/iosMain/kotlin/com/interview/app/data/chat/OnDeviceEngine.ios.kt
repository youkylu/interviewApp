package com.interview.app.data.chat

import com.interview.app.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * iOS actual（占位）：MediaPipe LLM Inference 需要 CocoaPod 依赖 + cinterop 桥接，
 * 本机无 Xcode 无法编译验证，因此先给出明确的功能占位——
 * 不影响远程大模型对话（远程走 Ktor Darwin 引擎，commonMain 实现）。
 *
 * 后续接入路径：
 * 1. iosApp 通过 CocoaPods 引入 `GoogleMediaPipeLLMInference`（或 tasks-genai 的 iOS pod）；
 * 2. shared 的 iosMain 开 cinterop（build.gradle.kts 加 cocoapods 插件与 pod 配置）；
 * 3. 在这里用同样的「增量差值 + Mutex 串行」模式包装 Objective-C 的 LlmInference API。
 */
actual class OnDeviceEngine {
    actual val isLoaded: Boolean get() = false
    actual val loadedModelPath: String get() = ""
    actual val contextTokens: Int get() = 0

    actual suspend fun load(modelPath: String, temperature: Float, maxTokens: Int) {
        throw NotImplementedError("iOS 端侧推理尚未接入：请使用远程大模型（设置页配置 API）")
    }

    actual fun unload() = Unit

    actual fun cancel() = Unit

    actual fun generateStream(history: List<ChatMessage>): Flow<String> =
        flow {
            throw NotImplementedError("iOS 端侧推理尚未接入：请使用远程大模型（设置页配置 API）")
        }
}

/**
 * iOS 默认模型：与 Android 用同一份 litert-community 产物（.litertlm），
 * 接入 LiteRT-LM 的 Swift/Kotlin 桥后再复用。
 */
actual val onDeviceModelUrlDefault: String =
    "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm"

actual val onDeviceModelExtension: String = ".litertlm"

/** iOS：Documents/models 目录 */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
actual fun modelDirectory(): String {
    val dir = platform.Foundation.NSHomeDirectory() + "/Documents/models"
    // NSFileManager 建目录（kotlinx-io 的 createDirectories 交给下载器做，这里保证目录存在）
    val fm = platform.Foundation.NSFileManager.defaultManager
    fm.createDirectoryAtPath(dir, true, null, null)
    return dir
}
