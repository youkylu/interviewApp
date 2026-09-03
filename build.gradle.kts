plugins {
    // 注意：kotlinMultiplatform / kotlinAndroid / kotlinJvm 三个 plugin id 背后都是同一个
    // org.jetbrains.kotlin:kotlin-gradle-plugin 产物。这里只能给其中一个声明版本，
    // 否则子模块再按版本请求另外两个时，Gradle 会报
    // "already on the classpath with an unknown version, so compatibility cannot be checked"。
    // 因此：root 只声明这一个，子模块里用不带版本的 id("org.jetbrains.kotlin.android") / id("org.jetbrains.kotlin.jvm")。
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.jetbrainsCompose) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKmpLibrary) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidxRoom3) apply false
}
