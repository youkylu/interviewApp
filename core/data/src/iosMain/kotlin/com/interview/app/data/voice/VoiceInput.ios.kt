package com.interview.app.data.voice

import com.interview.app.domain.model.VoiceStatus

/**
 * iOS actual：占位实现（与 OnDeviceEngine.ios.kt 同策略）。
 * 真实实现应走 SFSpeechRecognizer（Speech framework），需要 Xcode/cinterop 环境，
 * 当前机器无 Xcode 无法编译验证。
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
