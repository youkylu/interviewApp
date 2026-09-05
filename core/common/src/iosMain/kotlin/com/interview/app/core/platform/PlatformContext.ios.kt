package com.interview.app.core.platform

import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

/** iOS：占位类型（后续接 CocoaPod 能力时可替换为 UIApplication 等） */
actual abstract class PlatformContext

actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()
