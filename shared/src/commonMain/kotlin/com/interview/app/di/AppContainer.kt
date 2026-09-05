package com.interview.app.di

import com.interview.app.data.QuestionRepository
import com.interview.app.data.chat.ChatRepository
import com.interview.app.data.db.AppDatabase
import com.interview.app.data.db.buildDatabase
import com.interview.app.data.db.getDatabaseBuilder

/**
 * 手写 DI，不引 Koin：这个 App 依赖极少，一个单例容器就够。
 *
 * 需要在各端入口（Application.onCreate / main() / MainViewController）先调用一次 init()。
 * 放在启动阶段调用是安全的：Room 的 build() 只是建对象，不会打开数据库文件。
 */
object AppContainer {
    private var database: AppDatabase? = null
    private var repository: QuestionRepository? = null
    private var chatRepository: ChatRepository? = null

    fun init() {
        if (database == null) {
            val db = buildDatabase(getDatabaseBuilder())
            database = db
            repository = QuestionRepository(db)
            chatRepository = ChatRepository(db.chatMessageDao())
        }
    }

    fun database(): AppDatabase =
        checkNotNull(database) { "AppContainer.init() 尚未调用，请在 App 启动时先初始化" }

    fun repository(): QuestionRepository =
        checkNotNull(repository) { "AppContainer.init() 尚未调用，请在 App 启动时先初始化" }

    fun chatRepository(): ChatRepository =
        checkNotNull(chatRepository) { "AppContainer.init() 尚未调用，请在 App 启动时先初始化" }
}
