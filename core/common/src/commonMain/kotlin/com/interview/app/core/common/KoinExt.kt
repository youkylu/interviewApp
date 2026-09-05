package com.interview.app.core.common

import org.koin.mp.KoinPlatformTools

/**
 * 非 Composable 代码（数据层、种子导入等）取依赖：走 Koin 全局上下文。
 * Composable 里请用 koinInject()（koin-compose）。
 *
 * 注意要 .get().get(T::class)——defaultContext() 返回 KoinContext，
 * 它的无参 get() 是「取 Koin 实例」的成员方法，泛型取依赖要用 Koin 的 get(KClass)。
 */
inline fun <reified T : Any> koinGet(): T =
    KoinPlatformTools.defaultContext().get().get(T::class)
