package com.interview.app.data.chat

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

    actual suspend fun load(modelPath: String, temperature: Float, maxTokens: Int) {
        throw NotImplementedError("iOS 端侧推理尚未接入：请使用远程大模型（设置页配置 API）")
    }

    actual fun unload() = Unit

    actual fun cancel() = Unit

    actual fun generateStream(prompt: String): Flow<String> =
        flow {
            throw NotImplementedError("iOS 端侧推理尚未接入：请使用远程大模型（设置页配置 API）")
        }
}

/**
 * iOS 默认模型：同样用 litert-community 的 Qwen2.5-0.5B（.task 格式，与 Android 相同），
 * 接入 MediaPipe iOS 后可直接复用。
 */
actual val onDeviceModelUrlDefault: String =
    "https://hf-mirror.com/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"

actual val onDeviceModelExtension: String = ".task"

/** iOS：Documents/models 目录 */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
actual fun modelDirectory(): String {
    val dir = platform.Foundation.NSHomeDirectory() + "/Documents/models"
    // NSFileManager 建目录（kotlinx-io 的 createDirectories 交给下载器做，这里保证目录存在）
    val fm = platform.Foundation.NSFileManager.defaultManager
    fm.createDirectoryAtPath(dir, true, null, null)
    return dir
}
