/**
 * core:model —— 纯领域模型。零框架依赖（只有 kotlinx-serialization），
 * 任何一层都能安全引用，是四端与各模块之间的「共同语言」。
 */
plugins {
    id("interview.kmp.library")
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
    }
}
