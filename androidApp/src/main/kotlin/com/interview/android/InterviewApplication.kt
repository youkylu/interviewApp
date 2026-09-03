package com.interview.android

import android.app.Application
import com.interview.app.data.db.setAppContext

class InterviewApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 把 Context 注入数据层，供 Room 在 Android 上构建数据库
        setAppContext(this)
    }
}
