package com.interview.app.data.db

import androidx.room3.Room
import androidx.room3.RoomDatabase
import java.io.File

actual fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase> {
    val dir = File(System.getProperty("user.home"), ".interview")
    if (!dir.exists()) {
        dir.mkdirs()
    }
    val dbFile = File(dir, "interview.db")
    return Room.databaseBuilder<AppDatabase>(name = dbFile.absolutePath)
}
