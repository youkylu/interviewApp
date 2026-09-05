package com.interview.app.data.voice

import com.interview.app.domain.model.VoiceStatus
import com.interview.app.domain.repository.VoiceInputEngine

/**
 * [VoiceInputEngine]（domain 接口）与平台 expect 类 [VoiceInput] 的适配器。
 * 平台 actual 无需感知 domain 接口，接口演进只改这一处。
 */
class VoiceInputAdapter(
    private val impl: VoiceInput = VoiceInput(),
) : VoiceInputEngine {

    override val isSupported: Boolean get() = impl.isSupported

    override val needsMicPermission: Boolean get() = impl.needsMicPermission

    override fun hasMicPermission(): Boolean = impl.hasMicPermission()

    override val isListening: Boolean get() = impl.isListening

    override fun start(
        onStatus: (VoiceStatus) -> Unit,
        onPartial: (String) -> Unit,
        onFinal: (String?) -> Unit,
    ) = impl.start(onStatus, onPartial, onFinal)

    override fun stop() = impl.stop()

    override fun destroy() = impl.destroy()
}
