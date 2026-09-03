import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    // 注意：AGP 9.0 起 Kotlin 支持已内置，再挂 org.jetbrains.kotlin.android 会直接报错
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "com.interview.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.interview.android"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // 用 project(":shared") 而非 projects.shared —— 类型安全访问器默认未开启
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}
