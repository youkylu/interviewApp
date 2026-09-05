import org.gradle.api.artifacts.VersionCatalogsExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * feature 模块约定：Compose UI + 标准跨模块依赖。
 * feature 只允许依赖 core:ui / core:domain（接口层），**禁止直接依赖 core:data**——
 * 这条依赖规则是本架构可替换性的根基，谁破坏谁重构。
 */
plugins {
    id("interview.compose.library")
}

// Precompiled Script Plugin 里用不了类型安全的 libs 访问器，走 VersionCatalog 查询
private val libs = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")

private fun lib(alias: String) = libs.findLibrary(alias).get()

extensions.configure<KotlinMultiplatformExtension> {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:common"))
            implementation(project(":core:model"))
            implementation(project(":core:domain"))
            implementation(project(":core:ui"))

            implementation(lib("kotlinx-coroutines-core"))
            implementation(lib("lifecycle-viewmodel-compose"))
            implementation(lib("koin-core"))
            implementation(lib("koin-compose"))
        }
    }
}
