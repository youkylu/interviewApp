# LiteRT-LM 配置面全表（0.18.0 实测）

取证方式：解包 `~/.gradle/caches/modules-2/files-2.1/com.google.ai.edge.litertlm/litertlm-android-0.18.0/*/litertlm-android-0.18.0.aar`
里的 `classes.jar`，逐个 `javap` 出构造签名，再用 `javap -c` 读 `DefaultConstructorMarker` 构造推导**默认值**。
所有默认值都是字节码实测，不是文档抄的。

## 一、项目实际只用了 7 个参数

| 对象 | 参数总数 | 已用 |
|---|---|---|
| `EngineConfig` | 8 | `modelPath` / `backend` / `maxNumTokens` |
| `ConversationConfig` | 14 | `samplerConfig` |
| `SamplerConfig` | 4 | `topK` / `topP` / `temperature`（`seed` 走默认 0） |

## 二、EngineConfig（加载期，改一次）

`EngineConfig(String modelPath, Backend backend, Backend visionBackend, Backend audioBackend,
Integer maxNumTokens, Integer maxNumImages, String cacheDir, ActivationDataType activationDataType)`

默认值（字节码 `ifeq` 分支逐个确认）：

| 参数 | 默认 | 备注 |
|---|---|---|
| `modelPath` | **必填** | |
| `backend` | `Backend.CPU()` | 注意是 new 一个实例，不是 null |
| `visionBackend` / `audioBackend` | **null** | ⚠️ 不跟随 `backend`，多模态才需要 |
| `maxNumTokens` | null | null ⇒ native 收 `-1` ⇒ 运行时推导（0.18.0 上会推成 2，见 §六） |
| `maxNumImages` | null | 多图上限 |
| `cacheDir` | null | 编译产物缓存，二次加载快 |
| `activationDataType` | null | `FLOAT32` / `FLOAT16` / `INT16` / `INT8` |

## 三、Backend 的子类还有参数（不在 EngineConfig 里，最容易漏）

```kotlin
Backend.CPU(threadCount: Integer?, numOfThreads: Integer?)  // numOfThreads 带过时注解，用 threadCount
Backend.GPU()                    // 无参；需 manifest <uses-native-library>
Backend.NPU(nativeLibraryDir: String?)
Backend.GOOGLE_TENSOR            // 第五种后端
```
`BackendType` 枚举只有 `CPU` / `GPU` / `NPU` 三个。

## 四、ConversationConfig 的 14 个参数与默认值

```
ConversationConfig(Contents? systemInstruction, List<Message>? initialMessages,
  List<ToolProvider>? tools, SamplerConfig? samplerConfig, boolean automaticToolCalling,
  List<Channel>? channels, Map<String,Any>? extraContext, LoraConfig? loraConfig,
  boolean prefillPrefaceOnInit, Integer? maxOutputToken, ThinkingConfig? thinkingConfig,
  boolean enableResponseFormat, Boolean? enableSpeculativeDecoding, String? chatTemplate)
```

| 参数 | 默认 | 用途 |
|---|---|---|
| `systemInstruction` | null | **官方 system 位**（`Contents` 类型） |
| `initialMessages` | 空 | 预置历史 |
| `tools` | 空 | function calling |
| `samplerConfig` | null | §五 |
| `automaticToolCalling` | **true** | 自动执行工具调用 |
| `channels` / `extraContext` | 空 / 空 | 模板变量注入 |
| `loraConfig` | null | 热插 LoRA |
| `prefillPrefaceOnInit` | **false** | 建会话时预填前导 |
| `maxOutputToken` | null | **输出单限**，与 `maxNumTokens`（总预算）不同 |
| `thinkingConfig` | null | 思考模式，`(enableThinking, thinkingTokenBudget)` |
| `enableResponseFormat` | **false** | 约束解码总开关 |
| `enableSpeculativeDecoding` | null | 投机解码 |
| `chatTemplate` | null | **可覆盖对话模板** |

⚠️ **曾经的错误结论**：早期判断「LiteRT-LM 没有 system role，所以只能手拼 ChatML」是**错的**——
那是只看了 `sendMessage(String)` 签名就下的结论，没翻 `ConversationConfig`。
`systemInstruction` 和 `chatTemplate` 都在，手拼模板只是当前的选择，不是唯一路径。

## 五、SamplerConfig 与 per-message 配置

`SamplerConfig(int topK, double topP, double temperature, int seed = 0)`
⚠️ **只有 `seed` 有默认值**，`topK`/`topP`/`temperature` 三个都必填（不像很多 API 那样可省）。

`sendMessage` / `sendMessageAsync` **每次调用**都能传（不写进 ConversationConfig）：

```
sendMessageAsync(text, extraContext, RepetitionPenaltyConfig, NoRepeatNgramConfig,
                 SuppressTokensConfig, maxOutputToken: Integer?, ThinkingConfig, ResponseFormat)
```

| 配置 | 字段 |
|---|---|
| `RepetitionPenaltyConfig` | `(Float? repetitionPenalty, Float? presencePenalty, Float? frequencyPenalty, Integer? windowSize)`，全可空 |
| `NoRepeatNgramConfig` | `(Integer? noRepeatNgramSize, Integer? windowSize)` |
| `SuppressTokensConfig` | `(Collection<Int>)`，屏蔽指定 token |
| `ResponseFormat` | `ResponseFormat.json(schema)` / `.json(Map)` / `.regex(pattern)`；`Type` 只有 `JSON_OBJECT` / `REGEX` |

## 六、必记的两个坑

1. **`maxNumTokens` 必须显式传**：不传 ⇒ 绑定层 `iconst_m1` ⇒ native 收 `-1` ⇒ 推导出 2 ⇒
   `Input token ids are too long ... 285 >= 2`，一个 token 都不生成。
2. **`ResponseFormat` 需要 `ExperimentalFlags.INSTANCE.enableConversationConstrainedDecoding = true`**，
   否则 `enableResponseFormat` 形同虚设。

## 七、ExperimentalFlags（全局静态单例，不是配置对象）

`ExperimentalFlags.INSTANCE` 上的可写属性：
`enableBenchmark` / `enableSpeculativeDecoding` / `enableConversationConstrainedDecoding` /
`convertCamelToSnakeCaseInToolDescription` / `filterChannelContentFromKvCache` /
`overwritePromptTemplate`（全局覆盖模板，比 per-conversation 的 `chatTemplate` 更粗）/ `visualTokenBudget`。

## 八、没被使用的两条 API 分支

1. **`Engine.createSession(SessionConfig)` → `Session`**：裸接口
   `runPrefill(List<InputData>)` / `runDecode()` / `generateContent` / `generateContentStream`，
   不套模板、不管历史。`SessionConfig(SamplerConfig?, LoraConfig?, Boolean? enableSpeculativeDecoding)`。
   `Conversation` 是它的高层封装。
2. **`EmbeddingEngine` + `EmbeddingEngineConfig` + `EmbeddingOptions`**：向量化。
   `EmbeddingOptions(Boolean? normalize, Boolean? insertSpecialTokens, Integer? outputSize, Integer? visionTokensPerImage)`。
   `EmbeddingEngineConfig` 比 `EngineConfig` 多 `modelFd` / `maxInputLength` / `visionTokensPerImage`。

## 九、替代「手工兜底」的官方 API（项目当前用的是土办法）

| 项目现状 | 官方 API | 状态 |
|---|---|---|
| `cancel()` 靠 `conversation.close()` 硬关 | `Conversation.cancelProcess()` | 签名存在，**语义未真机验证** |
| prompt 按「1 字符 ≈ 1 token」估算裁剪 | `Conversation.getTokenCount()` | 语义（累计 or 单轮）待验证 |
| 无法测速（35 tok/s 靠官方数据） | `getBenchmarkInfo()` → `initTimeInSecond` / `timeToFirstTokenInSecond` / `lastPrefill·DecodeTokensPerSecond` | 需先开 `ExperimentalFlags.enableBenchmark` |
| 手拼 ChatML 调试困难 | `renderMessageIntoString(message, extraContext)` | 可用来验证「模板是否被重复套」 |

## 十、四项已落地（2026-11-11，全部在 `OnDeviceEngine.android.kt`）

| 项 | 取值 | 落点 |
|---|---|---|
| 重复惩罚 | `REPETITION_PENALTY = 1.2f`，走 `RepetitionPenaltyConfig(repetitionPenalty = …)` | per-message，`sendMessageAsync` 命名参数 |
| CPU 线程数 | `INFER_THREADS = (availableProcessors() - 1).coerceIn(2, 4)` | `Backend.CPU(threadCount = …)` |
| 输出上限 | `outputBudget(maxTokens) = (maxTokens/4).coerceIn(128,512).coerceAtMost(maxTokens)`，`maxTokens<=0` 返回 0（= 不指定） | per-message `maxOutputToken`，load 时算好存 `maxOutputTokens` 字段 |
| 中断 | `Conversation.cancelProcess()`，抛错才回退 `close()` | `cancel()` |

验证方式（增量构建不可信，必须核产物）：`javap -c` 确认
`invokevirtual Conversation.cancelProcess:()V`、`Backend$CPU.<init>` 前有 `access$getINFER_THREADS$p()`、
`RepetitionPenaltyConfig.<init>` 前是 `ldc float 1.2f` 且其余三参 `aconst_null`（掩码 14）、
`sendMessageAsync$default` 走的是 8 参重载。`compileAndroidMain --rerun-tasks` 零新增告警。

三个**行为变更**（改后效果不同，不是纯参数）：
- 回答会被截在 512 token 内（`maxTokens` 默认 2048 时）；
- 输出多样性上升，但 `>1.3` 会开始用词单调；
- 线程数从「全部核心」降到 2~4，小核机通常变快、大核机可能略慢 —— 最优值必须真机测。

## 十一、真机定案：`10 >= 2` 的根因是**模型包**，不是配置（2026-11-11，小米 adb 实测）

### 怎么拿到的结论（方法可复用）

小米不允许 `adb shell input` 注入事件（`INJECT_EVENTS` 被拒），所以 UI 驱动没戏。
做法：在 `OnDeviceEngine` 的 `init` 里挂一个**临时探针**（`EngineProbe.kt`，验证完删除），
它在后台线程遍历 `files/models/*.litertlm`，对每个包走一遍 App 真实链路
`ModelInfo.from() → load() → generateStream()`，只打 logcat。启动 App 即触发，全程零 UI 操作：

```bash
adb -s <device> logcat -d -s OnDeviceEngine:*      # 关掉 logcat -c 之后再 am start
```

探针里调 `new OnDeviceEngine()` 会再次触发 `init` ⇒ 必须用一个 `AtomicBoolean` 防重入。

### 实测结果

| 模型包 | `ModelInfo.maxContextTokens()` | 传 `maxNumTokens` | 结果 |
|---|---|---|---|
| `Qwen2.5-0.5B-Instruct_wi4b64_ekv1280.litertlm`（leuconoe 第三方 re-export，265 MB） | 1280（`dynamic=false`） | null / 512 / 1024 / 2048 | **全部** `INVALID_ARGUMENT: … 10 >= 2`（连 "hello" 都发不出） |
| `litert-community/Qwen3-0.6B/Qwen3-0.6B.litertlm`（官方 INT8，586 MiB） | 4096（`dynamic=false`） | 2048（被夹到 4096 内） | ✅ 首 token ~1.4 s，~5 s 出完整中文答案 |

**结论**：`maxNumTokens` 不是救命参数。这个包不论传什么，运行时给的可用上限**恒为 2** ——
它自报 1280 是"元数据说得挺好"，实际导出与 0.18.0 不兼容。之前「不传 maxNumTokens 才推出 2」的判断是**错的**，已更正。

### 选包规则（踩过的坑都在这）

- `litert-community/Qwen2.5-0.5B-Instruct` **没有 .litertlm**（只有 MediaPipe 的 .task），所以同家族最小可用包是 Qwen3-0.6B。
- `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm`（343 MB，external weights）**不要用**：官方模型卡明说
  LiteRT-LM **0.18.0/0.18.1 的 Android 版加载 external weights 会崩**，需 0.19.0+。
- `Qwen3-0.6B.mediatek.mt6993.litertlm` 绑死特定 NPU，不可通用。
- Qwen3 默认**开着思考**（推理走 thought 通道，本 App UI 不展示）⇒ `ThinkingConfig(enableThinking = false)`。
  对 Qwen2.5 这类无思考模型是空操作。

### 顺带修掉的两个真问题

1. **双层模板**：LiteRT-LM 的 `Conversation` 会按模型自带 template **再渲染一次**，而旧代码把
   ChatML 字符串当普通文本发 ⇒ `<|im_start|>user` 里嵌一层 `<|im_start|>system`，白烧上下文还降质。
   现在 `expect fun generateStream(history: List<ChatMessage>)` 收**结构化历史**：
   Android 走 `systemInstruction` + `initialMessages` + `sendMessageAsync(本轮文本)`；
   桌面（llama.cpp 无模板层）在 jvm actual 里自己拼 ChatML。裁剪历史的逻辑留在 commonMain（`trimHistory`）。
   *`Message` 构造函数是 internal，只能用 `Message.user(String)` / `Message.model(Contents)` 工厂。*
2. **错误不可读**：`explainTokenOverflow()` 把 `…: N >= M` 里的两个数字抓出来，
   直接告诉用户"包不兼容 + 去设置页换下载源"，而不是把 native 原文甩到对话框里。
   注意先 `catch (e: CancellationException) { throw e }`，别把取消翻译成错误。

### 采样参数（按官方推荐调回）

`topK 20` / `topP 0.8`（Qwen2.5 与 Qwen3 官方推荐一致；之前 40/1.0 等于不截断，小模型长句容易跑偏），
`REPETITION_PENALTY` 1.2 → **1.05**（Qwen2.5 官方推荐 1.05，Qwen3 官方说不需要惩罚；1.2 会伤流畅度）。
温度仍取用户设置（默认 0.7）。

## 十二、升级评估：0.18.0 → 0.19.1 的 API 差异核对（2026-11-13，只读，未改代码）

### 核对方法（可复用，不装依赖、不碰 Gradle）

```bash
curl -o lm191.aar "https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/0.19.1/litertlm-android-0.19.1.aar"
unzip lm191.aar && mkdir cls && cd cls && unzip ../classes.jar
# 逐类 javap -p 后 diff；弃用项用 javap -v 抓 "Deprecated: true" 前面的成员行
# 注意：javap 要用 -cp <解包目录> + 点号类名（用斜杠路径 + .class 后缀那次没产出，别再踩）
```
litertlm 发布在 **Google Maven（dl.google.com）**，Maven Central 的 `repo1.maven.org` 上是空的。

### 结论：**源码级兼容**，升级是「加参数」不是「改签名」

98 个类里 11 个签名有变化，2 个是新增。**我们实际调用的 API 一个都没删、没改签名**：
`Engine(EngineConfig)` / `initialize()` / `createConversation()` / `sendMessageAsync()` /
`cancelProcess()` / `getTokenCount()` / `ModelInfo.from()` / `maxContextTokens()` /
`isDynamicContext()` / `Message.user/model` / `Contents.of` / `Backend.CPU` 全部原样。
14 个具名参数（`modelPath`/`backend`/`maxNumTokens`/`systemInstruction`/`initialMessages`/
`samplerConfig`/`thinkingConfig`/`maxOutputToken`/`repetitionPenalty`/`topK`/`temperature`/
`topP`/`threadCount`/`enableThinking`）在 0.19.1 的元数据里全部保留。

### 变化清单（只列有影响的）

| 类 | 变化 | 影响 |
|---|---|---|
| `EngineConfig` | 新增第 9 属性 `speculativeDecodingConfig`，**8 参旧构造仍在** | 无（我们只传 3 个具名参数） |
| `ConversationConfig` | 新增第 15 参数 `speculativeDecodingConfig`，**14 参旧构造仍在** | 无 |
| `SessionConfig` | 同上，另补了 1/2 参重载 | 无（未用 Session） |
| `Conversation` / `Session` | 新增 `clone()` | 可用：会话快照，做「重新生成」不必重 prefill |
| `SpeculativeDecodingConfig` / `...Mode` | **新类**，mode ∈ {OFF, ON, ADAPTIVE} | 投机解码，CPU 上小模型可能提速 |
| `ExperimentalFlags` | 新增 `enableYnnpack` | 可选开关 |
| `BenchmarkInfo` | 新增 `markDurationsInSecond`、`maxNumTokens` | 仅 benchmark |
| `LiteRtLmJni` | **native 方法签名变了**（加 `Boolean`/`Integer`；新增 `nativeCloneSession/Conversation`） | ⚠️ jar 与 so **必须同版本**，绝不能混搭（0.19 的 jar 调 0.18 的 so 会直接 `UnsatisfiedLinkError`） |

### 弃用面：**升级不会新增一条告警**

0.19.1 只新增了 `enableSpeculativeDecoding`（Boolean 老字段，被 `speculativeDecodingConfig` 取代）
这一族弃用项，而我们**没用到**它。`Conversation`/`Session`/`Engine`/`ModelInfo` 里零弃用。

### 体积与依赖

- so：arm64-v8a 21.1 → 21.6 MB，x86_64 25.1 → 25.6 MB（各 +0.5 MB，APK 双 ABI 约 +1 MB）
- 依赖**完全一致**：`gson 2.14.0` / `kotlin-reflect 2.4.0` / `kotlinx-coroutines-android 1.11.0`（与 Kotlin 2.4.0 对得上）
- 原生符号：`speculative` 9→20、`draft` 23→44，说明投机解码是真编进 so 的；`clCreateBuffer` 4→6（OpenCL 路径仍在，我们没启用）

### 升级前置条件（还没做）

1. 只是「改 toml 一行 + 重新编译」，但**必须真机验证**：0.18.0 上正常的 `Qwen3-0.6B.litertlm`（自报 4096）在 0.19.1 是否照旧加载。
2. 0.19.0 把 **C API 升到 1.0.0（breaking）**，Kotlin 层没跟着破坏，但 native 行为以真机为准。
3. 升级后才谈得上「要不要开 `SpeculativeDecodingMode.ADAPTIVE`」——0.6B 在 CPU 上有没有收益只能实测，别预设。
