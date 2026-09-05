package com.interview.app.data.chat

import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.interview.app.core.platform.AppContextHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "OnDeviceEngine"

/** 采样参数：与 LlmInferenceSession.LlmInferenceSessionOptions.builder() 的默认值保持一致 */
private const val DEFAULT_TOP_K = 40

/** LlmInference.LlmInferenceOptions 的默认温度，load() 之前用它占位 */
private const val DEFAULT_TEMPERATURE = 0.8f

/**
 * Android actual：MediaPipe LLM Inference API（com.google.mediapipe:tasks-genai:0.10.35）。
 *
 * 几个关键取舍：
 *
 * 1. **引擎与会话分层**：0.10.35 把 temperature / topK 等采样参数从 [LlmInference] 挪到了
 *    [LlmInferenceSession]，所以 [load] 只负责加载权重（耗时，秒级），每轮 [generateStream]
 *    再拿 [load] 时存下的参数现开一个 session。session 会保留历史上下文，而多轮对话是调用方
 *    拼好 prompt 后一次性传进来的，所以必须每轮新建，否则上下文会被累计两遍。
 *
 * 2. **增量差值**：[com.google.mediapipe.tasks.genai.llminference.ProgressListener] 在 0.10.35
 *    里传的是 `decodeResponse(本次新增 responses)`（即增量），但早期版本传的是累积全文。
 *    这里用前缀判断同时兼容两种语义，对外只 emit 增量。
 *
 * 3. **串行化**：MediaPipe 的 taskRunner 是单锁的，并发调用会抛
 *    "Cannot acquire LLM task lock while locked."，因此整段生成过程用 [Mutex] 串行。
 *
 * 4. **会话释放时机**：绝不在 native 回调栈里 close session（回调线程还在 unwinding，
 *    直接 close 有 use-after-free 风险）。旧会话统一在「下一次生成开始前」和「unload」时释放，
 *    与 LlmInference 内部 resetImplicitSession() 的做法一致。
 */
actual class OnDeviceEngine {
    private val mutex = Mutex()

    /** 用户点了「停止」：置位后回调里的增量不再 emit，并让流尽快结束 */
    private val cancelled = AtomicBoolean(false)

    /** 是否有一轮生成正在跑（决定 unload 能否立刻释放引擎） */
    private val generating = AtomicBoolean(false)

    /** 生成过程中调了 unload：真正的释放推迟到本轮收尾，避免回调打到已关闭的引擎上 */
    private val unloadRequested = AtomicBoolean(false)

    @Volatile private var inference: LlmInference? = null

    @Volatile private var session: LlmInferenceSession? = null

    /** 当前正在收集中的流，供 [cancel] 兜底关闭 */
    @Volatile private var activeChannel: SendChannel<String>? = null

    @Volatile private var loadedPath: String = ""

    @Volatile private var temperature: Float = DEFAULT_TEMPERATURE

    actual val isLoaded: Boolean
        get() = inference != null && !unloadRequested.get()

    actual val loadedModelPath: String
        get() = loadedPath

    actual suspend fun load(modelPath: String, temperature: Float, maxTokens: Int) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                unloadRequested.set(false)
                releaseEngine()

                val file = File(modelPath)
                if (!file.isFile) {
                    throw IllegalArgumentException("端侧模型文件不存在：$modelPath")
                }

                // maxTokens 是「输入 + 输出」的总长度；Backend 不显式指定，交给引擎按模型自选
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelPath)
                    .setMaxTokens(maxTokens)
                    .setMaxTopK(DEFAULT_TOP_K)
                    .build()

                inference = LlmInference.createFromOptions(AppContextHolder.require(), options)
                loadedPath = modelPath
                this@OnDeviceEngine.temperature = temperature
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
        releaseEngine()
    }

    actual fun cancel() {
        cancelled.set(true)
        // 官方取消方式：让底层尽快停掉当前解码，随后会带 done=true 回调并释放内部锁
        runCatching { session?.cancelGenerateResponseAsync() }
            .onFailure { Log.w(TAG, "cancelGenerateResponseAsync failed", it) }
        // 兜底：即便底层没及时回调 done，也让流立刻结束，UI 不会卡在「生成中」
        activeChannel?.close()
    }

    actual fun generateStream(prompt: String): Flow<String> = callbackFlow {
        val engine = inference
        if (engine == null) {
            close(IllegalStateException("端侧模型尚未加载，请先下载并加载 .task 模型"))
            return@callbackFlow
        }

        mutex.withLock {
            cancelled.set(false)
            generating.set(true)
            activeChannel = channel

            val llmSession = newSession(engine)
            val lastPartial = AtomicReference("")
            val finished = AtomicBoolean(false)

            try {
                llmSession.addQueryChunk(prompt)
                // 回调来自 native 线程，这里只做「算增量 + 转发」，不做重活
                llmSession.generateResponseAsync { partial, done ->
                    val delta = nextDelta(lastPartial, partial)
                    if (!cancelled.get() && delta.isNotEmpty()) {
                        trySend(delta)
                    }
                    if (done) {
                        finished.set(true)
                        close()
                    }
                }

                awaitClose {
                    if (!finished.get()) {
                        // 下游提前取消收集：让底层停下来（session 本身在下一次生成前才释放）
                        runCatching { llmSession.cancelGenerateResponseAsync() }
                            .onFailure { Log.w(TAG, "cancelGenerateResponseAsync on close failed", it) }
                    }
                    activeChannel = null
                }
            } finally {
                generating.set(false)
                activeChannel = null
                if (unloadRequested.getAndSet(false)) {
                    releaseEngine()
                }
            }
        }
    }
        // 回调线程比 UI 快，buffer 放开避免 trySend 因背压丢字
        .buffer(Channel.UNLIMITED)
        .flowOn(Dispatchers.IO)

    /** 开新会话前先释放上一轮的：此时上一轮一定已经停下来（或已被取消） */
    private fun newSession(engine: LlmInference): LlmInferenceSession {
        session?.let { stale ->
            runCatching { stale.close() }.onFailure { Log.w(TAG, "close stale session failed", it) }
        }
        return LlmInferenceSession.createFromOptions(engine, sessionOptions())
            .also { session = it }
    }

    private fun sessionOptions(): LlmInferenceSession.LlmInferenceSessionOptions =
        LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTemperature(temperature)
            .setTopK(DEFAULT_TOP_K)
            // topP=1.0、randomSeed=0、graphOptions 用 builder() 的默认值
            .build()

    private fun releaseEngine() {
        session?.let { s ->
            runCatching { s.close() }.onFailure { Log.w(TAG, "close session failed", it) }
        }
        session = null
        inference?.let { e ->
            runCatching { e.close() }.onFailure { Log.w(TAG, "close engine failed", it) }
        }
        inference = null
        loadedPath = ""
    }
}

/**
 * 算本次要 emit 的增量。
 *
 * 0.10.35 的 ProgressListener 传进来的是 `decodeResponse(本次新增 responses)`，也就是增量；
 * 但累积全文的语义在早期版本出现过。这里用前缀判断兼容两种情况：
 * 本次文本以上一次文本开头 ⇒ 说明是累积全文，取差值；否则视为增量直接发。
 */
private fun nextDelta(lastPartial: AtomicReference<String>, partial: String): String {
    val previous = lastPartial.get()
    lastPartial.set(partial)
    return if (previous.isNotEmpty() && partial.startsWith(previous)) {
        partial.substring(previous.length)
    } else {
        partial
    }
}

/**
 * 默认端侧模型：litert-community/Qwen2.5-0.5B-Instruct 的 dynamic-int8（q8）版本。
 *
 * 选它的理由（均已实测）：
 * - 仓库未设门槛（gated=false），匿名可直接下载；Gemma3-1B-IT 需要接受 Gemma 协议并登录，
 *   匿名拉取会返回 401，不适合当默认项。
 * - 模型卡明确写了 "ready for deployment on Android using ... MediaPipe LLM Inference API"。
 * - 体积 546,660,344 字节（约 521 MiB），q8 在 S24 Ultra 上约 30 tokens/s。
 *
 * 下载源用 **ModelScope（魔搭）**：走国内 CDN（cdn-lfs-cn-1.modelscope.cn），
 * 手机直连实测 5MB/s+，且 302 后的最终响应带 Content-Length（进度条可算百分比）。
 * 注意：hf-mirror.com 已于 2026-09-05 实测退化为对 hf 的一级 308 重定向器（不再代理文件本体），
 * huggingface.co 在国内不可直连，手机上会表现为「不报错但进度永远 0%」——勿再改回 hf-mirror。
 * ModelScope 上该文件与 HF 同名同大小（546,660,344 字节），revision=master。
 *
 * 想换更小的可选：
 * - SmolLM-135M 的 .task 约 159 MiB（ModelScope 未同步，需回 HF 系下载）
 * - Gemma3-1B-IT 的 int4/int8 .task 需先接受协议且下载需带 HF token。
 */
actual val onDeviceModelUrlDefault: String =
    "https://modelscope.cn/models/litert-community/Qwen2.5-0.5B-Instruct/resolve/master/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"

actual val onDeviceModelExtension: String = ".task"

/** Android：应用私有目录 files/models（卸载即清理，无需存储权限） */
actual fun modelDirectory(): String {
    val dir = java.io.File(AppContextHolder.require().filesDir, "models")
    if (!dir.exists()) dir.mkdirs()
    return dir.absolutePath
}
