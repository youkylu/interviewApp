package com.interview.app.core.platform

import kotlin.concurrent.Volatile

/**
 * 平台上文句柄：Android=Application Context，桌面 JVM / iOS = 无实际意义的占位类型。
 * common 代码永远不 import 平台类，需要平台能力时通过 [AppContextHolder] 拿这个句柄，
 * 再由平台侧 sourceSet（androidMain 等）把它当原生类型用（androidMain 里 PlatformContext == Context）。
 *
 * 注意：声明为 abstract 是为了 Android 端能 actual typealias 到抽象的 android.content.Context；
 * 它只作类型使用、从不被实例化，abstract 无副作用。
 */
expect abstract class PlatformContext

/**
 * 全局唯一的平台上下文持有者。
 * 各端入口（Application.onCreate / main / MainViewController）在**一切业务之前**调用 [set]。
 */
object AppContextHolder {

    @Volatile
    private var holder: PlatformContext? = null

    /** 入口处注入。重复调用以后者为准。 */
    fun set(context: PlatformContext) {
        holder = context
    }

    /** 数据层取上下文；未初始化直接抛错（fail-fast，比静默 NPE 好排查） */
    fun require(): PlatformContext =
        checkNotNull(holder) {
            "PlatformContext 尚未初始化：请在 Application / main / MainViewController 最先调用 AppContextHolder.set(...)"
        }
}
