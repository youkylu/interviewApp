package com.interview.app.domain.repository

import com.interview.app.domain.model.VoiceStatus

/**
 * 语音转文字引擎契约（双路径策略由实现层决定，UI 无感知）：
 *
 * - 路径 A（Android）：系统 SpeechRecognizer——带语音服务的设备免权限、免下载；
 * - 路径 B（Android，兜底）：sherpa-onnx 离线流式识别，需麦克风权限，模型缺省自动下载；
 * - 桌面 JVM / iOS：暂不支持（isSupported=false），UI 隐藏麦克风按钮。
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
interface VoiceInputEngine {
    /** 当前设备是否支持语音识别（决定 UI 是否显示麦克风按钮） */
    val isSupported: Boolean

    /** 走 [start] 前是否需要先申请麦克风权限 */
    val needsMicPermission: Boolean

    /** 是否已拥有麦克风权限 */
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

/**
 * 语音引擎工厂：引擎实例是「每次会话级」生命周期（用完 destroy），
 * 不能做成 DI 单例，所以由 UI 通过工厂按需创建。
 */
fun interface VoiceInputFactory {
    fun create(): VoiceInputEngine
}
