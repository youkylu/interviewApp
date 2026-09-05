package com.interview.app.core.platform

actual typealias PlatformContext = android.content.Context

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
