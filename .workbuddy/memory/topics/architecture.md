# 主题：架构细节（导航绑定、依赖方向的理由）

> `../MEMORY.md` 的「架构铁律」是规则；本文件是机制层面的展开。改导航 / 加模块时读这份。

## 一、类型安全导航的绑定机制

`composable<T>` 是 reified 的，拿 `T::class` 后调
`serializer().generateHashCode()` 作为 **destination id** ——
这个 hash 由 **serialName + 各属性名** 决定。

关键点：**注册端与 `navigate` 端各自独立算出同一个值**，两边不共享常量，
所以只要类名 / 属性名稳定，绑定就成立。

route 字符串的生成规则：
- 无默认值参数 → 拼成路径段 `/{name}`；
- 有默认值 / 集合类型 → 走查询串 `?name={name}`。

**因此：改类名或属性名 ⇒ id 变 ⇒ 已保存的导航状态（进程重建后的返回栈恢复）失效。**

## 二、为什么依赖链是单向的

**不是一条直线，是两条支线在 `feature` 汇合**（2026-10-08 读 build.gradle.kts 校正）：

```
数据支线:  core:common → core:model → core:domain → core:data
UI  支线:  core:common → core:model ──────────────────────→ core:ui
两支线汇合于 → feature:{questions,chat} → shared(壳) → androidApp/desktopApp/iosApp
```

- `core:ui` **只依赖 `core:common` + `core:model`**，不依赖 `core:domain` / `core:data`
  （证据：`core/ui/build.gradle.kts` 的 commonMain 只引这两个 project 依赖）。
  含义：UI 基建层看不到任何契约与实现，想在 UI 层用「需要 domain 契约的能力」
  只能走 feature，或把契约下沉到 `core:model`。
- **所有第三方实现集中在 `core:data`**（Room、Koin、sherpa、LiteRT-LM、llama.cpp…），
  feature 层只认 `core:domain` 的接口 ⇒ **换框架只动 `core:data` 的 impl + DataModule**。
- feature **禁依赖 `core:data`**：一旦破了这条，换实现就要改 UI 层。
- **唯一例外**：`core:ui/i18n/LanguageStore`（expect + 三端 actual，内部用 Context /
  NSUserDefaults / Preferences）是**平台实现放在 UI 层**。原因：语言偏好首帧就要用，
  而 ui 够不到 data，挪进 data 会迫使 ui 反向依赖 ⇒ 属**有意为之**，别当漏改去「修」。
  同理，判据是「平台/第三方 SDK + 需要多端不同实现」，不满足就不算违例。
- 导航下沉的理由：`@Serializable` 路由与 `NavGraphBuilder.xxxGraph()` 都在各 feature 自己的
  `ui/navigation/` 里；壳只调 `questionGraph(nav, onChangeLanguage)` / `chatGraph(chatVm)`，
  且只认三个 Tab 根路由名来决定选中态 ⇒ **壳不需要知道 feature 内部的任何路由**。
- navigation-compose 与 kotlinx-serialization 插件由 **feature 的约定插件**注入。
  注意 `core:model` 的序列化是 `implementation`，**不传递**，别的模块要用得自己声明。

### 判据：平台代码允许住在哪一层（2026-10-08 实测）

| 层 | expect 数 | 里面是什么 | 体量 |
|---|---|---|---|
| `core:common` | 3 | 零第三方依赖的平台**原语** | `Time.kt` 4 行、`DispatcherProvider.kt` 26 行、`PlatformContext.kt` 34 行 |
| `core:domain` | **0** | 纯契约 + 领域模型 | 22~82 行的 interface / data class |
| `core:data` | 9 | 带 SDK / IO / 进程外资源的实现 | Room、LiteRT-LM·llama.cpp、sherpa、设置存储 |

- **`core:domain` 是 KMP 模块、带 `androidMain`/`jvmMain`/`iosMain` 三个平台源集，
  但 expect 数 = 0** ⇒ 「domain 写不了 actual」不成立，是**刻意没写**。
- 判据一句话：**零依赖、几行的平台原语 → common；带 SDK / 带 IO / 带进程外资源 → data；
  domain 一个都不放。**

### 为什么 `TtsPlayer` 不能上移到 domain

1. **会成环**：`TtsPlayer.android.kt:10` 直接 `import com.interview.app.data.chat.HttpModelDownloader`，
   并在 `:275` 用它下载解包 167MB 模型 tar.bz2（`VoiceInput.android.kt:326` 同一套路）。
   domain 若依赖这个 data 类，而 `core/data/build.gradle.kts:15` 是 `api(project(":core:domain"))`
   ⇒ **循环依赖**。要挪得先把下载器一起搬，那 `HttpModelDownloader` 用的 Ktor 也会进 domain。
2. **体量不对等**：`TtsPlayer.android.kt` 397 行 + 4 个第三方/平台依赖
   （sherpa jar、AudioTrack、commons-compress、data 的下载器），
   对照 common 的三个 expect 是 4~34 行的零依赖原语。
3. **iOS 桩会污染契约层**：`TtsPlayer.ios.kt` 是 25 行 no-op（`isSupported=false`）；
   上移后「这个平台不支持」这件事就写进了接口层，而它本该是实现细节。
4. 对照：domain 里**已经有** TTS 的领域部分（`TtsState` 状态机模型、`TtsEngine`/`TtsEngineFactory` 契约），
   只把「怎么发声」挡在外面 —— 这个切分是「跨端共享的语义放 domain，跨端不同的机制放 data」。

**边界（什么时候用户的提议才是对的）**：若 TTS 只是「调系统 API、不下载、不管资源」
（如 Android 只用 `TextToSpeech`、macOS 只用 `say`），那 `TtsPlayer` 就是 `currentTimeMillis()`
那一类原语，放 domain 甚至 common 都合理。当前不这么做是 sherpa 这条设计（自带模型 +
native 库 + 下载解包）决定的，**不是分层洁癖**。

### `api` / `implementation` 的实际执行现状（2026-10-08 双向实测）

机制：`api` 除进自己的 classpath 外，还会把该依赖**继续传给下游消费者的编译 classpath**；
`implementation` 只进自己的编译/运行 classpath，**不传给下游**。

- **实测 A**：注释掉 `core:data` 的 `implementation(project(":core:model"))`
  → `:core:data:compileKotlinJvm` **BUILD SUCCESSFUL**（model 靠 `core:domain` 的
  `api(model)` 递过来）⇒ **那行不是编译必需**。
- **实测 B**：再把 `core:domain` 的 `api(model)` 收紧为 `implementation(model)`
  （data 保持无声明）→ `core:data` **编译失败**：
  `Mappers.kt:4:33 Unresolved reference 'Category'`、
  `QuestionRepositoryImpl.kt:5:33 Unresolved reference 'Category'` …
  ⇒ 显式声明是**依赖保险**：把「靠别人泄露」的隐式传递边变成自己的显式边，
  domain 哪天收紧封装就不会炸，且依赖报告/IDE 能直接看出真实依赖。
- **现状不一致（待用户决定，未改）**：`core:data` 直接用 `core:common` **11 处**
  （`AppContextHolder` ×5、`DispatcherProvider`/`DefaultDispatcherProvider` ×2、
  `currentTimeMillis`、`core.common.koinGet`），却**没有**声明 common，全靠
  `core:domain` 的 `api(common)` 递过来。建议补 `implementation(project(":core:common"))`
  与 model 保持一致。
- **为什么 data 是 `api(domain)` 而 `implementation(model)`**：`DataModule`（public val，
  内部 `bind QuestionRepository::class`）与 `QuestionRepositoryImpl : QuestionRepository`
  让 domain 类型出现在 data 的**公开面** ⇒ domain 必须 `api`；而 data 不对 model 新增
  对外承诺（消费者看到的 `Question` 已由 domain 契约的 `api(model)` 提供）⇒ `implementation`
  是正确范围。
- **附带发现**：`core:model` 的包名是 `com.interview.app.domain` + `.domain.model`，
  与 `core:domain` **共用命名空间** ⇒ 源码里 `import com.interview.app.domain.Question`
  看不出该类型属于哪个模块，更凸显显式声明依赖的价值。

## 三、「工厂单例 / 产品 per-page」

以 TTS 为例：Koin 里 `single<TtsEngineFactory>` 单例的是**工厂**，不是引擎。
- 产品（`OfflineTts` 等）每次 `create()` 新建，由调用方负责释放（VM 的 `onCleared`）——
  因为产品持有数百 MB native 内存，且 native 资源**谁创建谁释放**最安全。
- 工厂自带 `isSupported` **纯查询**：UI 想判断「这台机器支不支持」就直接问工厂，
  **不要 `create()` 一个出来探测**（那会凭空造出一个没人释放的引擎）。

### 工厂可以没有实现类：`fun interface` + SAM（2026-10-08 答疑）

`DataModule.kt:61` 的 `single<VoiceInputFactory> { VoiceInputFactory { VoiceInputAdapter(VoiceInput()) } }`
是**两层 lambda**，别读成「工厂调用自己」：

| 层 | 什么时候执行 | 产出 |
|---|---|---|
| `single<T> { … }` 外层 | 首次注入时，**一次** | 一个无状态工厂对象 |
| `VoiceInputFactory { … }` 内层（SAM 构造） | 注入时构造工厂 | 工厂实例（lambda 体 = `create()` 的实现体） |
| `VoiceInputAdapter(VoiceInput())` 最内层 | **每次 `create()`** | 一个新的引擎实例 |

- **为什么没有实现类**：`VoiceInputFactory` 是 `fun interface`（`VoiceInputEngine.kt:53`），
  只有一个抽象方法 `create()` ⇒ lambda 就是实现类，Kotlin 合成一个匿名实现。
- **全项目只有它一个 `fun interface`**（`grep "fun interface"` 只有这处 + TtsEngine.kt 的注释）。
  `TtsEngineFactory` 之所以必须有 `TtsEngineFactoryImpl` **类**，是因为它有**两个抽象成员**
  （`isSupported` 属性 + `create()` 方法）—— fun interface 只能有一个。见 `TtsEngine.kt:71` 注释。
- **`VoiceInput()` 必须写在 SAM lambda 内部**：写在外面被捕获就变成共享实例，
  破坏 per-session 生命周期（TTS 侧 `TtsEngineFactoryImpl.create()` 是同一模式）。
- 代价：将来给工厂加第二个抽象成员，就得改回普通 interface + 实现类，同时改 DI 与调用点；
  且堆栈里出现的是合成类名，可读性略差。
- 使用点（`ChatScreen.kt:151-152`）：`koinInject<VoiceInputFactory>()` +
  `remember { voiceFactory.create() }` + `DisposableEffect(Unit) { onDispose { voice.destroy() } }`。
  `remember` 不带 key 在这里安全——唯一捕获值 `voiceFactory` 是 Koin 单例、引用恒稳。
