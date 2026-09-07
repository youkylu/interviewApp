package com.interview.app.data.voice

import com.interview.app.domain.repository.TtsState

/**
 * iOS actual：占位实现（与 VoiceInput.ios.kt 同策略）。
 * 真实实现应走 AVSpeechSynthesizer（AVFoundation），需要 Xcode/cinterop 环境，
 * 当前机器无 Xcode 无法编译验证。
 */
actual class TtsPlayer actual constructor() {

    actual val isSupported: Boolean = false

    actual fun speak(
        segments: List<String>,
        speed: Float,
        onState: (TtsState) -> Unit,
    ) {
        onState(TtsState.Error("iOS TTS 暂未实现"))
    }

    actual fun stop() = Unit

    actual fun shutdown() = Unit
}

actual val isTtsSupported: Boolean = false
