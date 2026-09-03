import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // 不带版本：复用 root 已加载到 classpath 的 Kotlin Gradle Plugin
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    // 用 project(":shared") 而非 projects.shared —— 类型安全访问器默认未开启
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

compose.desktop {
    application {
        mainClass = "com.interview.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "InterviewApp"
            packageVersion = "1.0.0"

            macOS {
                bundleID = "com.interview.desktop"
            }

            windows {
                menuGroup = "Interview App"
            }
        }
    }
}
