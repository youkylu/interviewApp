# 主题：Compose 性能 / 重组 / 内边距（证据层）

> `../MEMORY.md` 只留判据与规则；本文件是做法、量化与窗口内边距的完整推导。
> 性能那轮的完整报告见 `docs/性能优化-2026-09-22.md`，弃用清理见 `docs/弃用API清理-2026-09-29.md`。

## 一、重组优化：先读数据，再动手

**数据来源**：`build-logic/interview.compose.library.gradle.kts` 里已开
`composeCompiler { metricsDestination; reportsDestination }`，产物在
`{module}/build/compose-reports/*-composables.txt|csv|log` 与 `compose-metrics/*/module.json`
（`build/` 已在 ignore 里）。
流程：先看 `*-composables.txt` 里哪些组件**不是** `restartable skippable`，再回源码找根因。

### strong skipping 改变了判据
Kotlin 2.4 默认开 strong skipping：unstable 参数按 `===` 比较、lambda 自动被 remember。
所以「给 UiState 加 `@Immutable`」「换 `kotlinx.collections.immutable`」这类**经典稳定性优化收益极小**。
省时间该压两件事：
1. **状态更新频率**（流式输出按时间片 flush，而不是每个 token 一次 `setState`）；
2. **状态读取作用域**（把大组件拆小，让不相关的子树拿到不变的入参）。

**唯一必须改的例外 —— `List` / `Map` 参数**：它们永远被判 unstable ⇒ 按 `===` 比较，
所以**内联字面量**（`SegmentedControl(options = listOf(…)`）等于每帧都不相等，
子组件**永久无法跳过**。必须提到 `remember`。
判据：看参数类型是否重写 `equals` —— 有 ⇒ 值相等 ⇒ 能跳过，别动。

### 已验证「不是问题」，别再花时间查
- `TextFieldColors`：每帧由 `OutlinedTextFieldDefaults.colors(…)` copy 出来，
  但该类 `@Immutable` **且重写了 `equals`**（45 个字段逐个比）+ `hashCode`。
  （我一度误判成「没有 equals」—— 类是 27,981 字符，我截的前 4,000 字符没覆盖到。
  教训：判定「有没有某成员」必须切**整个类体**。）
- `TopAppBarColors` 是 `@Stable` 且有 `equals`。
- `TextStyle` / `Modifier` 元素 / `BorderStroke` 都有值相等语义。
⇒ **不需要** CompositionLocal 那套方案。

## 二、`MarkdownText` 的流式关隘（本轮最大的一笔）

`RenderBlock` 把整篇 `src` 往下传，而流式输出每 60ms 就变一次 ⇒
如果段落的 `remember` key 取 `src`，**每个段落每帧都会重建 `AnnotatedString`**，
`Text` 的入参恒不等 ⇒ 整条消息全量重新排版。

改法：段落独立成 `Paragraph` composable，`remember` key 取**本节点自己的子串**（`node.textIn(src)`）
⇒ 未变段落直接复用（`AnnotatedString` 是 `@Immutable` 且有 `equals`）⇒ `Text` 组件跳过。

**量化**：用真实 GFM 解析器跑 9 份真实答案（1,631~2,923 字），按 5/20/60 字步进模拟流式裁剪，
统计每个刷新点有多少段落子串变化 —— 从 **6~10 个**降到**中位数 0~1、最大 2**。
复现：`intellij-markdown` 的 jvm jar 在 Gradle 缓存里，用 `javac` + `java` 写几十行流式模拟
（`IElementType.toString()` 返回类型名；`MarkdownElementTypes.PARAGRAPH` 是 `@JvmField`，
Java 侧当静态字段用；`-cp` 带 `kotlin-stdlib-<ver>.jar`，**不要**带 `-all` 那个，会
`NoClassDefFoundError`）。

**这个改法的前提**：行内渲染只读节点自身范围（引用式链接定义 `[b]: url` 会破坏它）——
本项目数据不会出现。

## 三、流式累积：`StringBuilder` 而不是 `+=`

`draft += delta` 是 `String.plus`，每个 token 复制全部已累积内容 ⇒ O(n²)。
**量化**：同样 9 份样本，`+=` 累计 **5,433,564** 字符 vs `append` 累计 **192,920** 字符 ⇒ **28×**
（约 10.4 MB → 0.37 MB 的 UTF-16 搬运量），单题区间 20×~37×。
Kotlin/Native 没有 JIT，这项收益比 JVM 上更值钱。

**下载进度节流统一 200ms**：详情页 TTS 是 `throttleDownloading(200L)`，
设置页模型下载已对齐（原本每 1 MB 发一次 ⇒ 整页重组）。

## 四、组合期陷阱（都踩过）

- **`remember { derivedStateOf { … } }` 里绝不能捕获外层局部 `val`**：`remember` 无 key ⇒
  只求值一次 ⇒ 闭包永久持有**首帧**的值。曾因此让 `questions.size` 冻结在 0、
  `shouldLoadMore` 恒真，无限滚动退化成**全量加载**。
  正确做法：在 derived 块内直接读 `state.items`（`by collectAsState` 的委托读 = 快照读，
  自动成为依赖）。
- **`@Composable` getter 不能在非组合上下文调用**（`derivedStateOf` / `remember` 的 lambda 里）。
  典型：`val WindowInsets.Companion.ime` 是 `@Composable @NonRestartableComposable get()`。
  解法：先在组合作用域取到对象，再进 derived —— 只要对象方法内部读的是 snapshot state，
  derived 照样能追踪。
- **`koinInject` 是 `@Composable`，不能放进 `remember {}` lambda**。
- **搜索框每敲一个字重组整屏**：`QuestionListScreen` 读了整个 state，而敲字期间**列表数据没变**。
  改法：把 `LazyColumn` 抽成 `QuestionListBody(questions, isLoading, endReached, listState, …)`，
  敲字时它的入参全不变 ⇒ 整个列表跳过，只有输入框自己重组。
  与聊天页的 `ChatMessageList` 同一手法。
- **网格切分 `Category.all.dropLast(…)` 写在 grid content lambda 里**：每次分配新 List 实例
  ⇒ item provider 重建。提到 `remember`。
- **`LanguageTabs` 用 `listOf(…).forEach`**：选中态一变两个 Tab 全重组。
  抽 `LanguageTab(code, label, isSelected, …)`，只重组那一个。
- **`Regex("\\s+")` 写在组合里**：每次重组都 `Pattern.compile`。提成文件级 `private val`。

## 五、`AppIcons` 自绘套路

不引 material-icons-extended（最高 1.7.3，与 1.12.0 不匹配）。做法：
- 圆用两段半圆弧拼（起终点相距 2r，`A r r 0 0 1` 各画半个）；连线用矩形；
  所有子路径**同向（顺时针）**绘制，靠 NonZero 规则求并集。
- 目视验证：`qlmanage -t` 在沙箱下失败 → 改用**无头 Chrome** 截图
  （`--headless=new --screenshot=… file:///x.svg`；SVG 里 width/height 写 240 +
  viewBox `0 0 24 24` 即 10 倍放大）。
- **26 个图标一律 `by lazyIcon(…)`**（返回 `Lazy<ImageVector>`）：`buildIcon` 里的
  `addPathNodes` 要解析 SVG path，而 `object` 初始化是全有或全无 ——
  饿汉式会让「取任意一个图标」= 一次性解析全部 26 个，全部压在首帧（iOS 无 JIT 更明显）。

### `MarkdownText` 的能力边界（渲染器本身）
自写的 GFM 子集渲染器，**不支持表格**：标题 / 段落 / 有序无序列表 / 围栏代码块 /
行内代码 / 粗体斜体删除线 / 引用 / 分割线 / 链接。
题库答案**禁止用表格** —— 会落到 else 分支被逐子节点渲染成一堆散行，对比改用列表。

## 六、系统内边距所有权

结构是**双层 Scaffold**：`App.kt` 壳层只管底栏；5 个页面各自 `Scaffold` + TopAppBar。

material3 `ScaffoldLayout` 的公式：
`top` = 无 topBar 时取 `insets.top`，否则取 topBarHeight；
`bottom` = 有 bottomBar 时取底栏高度，否则取 `insets.bottom`；
且 **Scaffold 自身从不消费内边距**（`consumeWindowInsets` 只是 KDoc 引用，不生效）。

- **顶部只能有一层管**：TopAppBar 默认 `windowInsets = TopAppBarDefaults.windowInsets`
  （`systemBars.only(Horizontal + Top)`）并在内部 `windowInsetsPadding`；
  壳层若再按 Scaffold 默认的 `systemBars` 算一遍 ⇒ 状态栏叠两次，标题上方多一条空白。
  **壳层已设 `contentWindowInsets = systemBars.only(Horizontal + Bottom)`**。
- **targetSdk 37 ⇒ Android 15+ 强制 edge-to-edge**，这些内边距都非 0，必须当真实值处理。
  （本地主题是 `Theme.Material.Light.NoActionBar`，`MainActivity` 没调 `enableEdgeToEdge`，
  但系统强制，所以照样生效。）
- **已知遗留**：内层 Scaffold 用默认 `systemBars`，其 content 会**再加一次**底部导航栏高度
  （滚动末尾多一截空白；横屏左右同理），并让二级页 FAB 高出一个导航栏高度。
  彻底修法是内层也写 `contentWindowInsets = WindowInsets(0, 0, 0, 0)`
  （聊天页已这么写），**尚未逐个验证**。
- **不要用 `Modifier.consumeWindowInsets(padding)` 交给 NavHost 统一扣减**：
  键盘弹出时壳层 `padding.bottom = 导航栏高度`，被消费后 `WindowInsets.safeDrawing` 的 bottom
  被多扣这一截 ⇒ 聊天输入栏下缘被键盘盖住（IME inset 本身已含导航栏区域）。
- **查证方法**：从 gradle 缓存取 `material3-android-*-sources.jar` /
  `foundation-layout-android-*-sources.jar`，读 `Scaffold.kt`、`AppBar.kt`、`WindowInsets.kt`。
  注意 sources jar 有 `samples-sources` 与普通两种，别取错。

## 七、视觉层细节

装配点在 `core/ui/src/commonMain/kotlin/com/interview/app/ui/theme/`，**全 App 唯一的主题装配点**。
四个文件的完整内容：

- `AppTokens.kt`
  - `AppSpacing` 8 档（xs / sm / md / lg / xl / xxl / …）
  - `AppRadius` — tiny6 / small10 / card14 / cardLarge18 / sheet24，另有
    `AppRadius.concentric(outer, padding)` 用于「外层圆角 = 内层圆角 + 内边距」的同心圆角
  - `AppSizes` — minTouchTarget 44 / Compact 40 / 各档图标尺寸
  - `AppMotion` — standard ζ1.0·k700、sheet ζ0.8·k900、press ζ1.0·k2200、pressScale 0.96、
    enter220 / exit150；另有泛型 `standardAs()` / `sheetAs()` 供颜色动画用
- `AppColors.kt` — 品牌色 + 深浅两套 `ColorScheme` + `AppExtraColors`
  (`isDark` / `category` / `brandGradient` / `success` / `warning` / `neutralEmphasis`)
  + `LocalAppColors`。6 个分类色分别在 `LightCategory` / `DarkCategory` 两张表里。
- `AppTypography.kt` — 字阶 + `TextStyle.tabular()`
- `AppModifiers.kt` — `AppShapes`（挂到 `MaterialTheme.shapes`）、`AppElevation`、
  `Modifier.pressScale(…)`
- `components/AppCard.kt` — 统一卡片（形状 / 描边 / 阴影 / 按压反馈 / 深色去阴影）

**CSS 规则 → Compose 对应**：
`text-wrap: balance` → `LineBreak.Heading`（只给标题档）；
`text-wrap: pretty` → `LineBreak.Paragraph`（给短正文与标签，**长答案正文不设**）；
`tabular-nums` → `fontFeatureSettings = "tnum"`；
`outer = inner + padding` → 自算 `AppRadius.concentric`；
动效可中断 → 用弹簧，不要 `tween(固定时长)`。

**`Modifier.pressScale` 两个要点**：
1. 读 `scale` 必须在 `graphicsLayer` 的 lambda **内**，否则每秒几十次按压变化会全组件重组；
2. 它有 `InteractionSource` 与 `Boolean` 两个重载 —— **自绘手势控件**
   （如聊天页麦克风的 `pointerInput + detectTapGestures`）**不发布 InteractionSource 事件**，
   只能用 Boolean 版自己记按住状态。

## 八、订阅收窄：`stateField` 与「传 `State` 不传值」

完整报告见仓库 `docs/重组收窄-2026-09-30.md`，这里只留判据与坑。

**机制**：Compose 的订阅粒度是 **`State` 对象**，不是字段。`val state by vm.state.collectAsState()`
之后在函数体里读任意字段，整页就成为**整份 UiState** 的订阅者 —— 该页任何字段变化都重跑页面函数体。

**工具**：`core/ui/.../ui/runtime/UiStateField.kt` 的

```kotlin
@Composable
fun <S, T> stateField(source: State<S>, selector: (S) -> T): State<T> = remember(source) {
    derivedStateOf(structuralEqualityPolicy()) { selector(source.value) }
}
```

**「值没变就不重组」的权威依据**（`runtime-1.12.0-sources.jar`，
`commonMain/.../snapshots/SnapshotStateObserver.kt`）：

```kotlin
// Invalidate only if currentValue is different than observed on read
val policy = derivedState.policy ?: structuralEqualityPolicy()
if (!policy.equivalent(derivedState.currentRecord.currentValue, previousValue)) {
    valueToScopes.forEachScopeOf(derivedState) { scope -> invalidated.add(scope) }
} else {
    statesToReread.add(derivedState)   // 值相等：不失效，只补读依赖
}
```

两点必须知道：
1. `derivedStateOf { }` **不带 policy 时 policy 是 `null`**（`DerivedState.kt` 的 KDoc：
   *"Derived states without mutation policy trigger updates on each dependency change"*）。
   上面那段 `?: structuralEqualityPolicy()` 是**兜底实现细节**，所以包装里显式传 policy。
2. List 的比较走 `AbstractList.equals` 开头的 `if (o == this) return true` 短路 ——
   `UiState.copy()` 没改到的字段仍是**同一个引用** ⇒ **O(1)**，不是逐元素比。

**核心手法（比 `stateField` 本身更重要）**：**传 `State`，不要传值**。
`SearchField(uiState, …)` / `InputRow(text: State<String>, …)` / `ChatMessageList(uiState, …)`
之所以收 `State` 而不是 `String`，是因为**传值等于在调用方先把值读出来**，订阅照样留在调用方。
Compose 的订阅是**读取时**登记的，不是参数传递时登记的。

**两个约束**：
- `selector` 必须是**不捕获外部变量**的纯选择器（`remember(source)` 只认 `source`；
  捕获变量的选择器会被永久冻结）。调用点一律写 `{ it.xxx }` 字面量。
- 同一个字段**不能在别处再读一次**，否则订阅又回到外层。

**坑：`by` 委托属性不能 smart cast**。`val tts by stateField(uiState) { it.ttsState }` 之后
`if (tts is TtsState.Error) { tts.message }` 编译报
*"'tts' is a property that has open or custom getter"* —— 委托属性每次访问都调 `getValue`，
编译器无法保证两次读到同一对象。**先取局部 val 再用**。（本项目两处：
详情页 `ttsState`、聊天页 `draft`。）

**量化（按状态迁移数出来，非运行时打点）**：聊天流式 flush 200ms
⇒ 一次 20s 回答旧写法 ≈100 次页面重跑、新写法 **2 次**（`draft` 在本页只读成 `{ it.draft != null }`）；
设置页下载 334MB 模型（3min）旧写法 ≈900 次、新写法 **0 次**；
四个输入框（题库搜索 / 详情编辑 / 设置 base url / 设置 model path）敲字旧写法每键 1 次整页、新写法 **0 次**。
