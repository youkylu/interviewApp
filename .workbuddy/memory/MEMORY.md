# 项目长期记忆：interview（面试题 App）

## 〇、主题文件（按需读，别一次全读）
本文件只留**铁律与判据**。细节、证据链、量化数据在同目录 `topics/`：
- `architecture.md` — 导航绑定机制、依赖链方向、工厂/产品模式、`api` vs `implementation` 实测
- `build.md` — 构建命令与坑、iOS 全流程、依赖版本细节（**§三/§四 的原文都在这**）
- `lifecycle.md` — VM 生命周期、TTS 引擎结构、语音会话、TTS 平台坑完整证据
- `compose.md` — 重组优化做法与量化、组合期陷阱、窗口内边距推导、视觉 token 明细
- `seed-bank.md` — 四段式答案格式、双语批量流程、种子同步机制
- `model-download.md` — 模型下载三条能力（断点续传/自动重试/前台保活）、清单与权限落点
- `litertlm.md` — LiteRT-LM 0.18.0 **全部配置面**（EngineConfig 8 / ConversationConfig 14 / per-message / ExperimentalFlags / 未用的 Session 与 Embedding 分支），含字节码实测默认值
- `tooling.md` — 查 API 快捷取证法、技能清单、技能市场、工具坑

日期日志同目录 `YYYY-MM-DD.md`（append-only，只追加不重写）。

## 一、项目定位
CMP 四端面试题 App（Windows/macOS/Android/iOS）。底部三 Tab（题库/AI 对话/设置）。
6 分类（`Category` 枚举顺序即首页顺序）：frontend / android / ios / harmony / git / system_design。
题量（双语成对）：android 177 / frontend 59 / ios 65 / harmony 54 / system_design 45 / git 30，共 446。
三端编译已打通（Android APK / 桌面 JVM / iOS xcodebuild，Xcode 26.6）。

## 二、架构铁律
**依赖链（两条支线，在 feature 汇合）**：数据支线 `core:common`→`core:model`→`core:domain`→`core:data`(所有第三方/平台实现)；UI 支线 `core:common`/`core:model`→`core:ui`（**ui 不依赖 domain/data**）；两支线汇于 `feature:{questions,chat}`→`shared`(壳)→三端 App。证据与例外见 `topics/architecture.md`。
- feature 只准依赖 core:common/model/domain/ui，**禁依赖 core:data**；换框架只动 data impl + DataModule。
- 「工厂单例 / 产品 per-page」：`single<XxxFactory>` 单例的是**工厂**，产品每次 `create()` 新建、由调用方（VM `onCleared`）释放。工厂自带 `isSupported` 纯查询，**UI 不要 `create()` 探测**。
- **工厂可以没有实现类**：`fun interface`（只有一个抽象方法）直接传 lambda，如 `VoiceInputFactory { VoiceInputAdapter(VoiceInput()) }`；出现第二个抽象成员（如 `TtsEngineFactory.isSupported`）就必须写真实现类。

**导航下沉**：`@Serializable` 路由 + `NavGraphBuilder.xxxGraph()` 都在各 feature 的 `ui/navigation/`；壳只调 `questionGraph(nav, onChangeLanguage)` / `chatGraph(chatVm)`，只认三个 Tab 根路由名做选中态。navigation-compose 与 serialization 插件由 feature 约定插件注入（`core:model` 的序列化是 implementation，**不传递**）。新建/查看拆成 `QuestionCreateRoute`/`QuestionDetailRoute`，负 id 哨兵收进 feature。
- destination id = `serializer().generateHashCode()`（由 serialName + 各属性名决定）⇒ **改类名/属性名 ⇒ id 变 ⇒ 已保存的导航状态失效**。

**MVI**：`MviViewModel<S,I,E>`；`setState` 用**隐式 this 的 `copy(...)`**，不要 `setState { s -> … }`（接收者是 `S.() -> S`）。`onCleared` 要 `intents.close()` **再** `intentLoop.cancel()`（顺序不可反，理由见 `topics/architecture.md`）。

## 三、构建与运行（细节全在 `topics/build.md`，改构建前先读）
- 常量级必记：**用项目根 `gw`**（用户不想改全局 `gradle.properties` 的失效代理）；`JAVA_HOME` = Android Studio 自带 jbr（JDK 21）；`KSP 2.3.11` 配 Kotlin 2.4.x。
- **别跑 `./gradlew build`**（触发 iOS 原生编译）。日常验证 `./gw :androidApp:assembleDebug :desktopApp:compileKotlin`，改 commonMain 再补 iOS 目标。
- **iOS 三件套**：先 export `DEVELOPER_DIR`；xcodebuild 显式 `ARCHS=arm64`；**必须沙箱豁免 + 前台跑**。
- **Kotlin/Native**：`Dispatchers.IO` 是 JVM-only ⇒ 走 `platformIoDispatcher`；ObjC category 方法生成**包级扩展**，要 `import platform.Foundation.xxx`。
- 其它（Android 变体任务名、`libs-repo` 引 jar、手写 pbxproj）见 topics。

## 四、依赖版本必记（细节见 `topics/build.md`）
- `compose.material3` 钉 `1.12.0-alpha03`；**CMP 没有 BOM**（版本对齐＝toml 一个 version ref 喂 5 个构件）；**`androidResources.enable = true` 必配**（CMP-9547）。
- TopAppBar 配色只剩 `TopAppBarDefaults.topAppBarColors(...)`（`centerAligned`/`medium`/`large` 已弃用）。
- **端侧推理安卓端已迁 LiteRT-LM**（2026-11-11）：`litertlm 0.18.0`（仅 `androidMain`；jvm 走 llama.cpp、iOS 占位）。**三条铁律**：① **只认官方 litert-community 的 `.litertlm`** —— 第三方 re-export 包实测恒报 `Input token ids are too long: 10 >= 2`（`ModelInfo` 谎报 1280，`maxNumTokens` 传 null/512/1024/2048 全都一样），换官方 `Qwen3-0.6B.litertlm` 立即正常；② 上下文上下界一律取 `ModelInfo.maxContextTokens()`（expect 属性 `contextTokens`），别用设置里的 `maxTokens`；③ **渲染必须下放 actual** —— LiteRT-LM 自带 chat template，手拼 `<|im_start|>` 会被套两层（system→`systemInstruction`、历史→`initialMessages`、本轮→`sendMessageAsync`；`Message` 构造函数 internal，只能用 `Message.user/model` 工厂），桌面没有模板层才自己拼 ChatML。配置面全表与踩坑证据见 `topics/litertlm.md`；下载器（续传+重试+前台服务）见 `topics/model-download.md`，其三条铁律：失败/取消**永不删 `.part`**、重试判据是**「本轮有无新增字节」**而非失败次数、保活失败一律**降级为不保活**。

## 五、数据与种子题库（细节见 `topics/seed-bank.md`）
- **Room KMP 3.0.2**（包名/插件 `androidx.room3`，扩展 `room3 { }`）；**手动迁移必须显式 CREATE TABLE**（空迁移启动即崩）。分页 `LIMIT/OFFSET`+`COUNT(*)`；搜索 `LIKE`，**不做 FTS**。
- DI **Koin 4.1.1**（只用 koinInject，不引 koin-compose-viewmodel；VM 由 UI 创建）。i18n `AppStrings` 类型安全双语文案 + CompositionLocal；题库双语靠行级 `lang` + `pairKey`。
- 种子在 `core/data/.../composeResources/files/seed_<分类>.json`(+`_en`)，首启动导入；按 **(category, title, lang)** 增量补录 + 内容不一致自动刷新（`userModified=1` 跳过）。
- **去重键必须带 category**；**禁止改种子 `title`**（会重复导入）；改内容只替换 `summary`/`answer`，收尾用 `git show HEAD:<seed>` 比对 title 序列。
- **新增分类要动 4 处**：`Category` 枚举 → `SeedLoader.SEED_BASES` → `HomeScreen.styleOf()`（穷尽 `when`，漏了编译失败）→ `AppIcons` 自绘图标 + `AppColors` 分类色表。
- **答案标准＝四段式面试稿**（全 6 分类已达标）：`**一句话**` → 4-5 条加粗小标题 → 顶层代码块 → `**加分点**`（英文对应 `**In one sentence**`/`**Bonus points**`），每题 800-1200 字，**禁止用表格**（`MarkdownText` 不支持）。
- **英文答案必须零 CJK**；中英不得串味（zh 里不许有 `**In one sentence**`，en 里不许有 `**一句话**`）。

## 六、内存与资源生命周期（规则；证据见 `topics/lifecycle.md`）
- **页面级 VM 必须用 `viewModel(key=…)` 挂在 NavBackStackEntry 上，不能用 `remember`**（remember ⇒ 列表丢分页 / 详情 `onCleared` 永不触发 ⇒ TTS 泄漏）。factory 的 `remember` key 必须覆盖它捕获的**全部入参**。VM 保活后要补「原地刷新」意图。
- **根部 VM（`ChatViewModel`）挂根 ViewModelStoreOwner**（三端都现成）。**壳模块 `shared` 必须显式加 `implementation(libs.lifecycle.viewmodel.compose)`**（feature 的是 implementation、不传递）。
- **首屏 loading 的初值必须是 `true`**：`init` 第一句若是挂起调用（如 `resolveLang` 的 Room 查询）会先让出线程 ⇒ 组合用**初始状态**渲染首帧；初值 `false` 时「items 空 + 未加载」命中空状态分支，**每开一次页面闪一帧**。
- **页面级生命周期不许 close 进程级单例**：`ChatEngine` 是 Koin `single`、`HttpClient` 是 `by lazy` 且 close 后不重建 ⇒ `ChatViewModel.onCleared` **只留 `onDeviceController.unload()`**（可逆+幂等），**已删 `remoteEngine.close()`**。
- **TTS 引擎「每轮一个」**：`OfflineTts` 与 `AudioTrack` **不做实例字段**，是 `speak()` 工作线程的局部变量、在各自 `finally` 里释放；`shutdown()` 只 `stop()+join`、**不 free**。规则：**谁创建谁释放，且始终同一条线程**。
- **`HttpModelDownloader` 的 HttpClient 收进伴生对象 `by lazy` 共享**（生命周期与进程一致）。
- **语音会话有效性看 `sessionActive`，不看 `running`**（后者走系统识别路径 A 时恒 false），且在 `onError` 降级条件与 `startSherpa()` 开头**双重校验**。

## 七、TTS 平台坑（细节全在 `topics/lifecycle.md`）
做 TTS / JNI / 语音相关改动前**先读它**。两条最容易翻车的：
- **⚠️ Android 收尾死循环**：`stop()` 会**冻结** `playbackHeadPosition` ⇒ `while (head < totalFramesWritten)` 永不退出（症状：只念第一段、按钮卡死）。
- **⚠️ JNI 回调必须用具名类**：native 侧要的是**装箱 `Integer`** 描述符，Kotlin lambda 只生成 `int invoke(float[])` ⇒ `NoSuchMethodError` → Runtime abort。**任何 JNI 回调都要 javap/dexdump 核对描述符**。

## 八、Compose 性能与重组（做法与量化见 `topics/compose.md`）
- **别做经典稳定性优化**：Kotlin 2.4 默认 strong skipping（unstable 参数按 `===` 比、lambda 自动 remember）。要压的是**状态更新频率**与**状态读取作用域**。判据＝类型是否重写 `equals`；唯一例外：`List`/`Map` 内联字面量（`listOf(…)`）永远判不等 ⇒ 必须 `remember`。
- **订阅粒度＝`State` 对象，不是字段**：`by vm.state.collectAsState()` 后在函数体读任意字段 ⇒ 整页订阅整份 UiState。切字段用 `ui/runtime/stateField(uiState) { it.xxx }`；**要收窄的值必须下沉进子组件、并传 `State` 而不是值**（传值＝在调用方先读，收窄作废）。四页已收窄（题库/详情/聊天/设置），量化见 `docs/重组收窄-2026-09-30.md`。**`by` 委托属性不能 smart cast**（`tts is Error` 后取字段须另存局部 val）。
- **先读编译器报告再动手**：`{module}/build/compose-reports/*-composables.txt` 里找**不是** `restartable skippable` 的组件。
- **流式累积必须用 `StringBuilder`**（`draft += delta` 是 O(n²)）；**流式 `setState` 与下载进度都按 200ms 时间片收敛**。
- **`MarkdownText` 段落 `remember` key 取「本节点自己的子串」**，不能取整篇 `src`。
- **`remember { derivedStateOf { … } }` 里绝不能捕获外层局部 `val`**（会冻结在**首帧**）—— 在 derived 块内直接读 `state.items`。
- **`@Composable` getter 不能在非组合上下文调用**（如 `WindowInsets.ime`）；**`koinInject` 也不能放进 `remember {}`**。
- **列表拆分**：`LazyColumn` 必须独立成组件，否则敲字每键重组整屏；网格切分算出的 List、`listOf`、组合期 `Regex(…)` 一律提前到 `remember`/文件级。**26 个自绘图标**一律 `by lazyIcon(…)`。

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
- **技能**：自建 `compose-recomposition-optimize` / `compose-kmp-leak-audit` / `compose-design-system-tokens` / `deprecated-api-cleanup` / `bilingual-seed-batch` / `memory-md-layering`；外部设计类 `ui-ux-design-system`（本品类反模式＝**AI 紫粉渐变**）、`apple-design`、`zxh-make-interfaces-feel-better`。
- **技能市场**：内置市场只支持**单关键词**；SkillHub 的 `lightmake.site` 语义搜索**已失效**，别用。装完必须**审包**（U+2011 连字符文件名、`@references` 是否真能解析）。

## 十二、用户协作偏好
- 决策类问题直接选推荐项，但会质疑结构性设计——主动解释「为什么这么分」。
- 不喜欢验证阶段被弹窗/占屏打扰（不跑桌面窗口、不启模拟器）。
- **同文件多次编辑要串行**（一次 Edit 块里多条只有最后一条生效，改完 grep 复核）。
- 期望结论有证据（grep/读源码，不靠猜）+ 可量化，注释写「为什么」，收尾给中文汇报。
