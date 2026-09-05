package com.interview.app.di

import com.interview.app.domain.usecase.SaveChatToBankUseCase
import org.koin.dsl.module

/** AI 对话 feature 的 DI 模块 */
val chatModule = module {
    factory { SaveChatToBankUseCase(get()) }
}
