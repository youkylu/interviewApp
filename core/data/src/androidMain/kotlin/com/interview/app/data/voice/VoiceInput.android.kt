package com.interview.app.data.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.interview.app.domain.model.VoiceStatus
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.interview.app.data.chat.HttpModelDownloader
import com.interview.app.core.platform.AppContextHolder
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineParaformerModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.max

/**
 * Android actual：双路径语音转文字（2026-09-05 定型）。
 *
 * **路径 A：系统 SpeechRecognizer**（带 Google 语音服务 / 厂商识别服务的设备）。
 * 不需要 RECORD_AUDIO 权限，支持边说边出中间结果，质量与延迟最佳。
 *
 * **路径 B：sherpa-onnx 离线流式识别**（小米等无系统语音服务的国产 ROM 兜底）。
 * - 模型：streaming paraformer bilingual zh-en int8（encoder 165MB + decoder 71MB + tokens），
 *   从 ModelScope 镜像下载（国内直连 10MB/s+，见 MODEL_TAR_URL 注释），tar.bz2 用
 *   commons-compress（纯 Java）解包，解完删包。
 * - 需要 RECORD_AUDIO 权限（自己用 AudioRecord 收音），UI 层在 start 前负责申请
 *   （[needsMicPermission] / [hasMicPermission]）。
 * - 采样流程：AudioRecord 16k mono → acceptWaveform → decode → 部分结果回调；
 *   端点检测触发时分段累积，stop 后拼接为最终结果。
 * - 仅 arm64-v8a / x86_64 带 native 库；其他 ABI（老 v7a 设备）直接判不可用。
 */
actual class VoiceInput actual constructor() {

    private val mainHandler = Handler(Looper.getMainLooper())

    // ---------- 回调（每次 start 替换） ----------
    @Volatile private var onStatus: ((VoiceStatus) -> Unit)? = null
    @Volatile private var onPartial: ((String) -> Unit)? = null
    private var onFinalCb: ((String?) -> Unit)? = null

    // ---------- 路径 A 状态 ----------
    private var systemRecognizer: SpeechRecognizer? = null
    /** 本次会话里系统识别是否已产出过部分结果（判断「服务坏了」还是「真没听到」） */
    private var hadPartial = false
    /** 本次会话是否已经从系统路径降级到 sherpa（防循环降级） */
    private var fellBack = false

    // ---------- 路径 B 状态 ----------
    private val running = AtomicBoolean(false)
    private val finalSent = AtomicBoolean(false)
    private var recThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var sherpaRecognizer: OnlineRecognizer? = null
    private var sherpaStream: OnlineStream? = null

    /**
     * 本次会话是否仍然有效（用户没点停止、页面没销毁、也还没收尾）。
     *
     * 与 [running] 的区别很关键：`running` 只表示「sherpa 的录音循环在跑」，走系统识别
     * 路径 A 时它一直是 false，因此判断不了「用户是不是已经把这次会话关掉了」。
     * 本标志在 [start] 置位，在 [stop] / [destroy] / [finishWith]（经 [stopInternal]）清除，
     * 专门挡住这条竞态：用户短按两下只想要一次识别 → 系统服务随后才回调 onError →
     * 降级逻辑又无条件把麦克风重新打开并持续录音（既占资源也是隐私问题）。
     */
    private val sessionActive = AtomicBoolean(false)

    private fun systemAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(AppContextHolder.require())

    // 路径 B 的 native 库只编了 arm64-v8a / x86_64，其他 ABI 上不能加载
    private fun sherpaAbiSupported(): Boolean =
        Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }

    actual val isSupported: Boolean
        get() = true // Android 平台恒显示麦克风按钮；不支持时 start 后立刻以失败收尾并给提示

    actual val needsMicPermission: Boolean
        // 只要 sherpa 兜底是可能路径（ABI 匹配），就提前要麦克风权限——
        // 小米等 ROM 报「系统服务可用」但实际一用就报错，会自动降级到 sherpa，
        // 降级路径自己用 AudioRecord 收音，没有权限就只能静默失败
        get() = sherpaAbiSupported()

    actual fun hasMicPermission(): Boolean =
        AppContextHolder.require().checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    actual val isListening: Boolean
        get() = running.get() || systemRecognizer != null

    actual fun start(
        onStatus: (VoiceStatus) -> Unit,
        onPartial: (String) -> Unit,
        onFinal: (String?) -> Unit,
    ) {
        stopInternal()
        finalSent.set(false)
        hadPartial = false
        fellBack = false
        this.onStatus = onStatus
        this.onPartial = onPartial
        onFinalCb = onFinal
        // 标记会话开始：之后任何异步回调（尤其系统服务的 onError）都以它判断「这次还算不算数」
        sessionActive.set(true)

        when {
            systemAvailable() -> startSystem()
            sherpaAbiSupported() -> startSherpa()
            else -> finishWith(null) // 无服务且 native 库不匹配（老 v7a 设备）
        }
    }

    actual fun stop() {
        // 会话就此作废：先清除有效标志，再打断两条路径各自的进行中流程。
        // 顺序不能反——后到的异步回调（onError）必须看到 false 才不会再开麦克风
        sessionActive.set(false)
        // 路径 A：让系统服务收尾，结果照常回调
        mainHandler.post { systemRecognizer?.stopListening() }
        // 路径 B：置位停止，录音线程收尾并回调最终结果
        running.set(false)
    }

    actual fun destroy() {
        stopInternal()
    }

    // ================= 路径 A：系统 SpeechRecognizer =================

    private fun startSystem() {
        mainHandler.post {
            destroySystemRecognizer()
            if (!SpeechRecognizer.isRecognitionAvailable(AppContextHolder.require())) {
                finishWith(null)
                return@post
            }
            val sr = SpeechRecognizer.createSpeechRecognizer(AppContextHolder.require())
            sr.setRecognitionListener(systemListener)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                // 跟随系统语言（中文系统识别中文，英文系统识别英文）
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Locale.getDefault().toLanguageTag())
            }
            sr.startListening(intent)
            systemRecognizer = sr
        }
    }

    private fun destroySystemRecognizer() {
        systemRecognizer?.destroy()
        systemRecognizer = null
    }

    private val systemListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            // 系统服务报错：小米等 ROM 会「报可用但一用就报错」（NO_MATCH / SPEECH_TIMEOUT
            // 之外的错误码尤其如此）。只要本次没收到过任何部分结果且还没降级过，
            // 就自动切换到 sherpa 离线识别；收到过部分结果说明服务是好的，按正常结束处理。
            //
            // sessionActive 这一项必不可少：用户可能已经点了停止（甚至已离开页面），
            // 这个 onError 只是迟到而已。此时再降级 = 把刚关掉的麦克风重新打开并一直录音，
            // 用户看到的是「明明关了还在录」。会话已作废就按正常失败收尾。
            if (!hadPartial && !fellBack && sherpaAbiSupported() && sessionActive.get()) {
                fellBack = true
                destroySystemRecognizer()
                startSherpa()
            } else {
                finishWith(null)
            }
        }

        override fun onResults(results: Bundle?) {
            finishWith(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrEmpty()) {
                hadPartial = true
                onPartial?.invoke(text)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    // ================= 路径 B：sherpa-onnx 离线识别 =================

    private fun startSherpa() {
        // 兜底防线：会话已取消（用户点过停止 / 页面已销毁 / 已收尾）就绝不重开麦克风。
        // startSherpa 有两个入口（start 直接走、onError 降级走），后者是异步回调，
        // 从「判断要不要降级」到「真的开始录音」之间存在窗口，所以这里必须再确认一次。
        if (!sessionActive.get()) return
        running.set(true)
        recThread = thread(name = "sherpa-voice") {
            try {
                val dir = ensureModelFiles()
                if (!running.get()) return@thread
                if (dir == null) {
                    finishWith(null)
                    return@thread
                }

                // 构建识别器（耗时，秒级，且只需一次）
                val config = OnlineRecognizerConfig(
                    modelConfig = OnlineModelConfig(
                        paraformer = OnlineParaformerModelConfig(
                            encoder = File(dir, "encoder.int8.onnx").absolutePath,
                            decoder = File(dir, "decoder.int8.onnx").absolutePath,
                        ),
                        tokens = File(dir, "tokens.txt").absolutePath,
                        numThreads = 2,
                    ),
                    decodingMethod = "greedy_search",
                )
                val rec = OnlineRecognizer(assetManager = null, config = config)
                sherpaRecognizer = rec
                val stream = rec.createStream()
                sherpaStream = stream

                // AudioRecord：16k 单声道 PCM16
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                )
                val ar = AudioRecord(
                    MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    max(minBuf * 2, 16384),
                )
                if (ar.state != AudioRecord.STATE_INITIALIZED) {
                    ar.release()
                    finishWith(null)
                    return@thread
                }
                audioRecord = ar
                ar.startRecording()

                val buf = ShortArray(1024)
                val segments = StringBuilder() // 端点检测切出的已完成分段
                var lastCurrent = ""
                var lastSent = ""
                while (running.get()) {
                    val n = ar.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    val floats = FloatArray(n) { buf[it] / 32768f }
                    stream.acceptWaveform(floats, SAMPLE_RATE)
                    while (rec.isReady(stream)) rec.decode(stream)

                    val text = rec.getResult(stream).text
                    if (text.isNotEmpty() && text != lastCurrent) {
                        lastCurrent = text
                        val combined = segments.toString() + text
                        if (combined != lastSent) {
                            lastSent = combined
                            onPartial?.invoke(combined)
                        }
                    }
                    // 端点检测：一段话说完，落入 segments 重新开始（让 UI 上的文字持续增长）
                    if (rec.isEndpoint(stream)) {
                        if (lastCurrent.isNotEmpty()) {
                            segments.append(lastCurrent)
                            onPartial?.invoke(segments.toString())
                        }
                        rec.reset(stream)
                        lastCurrent = ""
                    }
                }

                // 用户点了停止：冲刷剩余结果，拼成最终文本
                stream.inputFinished()
                while (rec.isReady(stream)) rec.decode(stream)
                val finalText = rec.getResult(stream).text
                finishWith((segments.toString() + finalText.ifEmpty { lastCurrent }).trim().ifBlank { null })
            } catch (e: Throwable) {
                finishWith(null)
            } finally {
                cleanupSherpa()
            }
        }
    }

    /**
     * 确保离线识别模型就绪：三个文件齐了直接返回目录；缺了先下载 tar.bz2 再解包。
     * 返回 null 表示下载/解包失败（或中途被取消）。
     */
    private fun ensureModelFiles(): File? {
        val dir = File(AppContextHolder.require().filesDir, "voice_model")
        val encoder = File(dir, "encoder.int8.onnx")
        val decoder = File(dir, "decoder.int8.onnx")
        val tokens = File(dir, "tokens.txt")
        if (encoder.isFile && decoder.isFile && tokens.isFile) return dir

        onStatus?.invoke(VoiceStatus.Preparing)
        val tar = File(AppContextHolder.require().filesDir, "voice_model.tar.bz2")
        try {
            // 下载（ModelScope 国内直连，实测 10MB/s+）；取消时抛 CancellationException。
            // 临时 new 一个下载器是安全的：HttpModelDownloader 的 HttpClient 已收到
            // 伴生对象里全进程共享（见其 sharedClient 注释），不会多出连接池。
            runBlocking {
                HttpModelDownloader().download(MODEL_TAR_URL, tar.absolutePath).collect { p ->
                    if (!running.get()) throw CancellationException("voice model download cancelled")
                    onStatus?.invoke(VoiceStatus.DownloadingModel(p.bytesDownloaded, p.totalBytes))
                }
            }
            if (!running.get()) return null

            // 解包：只留需要的三个文件
            onStatus?.invoke(VoiceStatus.Preparing)
            dir.mkdirs()
            TarArchiveInputStream(
                BZip2CompressorInputStream(BufferedInputStream(FileInputStream(tar))),
            ).use { tais ->
                while (true) {
                    // getNextEntry() 而非已弃用的 getNextTarEntry()：前者就是后者的协变重写，纯改名
                    val entry = tais.nextEntry ?: break
                    val name = File(entry.name).name
                    if (name in EXTRACT_FILES) {
                        FileOutputStream(File(dir, name)).use { out -> tais.copyTo(out) }
                    }
                }
            }
            return if (encoder.isFile && decoder.isFile && tokens.isFile) dir else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return null
        } finally {
            tar.delete() // 无论成败都删压缩包（237MB，不留垃圾）
        }
    }

    private fun cleanupSherpa() {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { sherpaStream?.release() }
        sherpaStream = null
        runCatching { sherpaRecognizer?.release() }
        sherpaRecognizer = null
        recThread = null
    }

    private fun stopInternal() {
        // 作废当前会话：之后到达的异步回调（系统服务 onError / 下载进度）都不该再启动录音
        sessionActive.set(false)
        mainHandler.post { destroySystemRecognizer() }
        running.set(false)
    }

    /** 收尾回调：整次会话只发一次 */
    private fun finishWith(text: String?) {
        if (finalSent.getAndSet(true)) return
        stopInternal()
        mainHandler.post {
            onStatus?.let { _ -> onStatus = null }
            onPartial = null
            val cb = onFinalCb
            onFinalCb = null
            cb?.invoke(text)
        }
    }

    companion object {
        private const val SAMPLE_RATE = 16000

        /** tar 包里要解出来的文件（按文件名匹配，忽略包内目录前缀） */
        private val EXTRACT_FILES = setOf("encoder.int8.onnx", "decoder.int8.onnx", "tokens.txt")

        /**
         * 流式中英双语 Paraformer（int8）：encoder 165MB + decoder 71MB + tokens 75KB。
         * 来源：ModelScope 镜像仓库 zhaochaoqun/sherpa-onnx-asr-models（k2-fsa 官方模型的
         * 国内镜像，实测直连 10MB/s+）。勿换回 huggingface.co / hf-mirror.com（国内不可达，
         * hf-mirror 现已退化为 308 重定向器，2026-09-05 实测）。
         */
        private const val MODEL_TAR_URL =
            "https://modelscope.cn/models/zhaochaoqun/sherpa-onnx-asr-models/resolve/master/sherpa-onnx-streaming-paraformer-bilingual-zh-en.tar.bz2"
    }
}
