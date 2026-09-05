package com.interview.app.domain.repository

import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatSettings
import com.interview.app.domain.model.DownloadProgress
import kotlinx.coroutines.flow.Flow

/**
 * 大模型对话引擎契约：远程 OpenAI 兼容 API 与端侧本地模型实现同一接口，
 * ChatViewModel 只做「选引擎 + 编排流」，不感知任何具体框架（Ktor / MediaPipe / llama.cpp）。
 */
interface ChatEngine {

    /**
     * 流式生成：产出**增量**文本（只发新产生的那一段）。
     * 结束或出错时流关闭；取消 Flow 会中断生成。
     * 失败抛异常，由上层转成错误提示（或触发另一路引擎兜底）。
     */
    fun stream(settings: ChatSettings, history: List<ChatMessage>): Flow<String>

    /** 释放引擎持有的资源（HttpClient / 已加载模型等） */
    fun close()
}

/**
 * 端侧模型的生命周期控制（加载 / 卸载 / 中断）。
 * 与 [ChatEngine] 拆开：加载模型是重操作，只有端侧引擎支持，UI 按需注入。
 */
interface OnDeviceModelController {
    /** 模型是否已加载（未加载时 stream 会直接报错） */
    val isLoaded: Boolean

    /** 加载模型。耗时操作，失败抛异常 */
    suspend fun load(modelPath: String, temperature: Float, maxTokens: Int)

    fun unload()

    /** 中断当前生成（不卸载模型） */
    fun cancel()
}

/** 端侧模型文件下载器契约（写入 .part 临时文件 + 原子改名是实现细节） */
interface ModelDownloader {
    fun download(url: String, targetFile: String): Flow<DownloadProgress>
}

/**
 * 端侧模型的平台元信息：默认下载地址、文件后缀（.task / .gguf）、默认存放目录。
 * UI 层用它展示「默认模型下载」入口，不直接接触平台路径逻辑。
 */
interface OnDeviceModelInfo {
    val defaultUrl: String
    val fileExtension: String
    fun defaultDirectory(): String
}

/**
 * 对话配置持久化契约。整个 App 一份，各端存偏好（SharedPreferences / java.util.prefs / NSUserDefaults）。
 */
interface ChatSettingsStore {
    fun load(): ChatSettings
    fun save(settings: ChatSettings)
}
