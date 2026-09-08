package com.interview.app.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.interview.app.core.platform.AppContextHolder
import com.interview.app.data.chat.HttpModelDownloader
import com.interview.app.domain.repository.TtsState
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android actual：sherpa-onnx 离线 TTS（vits-melo-tts-zh_en 中英混合模型）。
 *
 * - 模型缺省时自动下载 tar.bz2 并解包（与 STT 的 [VoiceInput] 同一套路：
 *   HttpModelDownloader 下载 + commons-compress 解包，进度经 [TtsState.Downloading] 上报）；
 * - 合成用 `OfflineTts.generateWithCallback`：回调逐块产出 PCM 浮点样本，
 *   直接写入 AudioTrack 边合成边播（长段落无需等整段合成完）；
 * - 段队列逐段朗读，[stop] 置位 active 后回调返回 0 使合成提前中止。
 *
 * 全部重活在工作线程做；onState 回调也来自工作线程（消费方用 StateFlow 兜底）。
 */
/**
 * 与 STT 的 sherpa 兜底同一条 ABI 约束：native 库只编了 arm64-v8a / x86_64。
 * 提为顶层，供实例属性与 [isTtsSupported] 共用（两者判断必须一致）。
 */
private val ttsAbiSupported: Boolean =
    Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }

actual val isTtsSupported: Boolean get() = ttsAbiSupported

actual class TtsPlayer actual constructor() {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val active = AtomicBoolean(false)
    private var worker: Thread? = null
    private var tts: OfflineTts? = null
    private var audioTrack: AudioTrack? = null

    actual val isSupported: Boolean get() = ttsAbiSupported

    actual fun speak(
        segments: List<String>,
        speed: Float,
        onState: (TtsState) -> Unit,
    ) {
        stop()
        if (segments.isEmpty()) return
        active.set(true)
        worker = Thread {
            var track: AudioTrack? = null
            try {
                AppContextHolder.require() // fail-fast：上下文未初始化立刻抛
                val modelDir = ensureModelFiles(onState) ?: return@Thread // 失败已在内部上报

                onState(TtsState.Preparing)
                val engine = OfflineTts(
                    // 从文件系统加载，不用 assets（第一参数 AssetManager? 传 null）
                    null,
                    OfflineTtsConfig(
                        model = OfflineTtsModelConfig(
                            vits = OfflineTtsVitsModelConfig(
                                model = File(modelDir, MODEL_FILE).absolutePath,
                                lexicon = File(modelDir, LEXICON_FILE).absolutePath,
                                tokens = File(modelDir, TOKENS_FILE).absolutePath,
                                dataDir = "",
                                dictDir = File(modelDir, DICT_DIR).absolutePath,
                            ),
                            numThreads = 2,
                            debug = false,
                            provider = "cpu",
                        ),
                    ),
                ).also { tts = it }

                val sampleRate = engine.sampleRate()
                segments.forEachIndexed { index, text ->
                    if (!active.get()) return@Thread
                    onState(TtsState.Speaking(index))

                    track = createTrack(sampleRate).also { audioTrack = it }
                    // 回调必须走 PcmChunkSink 具名类，不能直接写 lambda：
                    // native 用 JNI GetMethodID 按 "invoke([F)Ljava/lang/Integer;" 查找，
                    // Kotlin lambda 只有 int invoke(float[]) + Object invoke(Object)，
                    // 对不上会抛 NoSuchMethodError 且不清除异常 → 进程直接 abort
                    @Suppress("UNCHECKED_CAST")
                    val sink = PcmChunkSink(
                        isActive = { active.get() },
                        onChunk = { chunk -> track?.writePcm(chunk) },
                    ) as Function1<FloatArray, Int>
                    engine.generateWithCallback(text, 0, speed, sink)
                    // 收尾：把缓冲里剩余音频播完再进下一段
                    track?.let { t ->
                        t.stop()
                        while (t.playbackHeadPosition < totalFramesWritten.get()) {
                            if (!active.get()) break
                            Thread.sleep(50)
                        }
                        releaseTrack(t)
                    }
                    audioTrack = null
                    track = null
                }
                onState(if (active.get()) TtsState.Stopped else TtsState.Idle)
            } catch (e: CancellationException) {
                onState(TtsState.Idle) // 手动取消（stop 置位），不算错误
            } catch (e: Throwable) {
                if (active.get()) onState(TtsState.Error(e.message ?: "TTS playback failed"))
            } finally {
                track?.let(::releaseTrack)
                audioTrack = null
            }
        }.also { it.start() }
    }

    actual fun stop() {
        active.set(false)
        mainHandler.post { /* 预留：如需在主线程操作引擎再挂这里 */ }
    }

    actual fun shutdown() {
        stop()
        // 等工作线程退出（stop 置位后合成回调会尽快返回 0，通常毫秒级），
        // 避免 native free() 与进行中的合成竞争
        worker?.join(1000)
        worker = null
        runCatching { audioTrack?.release() }
        audioTrack = null
        runCatching { tts?.free() }
        tts = null
    }

    // ================= 音频输出 =================

    /** 逐块写入的累计帧数：收尾时用来等 AudioTrack 把缓冲播完 */
    private val totalFramesWritten = java.util.concurrent.atomic.AtomicLong(0)

    private fun createTrack(sampleRate: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        return AudioTrack(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
            AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            maxOf(minBuf, sampleRate), // 至少 1 秒缓冲
            AudioTrack.MODE_STREAM,
            AudioManager.AUDIO_SESSION_ID_GENERATE,
        ).apply {
            totalFramesWritten.set(0)
            play()
        }
    }

    private fun AudioTrack.writePcm(chunk: FloatArray) {
        val pcm = ShortArray(chunk.size) { i ->
            (chunk[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }
        var offset = 0
        while (offset < pcm.size && active.get()) {
            offset += write(pcm, offset, pcm.size - offset) // 阻塞写：天然限速于播放进度
        }
        totalFramesWritten.addAndGet(pcm.size.toLong())
    }

    private fun releaseTrack(track: AudioTrack) {
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    // ================= 模型准备 =================

    /**
     * 确保 TTS 模型就绪：四个关键项齐了直接返回目录；缺了先下载 tar.bz2 再解包
     * （melo 包含 dict/ 子目录，解包要保留相对路径）。返回 null 表示失败/被取消。
     */
    private fun ensureModelFiles(onState: (TtsState) -> Unit): File? {
        val ctx: Context = AppContextHolder.require()
        val dir = File(ctx.filesDir, "tts_model")
        if (isModelReady(dir)) return dir

        val tar = File(ctx.filesDir, "tts_model.tar.bz2")
        try {
            runBlocking {
                HttpModelDownloader().download(MODEL_TAR_URL, tar.absolutePath).collect { p ->
                    if (!active.get()) throw CancellationException("tts model download cancelled")
                    onState(TtsState.Downloading(p.bytesDownloaded, p.totalBytes))
                }
            }
            if (!active.get()) return null

            onState(TtsState.Preparing)
            extractTarBz2(tar, dir)
            if (!isModelReady(dir)) {
                // 必须显式报错：静默返回 null 只会让进度框「消失」，
                // 用户看不到原因，下一次点击又会重新下载一遍
                onState(TtsState.Error("语音模型解压后校验失败，请重试"))
                return null
            }
            return dir
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onState(TtsState.Error("TTS 模型下载失败，请检查网络后重试"))
            return null
        } finally {
            tar.delete() // 无论成败都删压缩包（167MB，不留垃圾）
        }
    }

    /** 解包 tar.bz2：剥掉顶层目录，保留 dict/ 等子目录结构 */
    private fun extractTarBz2(tar: File, targetDir: File) {
        targetDir.mkdirs()
        TarArchiveInputStream(
            BZip2CompressorInputStream(BufferedInputStream(FileInputStream(tar))),
        ).use { tais ->
            while (true) {
                val entry = tais.nextTarEntry ?: break
                if (entry.isDirectory) continue
                // vits-melo-tts-zh_en/xxx -> xxx（去掉顶层组件）
                val relative = entry.name.split('/').dropWhile { it.isBlank() }.toMutableList()
                if (relative.isEmpty()) continue
                relative.removeAt(0)
                if (relative.isEmpty()) continue
                val out = File(targetDir, relative.joinToString("/"))
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { tais.copyTo(it) }
            }
        }
    }

    private fun isModelReady(dir: File): Boolean =
        File(dir, MODEL_FILE).isFile &&
            File(dir, LEXICON_FILE).isFile &&
            File(dir, TOKENS_FILE).isFile &&
            File(dir, DICT_DIR).isDirectory

    companion object {
        private const val MODEL_FILE = "model.onnx"
        private const val LEXICON_FILE = "lexicon.txt"
        private const val TOKENS_FILE = "tokens.txt"
        private const val DICT_DIR = "dict"

        /**
         * vits-melo-tts-zh_en：中英混合离线 TTS（167MB tar.bz2）。
         * 来源：k2-fsa 官方 release（本机直连可达，2026-09-06 实测 200）。
         * 模型包含 dict/ 子目录（jieba 词典），解包必须保留相对路径。
         */
        private const val MODEL_TAR_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-melo-tts-zh_en.tar.bz2"
    }
}

/**
 * sherpa-onnx 离线合成的 PCM 块回调。
 *
 * **为什么必须是具名类、且返回类型写成可空的 `Int?`**：
 * native 层是直接用 JNI 反射这个对象的方法：
 * `GetMethodID(objClass, "invoke", "([F)Ljava/lang/Integer;")` —— 要的是**装箱** Integer 返回。
 * 而 Kotlin 里写 `{ chunk: FloatArray -> 1 }`，编译器生成的是
 * `int invoke(float[])`（原始类型）+ `Object invoke(Object)` 桥接，两个都对不上，
 * ART 抛 NoSuchMethodError 后 native 没清异常继续调 NewFloatArray → JNI 检查失败 → 进程 abort。
 * 返回类型声明为 `Int?` 后，编译器生成的特化方法描述符正是 `([F)Ljava/lang/Integer;`。
 *
 * 语义（sherpa 约定）：返回 1 继续合成，返回 0 提前中止。
 */
private class PcmChunkSink(
    private val isActive: () -> Boolean,
    private val onChunk: (FloatArray) -> Unit,
) : Function1<FloatArray, Int?> {

    override fun invoke(samples: FloatArray): Int? {
        if (!isActive()) return 0
        onChunk(samples)
        return 1
    }
}
