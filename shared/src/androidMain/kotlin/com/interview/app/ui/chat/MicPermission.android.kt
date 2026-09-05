package com.interview.app.ui.chat

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

/**
 * Android actual：用 Activity Result API 弹系统麦克风权限对话框。
 * 连续两次拒绝后系统会自动给「不再询问」态，用户需去设置里开——这是平台行为。
 */
@Composable
actual fun rememberMicPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> onResult(granted) }
    return { launcher.launch(Manifest.permission.RECORD_AUDIO) }
}
