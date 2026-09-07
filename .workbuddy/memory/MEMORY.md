# 项目长期记忆：interview（面试题 App）

## 项目定位
Compose Multiplatform 四端面试题 App（Windows / macOS / Android / iOS）。
分类（前端/Android/iOS/鸿蒙）→ 分页+搜索列表 → 详情查看/编辑/保存 → 新增/删除，Room KMP 本地存储。

**当前进度（2026-09-05）：多模块分层架构 + MVI 重构完成并通过 Android + 桌面 JVM 编译验证（commit e477711）**。此前底部 Tab + AI 对话（远程流式 + 端侧大模型）+ i18n 双语 + 题库修复也全部完成（APK debug 192MB，MediaPipe 4 ABI + sherpa-onnx native 库占大头；题库 390×2，答案修正 61 处）。iOS 仅 Xcode 脚手架 + 占位端侧引擎，未编译。仍不要跑 `./gradlew build`。**

## 多模块分层架构 + MVI（2026-09-05 定型，用户要求「一看就是资深架构师写的」）
- **9 模块分层**：`core:common`（MviViewModel 基类/PlatformContext/DispatcherProvider/Time）→ `core:model`（Question/Category + domain/model/ChatModels·VoiceStatus·DownloadProgress）→ `core:domain`（repository 接口 + useCase）→ `core:data`（Room/Ktor/MediaPipe/llama/语音等全部第三方框架实现）→ `core:ui`（主题/组件/i18n）→ `feature:questions` / `feature:chat`（MVI 页面）→ `shared`（壳：导航+DI 装配）→ androidApp/desktopApp。
- **依赖铁律**：feature 只准依赖 core:common/model/domain/ui，**禁止依赖 core:data**；core:data 的 build.gradle 注释里写明这条规则。换框架只动 core:data 的 impl + DataModule 绑定。
- **build-logic included build**：三个约定插件 `interview.kmp.library`（KMP 三端目标+namespace 推导）/ `interview.compose.library` / `interview.feature`（feature 统一依赖）。Precompiled Script Plugin 里用不了类型安全 libs 访问器，要用 `VersionCatalogsExtension`。
- **MVI**：`MviViewModel<S:UiState,I:UiIntent,E:UiEffect>`（Channel 收意图→handleIntent→setState/sendEffect）；三页面各自 State/Intent/Effect。**setState 用隐式 this 的 `copy(...)`，不要写 `setState { s -> ... }`**（接收者是 S.() -> S，显式参数会编译错）。
- **用例层**：ResolveQuestionLanguage/SaveQuestion/DeleteQuestion/RestoreQuestionBank/SaveChatToBank，Koin factory 注册在各 feature 的 di/XxxModule.kt。
- **接口隔离**：domain 定义 ChatEngine/OnDeviceModelController/ModelDownloader/ChatSettingsStore/VoiceInputFactory 等契约；core:data 用适配器（OnDeviceChatEngine/ChatSettingsStoreAdapter/VoiceInputAdapter）包装平台 expect 类。引擎用 Koin `named("remote")` / `named("on_device")` 限定。
- **本轮踩坑**：①`koinInject` 是 @Composable，**不能放进 remember{} lambda**——先在组合作用域解析依赖，再 remember(sharedVm)；②expect class 要 actual typealias 到抽象类（如 android.content.Context）时，expect/actual 都必须 `abstract class`（默认 final 冲突）；③DataModule 里 data 层与 domain 层 `ChatSettingsStore` 同名冲突 → domain import 加 `as ChatSettingsStoreContract` 别名；④core:data 要读 composeResources 时必须加 `implementation(compose.runtime)` + `compose.components.resources`（compose 编译器插件强制 runtime 在 classpath）；⑤`packageOfResClass` 只填**包名**，类名固定为 Res（填全限定名会把 Res 当成包段）。

## AI 对话架构（2026-09-05 定型）
- App.kt：Scaffold + NavigationBar 三 Tab（题库/AI 对话/设置），单 NavHost 五路由；底栏只在根页显示（destination.route 与 object 路由 qualifiedName 比对）；Tab 切换 saveState/restoreState。ChatViewModel 在根部 remember 并共享两页——**remember 里必须先 AppContainer.init()**（组合早于 LaunchedEffect）。
- 远程：RemoteChatEngine，Ktor 3.1.3 `preparePost`+手工 SSE 解析（**勿升 3.2.0**：字段名带空格致 minSdk24 D8 dex 失败）；HttpClient() 自动选平台引擎。历史裁 20 条。
- 端侧：Android=MediaPipe tasks-genai 0.10.35（引擎/会话分层，采样参数在 LlmInferenceSession；默认 litert-community Qwen2.5-0.5B q8 .task，Gemma 要 HF token）；桌面=de.kherud:llama 4.2.0（4.x API `ModelParameters().setModel(path)`；取消只在 token 边界 break；默认 Qwen2.5-0.5B q4_k_m .gguf）；iOS 占位。
- 数据：DB v4 加 chat_messages（**MIGRATION_3_4 必须显式 CREATE TABLE，Room 手动迁移不自动建新表**——空迁移会启动即崩 "Migration didn't properly handle"，2026-09-05 实测踩坑）；ChatSettings JSON 存三端偏好；ModelDownloader（kotlinx-io：SystemFileSystem 顶层属性/write(ByteArray,Int,Int)/readByteArray 扩展）.part 临时文件+原子改名。
- 流式渲染：draft 用独立 `ChatUiState.draft` 字段，完成才落库——**不能往消息列表 append 增量**（会产生重复行）。

## TTS 语音朗读（2026-09-06 定型）
- 详情页顶栏播放按钮整题连播（标题→概要→题目→答案），朗读当前展示语言版本，进编辑模式自动停。
- 分层照搬 STT：domain `TtsEngine`/`TtsState`/`TtsEngineFactory` → data `expect class TtsPlayer` + `TtsEngineAdapter`（回调转 StateFlow）→ DataModule `single<TtsEngineFactory>`；feature VM 页面级 create / onCleared shutdown。
- **Android**：sherpa-onnx `OfflineTts`（1.13.5 jar 已有）。API 实测签名：构造 `OfflineTts(null, config)`（文件系统加载不用 assets）；`generateWithCallback(text, sid, speed) { chunk: FloatArray -> Int }` 返回 **1 继续 / 0 中止**；`OfflineTtsVitsModelConfig(model, lexicon, tokens, dataDir, dictDir, ...)`。模型 **vits-melo-tts-zh_en 167MB**（GitHub release `tts-models` tag，直连实测可达），tar 内含 `dict/` 子目录，解包必须保留相对路径（与 STT 只抽文件名的模式不同）。播放：AudioTrack MODE_STREAM PCM16 边合成边写。ABI 约束与 STT 相同（arm64-v8a/x86_64）。
- **桌面**：macOS `say -r <速率> -f <临时文件>` / Windows PowerShell System.Speech 读 UTF-8 临时文件。**坑：PowerShell 的 `$` 在 Kotlin 字符串必须写 `${'$'}`**，直接 `$(...)` 是语法错误。
- 朗读文本清洗：`Question.toSpeechSegments()`（feature/questions/ui/detail/SpeechText.kt）剔除围栏代码块/表格/图片 URL，保留列表符号与行内文字。
- `ChatSettings.ttsSpeed`（默认 1.0f）语速；下载/准备进度对话框可取消；`TtsState.Downloading.fraction` 取进度。

## i18n 双语架构（2026-09-04 定型）
- UI 文案：`i18n/AppStrings.kt` 类型安全双语文案类（漏翻编译期报错）+ `LocalStrings`/`LocalLanguage` CompositionLocal + `ProvideStrings`；`AppLanguage` = SYSTEM/ZH/EN；`LanguageStore` expect/actual 持久化（SharedPreferences/Preferences/NSUserDefaults）。
- 题库双语：行级 `lang` 字段（''=通用自建题两端可见/zh/en）；DAO 查询按 lang 过滤 + lang='' 兜底；列表 VM 以 `remember(category, language)` 重建。
- **详情页对照**：查看模式顶部「中文 | English」Tab（LanguageTabs），按 `pairKey` 查另一语言行即时切换；编辑模式隐藏；自建题不显示。
- **DB version 3**：v2 加 lang（MIGRATION_1_2），v3 加 `pairKey`（中英同 key 配对，种子 JSON 带 key 字段如 "android-042"）+ `userModified`（用户编辑过的内置题标记）。
- 种子：中英各 5 个文件（共 10 个），启动时全部导入；`seedIfNeeded()` 按 **(title, lang)** 增量补录 + **内容不一致的内置题自动刷新**（userModified=1 跳过仅回填 pairKey）——修正答案后装新包即生效，无需手动恢复题库。改种子里任何一题的 title 都会导致重复导入，禁止。

## 已定型的技术选型（勿再反复讨论）
- 数据库 **Room KMP 3.0.2（包名 `androidx.room3`）**。2026-09-02 从 2.8.4 迁移上来，纯机械替换（import 前缀 + 版本 + KSP 处理器 + Gradle 插件），四端编译已验证通过。Room 3.0 是 KMP 优先大重写（协程优先/去 SupportSQLite/新增 JS·WasmJS）；2.8.4 同样能跨四端，迁移主要是面向生态未来。不用 SQLDelight。
- 模块结构 **9 模块分层（core×5 + feature×2 + shared 壳 + androidApp/desktopApp/iosApp）**，2026-09-05 起废弃单 shared 大模块（用户先要求 Android 独立、后要求多模块分层，勿回退）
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
