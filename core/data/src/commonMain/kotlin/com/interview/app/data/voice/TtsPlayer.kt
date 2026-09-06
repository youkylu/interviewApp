package com.interview.app.data.voice

import com.interview.app.domain.repository.TtsState

/**
 * TTS 语音播放的裸平台实现（expect/actual）。
 * 只做「读一段文字发一声」，不带任何状态机——状态流转由 [TtsEngineAdapter] 包装成
 * domain 的 StateFlow；模型下载/解包是 Android 实现的内部细节。
 *
 * 回调线程：onState 可能在工作线程被调用，消费方必须线程安全
 * （StateFlow.value 赋值本身线程安全，VM collect 回主线程）。
 */
expect class TtsPlayer() {
    /** 当前端是否支持语音播放 */
    val isSupported: Boolean

    /** 播放段队列（顺序连播）。重复调用会先打断上一轮 */
    fun speak(segments: List<String>, speed: Float, onState: (TtsState) -> Unit)

    /** 停止当前播放（下载/合成/发声全部打断） */
    fun stop()

    /** 释放底层资源；释放后不可再用 */
    fun shutdown()
}
