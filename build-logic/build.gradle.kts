import org.gradle.api.provider.Provider
import org.gradle.plugin.use.PluginDependency

plugins {
    `kotlin-dsl`
}

dependencies {
    // 约定插件里要 apply 的插件必须出现在 build-logic 的 classpath 上。
    // 版本统一来自 libs.versions.toml（settings.gradle.kts 里共享了同一份 catalog）。
    implementation(libs.plugins.kotlinMultiplatform.marker())
    implementation(libs.plugins.androidKmpLibrary.marker())
    implementation(libs.plugins.composeCompiler.marker())
    implementation(libs.plugins.jetbrainsCompose.marker())
    implementation(libs.plugins.kotlinSerialization.marker())
}

/**
 * 把 catalog 里的 plugin entry 转成 Maven 坐标：
 * plugin marker 的坐标固定为 "<pluginId>:<pluginId>.gradle.plugin"。
 */
private fun Provider<PluginDependency>.marker(): Provider<String> = map {
    "${it.pluginId}:${it.pluginId}.gradle.plugin:${it.version}"
}
