# 项目长期记忆：interview（面试题 App）

## 项目定位
Compose Multiplatform 四端面试题 App（Windows / macOS / Android / iOS）。
分类（前端/Android/iOS/鸿蒙）→ 分页+搜索列表 → 详情查看/编辑/保存 → 新增/删除，Room KMP 本地存储。

**当前进度：底部 Tab + AI 对话（远程流式 + 端侧大模型）+ i18n 双语 + 题库修复（至 2026-09-05）全部完成并通过 Android + 桌面 JVM 编译验证**（APK 约 124MB，MediaPipe 4 ABI native 库占大头；题库 390×2，答案修正 61 处）。iOS 仅 Xcode 脚手架 + 占位端侧引擎，未编译。仍不要跑 `./gradlew build`。**

## AI 对话架构（2026-09-05 定型）
- App.kt：Scaffold + NavigationBar 三 Tab（题库/AI 对话/设置），单 NavHost 五路由；底栏只在根页显示（destination.route 与 object 路由 qualifiedName 比对）；Tab 切换 saveState/restoreState。ChatViewModel 在根部 remember 并共享两页——**remember 里必须先 AppContainer.init()**（组合早于 LaunchedEffect）。
- 远程：RemoteChatEngine，Ktor 3.1.3 `preparePost`+手工 SSE 解析（**勿升 3.2.0**：字段名带空格致 minSdk24 D8 dex 失败）；HttpClient() 自动选平台引擎。历史裁 20 条。
- 端侧：Android=MediaPipe tasks-genai 0.10.35（引擎/会话分层，采样参数在 LlmInferenceSession；默认 litert-community Qwen2.5-0.5B q8 .task，Gemma 要 HF token）；桌面=de.kherud:llama 4.2.0（4.x API `ModelParameters().setModel(path)`；取消只在 token 边界 break；默认 Qwen2.5-0.5B q4_k_m .gguf）；iOS 占位。
- 数据：DB v4 加 chat_messages（**MIGRATION_3_4 必须显式 CREATE TABLE，Room 手动迁移不自动建新表**——空迁移会启动即崩 "Migration didn't properly handle"，2026-09-05 实测踩坑）；ChatSettings JSON 存三端偏好；ModelDownloader（kotlinx-io：SystemFileSystem 顶层属性/write(ByteArray,Int,Int)/readByteArray 扩展）.part 临时文件+原子改名。
- 流式渲染：draft 用独立 `ChatUiState.draft` 字段，完成才落库——**不能往消息列表 append 增量**（会产生重复行）。

## i18n 双语架构（2026-09-04 定型）
- UI 文案：`i18n/AppStrings.kt` 类型安全双语文案类（漏翻编译期报错）+ `LocalStrings`/`LocalLanguage` CompositionLocal + `ProvideStrings`；`AppLanguage` = SYSTEM/ZH/EN；`LanguageStore` expect/actual 持久化（SharedPreferences/Preferences/NSUserDefaults）。
- 题库双语：行级 `lang` 字段（''=通用自建题两端可见/zh/en）；DAO 查询按 lang 过滤 + lang='' 兜底；列表 VM 以 `remember(category, language)` 重建。
- **详情页对照**：查看模式顶部「中文 | English」Tab（LanguageTabs），按 `pairKey` 查另一语言行即时切换；编辑模式隐藏；自建题不显示。
- **DB version 3**：v2 加 lang（MIGRATION_1_2），v3 加 `pairKey`（中英同 key 配对，种子 JSON 带 key 字段如 "android-042"）+ `userModified`（用户编辑过的内置题标记）。
- 种子：中英各 5 个文件（共 10 个），启动时全部导入；`seedIfNeeded()` 按 **(title, lang)** 增量补录 + **内容不一致的内置题自动刷新**（userModified=1 跳过仅回填 pairKey）——修正答案后装新包即生效，无需手动恢复题库。改种子里任何一题的 title 都会导致重复导入，禁止。

## 已定型的技术选型（勿再反复讨论）
- 数据库 **Room KMP 3.0.2（包名 `androidx.room3`）**。2026-09-02 从 2.8.4 迁移上来，纯机械替换（import 前缀 + 版本 + KSP 处理器 + Gradle 插件），四端编译已验证通过。Room 3.0 是 KMP 优先大重写（协程优先/去 SupportSQLite/新增 JS·WasmJS）；2.8.4 同样能跨四端，迁移主要是面向生态未来。不用 SQLDelight。
- 模块结构 **shared + androidApp + desktopApp + iosApp**（用户明确要求 Android 独立成模块，便于单独调试；不要退回单模块 composeApp）
- 分页用 SQL `LIMIT/OFFSET` + `COUNT(*)`；搜索用 `LIKE`，**不做 FTS**
- 题库种子放 `composeResources/files/seed_questions.json`，首启动导入（不硬编码进 Kotlin，避免 64KB 方法体上限）
- 导航用 CMP 版 navigation-compose + `@Serializable` 类型安全路由；状态用 ViewModel + StateFlow
- DI：**Koin 4.1.1**（2026-09-05 用户明确要求，从手写 AppContainer 迁移）。commonMain 加 koin-core + koin-compose（只用 koinInject，不引 koin-compose-viewmodel）；模块在 di/AppModule.kt（AppDatabase/QuestionRepository/ChatRepository/ChatSettingsStore 四个 single）；initKoin() 幂等，各端入口调用（Application.onCreate / main.kt / MainViewController）；非组合代码用 koinGet<T>()（= defaultContext().get().get(T::class)，注意 KoinContext 无参 get() 返回的是 Koin 实例本身）；VM 仍由 UI remember 创建、依赖走 koinInject（列表 VM 要按 (分类,语言) 重建、ChatViewModel 跨 Tab 共享，koinViewModel 语义会破坏这两点）
- 内置题可改可删，配「恢复内置题库」

## 本机构建约定（重要）
- **必须用项目根的 `gw` 脚本构建**。它把四个代理属性置空（`-Dhttp.proxyHost= -Dhttp.proxyPort= -Dhttps.proxyHost= -Dhttps.proxyPort=`），
  用来覆盖 `~/.gradle/gradle.properties` 里钉死的**失效代理端口 12334**（该文件优先级高于项目级，写 systemProp 无效，只有命令行 `-D` 能覆盖）。
  置空后本机走**直连互联网**（curl 已验证可达 Maven Central / Google Maven）。**用户不希望改动这个全局文件。**
- `JAVA_HOME` 用 `/Applications/Android Studio.app/Contents/jbr/Contents/Home`（JDK 21）。该 JBR **无 jpackage**。
- **不要执行 `./gradlew build`**：会触发 iOS 原生编译，本机无 Xcode 必然失败。
  验证只用 `:androidApp:assembleDebug` 与 `:desktopApp:compileKotlin`。
- 原生安装包限制：macOS 的 dmg 受 jpackage 缺失所限；Windows 的 exe/msi 只能在 Windows 上打。

## CMP 1.12.0 版本坑（复用）
- `compose.material3` 无 stable，版本目录单独钉 `1.12.0-alpha03`，其余 compose 库保持 `1.12.0`。
- `material-icons-extended` 在 `org.jetbrains.compose.material` 组最高仅 `1.7.3`，与 compose 1.12 不匹配 → 不引图标库；UI 用 `ui/components/AppIcons.kt` 自绘矢量图标（`ImageVector.Builder`+`addPathNodes()` 解析 Material 24dp path；注意 `addPath` 参数名是 `strokeLineCap`）。
- `androidx.activity:activity-compose` 无 `1.13.0`，可用 `1.10.1`（Google Maven 有 1.9.3~1.12.1）。
- Compose Resources 生成的 `Res` 包名是 `interviewapp.shared.generated.resources.Res`（非 `org.jetbrains.compose.resources.Res`）；`Res.readBytes("files/x.json")` 为公开挂起函数，无需 experimental opt-in。
- 纯 Kotlin-JVM 桌面模块源码放 `src/main/kotlin`（不是 KMP 的 `src/jvmMain/kotlin`），否则 `compileKotlin` 显示 NO-SOURCE。
- 桌面 `compileJava`(21) 与 `compileKotlin`(17) JVM target 不一致会报错 → Kotlin 设 `JVM_21`。
- KSP 须匹配 Kotlin：Kotlin 2.4.x → KSP `2.3.11`（已验证与 Room 3.0.2 兼容）。
- **【必配，删了就崩】`kotlin { android { androidResources.enable = true } }`**（2026-09-03 修崩溃时加）。
  原因：JetBrains 已知缺陷 **CMP-9547** —— AGP 9 的 `com.android.kotlin.multiplatform.library` 下，
  composeResources 不会自动拷进 Android assets（CopyResourcesToAndroidAssetsTask 缺 outputDirectory），
  运行期必抛 `MissingResourceException`，APK 里 `assets/` 整个为空。
  **任何放 composeResources 的文件（种子 JSON / 图片 / 字符串）都依赖这一行**。
- Room 3.0 的 Gradle 插件 id 是 `androidx.room3`（不是 `androidx.room`），其扩展块是 `room3 { schemaDirectory(...) }`（不是 `room { }`）；`@Database` 里 `exportSchema=false` 可免去提交 schema JSON。Room 3.0 仍要求 `@ConstructedBy`+`RoomDatabaseConstructor`、`setDriver(BundledSQLiteDriver())`、`expect/actual getDatabaseBuilder`，与 2.x 写法一致。

## 用户协作偏好
- 决策类问题倾向直接选推荐项，但会对结构性设计提出质疑并要求改（如否决单模块方案）——设计时应主动解释「为什么这么分」。
- 不喜欢在验证阶段被弹窗/占屏打扰（明确选了「不跑桌面窗口、不启模拟器」）。
