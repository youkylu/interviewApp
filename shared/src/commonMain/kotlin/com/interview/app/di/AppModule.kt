package com.interview.app.di

import com.interview.app.data.QuestionRepository
import com.interview.app.data.chat.ChatRepository
import com.interview.app.data.chat.ChatSettingsStore
import com.interview.app.data.db.AppDatabase
import com.interview.app.data.db.buildDatabase
import com.interview.app.data.db.getDatabaseBuilder
import org.koin.core.context.startKoin
import org.koin.dsl.module

/**
 * Koin 依赖注入（2026-09-05 从手写 AppContainer 迁移）。
 *
 * [initKoin] 必须在任何 UI 组合之前调用（各端入口负责）：
 * - Android: InterviewApplication.onCreate
 * - 桌面: Main.kt
 * - iOS: MainViewController
 *
 * 注意：ViewModel 仍由 UI 层用 remember 创建（其依赖通过 koinInject 解析）——
 * QuestionListViewModel 要按 (分类, 语言) 参数重建以支持语言切换，
 * ChatViewModel 要在根部 remember 跨 Tab 共享，
 * 换成 Koin 的 ViewModelStore 语义（koinViewModel）反而会破坏这两个行为。
 */
private val appModule = module {
    // Room 数据库：惰性单例，build() 只建对象不打开数据库文件
    single { buildDatabase(getDatabaseBuilder()) }
    single { QuestionRepository(get()) }
    single { ChatRepository(get<AppDatabase>().chatMessageDao()) }
    single { ChatSettingsStore() }
}

private var started = false

/** 启动 Koin。幂等：重复调用（如 iOS 入口可能随组合多次执行）只生效一次。 */
fun initKoin() {
    if (started) return
    started = true
    startKoin { modules(appModule) }
}

/**
 * 非 Composable 代码（SeedLoader 等）取依赖：走 Koin 全局上下文。
 * 注意要 .get().get(T::class)——defaultContext() 返回 KoinContext，
 * 它的无参 get() 是「取 Koin 实例」的成员方法，泛型取依赖要用 Koin 的 get(KClass)。
 */
inline fun <reified T : Any> koinGet(): T =
    org.koin.mp.KoinPlatformTools.defaultContext().get().get(T::class)
