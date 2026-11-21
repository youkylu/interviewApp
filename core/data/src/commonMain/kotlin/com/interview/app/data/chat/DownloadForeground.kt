package com.interview.app.data.chat

/**
 * 下载期间的「别让系统把我冻住」句柄。
 *
 * 为什么需要它：模型是几百 MB，熄屏后 Android 会把进程降到后台优先级，网络读被冻结
 * （`Socket timeout has expired` 就是这么来的），厂商省电策略还会直接杀进程。
 * 断点续传只能保证「下次接着下」，保证不了「熄屏也能下完」——后者必须靠**前台服务**。
 *
 * 分工：
 * - 本类只负责「开始 / 报进度 / 结束」三件事，不含任何 Android 类型；
 * - Android 侧拉起 `ModelDownloadService`（前台服务 + 进度通知，见 androidMain）；
 * - 桌面 / iOS 没有这个概念，空实现（桌面窗口不会熄屏，iOS 也不允许长期后台）。
 *
 * 生命周期约定：**谁 start 谁 stop**，由 [HttpModelDownloader.download] 用 try/finally 包住
 * 整个下载，成功、失败、取消都必须走到 [stop]，否则通知会一直挂在那里。
 */
internal expect class DownloadForeground() {

    /** 开始保活；[total] <= 0 表示总量未知（通知先显示为不确定进度） */
    fun start(total: Long)

    /** 更新进度供通知展示（调用方已按时间节流，不必自己再节流） */
    fun update(downloaded: Long, total: Long)

    /** 结束保活并撤掉通知 */
    fun stop()
}
