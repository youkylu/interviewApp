import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/**
 * 壳模块（app shell）：只负责两件事——
 * 1. 导航（App.kt：路由 + 底部 Tab）；2. DI 装配（di/AppModule.kt：initKoin）。
 * 业务代码分别在 core 层与 feature 层，本模块不承载任何业务逻辑。
 */
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    // AGP 9.0 起，KMP 模块里 com.android.library 与 org.jetbrains.kotlin.multiplatform 不再兼容，
    // 必须用 com.android.kotlin.multiplatform.library（配置块在 kotlin { android { ... } }）
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.jetbrainsCompose)
}

kotlin {
    android {
        namespace = "com.interview.app"
        compileSdk = 37
        minSdk = 24
        // CMP 已知缺陷（YouTrack CMP-9547）：AGP 9 的 com.android.kotlin.multiplatform.library 下，
        // composeResources 不会自动拷进 Android assets。壳模块已无资源文件，但保留开关以防回归。
        androidResources.enable = true
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm()

    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            // 分层模块：壳对 feature 是 implementation（端入口经 api 链拿到 compose/ui 能力）
            api(project(":core:common"))
            api(project(":core:model"))
            api(project(":core:domain"))
            api(project(":core:ui"))
            implementation(project(":core:data"))
            implementation(project(":feature:questions"))
            implementation(project(":feature:chat"))

            // Compose 用 api 暴露：androidApp / desktopApp 里的壳模块也要能编译 @Composable 调用
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.compose.ui)
            api(libs.compose.components.resources)
            implementation(libs.compose.components.ui.tooling.preview)

            // 导航与 Koin
            implementation(libs.navigation.compose)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            // 根部共享的 ChatViewModel 要挂在「根 ViewModelStoreOwner」上（不能用 remember），
            // 所以壳层需要 viewModel()。feature 模块是 implementation 引它，不传递。
            implementation(libs.lifecycle.viewmodel.compose)

            implementation(libs.kotlinx.coroutines.core)
        }
    }
}
