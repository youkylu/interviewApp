package com.interview.app.data.db

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.interview.app.core.platform.AppContextHolder

actual fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase> {
    // PlatformContext 在 androidMain 里就是 android.content.Context（typealias）
    val appContext = AppContextHolder.require()
    val dbFile = appContext.getDatabasePath("interview.db")
    return Room.databaseBuilder<AppDatabase>(
        context = appContext,
        name = dbFile.absolutePath,
    )
}
