package com.interview.android

import android.app.Application
import com.interview.app.core.platform.AppContextHolder
import com.interview.app.di.initKoin

class InterviewApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 把平台上下文注入 core:common（Room / 偏好存储 / 语音 / 端侧引擎都从这里取）
        AppContextHolder.set(this)
        // 启动 Koin 依赖注入容器（在任何 UI 组合之前）
        initKoin()
    }
}
