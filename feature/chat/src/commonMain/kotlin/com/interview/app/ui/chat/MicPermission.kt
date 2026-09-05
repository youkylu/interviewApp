package com.interview.app.ui.chat

import androidx.compose.runtime.Composable

/**
 * 麦克风权限申请（expect/actual）。
 *
 * 返回一个「发起申请」的函数；申请结果通过 [onResult] 回调（true = 用户同意）。
 * 非 Android 平台没有权限概念，触发函数为空操作且恒回调 true。
 */
@Composable
expect fun rememberMicPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit
