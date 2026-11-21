package com.interview.app.data.chat

import android.content.Intent
import android.os.Build
import com.interview.app.core.platform.AppContextHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android 侧的前台服务保活。
 *
 * 只做两件事：拉起 / 停止 [ModelDownloadService]，并把进度塞进 [DownloadForegroundState]
 * 让服务自己更新通知。**下载本身仍跑在调用方协程里**——服务是「撑住进程优先级」的，
 * 不是「搬运数据」的，这样断点续传、重试、进度节流全都不用跨进程重做一遍。
 */
internal actual class DownloadForeground actual constructor() {

    private var joined = false

    private val context get() = runCatching { AppContextHolder.require() }.getOrNull()

    actual fun start(total: Long) {
        if (joined) return
        joined = true
        // 先落状态再起服务：服务 onCreate 时收集器会立刻拿到当前值，
        // 不会先闪一下「总量未知」的骨架再跳进度。
        DownloadForegroundState.set(DownloadForegroundProgress(0L, total))

        if (!KeepAlive.acquire()) return // 已有别的下载在跑，服务已在前台，无需重复拉起

        val ctx = context ?: return
        // 起不来（后台启动受限 / 组件没在清单里声明 / 厂商拦了）就降级成「不保活」：
        // 下载照常进行，只是熄屏可能被冻住。绝不让「保活失败」升级成「下载失败」。
        runCatching {
            val intent = Intent(ctx, ModelDownloadService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(intent)
            } else {
                ctx.startService(intent) // API 24~25 没有 startForegroundService
            }
        }
    }

    actual fun update(downloaded: Long, total: Long) {
        if (!joined) return
        DownloadForegroundState.set(DownloadForegroundProgress(downloaded, total))
    }

    actual fun stop() {
        if (!joined) return
        joined = false
        // 只有最后一个下载退出时才真的停服务：TTS / STT 的模型下载走的是同一个
        // HttpModelDownloader，两个下载并发时先结束的那个不能把通知和服务带走。
        if (!KeepAlive.release()) return
        // 注意**不要**在这里把状态置 null：那会让服务的收集器先画出一次「0 / 总量未知」
        // 的骨架通知，紧接着才被 stopService 撤掉 —— 用户会看到通知闪一下归零。
        // 服务销毁时通知本来就会被移除，留着旧快照没有任何副作用（下次 start 会先覆盖它）。
        val ctx = context ?: return
        runCatching { ctx.stopService(Intent(ctx, ModelDownloadService::class.java)) }
    }
}

/**
 * 进程级的「还有几个下载在用前台服务」计数。
 *
 * 为什么需要：`ModelDownloadService` 是系统单例，而下载器实例可以有多个
 * （聊天页下模型 + TTS/STT 兜底路径下语音模型）。没有引用计数就会「第一个下载结束
 * ⇒ 停服务 ⇒ 第二个下载失去保护还被撤掉通知」。
 */
private object KeepAlive {
    private val lock = Any()
    private var refs = 0

    /** @return true 表示这是第一个使用者，需要真正拉起服务（0 → 1） */
    fun acquire(): Boolean = synchronized(lock) { refs++ == 0 }

    /** @return true 表示这是最后一个使用者，需要真正停止服务（1 → 0） */
    fun release(): Boolean = synchronized(lock) {
        refs = (refs - 1).coerceAtLeast(0)
        refs == 0
    }
}

/** 通知要展示的一次进度快照；[total] <= 0 表示总量未知 */
internal data class DownloadForegroundProgress(val downloaded: Long, val total: Long)

/**
 * 下载协程 → 前台服务 的唯一通道。
 *
 * 用进程内 StateFlow 而不是 Intent extra 传进度：进度每秒一次，走 Binder 传一遍太贵，
 * 而且服务和下载都在同一个进程，没必要跨进程。服务一旦起来就收集它，自己发 notify。
 */
internal object DownloadForegroundState {
    private val _progress = MutableStateFlow<DownloadForegroundProgress?>(null)
    val progress: StateFlow<DownloadForegroundProgress?> = _progress.asStateFlow()

    fun set(value: DownloadForegroundProgress?) {
        _progress.value = value
    }
}
