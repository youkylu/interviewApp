import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * 全部 KMP 库模块的统一约定：三端目标（Android / 桌面 JVM / iOS）+ 基础配置。
 *
 * 包含的坑（都是实测踩出来的，动之前先读注释）：
 * - AGP 9 的 KMP 模块必须用 com.android.kotlin.multiplatform.library，
 *   且 android {} 配置块挂在 kotlin {} 里，不是顶层。
 * - CMP-9547：AGP 9 下 composeResources 不会自动拷进 Android assets，
 *   androidResources.enable = true 必须开着（没有资源的模块开着也无害）。
 * - Android 的 jvmTarget 固定 17；桌面壳模块自己用 21，两者消费关系兼容。
 */
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

extensions.configure<KotlinMultiplatformExtension> {
    android {
        // namespace 由模块路径推导：:core:model -> com.interview.app.core.model
        namespace = "com.interview.app" + project.path.replace(':', '.')
        compileSdk = 37
        minSdk = 24
        androidResources.enable = true
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm().compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }

    listOf(iosArm64(), iosSimulatorArm64())
}
