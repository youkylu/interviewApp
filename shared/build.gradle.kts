import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    // AGP 9.0 起，KMP 模块里 com.android.library 与 org.jetbrains.kotlin.multiplatform 不再兼容，
    // 必须用 com.android.kotlin.multiplatform.library。
    // 它的配置块不是顶层的 android {}，而是 kotlin { android { ... } }
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidxRoom3)
}

kotlin {
    android {
        namespace = "com.interview.app"
        compileSdk = 37
        minSdk = 24
        // CMP 已知缺陷（YouTrack CMP-9547）：AGP 9 的 com.android.kotlin.multiplatform.library 下，
        // composeResources 不会自动拷进 Android assets（CopyResourcesToAndroidAssetsTask 拿不到 outputDirectory），
        // 运行期必然抛 MissingResourceException。必须显式开启，否则 APK 里一个 assets 都没有。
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
            // Compose 用 api 暴露：androidApp / desktopApp 里的壳模块也要能编译 @Composable 调用
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.compose.ui)
            api(libs.compose.components.resources)
            implementation(libs.compose.components.ui.tooling.preview)

            // Room KMP
            implementation(libs.androidx.room3.runtime)
            implementation(libs.androidx.sqlite.bundled)

            // Markdown 解析（题库答案 / AI 回复富文本，配合 ui/components/MarkdownText.kt 渲染）
            implementation(libs.jetbrains.markdown)

            // Koin 依赖注入（koin-compose 提供 koinInject 组合函数）
            implementation(libs.koin.core)
            implementation(libs.koin.compose)

            // 导航与 ViewModel（CMP 版）
            implementation(libs.navigation.compose)
            implementation(libs.lifecycle.viewmodel.compose)

            // Kotlinx
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)

            // 网络（远程大模型流式对话 / 端侧模型下载）——各端引擎在对应 sourceSet 里加
            api(libs.ktor.client.core)
            implementation(libs.kotlinx.io.core)
        }

        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            // MediaPipe LLM Inference：Android 端侧大模型推理
            implementation(libs.mediapipe.tasks.genai)
            // sherpa-onnx：语音转文字兜底方案（小米等无系统语音服务的设备）。
            // jar 来自官方 JitPack AAR v1.13.5 的 classes.jar；
            // 对应的 libsherpa-onnx-jni.so / libonnxruntime.so 在 androidApp/src/main/jniLibs/
            implementation(files("src/androidMain/libs/sherpa-onnx-1.13.5.jar"))
            // 纯 Java 的 tar.bz2 解包（离线语音模型压缩包用 bz2 格式，Android 无内置解压）
            implementation(libs.commons.compress)
            // 麦克风权限申请（rememberLauncherForActivityResult）
            implementation(libs.androidx.activity.compose)
        }

        jvmMain.dependencies {
            implementation(libs.ktor.client.java)
            // llama.cpp 的 Java 绑定：桌面端跑 GGUF 模型
            implementation(libs.llama.cpp.java)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Room 的 KSP 必须按 target 分别挂，ksp(...) 只对 Android 生效
dependencies {
    add("kspAndroid", libs.androidx.room3.compiler)
    add("kspJvm", libs.androidx.room3.compiler)
    add("kspIosArm64", libs.androidx.room3.compiler)
    add("kspIosSimulatorArm64", libs.androidx.room3.compiler)
}

// Room 3 Gradle 插件强制要求配置 schemaDirectory
room3 {
    schemaDirectory("$projectDir/schemas")
}
