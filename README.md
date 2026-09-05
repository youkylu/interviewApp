# 面试题库 (InterviewApp) — Compose Multiplatform

跨平台面试题 App，覆盖 **Windows / macOS / Android / iOS** 四端。首页选择分类（前端 / Android / iOS / 鸿蒙 / 系统设计），
进入滚动加载 + 搜索的题目卡片列表，点卡片看详情（问题内容 + 答案），可编辑保存，列表可新增题目。
数据用 **Room KMP** 本地存储。**支持中英文一键切换**，内置 **390 道题 × 中英双语**（共 780 条记录）。

**底部 Tab 三页**：题库 / **AI 对话**（远程大模型流式对话 + 端侧模型离线推理）/ 设置（模型配置与下载）。

## 技术栈

| 组件 | 版本 |
| --- | --- |
| Kotlin | 2.4.10 |
| Compose Multiplatform | 1.12.0 |
| Android Gradle Plugin | 9.2.0 |
| Gradle | 9.4.1 |
| Room KMP | 3.0.2（androidx.room3，KMP 优先重写） |
| BundledSQLite | 2.7.0 |
| navigation-compose (CMP) | 2.9.2 |
| lifecycle-viewmodel-compose | 2.11.0 |
| KSP | 2.3.11 (须匹配 Kotlin 2.4.x) |
| Ktor Client | 3.1.3（远程对话 SSE 流式 / 模型下载；3.2.0 在 minSdk 24 下 dex 失败，勿升） |
| MediaPipe tasks-genai | 0.10.35（Android 端侧推理） |
| de.kherud:llama (llama.cpp) | 4.2.0（桌面 JVM 端侧推理） |

## 模块结构

```
interview/
├── shared/            # 公共逻辑：data(Entity/DAO/Database/Repository/SeedLoader) + ui(主题/导航/首页/列表/详情) + i18n(语言/文案) + di(AppContainer)
│   └── src/commonMain/composeResources/files/   # 10 个种子 JSON（中英各 5：frontend/android/ios/harmony/system_design）
├── androidApp/        # Android 入口（Application + MainActivity）
├── desktopApp/        # 桌面 JVM 入口（可打包 Windows/macOS/Linux）
└── iosApp/            # Xcode 工程脚手架 + shared 导出的 iOS framework
```

依赖注入为手写 `AppContainer`（不引入 Koin）；状态用跨平台 ViewModel + `StateFlow`；
导航用 navigation-compose + `@Serializable` 类型安全路由。

## 构建与运行

### 前置环境
- JDK 21（推荐 Android Studio 自带 JBR：`/Applications/Android Studio.app/Contents/jbr/Contents/Home`）
- Android SDK，`compileSdk = 37`（需安装 `platforms;android-37.0`）
- **必须用项目根的 `./gw` 脚本构建**：它会用空值覆盖 `~/.gradle/gradle.properties` 里钉死的失效代理端口 12334，
  本机直连互联网即可。请勿改动全局 gradle.properties。

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

### Android
```sh
./gw :androidApp:assembleDebug
# 产物：androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

### 桌面（macOS / Windows / Linux）
```sh
./gw :desktopApp:compileKotlin                 # 仅编译验证
./gw :desktopApp:packageDistributionForCurrentOS   # 打包为当前系统的安装包
# 产物：desktopApp/build/compose/binaries/...
```
> 打包 dmg / exe / msi 依赖 **jpackage**。Android Studio 自带 JBR 不含 jpackage，
> 仅编译可用 JBR；若要出原生安装包，请改用带 jpackage 的 JDK（如 Oracle JDK / Azul Zulu）。

### iOS
- 需 macOS + Xcode（本机未安装，未做编译验证）。
- 先生成 framework：`./gw :shared:compileKotlinIosArm64`（或 SimulatorArm64）。
- 用 Xcode 打开 `iosApp/iosApp.xcodeproj` 运行（deployment target 16.0，bundleId `com.interview.ios`）。

> ⚠️ **不要执行 `./gradlew build`**：会触发 iOS 原生编译，无 Xcode 必然失败。验证只用 `:androidApp:assembleDebug` 与 `:desktopApp:compileKotlin`。

## 内置题库

- **390 道题，中英双语各一份**：前端 59 / Android 167 / iOS 65 / 鸿蒙 54 / 系统设计 45。
- 种子 JSON 放在 `shared/src/commonMain/composeResources/files/`（`seed_*.json` 中文、`seed_*_en.json` 英文），
  启动时**全部增量导入**：`seedIfNeeded()` 按（标题, 语言）比对，只插入本地没有的内置题，
  老用户升级后新题自动补录，无需手动恢复。
- 所有内置题**可改可删**；首页右上角「恢复题库」可一键重新导入内置题（防误删丢失，也会刷新被修改的内置答案）。

## 中英文切换

- **入口**：首页顶栏翻译图标 →「跟随系统 / 中文 / English」，选择持久化保存
  （Android SharedPreferences / 桌面 JVM Preferences / iOS NSUserDefaults，expect/actual）。
- **详情页对照**：查看题目时顶部有「中文 | English」Tab，同一道题的中英版本随时切换对照
  （按 `pairKey` 配对查询，编辑模式隐藏 Tab；用户自建题无配对不显示）。
- **UI 文案**：`i18n/AppStrings.kt` 类型安全双语文案类（漏翻编译期即报错），经 `LocalStrings` 下发，切换即时重组。
- **题库双语**：题目行带 `lang` 字段（zh / en，空串 = 用户自建题，两种语言下均可见），DAO 查询按语言过滤；
  列表页语言变化时重建 ViewModel 重新加载。DB version 3（v2 加 lang，v3 加 pairKey + userModified）。
- **内置题自动更新**：启动时 `seedIfNeeded()` 按 (title, lang) 比对，缺失的题自动补录，
  **内容与种子不一致的内置题自动刷新为最新版本**（修正答案后无需手动「恢复题库」）；
  用户手动编辑过的内置题（userModified=1）不会被覆盖，仅回填配对键。
- 某分类缺某语言题库时自动回退到另一语言并显示提示条（当前 390 题双语齐全，该逻辑仅为扩展预留）。

## AI 对话（底部第二个 Tab）

- **远程大模型**：任意 OpenAI 兼容 API（OpenAI / DeepSeek / Ollama `/v1` / vLLM 等），设置页填
  base url + key + 模型名。Ktor `preparePost` + SSE 解析 `data:` 行取 `choices[0].delta.content`，
  增量实时上屏；历史带最近 20 条；点「停止」随时中断（半截回复保留落库）。
- **端侧模型（离线）**：
  - Android：MediaPipe LLM Inference（`.task`），默认 Qwen2.5-0.5B-Instruct q8（约 521MB，未设门槛可直接下载）；
  - 桌面 JVM：llama.cpp Java 绑定（`.gguf`），默认 Qwen2.5-0.5B-Instruct q4_k_m（约 469MB）；
  - 设置页一键下载默认模型（写 `.part` 临时文件、完成后原子改名、进度节流刷新），也可手动填本地路径加载；
  - iOS：MediaPipe 需 CocoaPod + cinterop，暂为明确提示的占位（远程对话不受影响）。
- **消息持久化**：Room `chat_messages` 表（DB v4），重启不丢对话；生成中内容以独立 draft 状态渲染，
  完成后才落库，避免流式过程中频繁写库。
- **配置持久化**：`ChatSettings` 序列化 JSON 存各端偏好（SharedPreferences / Preferences / NSUserDefaults），
  即改即存。

## 已踩的坑（CMP 1.12.0 专项）

1. **material3 无 stable**：`org.jetbrains.compose.material3:material3` 在 1.12.0 仅发布 `1.12.0-alpha03`，
   已在版本目录中单独钉到该 alpha；其余 compose 库保持 `1.12.0` stable。
2. **内置图标缺失**：`material-icons-extended` 在 CMP 组 `org.jetbrains.compose.material` 最高仅 1.7.3，
   与 compose 1.12.0 不匹配。为保证四端一致构建，UI 未引用图标库，统一用 `ui/components/AppIcons.kt`
   自绘矢量图标（`ImageVector.Builder` + `addPathNodes()` 解析 Material 24dp path；注意 `addPath` 参数名是 `strokeLineCap`）。
3. **activity-compose 版本**：`androidx.activity:activity-compose:1.13.0` 不存在，实际可用 `1.10.1`。
4. **Res 包名**：Compose Resources 生成的 `Res` 对象包名为 `interviewapp.shared.generated.resources.Res`
   （非 `org.jetbrains.compose.resources.Res`），`readBytes` 为公开挂起函数，无需 experimental opt-in。
5. **桌面源集**：desktopApp 是纯 Kotlin-JVM 模块，源码须放 `src/main/kotlin`（不是 KMP 的 `src/jvmMain/kotlin`）。
6. **JVM target 不一致**：desktopApp 的 `compileJava` 默认 21（JBR），Kotlin 需对齐为 `JVM_21`。

## 当前验证范围

本机已验证：`:shared` 的 Android / JVM 编译、`:androidApp:assembleDebug`（产出约 124MB APK——
MediaPipe 端侧推理的 4 个 ABI native 库占大头，release 按 ABI 拆分后可显著减小，内含中英 10 个种子资产）、
`:desktopApp:compileKotlin`。iOS 仅生成 Xcode 脚手架，未编译。
