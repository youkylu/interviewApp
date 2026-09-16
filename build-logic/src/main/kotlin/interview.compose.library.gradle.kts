/**
 * 需要参与 Compose / Compose Resources 的 KMP 库模块：
 * 在 [interview.kmp.library] 之上叠加 Compose 编译器与 JetBrains Compose 插件。
 * core:data 也用这个约定——它虽然不写 UI，但要读 composeResources 里的种子 JSON。
 */
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension

plugins {
    id("interview.kmp.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

/**
 * 打开 Compose 编译器的编译期报告：把「哪些 Composable 不可跳过 / 重启了多少次」落到 build 目录。
 * 重组优化先看这份报告，别凭感觉改。产物（模块构建目录下，不进版本库）：
 *   build/compose-metrics/module.json  —— 稳定性 / 可跳过性的结构化数据
 *   build/compose-reports/module.txt   —— 人读的重组报告
 * 生成命令：./gw :feature:chat:compileDebugKotlinAndroid（任意编译任务都会产出）
 */
extensions.configure<ComposeCompilerGradlePluginExtension> {
    metricsDestination.set(layout.buildDirectory.dir("compose-metrics"))
    reportsDestination.set(layout.buildDirectory.dir("compose-reports"))
}
