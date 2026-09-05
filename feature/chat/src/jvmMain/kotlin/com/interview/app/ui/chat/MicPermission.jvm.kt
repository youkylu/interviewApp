package com.interview.app.ui.chat

import androidx.compose.runtime.Composable

/** 桌面 JVM actual：无运行时权限概念，空实现 */
@Composable
actual fun rememberMicPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit {
    return { onResult(true) }
}
