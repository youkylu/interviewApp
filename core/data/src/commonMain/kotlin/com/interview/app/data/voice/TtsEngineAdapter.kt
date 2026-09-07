package com.interview.app.data.voice

import com.interview.app.domain.repository.TtsEngine
import com.interview.app.domain.repository.TtsEngineFactory
import com.interview.app.domain.repository.TtsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 把平台裸实现 [TtsPlayer]（回调风格）包装成 domain 的 [TtsEngine]
 * （StateFlow 风格）。状态回调可能来自工作线程，MutableStateFlow.value
 * 赋值本身线程安全，无需额外同步。
 */
class TtsEngineAdapter(
    private val impl: TtsPlayer = TtsPlayer(),
) : TtsEngine {

    private val mutableState = MutableStateFlow<TtsState>(TtsState.Idle)

    override val isSupported: Boolean get() = impl.isSupported

    override val state: StateFlow<TtsState> = mutableState.asStateFlow()

    override fun speak(segments: List<String>, speed: Float) {
        mutableState.value = TtsState.Preparing
        impl.speak(segments, speed) { newState -> mutableState.value = newState }
    }

    override fun stop() {
        impl.stop()
        // 立即回 Idle：实现层随后还会补一个 Stopped 终态，UI 两者都视为「不在播」
        if (mutableState.value is TtsState.Speaking ||
            mutableState.value is TtsState.Downloading
        ) {
            mutableState.value = TtsState.Idle
        }
    }

    override fun shutdown() {
        impl.shutdown()
        mutableState.value = TtsState.Idle
    }
}

/**
 * [TtsEngineFactory] 的平台实现：每次 [create] 产出一个新的引擎实例
 * （调用方负责 shutdown），而工厂自身无状态、全局一份即可。
 *
 * [isSupported] 直接委托给平台层常量 [isTtsSupported]，不创建任何实例。
 */
class TtsEngineFactoryImpl : TtsEngineFactory {

    override val isSupported: Boolean get() = isTtsSupported

    override fun create(): TtsEngine = TtsEngineAdapter(TtsPlayer())
}
