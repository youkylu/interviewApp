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
 * v3 → v4：AI 对话的消息历史表。
 *
 * **必须在迁移里显式建表**——Room 的手动迁移不会按实体自动执行 CREATE TABLE
 * （2026-09-05 用户实测踩坑：空迁移 → 启动即崩
 * "Migration didn't properly handle: chat_messages, Found: columns = {}"，
 * 且迁移失败不写版本号，不修的话每次启动都崩）。
 * 建表 SQL 必须与 [ChatMessageEntity] 注解生成的期望 schema 完全一致：
 * id 自增主键，Boolean 存 INTEGER，全部 NOT NULL，无索引。
 */
val MIGRATION_3_4 = Migration(3, 4) { connection ->
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `chat_messages` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`role` TEXT NOT NULL, " +
            "`content` TEXT NOT NULL, " +
            "`createdAt` INTEGER NOT NULL, " +
            "`fromOnDevice` INTEGER NOT NULL" +
            ")"
    )
}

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
