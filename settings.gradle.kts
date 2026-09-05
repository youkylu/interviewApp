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
