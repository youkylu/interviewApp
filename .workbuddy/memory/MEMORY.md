# 项目长期记忆：interview（面试题 App）

## 〇、主题文件（按需读，别一次全读）
本文件只留**铁律与判据**。细节、证据链、量化数据在同目录 `topics/`，动手前按需读对应那篇：
- `topics/architecture.md` — 导航绑定机制、依赖链为什么单向、工厂/产品模式展开
- `topics/build.md` — 构建命令与坑、iOS 全流程、依赖版本细节（CMP 1.12 / material3 / mediapipe）
- `topics/lifecycle.md` — VM 生命周期、TTS 引擎结构、语音会话、TTS 平台坑的完整证据
- `topics/compose.md` — 重组优化做法与量化、组合期陷阱、窗口内边距推导、视觉层 token 明细
- `topics/seed-bank.md` — 四段式答案格式、双语批量流程、种子同步机制
- `topics/tooling.md` — 查 API 的快捷取证法、技能清单、技能市场、工具坑

日期日志同目录 `YYYY-MM-DD.md`（append-only，只追加不重写）。

## 一、项目定位
CMP 四端面试题 App（Windows/macOS/Android/iOS）。底部三 Tab（题库/AI 对话/设置）。
题库 6 分类（`Category` 枚举顺序即首页顺序）：frontend / android / ios / harmony / git / system_design。
题量（双语成对）：android 177 / frontend 59 / ios 65 / harmony 54 / system_design 45 / git 30，共 446。
三端编译已打通（Android APK / 桌面 JVM / iOS xcodebuild，Xcode 26.6）。

## 二、架构铁律
**依赖链**：`core:common`→`core:model`→`core:domain`→`core:data`(所有第三方实现)→`core:ui`→`feature:questions`/`feature:chat`→`shared`(壳)→androidApp/desktopApp/iosApp。
- feature 只准依赖 core:common/model/domain/ui，**禁依赖 core:data**；换框架只动 data impl + DataModule。
- 「工厂单例 / 产品 per-page」：`single<TtsEngineFactory>` 单例的是**工厂**，产品每次 `create()` 新建、由调用方（VM `onCleared`）释放。工厂自带 `isSupported` 纯查询，**UI 不要 `create()` 探测**。

**导航下沉**：`@Serializable` 路由 + `NavGraphBuilder.xxxGraph()` 都在各 feature 的 `ui/navigation/`；壳只调 `questionGraph(nav, onChangeLanguage)` / `chatGraph(chatVm)`，只认三个 Tab 根路由名做选中态。navigation-compose 与 serialization 插件由 feature 约定插件注入（`core:model` 的序列化是 implementation，**不传递**）。新建/查看拆成 `QuestionCreateRoute`/`QuestionDetailRoute`，负 id 哨兵收进 feature。
- destination id = `serializer().generateHashCode()`（由 serialName + 各属性名决定），注册与 `navigate` 两端各自独立算出 ⇒ **改类名/属性名 ⇒ id 变 ⇒ 已保存的导航状态失效**。机制展开见 `topics/architecture.md`。

**MVI**：`MviViewModel<S,I,E>`；`setState` 用**隐式 this 的 `copy(...)`**，不要 `setState { s -> … }`（接收者是 `S.() -> S`）。
`onCleared` 要 `intents.close()` **再** `intentLoop.cancel()`：只 cancel 不 close ⇒ 销毁后 dispatch 仍静默入队、Channel 把意图与 continuation 一起兜着；只 close 不 cancel ⇒ 积压意图在 VM 销毁后继续执行。`intentFlow`（`intents.receiveAsFlow()`）已删（零调用点，且对外暴露不绑 VM 作用域的 Flow = 任意生命周期都能收集的误用入口）。

## 三、构建与运行（细节见 `topics/build.md`）
- **必须用项目根 `gw` 脚本**（置空四个 `-Dhttp(s).proxyHost=Port`，覆盖 `~/.gradle/gradle.properties` 里失效的代理端口 12334；**用户不想改那个全局文件**）。
- `JAVA_HOME` = `/Applications/Android Studio.app/Contents/jbr/Contents/Home`（JDK 21，无 jpackage）。
- **不要跑 `./gradlew build`**（会触发 iOS 原生编译）。验证用 `./gw :androidApp:assembleDebug :desktopApp:compileKotlin`，涉 commonMain 改动再补对应 iOS 目标。Android 变体任务名**不是** `compileDebugKotlinAndroid`（写错得到 `BUILD FAILED in 1s`，别误判成代码错）。
- KSP 须匹配 Kotlin：2.4.x → KSP `2.3.11`。
- **KMP 源集 `files()` 引 jar 在 AS 索引不可靠** → 用仓库内 Maven `core/data/libs-repo/`（jar+pom），settings 里加 `maven { url = uri(file(…)) }`（`PREFER_SETTINGS` 必须在 settings 里）。`.gitignore` 的 `*.jar` 要按路径加白名单。
- **iOS**：先 `export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer`（机器上 `xcode-select` 仍指 CommandLineTools）；`xcodebuild … ARCHS=arm64`（工程只声明 iosSimulatorArm64，缺了会 `Unknown iOS simulator arch`）；**必须沙箱豁免 + 前台跑**。
- **Kotlin/Native 两必知**：① `Dispatchers.IO` 是 JVM-only → 统一走 `platformIoDispatcher`；② ObjC **category** 方法（如 `preferredLanguages`）生成**包级扩展**，要 `import platform.Foundation.preferredLanguages`。

## 四、依赖版本必记（细节见 `topics/build.md`）
- `compose.material3` 钉 `1.12.0-alpha03`（该线无 stable，最高 stable 只有 1.9.0）；不引 material-icons-extended → `AppIcons.kt` 自绘。
- **CMP 没有 BOM**（JetBrains 不发布，实测 404）：版本对齐＝toml 里 `composePlugin` 一个 version ref 喂 5 个构件。
- **`kotlin { android { androidResources.enable = true } }` 必配**（CMP-9547：AGP 9 下 composeResources 不进 Android assets，运行期 `MissingResourceException`）。
- `packageOfResClass` 只填**包名**；读 composeResources 的模块要加 `compose.runtime` + `compose.components.resources`。
- 桌面纯 JVM 模块源码放 `src/main/kotlin`；Kotlin `JVM_21`。expect class actual typealias 到抽象类时，两边都要 `abstract class`。
- **TopAppBar 配色只剩一个工厂**：`TopAppBarDefaults.topAppBarColors(...)`（`centerAligned`/`medium`/`large` 三兄弟标弃用）；等价性证明见 `topics/build.md`。
- **⚠️ `mediapipe = "0.10.35"` 不能升到 1.x**：`LlmInference`/`LlmInferenceSession` 是**类级** `@Deprecated`、aar 内无替代类；官方已 maintenance-only，要求迁 **LiteRT-LM**。迁移是独立任务、必须真机验证，**不许夹带进告警清理**（背景见 `topics/build.md`）。

## 五、数据与种子题库（细节见 `topics/seed-bank.md`）
- **Room KMP 3.0.2**（包名/插件 `androidx.room3`，扩展 `room3 { }`）；**手动迁移必须显式 CREATE TABLE**（空迁移启动即崩）。分页 `LIMIT/OFFSET`+`COUNT(*)`；搜索 `LIKE`，**不做 FTS**。
- DI **Koin 4.1.1**（只用 koinInject，不引 koin-compose-viewmodel；VM 由 UI 创建）。i18n `AppStrings` 类型安全双语文案 + CompositionLocal；题库双语靠行级 `lang` + `pairKey`。
- 种子在 `core/data/.../composeResources/files/seed_<分类>.json`(+`_en`)，首启动导入；按 **(category, title, lang)** 增量补录 + 内容不一致自动刷新（`userModified=1` 跳过）。
- **去重键必须带 category**（frontend 与 harmony 都有「Promise 与 async/await」，只按 title+lang 建索引会让两条种子命中同一行、每次启动互相覆盖）。**禁止改种子 `title`**（会重复导入）；改内容只替换 `summary`/`answer`，收尾用 `git show HEAD:<seed>` 比对 title 序列。
- **新增分类要动 4 处**：`Category` 枚举 → `SeedLoader.SEED_BASES` → `HomeScreen.styleOf()`（穷尽 `when`，漏了编译失败）→ `AppIcons` 自绘图标 + `AppColors` 分类色表。
- **答案标准＝四段式面试稿**（全 6 分类已达标）：`**一句话**` → 4-5 条加粗小标题 → 顶层代码块 → `**加分点**`（英文对应 `**In one sentence**`/`**Bonus points**`），每题 800-1200 字，**禁止用表格**（`MarkdownText` 不支持）。格式与批量流程见 `topics/seed-bank.md` + 技能 `bilingual-seed-batch`。
- **英文答案必须零 CJK**；中英不得串味（zh 里不许有 `**In one sentence**`，en 里不许有 `**一句话**`）。

## 六、内存与资源生命周期（规则；证据见 `topics/lifecycle.md`）
- **页面级 VM 必须用 `viewModel(key=…)` 挂在 NavBackStackEntry 上，不能用 `remember`**（remember ⇒ 列表丢分页 / 详情 `onCleared` 永不触发 ⇒ TTS 泄漏）。factory 的 `remember` key 必须覆盖它捕获的**全部入参**。VM 保活后要补「原地刷新」意图。
- **根部 VM（`ChatViewModel`）挂根 ViewModelStoreOwner**（三端都现成，别再怀疑）。**壳模块 `shared` 必须显式加 `implementation(libs.lifecycle.viewmodel.compose)`**（feature 的是 implementation、不传递）。
- **首屏 loading 的初值必须是 `true`**：`init` 第一句若是挂起调用（如 `resolveLang` 的 Room 查询）会先让出线程 ⇒ 组合用**初始状态**渲染首帧；初值 `false` 时「items 空 + 未加载」命中空状态分支，**每开一次页面闪一帧**。（为什么中间态不漏到 UI：见 `topics/lifecycle.md`。）
- **页面级生命周期不许 close 进程级单例**：`ChatEngine` 是 Koin `single`、`HttpClient` 是 `by lazy` 且 close 后不重建 ⇒ `ChatViewModel.onCleared` **只留 `onDeviceController.unload()`**（可逆+幂等），**已删 `remoteEngine.close()`**。
- **TTS 引擎「每轮一个」**：`OfflineTts` 与 `AudioTrack` **不做实例字段**，是 `speak()` 工作线程的局部变量、在各自 `finally` 里释放；`shutdown()` 只 `stop()+join`、**不 free**。规则：**谁创建谁释放，且始终同一条线程**。
- **`HttpModelDownloader` 的 HttpClient 收进伴生对象 `by lazy` 共享**（生命周期与进程一致 ⇒ 不存在「谁来 close」）。
- **语音会话有效性看 `sessionActive`，不看 `running`**（后者走系统识别路径 A 时恒 false），且在 `onError` 降级条件与 `startSherpa()` 开头**双重校验**。

## 七、TTS 平台坑（细节全在 `topics/lifecycle.md`）
做 TTS / JNI / 语音相关改动前**先读它**。两条最容易翻车的：
- **⚠️ Android 收尾死循环**：`stop()` 会**冻结** `playbackHeadPosition` ⇒ `while (head < totalFramesWritten)` 永不退出（症状：只念第一段、按钮卡死）。
- **⚠️ JNI 回调必须用具名类**：native 侧要的是**装箱 `Integer`** 描述符，Kotlin lambda 只生成 `int invoke(float[])` ⇒ `NoSuchMethodError` → Runtime abort。**任何 JNI 回调都要 javap/dexdump 核对描述符**。

## 八、Compose 性能与重组（做法与量化见 `topics/compose.md`）
- **别做经典稳定性优化**：Kotlin 2.4 默认 strong skipping（unstable 参数按 `===` 比、lambda 自动 remember）。要压的是**状态更新频率**与**状态读取作用域**。判据＝类型是否重写 `equals`（有 ⇒ 能跳过）；**别查了**：`TextFieldColors`/`TopAppBarColors`/`TextStyle`/`Modifier` 元素/`BorderStroke` 都安全。唯一例外：`List`/`Map` 内联字面量（`listOf(…)`）永远判不等 ⇒ 必须 `remember`。
- **订阅粒度＝`State` 对象，不是字段**：`by vm.state.collectAsState()` 后在函数体读任意字段 ⇒ 整页订阅整份 UiState。切字段用 `ui/runtime/stateField(uiState) { it.xxx }`；**要收窄的值必须下沉进子组件、并传 `State` 而不是值**（传值＝在调用方先读，收窄作废）。四页已收窄（题库/详情/聊天/设置），量化见 `docs/重组收窄-2026-09-30.md`。**`by` 委托属性不能 smart cast**（`tts is Error` 后取字段须另存局部 val）。
- **先读编译器报告再动手**：`{module}/build/compose-reports/*-composables.txt` 里找**不是** `restartable skippable` 的组件。
- **流式累积必须用 `StringBuilder`**（`draft += delta` 是 O(n²)）；**流式 `setState` 与下载进度都按 200ms 时间片收敛**。
- **`MarkdownText` 段落 `remember` key 取「本节点自己的子串」**，不能取整篇 `src`。
- **`remember { derivedStateOf { … } }` 里绝不能捕获外层局部 `val`**（会冻结在**首帧**；曾让分页退化成全量加载）—— 在 derived 块内直接读 `state.items`。
- **`@Composable` getter 不能在非组合上下文调用**（如 `WindowInsets.ime`）；**`koinInject` 也不能放进 `remember {}`**。
- **列表拆分**：`LazyColumn` 必须独立成组件，否则敲字每键重组整屏 + 重建 item provider；网格切分算出的 List、`listOf`、组合期 `Regex(…)` 一律提前到 `remember`/文件级。**自绘图标** 26 个一律 `by lazyIcon(…)`。

## 九、UI 与内边距（完整推导见 `topics/compose.md`）
- **系统内边距所有权**：双层 Scaffold，壳层已设 `contentWindowInsets = systemBars.only(Horizontal + Bottom)` —— **顶部只能有一层管**（TopAppBar 内部已 `windowInsetsPadding`，壳层再算一遍就叠两次）。targetSdk 37 ⇒ Android 15+ 强制 edge-to-edge，这些值都非 0。
- **`Modifier.consumeWindowInsets(padding)` 不要用来交给 NavHost 统一扣减** ⇒ 键盘弹出时聊天输入栏下缘被盖住。**内层 Scaffold 的「末尾多一截空白 / FAB 偏高」是已知遗留**（修法＝内层写 `WindowInsets(0,0,0,0)`，聊天页已这么写，其余未逐个验证）。
- **下载进度对话框**：Downloading/Preparing **共用一个 AlertDialog**；标题不嵌百分比；防闪 `LaunchedEffect` 的 key 必须是**布尔 `ttsBusy`**（用 `ttsState` 会每次进度重启协程，`delay` 永远跑不完）。

## 十、视觉层（token 明细与映射表见 `topics/compose.md`）
- `core/ui/.../ui/theme/` 是**全 App 唯一主题装配点**；页面里**不应再出现** `Color(0xFF…)`、`RoundedCornerShape(12.dp)` 这类字面量。五个文件：`AppTokens.kt`（Spacing/Radius/Sizes/Motion）、`AppColors.kt`、`AppTypography.kt`、`AppModifiers.kt`、`components/AppCard.kt`。
- **新增分类要在这里补色**（`LightCategory` / `DarkCategory` 两张表）。新页面直接用 `AppCard`，**别再引 `OutlinedCard`**。
- **`Modifier.pressScale`**：读 `scale` 必须在 `graphicsLayer` 的 lambda **内**；**自绘手势控件（麦克风）不发布 InteractionSource 事件**，只能用 Boolean 重载自己记按住状态。

## 十一、工具链与技能（清单见 `topics/tooling.md`）
- **查 API 是否可用**：从 Gradle 缓存抠 aar → 内层 `classes.jar` → `javap`（查实验性加 `javap -v | grep -i Experimental`），比跑构建快。
- **扫弃用告警必须加 `--rerun-tasks`**（增量构建下 compile task 多 UP-TO-DATE，告警不重打印 ⇒ 会得出假的「零告警」）。
- **技能**：自建 `compose-recomposition-optimize` / `compose-kmp-leak-audit` / `compose-design-system-tokens` / `deprecated-api-cleanup` / `bilingual-seed-batch`；外部设计类 `ui-ux-design-system`（本品类反模式＝**AI 紫粉渐变**）、`apple-design`、`zxh-make-interfaces-feel-better`。
- **技能市场**：内置市场只支持**单关键词**；SkillHub 的 `lightmake.site` 语义搜索**已失效**，别用。装完必须**审包**（U+2011 连字符文件名、`@references` 是否真能解析）。

## 十二、用户协作偏好
- 决策类问题直接选推荐项，但会质疑结构性设计——主动解释「为什么这么分」。
- 不喜欢验证阶段被弹窗/占屏打扰（不跑桌面窗口、不启模拟器）。
- **同文件多次编辑要串行**（一次 Edit 块里多条只有最后一条生效，改完 grep 复核）。
- 期望结论有证据（grep/读源码，不靠猜）+ 可量化，注释写「为什么」，收尾给中文汇报。
