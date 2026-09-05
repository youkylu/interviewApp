package com.interview.app.data.voice

/**
 * 语音输入的中间状态（模型下载等准备工作），UI 据此显示提示文案。
 */
sealed interface VoiceStatus {
    /** 正在检查/准备离线识别模型 */
    data object Preparing : VoiceStatus

    /** 正在下载离线识别模型 */
    data class DownloadingModel(val bytesDownloaded: Long, val totalBytes: Long) : VoiceStatus
}

/**
 * 语音转文字引擎（expect/actual）。双路径策略（2026-09-05 定型）：
 *
 * - **路径 A（Android）**：系统 [android.speech.SpeechRecognizer]——带 Google/厂商语音
 *   服务的设备直接走这条，无需任何权限（不需要 RECORD_AUDIO，识别服务在系统侧收音）。
 * - **路径 B（Android，路径 A 不可用时的兜底）**：sherpa-onnx 离线流式识别
 *   （streaming paraformer bilingual zh-en int8，约 71MB，ModelScope 国内直连下载），
 *   需要麦克风权限；模型文件缺省时自动下载。
 * - 桌面 JVM / iOS：暂不支持，[isSupported] = false，UI 隐藏麦克风按钮。
 *
 * 使用模式（一次会话）：
 * ```
 * voice.start(
 *     onStatus  = { status -> ... },    // 准备阶段状态（仅路径 B 有内容）
 *     onPartial = { partial -> ... },   // 中间结果，实时回调
 *     onFinal   = { text -> ... },      // 识别结束：text = 最终文本；null = 失败/未识别到
 * )
 * voice.stop() // 用户主动结束（也可等静音自动结束）
 * ```
 */
expect class VoiceInput() {
    /** 当前设备是否支持语音识别（决定 UI 是否显示麦克风按钮） */
    val isSupported: Boolean

    /**
     * 走 [start] 前是否需要先申请麦克风权限（路径 B 自己收音，需要 RECORD_AUDIO；
     * 路径 A 走系统服务，不需要）。
     */
    val needsMicPermission: Boolean

    /** 是否已拥有麦克风权限（Android 路径 B 用；其他端恒 true） */
    fun hasMicPermission(): Boolean

    /** 是否正在监听 */
    val isListening: Boolean

    /** 开始监听。重复调用会先取消上一次会话 */
    fun start(
        onStatus: (VoiceStatus) -> Unit,
        onPartial: (String) -> Unit,
        onFinal: (String?) -> Unit,
    )

    /** 主动停止监听（识别结果会照常通过 onFinal 回调） */
    fun stop()

    /** 释放底层资源 */
    fun destroy()
}
