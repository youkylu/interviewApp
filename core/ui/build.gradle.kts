/**
 * core:ui —— 主题、通用组件（图标/Markdown 渲染）、i18n 双语体系。
 * feature 层从这里取 UI 基建；compose 相关库以 api 暴露给 feature。
 */
plugins {
    id("interview.compose.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.compose.ui)
            api(libs.compose.components.resources)
            implementation(libs.compose.components.ui.tooling.preview)

            implementation(project(":core:common"))
            implementation(project(":core:model"))

            implementation(libs.jetbrains.markdown)
            implementation(libs.kotlinx.coroutines.core)
        }
    }
}
