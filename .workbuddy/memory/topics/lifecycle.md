# 主题：内存与资源生命周期（证据层）

> `../MEMORY.md` 只留规则；本文件是「为什么这么写」的完整证据链。排查泄漏 / 改 VM、TTS、语音时读这份。
> 原始审计报告见 `docs/`（泄漏审计那轮）与 `../2026-09-20.md`。

## 一、ViewModel 生命周期

### 页面级 VM 必须挂 NavBackStackEntry
`viewModel(key = …)` 而不是 `remember`。两种写法的具体故障：
- 列表页用 `remember`：进详情时组合被销毁 ⇒ VM 连同已加载的分页一起丢，返回后只剩第一页，
  滚动位置也回不来。
- 详情页用 `remember`：`onCleared` **永不触发** ⇒ TTS 引擎泄漏，离开页面还在念。
- factory 的 `remember` key **必须覆盖它捕获的全部入参**（曾漏掉 `language` ⇒ 切换语言时
  key 变了、拿到的却是缓存里捕获旧 language 的 factory）。
- VM 保活之后要补一个「原地刷新」意图，否则详情页改了标题 / 删了条目，返回列表看不到变化。

### 根部 VM（`ChatViewModel`）挂根 ViewModelStoreOwner
曾经用 `remember` ⇒ 不进 ViewModelStore、`clear()` 永不调用。MainActivity 没声明
`configChanges`，于是每次旋转 / 深色切换 / 分屏重建 Activity 就泄漏一个 VM：
旧 VM 被 `AppDatabase → InvalidationTracker → Observer → Channel → 挂起 continuation`
强引用，GC 不掉，而且每次写库都要自查全表。
挂到根部后作用域 = Activity / 窗口级，**跨 Tab 共享的语义不变**，但能跨配置变更存活，
并在真正结束时收到 `onCleared`。

### 根部 owner 三端都现成（已查构件确认，别再怀疑）
`lifecycle-viewmodel-compose` 2.11.0 的 `LocalViewModelStoreOwner` 走 host-default 机制：
CMP 1.12.0 由 `ProvidePlatformCompositionLocals`（**skikoMain，桌面 + iOS 共用**）
把 owner 映射到 `ComposeContainer`，其 `setLifecycleState(DESTROYED)` 里调
`viewModelStore.clear()` —— 这就是「窗口关闭 → onCleared」的闭环来源。
**壳模块 `shared` 必须显式加 `implementation(libs.lifecycle.viewmodel.compose)`**：
feature 是 `implementation` 引的，不传递。

### 首屏 loading 初值
`viewModel()` 在组合期构造 VM → `init` 里第一句若是挂起调用（如 `repo.resolveLang` 的 Room 查询）
会先让出线程 → 组合用**初始状态**渲染首帧。
初值 `false` 时 `items 空 + 未加载` 会命中 `QuestionListScreen` 的空状态分支，
先画「没有匹配的题目」再切成转圈，**每开一次分类闪一帧**。
窗口长度 = 主线程 → IO executor → 回主线程这一趟往返，至少 1 帧；冷启动与 iOS（无 JIT）更久。
中间那个 `false` 不会漏到 UI：`reload()` 里清空 items 与置 `isLoading = true` 处在
**同一段不挂起的同步代码**内，而 collector 的恢复必然是一次派发，
`MutableStateFlow` 本身也是合并的（恢复时读最新值）。

### 页面级生命周期不许 close 进程级单例
`ChatEngine` 是 Koin `single`，它的 `HttpClient` 是 `by lazy`、close 之后**不会重建**。
所以 `ChatViewModel.onCleared` **只保留 `onDeviceController.unload()`**（可逆 + 幂等），
**已删掉 `remoteEngine.close()`** —— 那是单向操作，会导致「Activity 结束再重开 → 远程对话永久失败」。

## 二、TTS 引擎（Android）

### 「每轮一个引擎」结构
`TtsPlayer.android` 里 `OfflineTts` 与 `AudioTrack` **刻意不做实例字段**，
而是 `speak()` 工作线程的局部变量，各自在自己的 `finally` 里
`releaseTrack(out)` / `runCatching { engine.free() }`。
`speak()` 起新线程前先 `stop()` + `worker?.join(WORKER_JOIN_TIMEOUT_MS = 1500)`；
`shutdown()` 只 `stop() + join`、**不再 free**。

为什么：旧写法把新引擎赋给实例字段 `tts`，唯一的 `free()` 在 `shutdown()` ⇒
「播完 → 再播」直接覆盖引用，上一个 kokoro 引擎（数百 MB native 内存）没人 free。
`javap` 证实 jar 里**只有 `protected finalize()`、没有 Cleaner** ⇒ 只能等 GC + finalizer。
改成「一轮引擎只归一轮播放所有」后这条泄漏**从结构上消失**，
且 `shutdown()` 不再跨线程 `free()` —— **谁创建谁释放，永远在同一条线程**。

`totalFramesWritten` 仍是实例字段（在 `createTrack` 里 reset），
靠 `speak()` 的 join 保证同一时刻只有一个 worker 写它。
若要更快可叠「按模型目录缓存引擎」，但那会把 `free()` 变成跨线程资源，必须另加锁。

### `HttpModelDownloader` 的 HttpClient
收进伴生对象 `by lazy` 共享。过去是实例字段 ⇒ TTS / STT 的兜底路径
`runBlocking { HttpModelDownloader().download(…) }` 每 new 一个就多一套连接池 + 调度线程，
且没人 close。收进伴生对象后复用同一套，生命周期与进程一致，
**不存在「谁来 close」这个问题**。
（因此**没去**改 `TtsPlayer` / `VoiceInput` 的 expect/actual 构造函数 —— 要动 6~9 个文件，
风险与收益不匹配。）

## 三、语音会话

`VoiceInput.android` 的会话有效性看 **`sessionActive`**，不能看 `running`：
`running` 只表示「sherpa 录音循环在跑」，走系统识别路径 A 时它恒为 `false`，
判断不了用户是否已经关掉会话。
`sessionActive` 在 `start()` 置位，在 `stop()` / `destroy()` / `finishWith()`（经 `stopInternal()`）
清除，并在 `onError` 降级条件与 `startSherpa()` 开头**双重校验** ——
挡住这条竞态：短按两下只想要一次识别 → 系统服务随后回调 `onError` →
降级逻辑把刚关掉的麦克风重新打开并持续录音。

## 四、TTS 平台坑

### Android 收尾死循环（实测）
原写法 `t.stop(); while (t.playbackHeadPosition < totalFramesWritten)`：
`stop()` 会**冻结** head，于是它永远落后于已写入帧数，循环永不退出
⇒ 表现为「只念第一段、按钮卡死」。
修法：先 `drainTrack`（等缓冲排空，带 deadline 兜底）再 `releaseTrack`；
整轮共用一个 AudioTrack；段间插 260ms 静音；`writePcm` 只累计**实际写入**的字节。

### ⚠️ JNI 回调必须用具名类
sherpa 的 `generateWithCallback` native 侧用
`GetMethodID("invoke", "([F)Ljava/lang/Integer;")`，要的是**装箱 Integer**。
Kotlin lambda 只生成 `int invoke(float[])`，描述符对不上 → `NoSuchMethodError` → Runtime abort。
解法：用具名类实现 `: Function1<FloatArray, Int?>`（**返回可空**才会生成 Integer 描述符），
调用点再 `as Function1<FloatArray, Int>`。
**任何 JNI 回调都要用 `javap` / `dexdump` 核对描述符。**

### 状态机
播放结束、停止都回 `Idle`（adapter 无条件设），不再有 `Stopped` 终态。
`throttleDownloading(200ms)` 收敛下载进度。

### Android 模型 = kokoro-multi-lang-v1_0
tar 约 334MB，是从 vits-melo 换过来的：melo 的英文靠 `lexicon.txt` 整词查词典（19.5 万条），
题库里 2625 个词 OOV ⇒ 引擎回退成逐字母拼读；kokoro 走 `espeak-ng-data` 音素引擎，
任意英文都能读。
配置：`OfflineTtsKokoroModelConfig(model, voices.bin, tokens, dataDir = espeak-ng-data,
dictDir = dict, lexicon = 三个分语言词典逗号拼接)` + `OfflineTtsConfig(ruleFsts = date/number/phone-zh.fst)`。
**换模型要先 `deleteRecursively` 旧目录再解包。**
sherpa 依赖 `com.k2fsa:sherpa-onnx-android:1.13.5`（在仓库内 libs-repo）。
ABI 约束：arm64-v8a / x86_64。

### SpeechText 拆驼峰
`splitIdentifiers` 把 "onCreate" → "on create"、"Android12" → "android 12"；
全大写缩写（API / KMP）不动 —— 否则会被读成字母。

### 桌面
macOS 用 `say -r`；Windows 用 PowerShell `System.Speech`（读 UTF-8 临时文件）。
**PowerShell 的 `$` 在 Kotlin 字符串里要写 `${'$'}`**。

## 五、下载进度对话框（内存/生命周期的邻居问题）
Downloading / Preparing **必须共用一个 `AlertDialog`**（两个独立框会闪）；
标题里不要嵌百分比；防闪用的 `LaunchedEffect` key 必须是**布尔值 `ttsBusy`** ——
用 `ttsState` 会因每次进度更新重启协程，`delay` 永远跑不完。
