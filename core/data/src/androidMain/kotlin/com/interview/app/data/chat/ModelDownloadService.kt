package com.interview.app.data.chat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 下载端侧模型时撑住进程优先级的前台服务。
 *
 * 为什么必须有它：Android 从 8.0 起把后台进程的网络与 CPU 冻得很激进，熄屏后没有前台服务
 * 的进程迟早被冻结/杀掉，几百 MB 的下载根本下不完；厂商（小米等）更狠。
 *
 * 它**不搬运数据**——真正的下载仍在 [HttpModelDownloader] 的协程里跑。服务只做三件事：
 * 1. `startForeground` 把进程提到前台优先级（这才是「熄屏也能下完」的关键）；
 * 2. 收集 [DownloadForegroundState]，把进度画进常驻通知（用户能看见还剩多少）；
 * 3. 被停止时撤掉通知。
 *
 * 清单里由宿主 App 声明（`androidApp/src/main/AndroidManifest.xml`），权限同理：
 * `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC`（API 34+ 必须声明类型并匹配），
 * `POST_NOTIFICATIONS`（API 33+ 运行时权限，未授予时服务照跑、通知不显示）。
 */
class ModelDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var inForeground = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // 必须**立刻**进前台：用 startForegroundService 拉起的服务若 5 秒内不调
        // startForeground，系统会抛 ForegroundServiceDidNotStartInTimeException（ANR 级）。
        // 所以这里先用「总量未知」的骨架进前台，随后靠收集器刷新。
        enterForeground(buildNotification(null))
        progressJob = scope.launch {
            DownloadForegroundState.progress.collect { p ->
                // 进前台后的刷新走 notify 就行；startForeground 只在第一次用
                runCatching {
                    notificationManager().notify(NOTIFICATION_ID, buildNotification(p))
                }
            }
        }
    }

    /**
     * 服务是被 `startService` 拉起的，没有实际命令要处理：任务在下载协程里。
     * `START_NOT_STICKY` —— 进程被杀后不要重启一个「不知道该下什么」的空服务。
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Android 15（API 35）对 `dataSync` 类型的前台服务有每日 6 小时上限，
     * 到点系统会回调这里。此时主动退出前台（下载协程仍在跑，只是失去保护），
     * 别让系统按「超时未停」处理成更糟的结果。
     */
    override fun onTimeout(startId: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        progressJob?.cancel()
        scope.cancel()
        if (inForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            inForeground = false
        }
        super.onDestroy()
    }

    // ---------------- 通知 ----------------

    private fun enterForeground(notification: Notification) {
        if (inForeground) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // 三参重载要传类型，且必须与清单里的 foregroundServiceType 一致，否则 API 34+ 直接崩
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        inForeground = true
    }

    private fun buildNotification(progress: DownloadForegroundProgress?): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setPriority(Notification.PRIORITY_LOW)
        }

        val total = progress?.total ?: -1L
        val done = progress?.downloaded ?: 0L
        val text = when {
            total <= 0L -> "正在下载…"
            else -> "${mb(done)} / ${mb(total)} MB"
        }

        builder
            .setContentTitle("正在下载端侧模型")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)          // 不可划掉：划掉会让用户以为下载停了
            .setOnlyAlertOnce(true)    // 每秒一次 notify 不能每次都响/闪
            .setCategory(Notification.CATEGORY_PROGRESS)

        if (total > 0L) {
            val percent = ((done * 100L) / total).coerceIn(0L, 100L).toInt()
            builder.setProgress(100, percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }

        launchIntent()?.let { builder.setContentIntent(it) }
        return builder.build()
    }

    /** 点通知回到 App。用 launch intent 而不是显式 Activity，避免 data 层反向依赖 androidApp。 */
    private fun launchIntent(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "模型下载",
            NotificationManager.IMPORTANCE_LOW, // LOW：无声音、不弹横幅，只在通知栏常驻
        ).apply {
            description = "端侧模型文件下载进度"
            setShowBadge(false)
        }
        notificationManager().createNotificationChannel(channel)
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun mb(bytes: Long): Long = bytes / (1024 * 1024)

    private companion object {
        const val CHANNEL_ID = "model_download"
        /** 固定 id：前台服务的通知必须是一个固定的、可反复覆盖的条目 */
        const val NOTIFICATION_ID = 42
    }
}
