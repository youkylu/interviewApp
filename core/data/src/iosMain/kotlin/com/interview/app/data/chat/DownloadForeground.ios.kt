package com.interview.app.data.chat

/**
 * iOS 侧空实现。
 *
 * iOS 只允许「有限时长的后台任务」（`beginBackgroundTask`，约 30 秒），撑不住几百 MB 的下载；
 * 强行做需要 Background URLSession + 系统级委托，是另一套架构（本项目的端侧推理在 iOS 上
 * 仍是占位实现，还没走到那一步）。
 */
internal actual class DownloadForeground actual constructor() {
    actual fun start(total: Long) = Unit
    actual fun update(downloaded: Long, total: Long) = Unit
    actual fun stop() = Unit
}
