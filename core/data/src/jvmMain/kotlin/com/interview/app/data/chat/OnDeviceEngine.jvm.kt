package com.interview.app.data.chat

import de.kherud.llama.InferenceParameters
import de.kherud.llama.LlamaIterator
import de.kherud.llama.LlamaModel
import de.kherud.llama.ModelParameters
import com.interview.app.domain.model.ChatMessage
import com.interview.app.domain.model.ChatRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** KV cache 上下文长度：Qwen2.5 原生 32k，这里按面试问答 + 多轮历史取折中值 */
private const val DEFAULT_CTX_SIZE = 4096

/**
 * 卸载到 GPU 的层数：默认 0（纯 CPU）。
 *
 * 预编译的 jllama native 库未必带 CUDA / Metal 后端，写死 0 可以保证三端行为一致且不崩；
 * 若确认本机后端可用，改成 999 之类的值即可全量卸载。
 */
private const val DEFAULT_GPU_LAYERS = 0

/** 生成停止词：Qwen2.5 的 ChatML 结束标记 + 通用 EOS，避免模型自顾自续写出下一轮 */
private val STOP_STRINGS = arrayOf("<|im_end|>", "<|im_start|>", "<|endoftext|>")

/** load() 之前给采样参数的占位值，llama.cpp 的默认温度也是 0.8 */
private const val DEFAULT_TEMPERATURE = 0.8f

/** 同上，占位用；非正值表示不限制输出长度，由 ctx 兜底 */
private const val DEFAULT_MAX_TOKENS = 512

/**
 * 桌面 JVM（Windows / macOS / Linux）actual：llama.cpp 的 Java 绑定 de.kherud:llama:4.2.0。
 *
 * ## 内存占用（重要）
 *
 * GGUF 模型是**整份 mmap 进进程地址空间**的，权重会长期占用与文件体积同量级的内存，
 * KV cache 另算（4096 ctx 的 0.5B 模型约几十 MB）。因此：
 * - 默认模型选 0.5B Q4_K_M（约 350 MB），低配机器也能跑；换 7B 及以上前请先确认可用内存。
 * - 一个进程里不要同时加载多份模型；[load] 重复调用会先 close 掉旧实例再加载新的。
 * - 不用的模型务必调 [unload]，否则 native 侧的资源要等 GC 才有可能回收。
 *
 * ## 几个关键取舍
 *
 * 1. **4.x 的 API 形态**：构造是 `ModelParameters().setModel(路径)`（3.x/4.x 叫 `setModel`，
 *    2.x 的 `setModelPath` / Builder 已经不存在），推理参数是 `InferenceParameters(prompt)`
 *    配合 `model.generate(params)`，返回 [de.kherud.llama.LlamaIterable]（即
 *    `Iterable<LlamaOutput>`）。已用 javap 对 4.2.0 的 jar 逐条核对过签名。
 *
 * 2. **流式是原生逐 token 的**：`generate()` 内部只是 `requestCompletion()` 开任务，
 *    每调一次 `iterator.next()` 才 `receiveCompletion()` 阻塞取一个 token，
 *    所以 [LlamaOutput.text] 本身就是增量，直接 emit，不需要像某些引擎那样做前缀差值。
 *
 * 3. **取消走标志位，不走跨线程 cancel**：[LlamaIterator.cancel] 会直接触发 native 的
 *    `cancelCompletion(taskId)`，而我们没有证据表明它与正在阻塞的 `receiveCompletion`
 *    之间是线程安全的。所以 [cancel] 只置 [cancelled] 标志，生成循环在**下一个 token
 *    边界**（几十毫秒量级）break，随后由**生成线程自己**调 `cancel()` 释放 native 任务。
 *    代价是取消有一点延迟，换来的是不会在 native 层并发踩内存。
 *
 * 4. **串行化**：llama.cpp 的 context 不支持并发解码，整段生成用 [Mutex] 串起来，
 *    并发调用 [generateStream] 时后一次会等前一次结束。
 *
 * 5. **生成中 unload 要安全**：直接在 [unload] 里 close 模型会让还在跑的生成循环踩到
 *    已释放的 native 指针。这里沿用 Android 端的做法：[unload] 先 [cancel]，
 *    若还有生成在跑就只置 [unloadRequested]，真正的 close 推迟到生成收尾的 finally。
 *
 * ## native 库
 *
 * 4.2.0 的 jar 自带 macOS(x86_64/arm64) / Linux(x86_64/arm64) / Windows(x86/x86_64)
 * 的预编译库，运行时由 `de.kherud.llama.LlamaLoader` 自动解压到临时目录并加载，
 * 通常无需额外配置。若自动加载失败，可用 `-Dde.kherud.llama.lib.path=<目录>`
 * 指向自己编译的库，或用 `-Dde.kherud.llama.tmpdir=<目录>` 改解压位置。
 */
actual class OnDeviceEngine {
    private val mutex = Mutex()

    /** 真正的 close 动作与 load/unload 之间再加一层互斥，避免 unload 与生成收尾抢着关 */
    private val lock = Any()

    /** 用户点了「停止」：置位后生成循环在下一个 token 边界退出 */
    private val cancelled = AtomicBoolean(false)

    /** 是否有一轮生成正在跑（决定 unload 能否立刻释放模型） */
    private val generating = AtomicBoolean(false)

    /** 生成过程中调了 unload：真正的释放推迟到本轮收尾 */
    private val unloadRequested = AtomicBoolean(false)

    @Volatile private var model: LlamaModel? = null

    @Volatile private var loadedPath: String = ""

    @Volatile private var temperature: Float = DEFAULT_TEMPERATURE

    @Volatile private var maxTokens: Int = DEFAULT_MAX_TOKENS

    actual val isLoaded: Boolean
        get() = model != null && !unloadRequested.get()

    actual val loadedModelPath: String
        get() = loadedPath

    /** 桌面固定按 [DEFAULT_CTX_SIZE] 建 KV cache，所以自报的就是这个值 */
    actual val contextTokens: Int
        get() = DEFAULT_CTX_SIZE

    actual suspend fun load(modelPath: String, temperature: Float, maxTokens: Int) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                unloadRequested.set(false)
                releaseModel()

                val file = File(modelPath)
                if (!file.isFile) {
                    throw IllegalArgumentException("端侧模型文件不存在：$modelPath")
                }

                val params = ModelParameters()
                    .setModel(file.absolutePath)
                    .setCtxSize(DEFAULT_CTX_SIZE)
                    .setGpuLayers(DEFAULT_GPU_LAYERS)
                    // llama.cpp 默认会把大量初始化日志打到 stderr，对桌面 GUI 没意义
                    .disableLog()

                model = try {
                    LlamaModel(params)
                } catch (e: LinkageError) {
                    // 通常是 native 库解压/加载失败，给一句能直接照做的提示
                    throw IllegalStateException(
                        "llama.cpp native 库加载失败：${e.message}。" +
                            "可尝试用 -Dde.kherud.llama.lib.path=<目录> 指定预编译库位置",
                        e,
                    )
                } catch (e: Throwable) {
                    // 其余失败（文件损坏、不支持的 GGUF 版本、内存不足等）同样要显式抛出
                    throw IllegalStateException("端侧模型加载失败：${e.message}", e)
                }

                loadedPath = modelPath
                this@OnDeviceEngine.temperature = temperature
                this@OnDeviceEngine.maxTokens = maxTokens
            }
        }
    }

    actual fun unload() {
        cancel()
        if (generating.get()) {
            // 还有一轮生成在跑，等它收尾时再释放（见 generateStream 的 finally）
            unloadRequested.set(true)
            return
        }
        releaseModel()
    }

    actual fun cancel() {
        cancelled.set(true)
    }

    actual fun generateStream(history: List<ChatMessage>): Flow<String> = flow {
        val engine = model
        if (engine == null) {
            throw IllegalStateException("端侧模型尚未加载，请先下载并加载 .gguf 模型")
        }

        mutex.withLock {
            cancelled.set(false)
            generating.set(true)

            var iterator: LlamaIterator? = null
            var completed = false
            try {
                // llama.cpp 没有模板层，只有一段裸文本 ⇒ 这里自己拼 ChatML（Qwen2.5 训练格式）。
                // Android 端相反：模板由 LiteRT-LM 按模型自带的模板渲染，见 OnDeviceEngine 的 KDoc。
                val params = InferenceParameters(buildChatMl(history))
                    .setTemperature(temperature)
                    .setStopStrings(*STOP_STRINGS)
                // n_predict 只约束「输出」长度（Android 的 maxTokens 是输入+输出总长，语义不同）；
                // 非正值则交给 llama.cpp 自己按 ctx 截断
                if (maxTokens > 0) {
                    params.setNPredict(maxTokens)
                }

                iterator = engine.generate(params).iterator()
                while (iterator.hasNext()) {
                    if (cancelled.get()) break
                    val text = iterator.next().text
                    if (text.isNotEmpty() && !cancelled.get()) {
                        emit(text)
                    }
                }
                completed = !cancelled.get()
            } finally {
                // 只有「被打断」时才需要回收 native 任务：正常结束时 hasNext 已经是 false，
                // 再调 cancel() 反而会去 cancel 一个已完成的任务。这里一律由生成线程自己调，
                // 不做跨线程 cancel（见类 KDoc 第 3 点）。
                if (!completed) {
                    runCatching { iterator?.cancel() }
                        .onFailure { warn("cancel completion failed", it) }
                }
                generating.set(false)
                if (unloadRequested.getAndSet(false)) {
                    releaseModel()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * 把结构化历史渲染成 ChatML 文本（Qwen2.5 的训练格式，`<|im_end|>` 已在 [STOP_STRINGS] 里当停止词）。
     *
     * 为什么拼在 jvm 端而不是对话层：llama.cpp 只吃裸文本、没有 chat template；
     * 而 Android 的 LiteRT-LM 自带模板，拼文本反而会被套两层。渲染是**平台能力差异**，
     * 所以放在 actual 里（见 [OnDeviceEngine] 的 KDoc）。
     */
    private fun buildChatMl(history: List<ChatMessage>): String = buildString {
        append("<|im_start|>system\n")
        append(ON_DEVICE_SYSTEM_PROMPT)
        append("<|im_end|>\n")
        for (msg in history) {
            val role = if (msg.role == ChatRole.USER) "user" else "assistant"
            append("<|im_start|>$role\n${msg.content}<|im_end|>\n")
        }
        append("<|im_start|>assistant\n")
    }

    private fun releaseModel() {
        synchronized(lock) {
            model?.let { m ->
                runCatching { m.close() }.onFailure { warn("close model failed", it) }
            }
            model = null
            loadedPath = ""
        }
    }

    /** 桌面端没有 android.util.Log，统一打到 stderr，方便在终端里排查 */
    private fun warn(message: String, cause: Throwable) {
        System.err.println("OnDeviceEngine: $message: ${cause.message}")
    }
}

/**
 * 默认端侧模型：Qwen/Qwen2.5-0.5B-Instruct-GGUF 的 q4_k_m 量化版。
 *
 * 选它的理由：
 * - 仓库未设门槛（非 gated），匿名可直接下载，不需要 HF token。
 * - 体积 491,400,032 字节（约 469 MB），是能正常做中文问答里最小的档位之一，
 *   纯 CPU 推理在笔记本上也有十几 tokens/s，够演示「离线流式」。
 *   （0.5B 却有接近 470 MB，是因为 Qwen2.5 词表有 15 万+ token，embedding 本身就占大头。）
 * - GGUF 是 llama.cpp 原生格式，jllama 可直接加载，无需二次转换。
 *
 * 验证方式（2026-09-05 实测，ModelScope 魔搭）：
 * `curl -sL -r 0-2097151 https://modelscope.cn/models/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/master/qwen2.5-0.5b-instruct-q4_k_m.gguf`
 * → HTTP 302 到 `cdn-lfs-cn-1.modelscope.cn`（国内 CDN）→ 最终 206，带 `content-length`，
 * 实测直连约 3.6 MB/s。文件与 HF 同名同大小（491,400,032 字节）。
 * 注意：hf-mirror.com 已退化为对 huggingface.co 的一级 308 重定向器（不再代理文件），
 * 国内直连 huggingface.co 不通，勿再改回 hf-mirror / huggingface。
 *
 * 想换更小的可选同一仓库的 `qwen2.5-0.5b-instruct-q2_k.gguf`（实测 415,182,688 字节，
 * 约 396 MB，只省了 70 MB 左右，性价比不高）；
 * 想效果更好可用 `Qwen2.5-1.5B-Instruct-GGUF` 的 q4_k_m（实测 1,117,320,736 字节，
 * 约 1.04 GB），但内存占用会翻一倍多。
 */
actual val onDeviceModelUrlDefault: String =
    "https://modelscope.cn/models/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/master/qwen2.5-0.5b-instruct-q4_k_m.gguf"

actual val onDeviceModelExtension: String = ".gguf"

/** 桌面：~/.interview/models（与数据库同根，便于用户手动放模型文件） */
actual fun modelDirectory(): String {
    val dir = java.io.File(System.getProperty("user.home"), ".interview/models")
    if (!dir.exists()) dir.mkdirs()
    return dir.absolutePath
}
