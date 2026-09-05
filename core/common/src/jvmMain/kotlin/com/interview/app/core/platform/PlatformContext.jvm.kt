package com.interview.app.core.platform

/** 桌面 JVM：无系统上下文概念，占位类型 */
actual abstract class PlatformContext

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
