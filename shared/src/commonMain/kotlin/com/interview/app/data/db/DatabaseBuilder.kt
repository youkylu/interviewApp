package com.interview.app.data.db

import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** 各平台提供自己的 Builder：Android 需要 Context，JVM / iOS 只需要文件路径 */
expect fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase>

/**
 * 统一收口的构建逻辑：
 * - BundledSQLiteDriver：各端用同一份 SQLite 实现，避免 Android 系统 SQLite 版本漂移
 * - setQueryCoroutineContext：KMP 下 Room **不会**自动切到 IO 线程，不设就会在主线程查库
 */
fun buildDatabase(builder: RoomDatabase.Builder<AppDatabase>): AppDatabase =
    builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
