pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        // sherpa-onnx 的 Android jar-only 绑定（JNI 类，无 native 库）：官方没有
        // Maven Central 坐标，JitPack 只有带全 ABI 的 AAR，所以以仓库内 Maven
        // 模块形式提供，依赖走坐标解析（IDE 索引与 MediaPipe 等外部依赖一致）
        maven {
            url = uri(file("core/data/libs-repo"))
            content { includeGroup("com.k2fsa") }
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "InterviewApp"

// 构建约定层：所有模块的 KMP/Compose/依赖规则集中在 build-logic 里定义
includeBuild("build-logic")

// ---- core 层：自上而下单向依赖，禁止反向 ----
include(":core:common")
include(":core:model")
include(":core:domain")
include(":core:data")
include(":core:ui")

// ---- feature 层：只依赖 core:common/model/domain/ui，各自注册 Koin module ----
include(":feature:questions")
include(":feature:chat")

// ---- 壳与端 ----
include(":shared")
include(":androidApp")
include(":desktopApp")
