package com.interview.app.core.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Kotlin/Native 没有公开的 Dispatchers.IO（在 native 目标里是 internal），
 * 用 Default 顶替：Native 的 Default 背后本身就是多线程工作池。
 */
actual val platformIoDispatcher: CoroutineDispatcher = Dispatchers.Default
