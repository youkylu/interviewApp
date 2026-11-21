package com.interview.app.data.chat

import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ModelInfo
import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.interview.app.core.platform.AppContextHolder
import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "OnDeviceEngine"

/**
 * 采样参数按 Qwen 官方推荐值（top_k=20、top_p=0.8；Qwen2.5 与 Qwen3 的推荐一致）。
 *
 * 之前写的 40 / 1.0 是"通用默认"：top_p=1.0 等于不截断，0.6B 这种小模型在长句上会明显跑偏
 * （英文尤其明显）。温度仍由用户在设置里调。
 */
private const val DEFAULT_TOP_K = 20
private const val DEFAULT_TOP_P = 0.8

/** 输出长度预算与上下文预算的比例（其余留给 prompt） */
private const val OUTPUT_BUDGET_RATIO = 4

/** 加载前占位用的默认温度（Qwen 官方推荐 0.7） */
private const val DEFAULT_TEMPERATURE = 0.7f

/**
 * 重复惩罚：Qwen2.5 官方推荐 1.05（Qwen3 官方说"不需要"重复惩罚，所以取值贴近 1，取 1.05 折中）。
 * 之前取 1.2 是为了压 0.5B 的复读，但 1.2 在正常文本上已经开始伤流畅度，官方包里不需要压这么狠。
 */
private const val REPETITION_PENALTY = 1.05f

/** 上下文窗口小于这个值时视为「模型包不可用」，直接报错而不是等运行时报 token 越界 */
private const val MIN_USABLE_CONTEXT_TOKENS = 256

/** LiteRT-LM 的 token 越界错误原文（native 侧 absl::InvalidArgumentError） */
private const val TOKEN_OVERFLOW_HINT = "Input token ids are too long"

/** 从错误原文里抠出「…: 39 >= 2」这两个数字（第 1 组是输入长度，第 2 组是运行时的可用上限） */
private val TOKEN_LIMIT_REGEX = Regex("""(\d+)\s*>=\s*(\d+)""")

/**
 * 推理线程数。`Backend.CPU()` 不传时由运行时决定（通常给满全部核心），
 * 但小核机器上给满会和 UI 抢核、触发降频，反而更慢。
 * 这里「留一核给系统、上限 4」；具体最优值需真机测（不同 SoC 差异大）。
 */
private val INFER_THREADS: Int =
    (Runtime.getRuntime().availableProcessors() - 1).coerceIn(2, 4)

/**
 * Android actual：LiteRT-LM（com.google.ai.edge.litertlm:litertlm-android:0.18.0）。
 *
 * 这是 MediaPipe LLM Inference（com.google.mediapipe:tasks-genai）的官方替代运行时——
 * 后者在 0.10.35 已被整体标记 @Deprecated（类级，包内无替代类），Google 要求迁 LiteRT-LM。
 *
 * 关键取舍（与 MediaPipe 版本的映射）：
 *
 * 1. **引擎与会话分层**：[Engine] 负责加载权重（耗时，秒级），对应旧的 `LlmInference`；
 *    [Engine.createConversation] 每轮开一个 `Conversation`（持有 KV cache），对应旧的
 *    `LlmInferenceSession`。所以 [load] 只建一次引擎、存下来复用，每轮 [generateStream]
 *    再开一个 conversation。
 *
 * 2. **推理后端默认 CPU**：[EngineConfig] 的 backend 不显式指定 GPU，避免引入 GPU 所需的
 *    AndroidManifest `<uses-native-library>` 声明与 ABI 检查。如需 GPU 提速，再开启 backend=GPU
 *    并补 manifest 条目（属真机验证项，不在本轮做）。
 *
 * 3. **流式增量**：LiteRT-LM 的 `sendMessageAsync` 返回 `Flow<Message>`，每次 emit 即一个
 *    增量片段（与 MediaPipe 旧版「累积全文」语义不同，这里不再需要 nextDelta 差值计算）。
 *
 * 4. **串行化**：整段生成用 [Mutex] 串行，避免并发触发底层 native 锁竞争。
 *
 * 5. **会话释放时机**：旧会话统一在「下一次生成开始前」和「unload」时释放，绝不跨协程随意 close，
 *    与 [Engine.close] 的单一归属原则一致。
 *
 * 6. **模型格式**：LiteRT-LM 读 `.litertlm`（不是 MediaPipe 的 `.task`），见 [onDeviceModelUrlDefault]。
 *
 * 7. **模板由运行时渲染**：system 走 `systemInstruction`、历史走 `initialMessages`，
 *    绝不再手拼 `<|im_start|>…`（否则会被套两层模板），见 [OnDeviceEngine] 的 KDoc。
 */
actual class OnDeviceEngine {
    private val mutex = Mutex()

    /** 用户点了「停止」：置位后收集到的增量不再 emit，并让流尽快结束 */
    private val cancelled = AtomicBoolean(false)

    /** 是否有一轮生成正在跑（决定 unload 能否立刻释放引擎） */
    private val generating = AtomicBoolean(false)

    /** 生成过程中调了 unload：真正的释放推迟到本轮收尾，避免回调打到已关闭的引擎上 */
    private val unloadRequested = AtomicBoolean(false)

    @Volatile private var inference: Engine? = null

    /** 当前正在进行的 conversation，供 [cancel] 兜底中断 */
    @Volatile private var activeConversation: com.google.ai.edge.litertlm.Conversation? = null

    @Volatile private var loadedPath: String = ""

    @Volatile private var temperature: Float = DEFAULT_TEMPERATURE

    /**
     * 每轮输出的 token 上限（0 = 不指定，交给运行时）。
     *
     * 与 [EngineConfig.maxNumTokens] 的分工：后者是**输入 + 输出共用的总预算**，
     * 这个是**只限输出**。只设总预算时，长上下文会挤占输出空间，
     * 模型可能生成到一半撞上限报 `Not enough space left in the context window`。
     */
    @Volatile private var maxOutputTokens: Int = 0

    @Volatile private var contextTokensValue: Int = 0

    actual val isLoaded: Boolean
        get() = inference != null && !unloadRequested.get()

    actual val loadedModelPath: String
        get() = loadedPath

    actual val contextTokens: Int
        get() = contextTokensValue

    actual suspend fun load(modelPath: String, temperature: Float, maxTokens: Int) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                unloadRequested.set(false)
                releaseEngine()

                val file = File(modelPath)
                if (!file.isFile) {
                    throw IllegalArgumentException("端侧模型文件不存在：$modelPath")
                }

                // 上下文窗口以**模型文件自报的**为准，而不是设置里的 maxTokens：
                // 设置项是"期望值"（远程 API 的 max_tokens 也用它），可能远大于模型能力。
                val modelContext = readModelContextTokens(modelPath)

                // ⚠️ maxNumTokens 必须显式传，它就是旧 MediaPipe `LlmInferenceOptions.maxTokens`
                // 的对应物：**输入 + 输出共用的 KV-cache 总量**（不是只限输出）。
                //
                // 不传（传 null）时绑定层给 native 传 -1（javap 确认：iconst_m1），运行时自己推导。
                // 但**只传对的 maxNumTokens 并不能救一个坏模型包**：2026-11-11 在真机（小米）
                // 用 leuconoe/litert-lm-unity-quantized 的 0.5B 包实测，ModelInfo 自报
                // maxContextTokens=1280，而 maxNumTokens 分别传 null/512/1024/2048 时，
                // 运行时给的可用上限**恒为 2**，连 "hello"（10 token）都发不出去：
                //   INVALID_ARGUMENT: Input token ids are too long ... 10 >= 2
                // 所以下面除了传值，还要校验模型包本身是否和运行时兼容。
                val effectiveTokens = if (maxTokens > 0) minOf(maxTokens, modelContext) else modelContext
                val config = EngineConfig(
                    modelPath = modelPath,
                    // 线程数显式传入：默认（null）由运行时按全部核心开，见 INFER_THREADS 注释
                    backend = Backend.CPU(threadCount = INFER_THREADS),
                    maxNumTokens = effectiveTokens,
                )
                val engine = Engine(config)
                engine.initialize() // 阻塞数秒，已在 IO 协程，不阻塞 UI
                inference = engine
                loadedPath = modelPath
                this@OnDeviceEngine.temperature = temperature
                this@OnDeviceEngine.contextTokensValue = modelContext
                this@OnDeviceEngine.maxOutputTokens = outputBudget(modelContext)
            }
        }
    }

    /**
     * 读模型包自报的上下文窗口，并挡掉「运行时用不了」的包。
     *
     * 判据 `maxContextTokens < [MIN_USABLE_CONTEXT_TOKENS]`：正常 LLM 包都在 1k 以上，
     * 落到几百以内只可能是导出/元数据异常（真机踩过：一个第三方 re-export 的包自报 1280，
     * 但运行时把可用上限算成 2）。这种情况越早报错越好，否则用户只会看到神秘的
     * `Exceeding the maximum number of tokens allowed: 83 >= 2`。
     */
    private fun readModelContextTokens(modelPath: String): Int {
        val info = ModelInfo.from(modelPath)
        val context: Int
        val dynamic: Boolean
        try {
            context = info.maxContextTokens()
            dynamic = info.isDynamicContext()
        } finally {
            runCatching { info.close() }
        }
        Log.i(TAG, "model=$modelPath maxContextTokens=$context dynamicContext=$dynamic")
        if (context < MIN_USABLE_CONTEXT_TOKENS) {
            throw IllegalStateException(
                "这个模型包不可用：它自报的上下文只有 $context 个 token，" +
                    "当前 LiteRT-LM 运行时（0.18.0）无法正常使用（任何输入都会报 token 越界）。" +
                    "请换用官方 litert-community 的 .litertlm —— 设置页「模型下载地址」可改下载源。",
            )
        }
        return context
    }

    actual fun unload() {
        cancel()
        if (generating.get()) {
            // 还有一轮生成在跑，等它收尾时再释放（见 generateStream 的 finally）
            unloadRequested.set(true)
            return
        }
        releaseEngine()
    }

    actual fun cancel() {
        cancelled.set(true)
        // 官方中断 API：只停当前这一轮生成，**不销毁会话**。
        //
        // 旧写法直接 close() 有两个问题：一是把会话连同 KV cache 一起丢掉（语义过重），
        // 二是和 generateStream 的 finally 里的 close 重复关闭。
        // cancelProcess 抛错时（会话已被上一层关掉等）才退回 close 兜底。
        val conv = activeConversation ?: return
        runCatching { conv.cancelProcess() }
            .onFailure {
                Log.w(TAG, "cancelProcess failed, fallback to close", it)
                runCatching { conv.close() }
            }
    }

    actual fun generateStream(history: List<ChatMessage>): Flow<String> = flow {
        val engine = inference
        if (engine == null) {
            throw IllegalStateException("端侧模型尚未加载，请先下载并加载 .litertlm 模型")
        }

        mutex.withLock {
            cancelled.set(false)
            generating.set(true)

            try {
                // 模板交给运行时：system → systemInstruction，历史 → initialMessages，
                // 本轮问题 → sendMessageAsync 的 text。运行时用模型自带的 chat template
                // 渲染一次就好，绝不把 `<|im_start|>` 再塞进正文（否则会套两层）。
                val convConfig = ConversationConfig(
                    systemInstruction = Contents.of(ON_DEVICE_SYSTEM_PROMPT),
                    initialMessages = history.dropLast(1).map { it.toMessage() },
                    samplerConfig = SamplerConfig(
                        topK = DEFAULT_TOP_K,
                        topP = DEFAULT_TOP_P,
                        temperature = temperature.toDouble(),
                    ),
                    // Qwen3 默认开着"思考"，推理过程走 thought 通道；本 App 的 UI 只展示正文，
                    // 关掉可以把几十到几百 token 的推理预算省给答案（对 Qwen2.5 这类无思考模型是空操作）。
                    thinkingConfig = ThinkingConfig(enableThinking = false),
                )
                val conv = engine.createConversation(convConfig)
                activeConversation = conv
                try {
                    // sendMessageAsync 的参数都建会话时定不了，只能按条传：
                    // - repetitionPenaltyConfig：治小模型复读，见 REPETITION_PENALTY；
                    // - maxOutputToken：只限输出，与 EngineConfig.maxNumTokens（总预算）分工不同。
                    conv.sendMessageAsync(
                        text = history.lastOrNull()?.content.orEmpty(),
                        repetitionPenaltyConfig = RepetitionPenaltyConfig(
                            repetitionPenalty = REPETITION_PENALTY,
                        ),
                        maxOutputToken = maxOutputTokens.takeIf { it > 0 },
                    )
                        // takeWhile 是「取消」的第二道保险：cancelProcess 若在某些模型/版本上
                        // 没能真正中断底层解码，这里也会在下一个增量到达时立刻结束收集，
                        // 不至于把剩下的 token 一路生成到 maxOutputToken 才停。
                        .takeWhile { !cancelled.get() }
                        .collect { message -> emit(message.toString()) }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e // 取消不是错误，别被下面的翻译吃掉
                } catch (e: Throwable) {
                    throw explainTokenOverflow(e)
                } finally {
                    activeConversation = null
                    runCatching { conv.close() }
                        .onFailure { Log.w(TAG, "close conversation failed", it) }
                }
            } finally {
                generating.set(false)
                if (unloadRequested.getAndSet(false)) {
                    releaseEngine()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * 历史消息 → LiteRT-LM 的 [Message]。
     *
     * `Message` 的构造函数是 internal，只能用伴生对象里的工厂（`Message.user(String)` /
     * `Message.model(Contents)`）——这是官方给调用方准备的入口。
     */
    private fun ChatMessage.toMessage(): Message =
        if (role == ChatRole.USER) Message.user(content) else Message.model(Contents.of(content))

    /**
     * 把「token 越界」翻译成用户能照做的提示。
     *
     * 真机上踩到的形态：模型包自报 `maxContextTokens=1280`（`ModelInfo` 读得到、看起来一切正常），
     * 但运行时实际只允许 **2** 个 token，于是任何输入都报
     * `Exceeding the maximum number of tokens allowed: 39 >= 2` —— 这句话对用户毫无信息量。
     * 所以在这里把两个数字抓出来，直接说清「包不兼容 + 去哪儿换」。
     */
    private fun explainTokenOverflow(e: Throwable): Throwable {
        val message = e.message.orEmpty()
        if (!message.contains(TOKEN_OVERFLOW_HINT)) return e
        val allowed = TOKEN_LIMIT_REGEX.find(message)?.groupValues?.getOrNull(2)
        return IllegalStateException(
            "模型包与当前运行时（LiteRT-LM 0.18.0）不兼容：它自报的上下文是 $contextTokensValue token，" +
                "但运行时实际只允许 ${allowed ?: "极少"} token，任何输入都会失败。" +
                "请到设置页把「模型下载地址」换成官方 litert-community 的 .litertlm，删掉旧包后重新下载。",
            e,
        )
    }

    /**
     * 从总预算推每轮输出上限。
     *
     * 总预算要同时装下 prompt 与回答，输出占满就没法带历史 ⇒ 给输出留 1/4，
     * 夹在 [128, 512] 之间（再小答不完整；0.6B 超过 512 token 基本在复读或跑偏，
     * 且 CPU 上 15~30 tok/s，512 已经要等十几秒），且绝不超过总预算本身。
     */
    private fun outputBudget(maxNumTokens: Int): Int {
        if (maxNumTokens <= 0) return 0
        return (maxNumTokens / OUTPUT_BUDGET_RATIO).coerceIn(128, 512).coerceAtMost(maxNumTokens)
    }

    private fun releaseEngine() {
        activeConversation?.let { c ->
            runCatching { c.close() }.onFailure { Log.w(TAG, "close active conversation failed", it) }
        }
        activeConversation = null
        inference?.let { e ->
            runCatching { e.close() }.onFailure { Log.w(TAG, "close engine failed", it) }
        }
        inference = null
        loadedPath = ""
    }
}

/**
 * 默认端侧模型：litert-community/Qwen3-0.6B 的动态 INT8 版（约 586 MiB，模型自报上下文 4096）。
 *
 * 为什么是这个包（2026-11-11 真机实测过前一个包的坑）：
 * - 必须选**官方 litert-community** 的导出。之前用的第三方 re-export
 *   （leuconoe/litert-lm-unity-quantized）自报 maxContextTokens=1280，但 LitERT-LM 0.18.0
 *   实际给的可用上限恒为 2 token，任何输入都必然报 `Input token ids are too long`。
 * - `litert-community/Qwen2.5-0.5B-Instruct` 里**没有 .litertlm**（只有 MediaPipe 的 .task），
 *   所以同家族最小可用包就是 Qwen3-0.6B。
 * - 同仓库另外两个文件不要用：
 *   · `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm` 是 external weights 导出，
 *     官方模型卡明说 LiteRT-LM 0.18.0/0.18.1 的 Android 版**会崩**（需 0.19.0+）；
 *   · `Qwen3-0.6B.mediatek.mt6993.litertlm` 绑死特定 NPU。
 * - 这个包官方标注「needs litert-lm 0.18.0 or newer (tested on 0.18.0)」，与本项目版本一致。
 *
 * 上游地址随时可能调整，因此下载地址在设置页做成**可编辑**
 * （[com.interview.app.domain.model.ChatSettings.onDeviceModelUrl]）：
 * 若默认地址 404，粘贴一个可用的 .litertlm 即可，无需改代码重编。
 * 国内若 huggingface.co 拉取慢/不通，可手动下载 .litertlm 后用「模型文件路径」指向本地文件。
 */
actual val onDeviceModelUrlDefault: String =
    "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm"

actual val onDeviceModelExtension: String = ".litertlm"

/** Android：应用私有目录 files/models（卸载即清理，无需存储权限） */
actual fun modelDirectory(): String {
    val dir = java.io.File(AppContextHolder.require().filesDir, "models")
    if (!dir.exists()) dir.mkdirs()
    return dir.absolutePath
}
