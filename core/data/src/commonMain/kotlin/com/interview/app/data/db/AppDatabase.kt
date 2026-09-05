package com.interview.app.data.db

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

@Database(
    entities = [QuestionEntity::class, ChatMessageEntity::class],
    version = 4,
    exportSchema = false,
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao
    abstract fun chatMessageDao(): ChatMessageDao
}

/**
 * Room KMP 的必需样板：
 * - 这个 expect object 的 actual 由 KSP 在各 target 生成，**不要手写 actual**
 * - 必须加 @Suppress，否则编译期会报 "expected object has no actual declaration"
 */
@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}
