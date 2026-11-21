package com.interview.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.interview.app.ui.App

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        setContent {
            App()
        }
    }

    /**
     * Android 13+ 的通知是运行时权限。端侧模型下载靠前台服务的通知做进度展示，
     * 不授权的话服务照跑、下载照样完成，只是看不到进度（也不会因此失败）。
     *
     * 所以这里只问一次、拒绝了绝不阻塞任何功能（系统自己会记「不再询问」）。
     * 需要它而不是放到「点下载时再问」：真实下载入口在 commonMain 的 data 层，
     * 那里拿不到 Activity；而按 Android 的规矩，申请权限本来就该由 Activity 发起。
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return // 12L 及以下通知默认可见
        val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) return
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1
    }
}
