package com.interview.app.di

import com.interview.app.domain.usecase.DeleteQuestionUseCase
import com.interview.app.domain.usecase.ResolveQuestionLanguageUseCase
import com.interview.app.domain.usecase.RestoreQuestionBankUseCase
import com.interview.app.domain.usecase.SaveQuestionUseCase
import org.koin.dsl.module

/**
 * 题库 feature 的 DI 模块：只注册本功能用到的用例。
 * 依赖全部来自 domain 接口，多人协作时本模块与 chat 互不影响。
 */
val questionsModule = module {
    factory { ResolveQuestionLanguageUseCase(get()) }
    factory { SaveQuestionUseCase(get()) }
    factory { DeleteQuestionUseCase(get()) }
    factory { RestoreQuestionBankUseCase(get()) }
}
