/**
 * core:common —— 与业务无关的地基：MVI 基类、平台抽象（上下文/时钟）、协程调度约定。
 * 任何模块都可以依赖它，它不依赖任何业务模块。
 */
plugins {
    id("interview.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.koin.core)
        }
    }
}
