package com.interview.app.data.voice

import com.interview.app.domain.model.VoiceStatus

/**
 * 桌面 JVM actual：JVM 没有开箱即用的系统语音识别（macOS Speech 框架要走 cinterop，
 * Windows 要 SAPI COM 绑定），暂不支持——UI 根据 [isSupported] 隐藏麦克风按钮。
 */
actual class VoiceInput actual constructor() {

    actual val isSupported: Boolean = false

    actual val needsMicPermission: Boolean = false

    actual fun hasMicPermission(): Boolean = true

    actual val isListening: Boolean = false

    actual fun start(
        onStatus: (VoiceStatus) -> Unit,
        onPartial: (String) -> Unit,
        onFinal: (String?) -> Unit,
    ) {
        onFinal(null)
    }

    actual fun stop() {}

    actual fun destroy() {}
}
