/**
 * core:data —— 接口实现层：Room 数据库、远程/端侧大模型引擎、模型下载、语音识别、
 * 内置题库种子导入。所有「第三方框架」都被关在这一层，替换框架不影响其他模块。
 */
plugins {
    id("interview.compose.library") // 不写 UI，但要读 composeResources 里的种子 JSON
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidxRoom3)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:domain"))
            implementation(project(":core:model"))

            // Room KMP
            implementation(libs.androidx.room3.runtime)
            implementation(libs.androidx.sqlite.bundled)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.io.core)

            // 网络（远程大模型流式 / 模型下载），平台引擎在各 sourceSet 里
            api(libs.ktor.client.core)

            // compose.resources 运行时：Res 访问器与 MissingResourceException 都在这里。
            // 必须带上 compose.runtime——compose 编译器插件强制要求 runtime 在 classpath
            implementation(libs.compose.runtime)
            implementation(libs.compose.components.resources)

            implementation(libs.koin.core)
        }

        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            // MediaPipe LLM Inference：Android 端侧大模型推理
            implementation(libs.mediapipe.tasks.genai)
            // sherpa-onnx：语音转文字兜底 + 离线 TTS 合成。
            // jar 来自官方 JitPack AAR v1.13.5 的 classes.jar；libsherpa-onnx-jni.so 等
            // native 库在 androidApp/src/main/jniLibs/
            // 路径必须写全（$projectDir）：files() 的相对路径以「子项目目录」为基准，
            // IDE 建模时基准可能不同，导致 jar 不被索引（import com.k2fsa... 爆红）。
            // jar 放模块根 libs/（不在 src/ 源码树里），IDE 与 Gradle 都更容易识别
            implementation(files("$projectDir/libs/sherpa-onnx-1.13.5.jar"))
            // 纯 Java 的 tar.bz2 解包（离线语音模型压缩包）
            implementation(libs.commons.compress)
        }

        jvmMain.dependencies {
            implementation(libs.ktor.client.java)
            // llama.cpp 的 Java 绑定：桌面端跑 GGUF 模型
            implementation(libs.llama.cpp.java)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
    }
}

// Room 的 KSP 必须按 target 分别挂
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

// 种子 JSON 的生成资源类：注意本版本 packageOfResClass 只填「包名」，类名固定为 Res，
// 即生成 com.interview.app.data.generated.Res
compose.resources {
    packageOfResClass = "com.interview.app.data.generated"
}
