package com.interview.app.data.db

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase

/**
 * Android 端拿 Context 的标准做法：Application.onCreate 时把 Context 存到这里。
 * expect 函数签名不带参数（与 jvm / ios 保持一致），所以通过文件级 lateinit 注入。
 */
lateinit var appContext: Context
    private set

fun setAppContext(context: Context) {
    appContext = context.applicationContext
}

actual fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase> {
    val dbFile = appContext.getDatabasePath("interview.db")
    return Room.databaseBuilder<AppDatabase>(
        context = appContext,
        name = dbFile.absolutePath,
    )
}
