package com.interview.app.core.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * 协程调度器约定：数据层不直接引用 Dispatchers 单例，统一从这里取——
 * 未来要做主线程注入、测试调度器替换时，只换这一个实现。
 */
interface DispatcherProvider {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
}

/**
 * 平台 IO 调度器。`Dispatchers.IO` 只存在于 JVM/Android——Kotlin/Native 上它是
 * internal（common 源集里引用会直接编译失败），所以按平台 expect/actual：
 * - JVM / Android：真 IO 调度器，阻塞任务可弹性扩线程
 * - iOS / Native：退回 Default（Native 的 Default 本身就是多线程工作池）
 */
expect val platformIoDispatcher: CoroutineDispatcher

class DefaultDispatcherProvider : DispatcherProvider {
    override val io: CoroutineDispatcher get() = platformIoDispatcher
    override val default: CoroutineDispatcher get() = Dispatchers.Default
}
