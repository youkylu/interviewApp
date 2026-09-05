package com.interview.app.data.db

import androidx.room3.Room
import androidx.room3.RoomDatabase
import platform.Foundation.NSHomeDirectory

actual fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase> {
    val dbFilePath = NSHomeDirectory() + "/interview.db"
    return Room.databaseBuilder<AppDatabase>(name = dbFilePath)
}
