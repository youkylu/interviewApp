# 项目长期记忆：interview（面试题 App）

## 项目定位
CMP 四端面试题 App（Windows/macOS/Android/iOS）。底部三 Tab（题库/AI 对话/设置）。**2026-09-12：三端编译全部打通**（Android APK / 桌面 JVM / iOS `xcodebuild` BUILD SUCCEEDED，Xcode 26.6）。
题库分类 6 个（`Category` 枚举顺序即首页展示顺序）：frontend / android / ios / harmony / git / system_design。**2026-09-18 新增 git**（30 道双语高频题）。

## 架构（9 模块 + MVI）
- `core:common`→`core:model`→`core:domain`→`core:data`(所有第三方实现)→`core:ui`→`feature:questions`/`feature:chat`→`shared`(壳)→androidApp/desktopApp/iosApp。
- **铁律**：feature 只准依赖 core:common/model/domain/ui，**禁依赖 core:data**；换框架只动 data impl + DataModule。
- build-logic 三个约定插件（Precompiled Script 用 `VersionCatalogsExtension`）。
- **导航下沉（2026-09-10）**：`@Serializable` 路由 + `NavGraphBuilder.xxxGraph()` 都在各 feature 的 `ui/navigation/`；壳只调 `questionGraph(nav, onChangeLanguage)` / `chatGraph(chatVm)`，只认三个 Tab 根路由名做选中态。navigation-compose 与 serialization 插件由 feature 约定插件注入（core:model 的序列化是 implementation，不传递）。新建与查看拆成 `QuestionCreateRoute`/`QuestionDetailRoute`，负 id 哨兵收进 feature。**绑定机制**：`composable<T>` reified 拿 `T::class` → `serializer().generateHashCode()`（= serialName 与各属性名的 hash）作 destination id，注册与 `navigate` 两端独立算出同一值；route 字符串 = serialName（无默认值的参数拼 `/{name}`，有默认值/集合走 `?name={name}`）。改类名/属性名 ⇒ id 变 ⇒ 已保存的导航状态失效。
- **MVI** `MviViewModel<S,I,E>`；`setState` 用**隐式 this 的 `copy(...)`**，不要 `setState { s -> ... }`（接收者 S.() -> S）。`onCleared` 要 `intents.close()` **再** `intentLoop.cancel()`（2026-09-12）：只 cancel 不 close ⇒ 销毁后 dispatch 仍静默入队、Channel 缓冲把意图和协程 continuation 一起兜着；只 close 不 cancel ⇒ 积压意图会在 VM 销毁后继续执行。Channel 是纯内存对象，不 close 不泄漏系统资源，但语义不完整。**`intentFlow`（`intents.receiveAsFlow()`）已于 2026-09-20 删除**：全仓库零调用点，而对外暴露一个不绑 VM 作用域的 Flow 等于留了个「谁都能在任意生命周期收集」的误用入口。
- **工厂 vs 产品**：`single<TtsEngineFactory>` 单例的是工厂，产品每次 `create()` 新建、由调用方（VM `onCleared`）shutdown。工厂自带 `isSupported` 纯查询，UI 不要 `create()` 探测。

## TTS 关键坑
- **Android 死循环（2026-09-08 实测）**：原收尾 `t.stop(); while (t.playbackHeadPosition < totalFramesWritten)` → stop 冻结 head（永远落后于已写入帧数），循环永不退出 → **只念第一段、按钮卡死**。修法：先 `drainTrack`（等缓冲排空，带 deadline 兜底）再 `releaseTrack`；整轮共用一个 AudioTrack；段间 260ms 静音；`writePcm` 只累计实际写入。
- **⚠️ JNI 回调必须用具名类（8d7317f）**：sherpa `generateWithCallback` native 用 `GetMethodID("invoke","([F)Ljava/lang/Integer;")`（要**装箱 Integer**）。Kotlin lambda 只生成 `int invoke(float[])`，对不上 → NoSuchMethodError → Runtime abort。解法：具名类 `: Function1<FloatArray, Int?>`（**返回可空**才生成 Integer 描述符），调用点 `as Function1<FloatArray, Int>`。**任何 JNI 回调都要 javap/dexdump 核对描述符**。
- **状态机**：播放结束、停止都回 `Idle`（adapter 无条件设），不再有 `Stopped` 终态。`throttleDownloading(200ms)` 收敛下载。
- **Android 模型 = kokoro-multi-lang-v1_0（tar ~334MB，2026-09-08 从 vits-melo 换来）**：melo 英文靠 lexicon.txt 整词查词典（19.5万条），题库 2625 个词 OOV → 引擎回退逐字母拼读；kokoro 走 espeak-ng-data 音素引擎，任意英文可读。配置：`OfflineTtsKokoroModelConfig(model, voices.bin, tokens, dataDir=espeak-ng-data, dictDir=dict, lexicon=三个分语言词典逗号拼接)` + `OfflineTtsConfig(ruleFsts=date/number/phone-zh.fst)`；换模型先 `deleteRecursively` 旧目录再解包。sherpa `com.k2fsa:sherpa-onnx-android:1.13.5`（仓库内 libs-repo）。ABI 约束 arm64-v8a/x86_64。
- **SpeechText 拆驼峰**：`splitIdentifiers` 把 "onCreate"→"on create"、"Android12"→"android 12"，全大写缩写（API/KMP）不动。
- 桌面：macOS `say -r` / Windows PowerShell System.Speech（读 UTF-8 临时文件）。**PowerShell 的 `$` 在 Kotlin 字符串要写 `${'$'}`**。
- **✅ Android TTS 的「每轮一个引擎」结构（2026-09-20 重构，替代原字段缓存写法）**：`TtsPlayer.android` 里 **`OfflineTts` 引擎与 `AudioTrack` 都刻意不做实例字段**，而是 `speak()` 里工作线程的**局部变量**，在各自的 `finally` 里 `releaseTrack(out)` / `runCatching { engine.free() }`；`speak()` 起新线程前先 `stop()` + `worker?.join(WORKER_JOIN_TIMEOUT_MS=1500)`，`shutdown()` 只 `stop()+join`、**不再 free**。
  - 为什么：旧写法把新引擎赋给字段 `tts`、唯一 `free()` 在 `shutdown()`，于是「播完 → 再播一次」直接覆盖字段引用，上一个 kokoro 引擎（数百 MB native 内存）没人 free；`javap` 证实 jar 里 **只有 `protected finalize()`、没有 Cleaner** ⇒ 只能等 GC+finalizer，时机不可控。改成「一轮引擎只归一轮播放所有」后这条泄漏从结构上消失。
  - 顺带好处：`shutdown()` 不再跨线程 `free()`，与进行中的 native 合成的竞争窗口（原 `join(1000)` 超时后仍 free）也一起没了——**「谁创建谁释放」始终在同一条线程上**。
  - `totalFramesWritten` 仍是实例字段（`createTrack` 里 reset），靠 `speak()` 的 join 保证同一时刻只有一个 worker 在写它。
  - 性能未变（引擎本来就每轮加载）；若要变快可叠「按模型目录缓存引擎」，但那会把 `free()` 从线程私有变成跨线程资源，必须另外加锁。
- **`HttpModelDownloader` 的 `HttpClient` 是伴生对象里的 `by lazy` 共享实例（2026-09-20）**：过去是实例字段，于是 Android TTS / STT 兜底路径里 `runBlocking { HttpModelDownloader().download(...) }` 这种「临时 new 一个下载器」就会多出一整套连接池 + 调度线程，且没人负责 close。收到伴生对象后无论 new 多少下载器都复用同一套连接池，生命周期与进程一致，**不存在「谁来 close」这个问题**（也就没去改 `TtsPlayer`/`VoiceInput` 的 expect/actual 构造函数——那要动 6~9 个文件，风险不匹配）。

## 页面级 VM 生命周期
- **必须用 `viewModel(key=...)` 挂在 NavBackStackEntry 上**，不能用 `remember`：
  - 列表用 remember → 进详情时组合销毁、VM+分页丢失，返回后只剩第一页，rememberSaveable 的滚动 index 也落不回去。
  - 详情用 remember → `ViewModel.onCleared` 永不触发，TTS 引擎泄漏、离开页面后继续念。
- factory 的 `remember` key 必须覆盖它捕获的全部入参。
- VM 保活后要补「原地刷新」意图，否则详情页改动不反映。
- **✅ 根部 VM 也已改 `viewModel(factory=...)`（2026-09-20）**：`ChatViewModel` 是全项目唯一曾用 `remember` 创建 VM 的地方，那等于不进 ViewModelStore、`clear()` 永不调用——MainActivity 没声明 `configChanges`，每次旋转/深色切换/分屏就重建 Activity 并泄漏一个 VM（旧 VM 被 `AppDatabase → InvalidationTracker → Observer → Channel → 挂起 continuation` 强引用，GC 不掉且每次写库自己重查全表；连带模型 unload 与 generateJob 取消都不执行）。现在挂在**根 ViewModelStoreOwner** 上：作用域 = Activity / 窗口级，跨 Tab 共享语义不变，但能跨配置变更存活、并在真正结束时触发 `onCleared`。
- **根部 owner 三端都现成（查构件确认过，别再怀疑）**：`lifecycle-viewmodel-compose` 2.11.0 的 `LocalViewModelStoreOwner = compositionLocalWithHostDefaultOf(ViewModelStoreOwnerHostDefaultKey)`；CMP 1.12.0 的 `HostDefaultProviderImpl` 把该 key 映射到 `platformContext.architectureComponentsOwner.viewModelStoreOwner`，由 `ProvidePlatformCompositionLocals`（**skikoMain，桌面+iOS 共用**）provide `LocalHostDefaultProvider`；owner 实例来自 `ComposeContainer`（桌面 `ComposeContainer.desktop.kt:138` / iOS `ComposeContainer.ios.kt`，挂 `lifecycleDelegate.onLifecycleStateUpdated = ::setLifecycleState`），`setLifecycleState(DESTROYED)` 里 `viewModelStore.clear()` —— 这就是「窗口关闭 → onCleared」的闭环；连兜底的 `EmptyArchitectureComponentsOwner` 也是真实 `ViewModelStore` 持有者。**壳模块 `shared` 必须显式加 `implementation(libs.lifecycle.viewmodel.compose)`**（feature 是 implementation 引的，不传递）。
- **页面级生命周期不许 close 进程级单例**：`ChatEngine` 注册在 Koin 里是 `single`，其 `HttpClient` 是 `by lazy`、close 后不重建。所以 `ChatViewModel.onCleared` 里**只保留 `onDeviceController.unload()`**（可逆 + 幂等），**已删掉 `remoteEngine.close()`**（单向，且会导致「Activity 结束再重开 → 远程对话永久失败」）。只有「工厂单例 / 产品 per-page」的语音那套才该由调用方释放（见 DataModule 注释）。
- **`VoiceInput.android` 的会话有效性看 `sessionActive`（2026-09-20 新增）**：`running` 只表示「sherpa 录音循环在跑」，走系统识别路径 A 时恒为 false，判断不了「用户是不是已经关掉这次会话」。`sessionActive` 在 `start()` 置位，在 `stop()` / `destroy()` / `finishWith()`（经 `stopInternal()`）清除，并在 `onError` 降级条件与 `startSherpa()` 开头**双重校验**——挡住「用户短按两下只想要一次识别 → 系统服务随后才回调 onError → 降级逻辑把刚关掉的麦克风重新打开并持续录音」这条竞态。

## 本机构建约定
- **必须用项目根 `gw` 脚本**（置空四个 `-Dhttp(s).proxyHost=Port` 属性，覆盖 `~/.gradle/gradle.properties` 失效代理端口 12334；用户不想改这个全局文件）。
- `JAVA_HOME` = `/Applications/Android Studio.app/Contents/jbr/Contents/Home`（JDK 21，无 jpackage）。
- **不要跑 `./gradlew build`**（触发 iOS 原生编译）。验证只用 `./gw :androidApp:assembleDebug :desktopApp:compileKotlin`。
- KSP 须匹配 Kotlin：2.4.x → KSP `2.3.11`。

## iOS 构建（2026-09-12 首次打通）
- **命令**：先 `export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer`（`xcode-select` 仍指向 CommandLineTools，没动全局），再
  `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator -configuration Debug -destination 'generic/platform=iOS Simulator' ARCHS=arm64 ONLY_ACTIVE_ARCH=YES build`。
  **必须 `ARCHS=arm64`**：工程只声明 iosSimulatorArm64（无 iosX64），generic destination 默认带 x86_64 → `Unknown iOS simulator arch`。**xcodebuild 必须沙箱豁免**（写 `~/Library/Developer/Xcode/DerivedData`），后台跑必失败，只能前台。
- **Gradle 侧分步**：`:shared:compileKotlinIosSimulatorArm64`、`:shared:linkDebugFrameworkIosSimulatorArm64`。
- **Xcode 工程**：Run Script phase（`cd "$SRCROOT/.."` + 显式 export JAVA_HOME，Xcode 的 PATH 里没有 java）调 `./gw :shared:embedAndSignAppleFrameworkForXcode`；`ENABLE_USER_SCRIPT_SANDBOXING = NO`；源文件在 `iosApp/iosApp/`（与 PBXGroup `path=iosApp`、`INFOPLIST_FILE=iosApp/Info.plist` 对齐）。**手写 pbxproj 时 project 与 target 必须用两个不同的 XCConfigurationList**，指错会导致 SWIFT_VERSION/INFOPLIST_FILE 全部失效。
- **Kotlin/Native 两个必知**：① `Dispatchers.IO` 是 JVM-only（Native 上 internal，commonMain 引用即编译失败）→ 统一走 `platformIoDispatcher`（expect/actual，iOS 退 `Default`）；② ObjC **category** 方法（如 `NSLocale.preferredLanguages`）被生成为**包级扩展**，必须 `import platform.Foundation.preferredLanguages`——与挂在 companion 上的普通类属性（如 `standardUserDefaults`）写法不同，可用 `klib dump-metadata` 排查归属。

## 依赖管理
- **KMP 源集 `files()` 引 jar 在 AS 索引不可靠** → 用仓库内 Maven `core/data/libs-repo/`（jar+pom），settings.gradle.kts 的 `dependencyResolutionManagement` 加 `maven { url = uri(file("core/data/libs-repo")) }`（PREFER_SETTINGS 必须在 settings）。`.gitignore` 的 `*.jar` 要按路径加白名单。

## 已定型技术选型
- **Room KMP 3.0.2**（包名/插件 `androidx.room3`，扩展 `room3 { }`）；**手动迁移必须显式 CREATE TABLE**（空迁移启动即崩）。
- 分页 `LIMIT/OFFSET`+`COUNT(*)`；搜索 `LIKE`，**不做 FTS**。
- 种子在 `core/data/src/commonMain/composeResources/files/seed_<分类>.json`（中）+ `seed_<分类>_en.json`（英），首启动导入；按 **(category, title, lang)** 增量补录 + 内容不一致自动刷新（userModified=1 跳过）。**改种子 title 会重复导入，禁止**。
  - 去重键**必须带 category**（2026-09-18 修）：frontend 与 harmony 都有「Promise 与 async/await」，只按 title+lang 建索引会让两条种子命中同一行、每次启动互相覆盖内容。
  - **新增分类要动 4 处**：`Category` 枚举 → `SeedLoader.SEED_BASES` → `HomeScreen.styleOf()`（穷尽 `when`，漏了直接编译失败）→ `AppIcons` 自绘图标。
  - **答案内容标准＝四段式面试稿**（2026-09-20 起，**全 6 分类已达标**）：`**一句话**` → 4-5 条 `- **加粗小标题**：` → 顶层代码块（android 用 ```kotlin、frontend 用 ```javascript、系统设计用 ```text）→ `**加分点**`，英文对应 `**In one sentence**` / `**Bonus points**`，每题 800-1200 字，**禁用表格**（MarkdownText 不支持 GFM 表格）。分类题量：android 177（含 168-177 源码题）/ git / frontend 59 / harmony 54 / ios 65 / system_design 45，共 446 题双语。批量流程与校验清单见 skill `bilingual-seed-batch`。
  - 改种子内容时**只替换 summary/answer（content 可不动）**，key/顺序/title/category 必须逐位不变；收尾用 `git show HEAD:<seed>` 比对 title 序列，并核对 APK 内资产字节数与源文件相等。
  - **英文答案必须零 CJK**（EN 文件里出现汉字即回归）；中英答案不得互相串味（zh 里不许出现 `**In one sentence**`，en 里不许出现 `**一句话**`）。
  - **构建产物会藏脏数据（2026-09-20 踩到）**：往 `composeResources/files/` 里放过临时文件（如 `*.json.bak`）或改过 `packageOfResClass` 的包名，旧副本会留在 `*/build/generated/assets/`、`*/build/intermediates/assets/` 里，被 `mergeDebugAssets` → `compressDebugAssets` 一路打进 APK。**判定构建是否真的更新了种子：解包 APK 看 `assets/composeResources/<resPkg>/files/` 下 `seed_*.json` 字节数与源文件相等**（只看文件存在不算，Gradle 会 UP-TO-DATE 跳过打包）；同时确认该目录下只有**一个** res 包且无 `.bak`。清理办法：删掉 `*/build/**/composeResources/` 下的陈旧包目录与 `.bak`，再重新 `assembleDebug`。
- DI **Koin 4.1.1**（只用 koinInject，不引 koin-compose-viewmodel；VM 由 UI 创建）。
- i18n `AppStrings` 类型安全双语文案 + CompositionLocal；题库双语靠行级 `lang` + `pairKey`。

## CMP 1.12.0 必记
- `compose.material3` 钉 `1.12.0-alpha03`（1.12.0 线无 stable，Maven 上最高 stable 仅 1.9.0）；不引 material-icons-extended（最高 1.7.3）→ `AppIcons.kt` 自绘。
- **CMP 没有 BOM**（JetBrains 不发布 compose-bom，实测 Maven 404；BOM 是 androidx.compose 的机制）。1.12.0 废弃 `compose.*` 访问器后，版本对齐＝toml 里 `composePlugin` 一个 version ref 喂 5 个构件（人工 BOM）。material3 alpha03 依赖的是 1.12.0-beta01，Gradle 取高版本升到 1.12.0 stable，兼容。
- **`kotlin { android { androidResources.enable = true } }` 必配**（CMP-9547：AGP 9 下 composeResources 不拷进 Android assets，运行期 MissingResourceException）。
- `packageOfResClass` 只填**包名**；读 composeResources 的模块要加 `compose.runtime` + `compose.components.resources`。
- 桌面纯 JVM 模块源码放 `src/main/kotlin`；Kotlin `JVM_21`。
- expect class actual typealias 到抽象类时，expect/actual 都必须 `abstract class`。

## UI 踩坑
- **下载进度对话框**：Downloading/Preparing 必须**共用一个 AlertDialog**（两个独立框会闪）；标题不要嵌百分比；防闪 `LaunchedEffect` 的 key 必须是**布尔值 ttsBusy**（用 ttsState 会因每次进度更新重启协程，delay 永远跑不完）。
- `koinInject` 是 @Composable，**不能放进 `remember{}` lambda**。
- **`remember { derivedStateOf { ... } }` 里绝不能捕获外层局部 `val`**（2026-09-16）：`remember` 无 key ⇒ 只求值一次 ⇒ 闭包永久持有**首帧**的值。曾因此让 `questions.size` 冻结在 0、`shouldLoadMore` 恒真，分页退化成全量加载。正确做法是在 derived 块内直接读 `state.items`（`by collectAsState` 的委托读 = 快照读，会自动成为依赖）。
- **@Composable getter 不能在非组合上下文调用**（`derivedStateOf` / `remember` 的 lambda 里）。典型：`val WindowInsets.Companion.ime` 是 `@Composable @NonRestartableComposable get()`。解法：组合作用域先取对象，再进 derived —— 只要对象方法内部读的是 snapshot state，derived 照样能追踪。
- **别做经典稳定性优化**：Kotlin 2.4 默认开 strong skipping，unstable 参数按 `===` 比较、lambda 自动 remember。给 UiState 加 `@Immutable` / 换 `kotlinx.collections.immutable` 收益极小。要省时间就压**状态更新频率**（流式按时间片 flush setState）和**读取作用域**（拆小组件收窄重组）。
  - **但有个必须改的例外**（2026-09-22）：`List`/`Map` 参数永远判 unstable ⇒ 按 `===` 比较 ⇒ **内联字面量（`SegmentedControl(options = listOf(...))`）等于每帧都不相等，子组件永久无法跳过**。必须提到 `remember`。判据：看参数类型是否重写 `equals`（有 ⇒ 值相等 ⇒ 能跳过，别动）。
  - **已验证「不是问题」的**（别再花时间查）：`OutlinedTextFieldDefaults.colors(...)` 每帧 `copy` 出新 `TextFieldColors` —— 该类 `@Immutable` **且重写了 equals**（45 字段逐个比）；`TopAppBarColors` 是 `@Stable` 且有 equals；`TextStyle`/`Modifier` 元素/BorderStroke 都有值相等语义。
- **重组改成数据驱动**：`build-logic/interview.compose.library.gradle.kts` 已开 `composeCompiler { metricsDestination/reportsDestination }`，产物在 `{module}/build/compose-{metrics,reports}`（build/ 已 ignore）。先看 `*-composables.txt` 里哪些不是 `restartable skippable` 再动手。
- **`MarkdownText` 是自写的 GFM 子集渲染器，不支持表格**：支持标题/段落/有序无序列表/围栏代码块/行内代码/粗体斜体删除线/引用/分割线/链接。写题库答案**禁止用表格**（会落到 else 分支被逐子节点渲染成一堆散行），对比改用列表。
- **`MarkdownText` 的流式性能关隘（2026-09-22 改）**：`RenderBlock` 把整篇 `src` 往下传，流式期间每 60ms 变一次 ⇒ 若段落的 `remember` key 是 `src`，**所有段落每帧重建 `AnnotatedString` + `Text` 入参恒不等 ⇒ 整条消息全量重新排版**。改法：段落独立成 `Paragraph` composable，key 取**本节点自己的子串** ⇒ 未变段落复用（`AnnotatedString` 是 `@Immutable` 且有 equals）⇒ `Text` 跳过。已用真实解析器量化：6~10 段中每帧只重建中位 0~1 段。前提是行内渲染只读节点自身范围（引用式链接定义 `[b]: url` 会破坏，本项目数据不会出现）。**改动前先看 `docs/性能优化-2026-09-22.md`**。
- **流式累积必须用 `StringBuilder`，不能 `draft += delta`**：`+=` 是 `String.plus`，每 token 复制全部已累积内容，O(n²)。实测 1600~2900 字答案 20~37 倍差距（每条 35 万字符 → 1.7 万）。**下载进度节流统一 200ms**（详情页 TTS 是 `throttleDownloading(200L)`，设置页模型下载已对齐）。
- **自绘图标套路**（`AppIcons.kt`，不引 material-icons-extended）：圆用两段半圆弧拼（起终点相距 2r，`A r r 0 0 1` 各画半个）、连线用矩形，所有子路径**同向（顺时针）**绘制靠 NonZero 求并集。目视验证：`qlmanage -t` 在沙箱下失败，改用**无头 Chrome** 截图再看（`--headless=new --screenshot=… file:///x.svg`，SVG 里 width/height 写 240 + viewBox `0 0 24 24` 即 10 倍放大）。26 个图标一律 `by lazyIcon(...)`（`lazyIcon` 返回 `Lazy<ImageVector>`）—— `buildIcon` 里的 `addPathNodes` 要解析 SVG path 字符串，饿汉式会让「取任意一个图标」= 一次性解析全部 26 个，全压首帧（iOS 无 JIT 更明显）。

## 系统内边距（inset）所有权（2026-09-18）
**双层 Scaffold**：`App.kt` 的壳层只管底栏；5 个页面各自有 Scaffold + TopAppBar。material3 的 `ScaffoldLayout` 公式是 `top = 无 topBar 时取 insets.top，否则取 topBarHeight`、`bottom = 有 bottomBar 时取底栏高度，否则取 insets.bottom`，且 **Scaffold 自身从不消费内边距**（`consumeWindowInsets` 只是 KDoc 引用）。
- **顶部只能有一层管**：TopAppBar 默认 `windowInsets = TopAppBarDefaults.windowInsets`（= `systemBars.only(Horizontal+Top)`）并在内部 `windowInsetsPadding`。壳层若按 Scaffold 默认的 `systemBars` 再算一遍 ⇒ 状态栏被叠两次，标题上方凭空多一条状态栏高度的空白。**壳层已设 `contentWindowInsets = systemBars.only(Horizontal + Bottom)`**（只剔 Top）。
- targetSdk 37 ⇒ Android 15+ 强制 edge-to-edge，这些内边距都非 0，必须当真实值处理（本地主题 `Theme.Material.Light.NoActionBar`，`MainActivity` 未调 `enableEdgeToEdge`，但系统强制）。
- **已知遗留**：内层 Scaffold 用默认 `systemBars`，其 content 会**再加一次**底部导航栏高度（滚动末尾多一截空白；横屏左右同理），并让二级页的 FAB 高出一个导航栏高度。彻底修法是内层也写 `contentWindowInsets = WindowInsets(0,0,0,0)`（聊天页已经这么写），尚未逐个验证。
- **不要用 `Modifier.consumeWindowInsets(padding)` 交给 NavHost 统一扣减**：键盘弹出时壳层 `padding.bottom = 导航栏高度`，被消费后 `WindowInsets.safeDrawing` 的 bottom 被多扣这截 ⇒ 聊天输入栏下缘被键盘盖住（IME inset 本身已含导航栏区域）。
- 查证内边距行为的方法：从 gradle 缓存取 `material3-android-*-sources.jar` / `foundation-layout-android-*-sources.jar` 读 `Scaffold.kt`、`AppBar.kt`、`WindowInsets.kt`（注意 sources jar 有 `samples-sources` 与普通两种，别取错）。

## 视觉层（2026-09-18 重构完成）
`core/ui/src/commonMain/kotlin/com/interview/app/ui/theme/` 是**全 App 唯一主题装配点**，页面里**不应再出现** `Color(0xFF…)` 与 `RoundedCornerShape(12.dp)` 这类字面量：
- `AppTokens.kt` — `AppSpacing`(8 档) / `AppRadius`(tiny6/small10/card14/cardLarge18/sheet24 + `concentric(outer,padding)` 公式) / `AppSizes`(minTouchTarget 44 / minTouchTargetCompact 40 / 图标) / `AppMotion`(standard ζ1.0·k700、sheet ζ0.8·k900、press ζ1.0·k2200、pressScale 0.96、enter220/exit150，另有泛型版 `standardAs()/sheetAs()` 供颜色动画用)。
- `AppColors.kt` — 品牌色 + 深浅 ColorScheme + `AppExtraColors`(isDark / category / brandGradient / success / warning / neutralEmphasis) + `LocalAppColors`。6 个分类色在 `LightCategory`/`DarkCategory` 两张表里，**新增分类要在这里补色**。
- `AppTypography.kt` — 字阶 + `TextStyle.tabular()`。
- `AppModifiers.kt` — `AppShapes`(挂 MaterialTheme.shapes)、`AppElevation`、`Modifier.pressScale(...)`。
- `components/AppCard.kt` — 统一卡片（形状/描边/阴影/按压反馈/深色去阴影）。新页面直接用 `AppCard`，别再引 `OutlinedCard`。

**CSS 规则 → Compose 对应**（做样式时按这张表翻）：`text-wrap: balance`→`LineBreak.Heading`（只给标题档）；`text-wrap: pretty`→`LineBreak.Paragraph`（给短正文与标签，**长答案正文不设**）；`tabular-nums`→`fontFeatureSettings = "tnum"`；`outer=inner+padding`→自算 `AppRadius.concentric`；动效可中断→用弹簧不用 `tween(固定时长)`。

**`Modifier.pressScale` 的两个要点**：① 读 `scale` 必须在 `graphicsLayer` 的 lambda **内**，否则每秒几十次按压变化会全组件重组；② 有 `InteractionSource` 与 `Boolean` 两个重载 —— **自绘手势的控件（如聊天页麦克风 `pointerInput + detectTapGestures`）不会发布 InteractionSource 事件**，只能用 Boolean 版自己记按住状态。

## 设计类技能（`~/.workbuddy/skills/`，用户级，三个都装好了）
- `ui-ux-design-system` — 定方向：五域检索 + 反模式过滤，输出 PATTERN/STYLE/COLORS/TYPOGRAPHY/KEY EFFECTS/AVOID/CHECKLIST。本品类（开发者工具）的反模式是**「AI 紫粉渐变」**，渐变只走 indigo→violet 冷区。
- `apple-design` — 定动效：WWDC 弹簧参数表（移动 1.0/0.4s、旋转 0.8/0.4s、sheet 0.8/0.3s）+ 动量投射 `project()`（滚动 0.998 / 干脆 0.99）+ 橡胶边界。
- `zxh-make-interfaces-feel-better` — 定细节：同心圆角、图标光学对齐、边框 vs 阴影分工、换行、等宽数字、热区 40/44、按压 0.96。**纯 CSS 语境但每条都能翻成 Compose**（见上表）。
- **技能发现入口**：内置市场（`workbuddy_marketplace_skill`，**只支持单关键词**，多词查询返回 0）。SkillHub 的 `lightmake.site` 语义搜索**已失效**（任何查询都返回同一批热门技能、score 恒为 0.05），别用。
- 装完要**审包**：① 文件名是否用了 U+2011 非断行连字符（手敲路径必失败）② `@references/...` 是否真能解析、参考文件是否有实质内容（踩过一个包声称的 WWDC 规则文件与评审模板逐字节相同，等于空壳）。

## 查 Compose 新 API 是否可用的快办法
`~/.gradle/caches/modules-2/files-2.1/androidx.compose.<域>/<模块>-android/<版本>/*/*.aar` → 取内层 `classes.jar` → `javap -classpath`。比跑一次完整构建快得多。查是否实验 API 用 `javap -v | grep -i Experimental`。本项目已验证：`LineBreak.Heading/Paragraph` 存在且非实验；`TextStyle.fontFeatureSettings` 是 **String? 属性**（没有 `FontFeatureSettings` 这个类）。

## 用户协作偏好
- 决策类问题直接选推荐项，但会质疑结构性设计——主动解释「为什么这么分」。
- 不喜欢验证阶段被弹窗/占屏打扰（不跑桌面窗口、不启模拟器）。
- **同文件多次编辑要串行**（一次 Edit 块里多条只有最后一条生效，靠 grep 复核）。
