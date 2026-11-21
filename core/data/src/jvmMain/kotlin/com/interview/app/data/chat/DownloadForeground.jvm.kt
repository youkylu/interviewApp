package com.interview.app.data.chat

/**
 * 桌面端没有「后台冻结」这回事（窗口最小化/熄屏不会把 JVM 的网络读掐掉），
 * 也没有可用的前台服务概念，所以保活是空实现。
 *
 * 保留这个 actual 而不是让调用方判平台：`HttpModelDownloader` 是 commonMain，
 * 用 expect/actual 才能让下载逻辑保持一份。
 */
internal actual class DownloadForeground actual constructor() {
    actual fun start(total: Long) = Unit
    actual fun update(downloaded: Long, total: Long) = Unit
    actual fun stop() = Unit
}
