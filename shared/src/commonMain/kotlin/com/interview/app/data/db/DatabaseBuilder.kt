package com.interview.app.data.db

import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** 各平台提供自己的 Builder：Android 需要 Context，JVM / iOS 只需要文件路径 */
expect fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase>

/**
 * v1 → v2：题目表新增 lang 列（中英文题库）。
 *
 * 三个注意点：
 * 1. 必须带 NOT NULL DEFAULT ''——SQLite 的 ADD COLUMN 不允许 NOT NULL 且无默认值。
 * 2. 存量内置题一律标成 zh（它们确实是中文版），用户自建题留 ''（通用，中英文下都显示）。
 *    如果不做这一步 UPDATE，seedIfNeeded 会按 (title, lang) 判定内置题「不存在」而重复导入一遍中文。
 * 3. 不加迁移的话 Room 会直接崩（IllegalStateException: Migration didn't properly handle...），
 *    老用户的数据会被清掉。
 */
val MIGRATION_1_2 = Migration(1, 2) { connection ->
    connection.execSQL("ALTER TABLE questions ADD COLUMN lang TEXT NOT NULL DEFAULT ''")
    connection.execSQL("UPDATE questions SET lang = 'zh' WHERE isBuiltIn = 1")
}

/**
 * v2 → v3：详情页中英对照切换所需的配对键 + 题库自动刷新保护标记。
 * - pairKey：同一道题中/英两行共享的 key，seedIfNeeded 启动时统一回填（迁移里只加列）。
 * - userModified：用户编辑过的内置题记 1，题库内容更新时跳过，避免覆盖用户修改。
 */
val MIGRATION_2_3 = Migration(2, 3) { connection ->
    connection.execSQL("ALTER TABLE questions ADD COLUMN pairKey TEXT NOT NULL DEFAULT ''")
    connection.execSQL("ALTER TABLE questions ADD COLUMN userModified INTEGER NOT NULL DEFAULT 0")
}

/**
 * v3 → v4：AI 对话的消息历史表。新表不需要迁移旧数据，建表即可（Room 自动执行 CREATE TABLE）。
 */
val MIGRATION_3_4 = Migration(3, 4) { _ -> /* chat_messages 是新表，Room 按实体自动建 */ }

/**
 * 统一收口的构建逻辑：
 * - BundledSQLiteDriver：各端用同一份 SQLite 实现，避免 Android 系统 SQLite 版本漂移
 * - setQueryCoroutineContext：KMP 下 Room **不会**自动切到 IO 线程，不设就会在主线程查库
 * - addMigrations：版本升级时保留用户数据
 */
fun buildDatabase(builder: RoomDatabase.Builder<AppDatabase>): AppDatabase =
    builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        .build()
