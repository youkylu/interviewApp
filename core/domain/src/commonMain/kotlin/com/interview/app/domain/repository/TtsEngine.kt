package com.interview.app.domain.repository

import kotlinx.coroutines.flow.StateFlow

/**
 * TTS 语音播放的状态机，UI 据此切换播放/停止图标与进度提示。
 * [state] 以 StateFlow 对外暴露，回调线程安全（实现层保证赋值线程安全）。
 */
sealed interface TtsState {
    /** 空闲：无任何播放任务 */
    data object Idle : TtsState

    /** 引擎初始化 / 模型解包中 */
    data object Preparing : TtsState

    /** 正在下载离线 TTS 模型（仅 Android 离线引擎） */
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : TtsState {
        /** 0..1 的进度；总量未知时为 -1f */
        val fraction: Float
            get() = if (totalBytes > 0) bytesDownloaded.toFloat() / totalBytes else -1f
    }

    /** 正在朗读第 [segmentIndex] 段（0 起） */
    data class Speaking(val segmentIndex: Int) : TtsState

    /**
     * 失败（模型下载失败 / 引擎初始化失败等）。
     *
     * 注：播完不设独立终态，直接回 [Idle] —— 「不在播」对 UI 而言就是空闲，
     * 多一个终态只会让按钮停在停止态不复位。
     */
    data class Error(val message: String) : TtsState
}

/**
 * TTS 语音播放引擎契约：
 *
 * - Android：sherpa-onnx 离线 TTS（vits-melo-tts-zh_en 中英混合模型，首次播放自动下载）；
 * - 桌面 JVM：macOS `say` / Windows SAPI 命令行（系统自带、零依赖）；
 * - iOS：暂不支持（isSupported=false），UI 隐藏播放按钮。
 *
 * 使用模式：
 * ```
 * tts.speak(segments, speed)   // 段队列连播；状态经 [state] 流出
 * tts.stop()                   // 随时打断
 * tts.shutdown()               // 页面销毁时释放
 * ```
 * 与 [VoiceInputEngine] 的「会话级工厂」不同，TTS 引擎自带全局模型缓存，
 * 这里按「页面级创建、onCleared 释放」使用。
 */
interface TtsEngine {
    /** 当前端是否支持语音播放（决定 UI 是否显示播放按钮） */
    val isSupported: Boolean

    /** 播放状态流 */
    val state: StateFlow<TtsState>

    /** 播放段队列（顺序连播）。重复调用会先打断上一轮 */
    fun speak(segments: List<String>, speed: Float)

    /** 停止当前播放（下载/合成/发声全部打断） */
    fun stop()

    /** 释放底层资源；释放后引擎不可再用 */
    fun shutdown()
}

/**
 * TTS 引擎工厂：feature 只依赖这个契约，不感知任何平台实现。
 *
 * **为什么不是 `fun interface`**：工厂除 `create()` 外还要能回答「当前端支不支持」，
 * 且这个回答必须在**不创建引擎实例**的前提下给出——否则 UI 为了判断要不要显示
 * 播放按钮而 `create()` 出来的实例，就没有人负责 `shutdown()` 了。
 */
interface TtsEngineFactory {

    /** 当前端是否支持语音播放（纯查询，无副作用、不分配资源） */
    val isSupported: Boolean

    /** 创建一个页面级引擎实例；调用方负责在页面销毁时 [TtsEngine.shutdown] */
    fun create(): TtsEngine
}
