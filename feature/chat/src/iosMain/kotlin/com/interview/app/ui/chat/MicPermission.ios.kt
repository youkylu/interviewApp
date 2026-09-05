package com.interview.app.ui.chat

import androidx.compose.runtime.Composable

/** iOS actual：占位（权限要走 Info.plist + AVAudioSession，待有 Xcode 环境实现） */
@Composable
actual fun rememberMicPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit {
    return { onResult(true) }
}
