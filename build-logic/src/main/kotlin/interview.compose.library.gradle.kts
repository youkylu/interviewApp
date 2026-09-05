/**
 * 需要参与 Compose / Compose Resources 的 KMP 库模块：
 * 在 [interview.kmp.library] 之上叠加 Compose 编译器与 JetBrains Compose 插件。
 * core:data 也用这个约定——它虽然不写 UI，但要读 composeResources 里的种子 JSON。
 */
plugins {
    id("interview.kmp.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}
