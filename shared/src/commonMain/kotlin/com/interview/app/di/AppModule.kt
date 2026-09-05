package com.interview.app.di

import com.interview.app.data.di.dataModule
import org.koin.core.context.startKoin

/**
 * 应用组装车间（Composition Root）：
 * 壳模块把各 feature 注册的 DI 模块与 core:data 的数据模块装配成一个完整的依赖图。
 *
 * [initKoin] 必须在任何 UI 组合之前调用（各端入口负责）：
 * - Android: InterviewApplication.onCreate（先 AppContextHolder.set(this)）
 * - 桌面: Main.kt
 * - iOS: MainViewController
 *
 * 注意：ViewModel 仍由 UI 层用 remember 创建（其依赖通过 koinInject 解析）——
 * QuestionListViewModel 要按 (分类, 语言) 参数重建以支持语言切换，
 * ChatViewModel 要在根部 remember 跨 Tab 共享，
 * 换成 Koin 的 ViewModelStore 语义（koinViewModel）反而会破坏这两个行为。
 */
private var started = false

/** 启动 Koin。幂等：重复调用（如 iOS 入口可能随组合多次执行）只生效一次。 */
fun initKoin() {
    if (started) return
    started = true
    startKoin {
        modules(
            dataModule,       // core:data —— 接口绑定（仓库 / 引擎 / 下载器 / 语音工厂）
            questionsModule,  // feature:questions —— 题库用例
            chatModule,       // feature:chat —— 对话用例
        )
    }
}
