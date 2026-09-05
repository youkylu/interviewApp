package com.interview.android

import android.app.Application
import com.interview.app.data.db.setAppContext
import com.interview.app.di.initKoin

class InterviewApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 把 Context 注入数据层，供 Room 在 Android 上构建数据库
        setAppContext(this)
        // 启动 Koin 依赖注入容器（在任何 UI 组合之前）
        initKoin()
    }
}
