package com.interview.app.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import com.interview.app.core.platform.AppContextHolder
import com.interview.app.data.chat.HttpModelDownloader
import com.interview.app.domain.repository.TtsState
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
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
 * Android actual：sherpa-onnx 离线 TTS（kokoro-multi-lang-v1_0 中英混合模型）。
 *
 * - 模型缺省时自动下载 tar.bz2 并解包（与 STT 的 [VoiceInput] 同一套路：
 *   HttpModelDownloader 下载 + commons-compress 解包，进度经 [TtsState.Downloading] 上报）；
 * - 英文不靠整词词典，走 espeak-ng 音素引擎，任意英文词都能正常发音
 *   （曾用 vits-melo-tts-zh_en：词典外英文一律逐字母拼读，技术题库没法听）；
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

    private val active = AtomicBoolean(false)

    /**
     * 当前一轮播放的工作线程 —— 也是本类**唯一**的跨轮可变状态。
     *
     * 引擎（OfflineTts）与 AudioTrack 都刻意**不做实例字段**：它们是「一轮播放」的私有资源，
     * 由该轮线程自己在 finally 里释放（见 [speak] 的注释）。存成字段的旧写法会让
     * 「播完再播一次」直接覆盖引擎引用，上一个引擎就没人 free 了。
     */
    private var worker: Thread? = null

    actual val isSupported: Boolean get() = ttsAbiSupported

    actual fun speak(
        segments: List<String>,
        speed: Float,
        onState: (TtsState) -> Unit,
    ) {
        stop()
        // 等上一轮工作线程真正退出再起新一轮。两个理由：
        // 1) 它自己负责释放本轮的引擎与 AudioTrack，不等就可能两轮并发生命周期交叉；
        // 2) 两轮同时写 totalFramesWritten 这类实例字段会互相清掉对方的计数。
        // stop() 置位后合成回调会尽快返回 0，实际等待通常只有几十毫秒（线程已结束则立即返回）。
        runCatching { worker?.join(WORKER_JOIN_TIMEOUT_MS) }
        worker = null
        if (segments.isEmpty()) return
        active.set(true)
        worker = Thread {
            try {
                AppContextHolder.require() // fail-fast：上下文未初始化立刻抛
                val modelDir = ensureModelFiles(onState) ?: return@Thread // 失败已在内部上报

                onState(TtsState.Preparing)
                // 引擎是**本轮私有**的局部变量，用完即放（见下面的 finally）。
                // 旧写法把它存进实例字段、只由 shutdown() 释放：于是最普通的
                // 「播完 → 再播一次」会直接覆盖字段引用，上一个 kokoro 引擎（权重数百 MB
                // 的 native 内存）再也没人 free —— sherpa 的 jar 里只有 protected finalize()、
                // 没有 Cleaner，只能等 GC 触发 finalizer，时机不可控，而它本身就是内存压力源。
                // 改成一轮引擎只归一轮播放所有之后，这条泄漏路径从结构上消失。
                val engine = OfflineTts(
                    // 从文件系统加载，不用 assets（第一参数 AssetManager? 传 null）
                    null,
                    OfflineTtsConfig(
                        model = OfflineTtsModelConfig(
                            kokoro = OfflineTtsKokoroModelConfig(
                                model = File(modelDir, MODEL_FILE).absolutePath,
                                voices = File(modelDir, VOICES_FILE).absolutePath,
                                tokens = File(modelDir, TOKENS_FILE).absolutePath,
                                // espeak-ng 音素数据：英文不再依赖整词词典，任意词都能发音
                                dataDir = File(modelDir, ESPEAK_DATA_DIR).absolutePath,
                                // 中文 jieba 词典
                                dictDir = File(modelDir, DICT_DIR).absolutePath,
                                // 多语言版是三个分语言词典，官方约定逗号分隔传一个字段
                                lexicon = LEXICON_FILES.joinToString(",") { File(modelDir, it).absolutePath },
                            ),
                            numThreads = 2,
                            debug = false,
                            provider = "cpu",
                        ),
                        // 数字/日期归一化规则（"2015年4月" 这类整体转换，不逐字念）
                        ruleFsts = RULE_FSTS.joinToString(",") { File(modelDir, it).absolutePath },
                    ),
                )

                try {
                    val sampleRate = engine.sampleRate()
                    // 整轮共用一个 AudioTrack：不在段与段之间重建，避免每段开头丢一截缓冲
                    val out = createTrack(sampleRate)
                    try {
                        segments.forEachIndexed { index, text ->
                            if (!active.get()) return@Thread
                            onState(TtsState.Speaking(index))

                            // 回调必须走 PcmChunkSink 具名类，不能直接写 lambda：
                            // native 用 JNI GetMethodID 按 "invoke([F)Ljava/lang/Integer;" 查找，
                            // Kotlin lambda 只有 int invoke(float[]) + Object invoke(Object)，
                            // 对不上会抛 NoSuchMethodError 且不清除异常 → 进程直接 abort
                            @Suppress("UNCHECKED_CAST")
                            val sink = PcmChunkSink(
                                isActive = { active.get() },
                                onChunk = { chunk -> out.writePcm(chunk) },
                            ) as Function1<FloatArray, Int>
                            engine.generateWithCallback(text, 0, speed, sink)

                            // 段间留白：题目与答案之间插一段静音，否则连读会糊成一片
                            if (index < segments.lastIndex && active.get()) {
                                writeSilence(out, sampleRate, SEGMENT_GAP_MS)
                            }
                        }
                        // 收尾顺序很关键：先把缓冲播完，再 stop/release。
                        // 反过来看似只差一行，实际是死循环——stop() 会冻结 playbackHeadPosition，
                        // 而它本来就落后于已写入帧数，「等播完」的条件就永远不成立：
                        // 表现为只念第一段、状态停在 Speaking(0)、按钮卡在停止态不复位。
                        drainTrack(out, sampleRate)
                        onState(TtsState.Idle) // 播完自动复位，按钮回到播放态
                    } finally {
                        releaseTrack(out)
                    }
                } finally {
                    // 播完 / 被打断 / 抛异常，三条路径都无条件还回 native 内存
                    runCatching { engine.free() }
                }
            } catch (e: CancellationException) {
                onState(TtsState.Idle) // 手动取消（stop 置位），不算错误
            } catch (e: Throwable) {
                if (active.get()) onState(TtsState.Error(e.message ?: "TTS playback failed"))
            }
        }.also { it.start() }
    }

    actual fun stop() {
        // 只置位，不在这里动引擎/音频轨：工作线程会在下一个合成回调、写音频或排空的
        // 循环条件处看到它并收尾，由它自己 releaseTrack + free 本轮引擎。
        // 这样「谁创建谁释放」始终在同一条线程上，没有跨线程释放 native 资源的风险。
        active.set(false)
    }

    actual fun shutdown() {
        stop()
        // 等工作线程退出——它是本轮引擎与 AudioTrack 的唯一所有者。
        // 超时也不主动 free()：宁可晚几十毫秒归还 native 内存，也不和仍在跑的
        // 合成抢同一个 engine（native abort 级别的风险，收益完全不匹配）。
        runCatching { worker?.join(WORKER_JOIN_TIMEOUT_MS) }
        worker = null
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
            val written = write(pcm, offset, pcm.size - offset) // 阻塞写：天然限速于播放进度
            if (written <= 0) break // 出错/状态异常：不再死等，交给外层收尾
            offset += written
        }
        // 只累计真正写进去的帧数：多算了会让收尾的「等播完」永远等不到
        totalFramesWritten.addAndGet(offset.toLong())
    }

    /** 段间静音（留白），按块写以便 stop 时及时退出 */
    private fun writeSilence(track: AudioTrack, sampleRate: Int, durationMs: Int) {
        val frames = (sampleRate * durationMs / 1000).coerceAtMost(sampleRate)
        val zeros = ShortArray(1024)
        var written = 0
        while (written < frames && active.get()) {
            val n = track.write(zeros, 0, minOf(zeros.size, frames - written))
            if (n <= 0) break
            written += n
        }
        totalFramesWritten.addAndGet(written.toLong())
    }

    /**
     * 等 AudioTrack 把已写入的数据播完（stop / release 之前调用）。
     *
     * 另加 deadline 兜底：万一设备路由异常导致 head 不再推进（或 head 计数被重置），
     * 也不会把工作线程卡死在循环里。
     */
    private fun drainTrack(track: AudioTrack, sampleRate: Int) {
        val remaining = (totalFramesWritten.get() - headPosition(track)).coerceAtLeast(0)
        val deadline = System.currentTimeMillis() +
            remaining * 1000L / sampleRate.coerceAtLeast(1) + DRAIN_SLACK_MS
        while (active.get() &&
            headPosition(track) < totalFramesWritten.get() &&
            System.currentTimeMillis() < deadline
        ) {
            Thread.sleep(30)
        }
    }

    /** 播放头位置：可能为负（设备返回无符号溢出），统一按 0 处理 */
    private fun headPosition(track: AudioTrack): Long =
        track.playbackHeadPosition.toLong().coerceAtLeast(0)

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
            // 这里临时 new 一个下载器是安全的：HttpModelDownloader 的 HttpClient 已经
            // 收到伴生对象里全进程共享（见其 sharedClient 注释），new 多少都不会多出
            // 连接池与调度线程，也就不存在「临时实例没人 close」的问题。
            runBlocking {
                HttpModelDownloader().download(MODEL_TAR_URL, tar.absolutePath).collect { p ->
                    if (!active.get()) throw CancellationException("tts model download cancelled")
                    onState(TtsState.Downloading(p.bytesDownloaded, p.totalBytes))
                }
            }
            if (!active.get()) return null

            onState(TtsState.Preparing)
            // 换模型时旧目录会残留同名/不同名的旧文件（如 melo 版的 lexicon.txt），
            // 先整目录清掉再解包，保证目录内容只属于当前模型
            dir.deleteRecursively()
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
            tar.delete() // 无论成败都删压缩包（几百 MB，不留垃圾）
        }
    }

    /** 解包 tar.bz2：剥掉顶层目录，保留 dict/ 等子目录结构 */
    private fun extractTarBz2(tar: File, targetDir: File) {
        targetDir.mkdirs()
        TarArchiveInputStream(
            BZip2CompressorInputStream(BufferedInputStream(FileInputStream(tar))),
        ).use { tais ->
            while (true) {
                // getNextEntry() 而非已弃用的 getNextTarEntry()：前者在 TarArchiveInputStream 里
                // 就是 `return getNextTarEntry()` 的协变重写，返回类型仍是 TarArchiveEntry，纯改名
                val entry = tais.nextEntry ?: break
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
            File(dir, VOICES_FILE).isFile &&
            File(dir, TOKENS_FILE).isFile &&
            File(dir, DICT_DIR).isDirectory &&
            File(dir, ESPEAK_DATA_DIR).isDirectory &&
            LEXICON_FILES.all { File(dir, it).isFile }

    companion object {
        private const val MODEL_FILE = "model.onnx"
        private const val VOICES_FILE = "voices.bin"
        private const val TOKENS_FILE = "tokens.txt"
        private const val DICT_DIR = "dict"
        private const val ESPEAK_DATA_DIR = "espeak-ng-data"

        /**
         * 等上一轮工作线程退出的上限（毫秒）。stop() 置位后合成回调会尽快返回 0，
         * 正常只需几十毫秒；线程已结束的话 join 立即返回。
         * 给到 1.5 秒是为「AudioTrack 阻塞写正好占满一整个缓冲」这种最坏情况留余量——
         * 超时也只是放弃等待，不会去 free 仍在用的引擎。
         */
        private const val WORKER_JOIN_TIMEOUT_MS = 1500L

        /** 段与段之间的静音留白（毫秒） */
        private const val SEGMENT_GAP_MS = 260

        /** 收尾排空的兜底超时余量（毫秒）：按剩余音频时长算完再加这些 */
        private const val DRAIN_SLACK_MS = 2000L

        /** kokoro 多语言版的分语言词典（官方约定逗号分隔放进一个 lexicon 字段） */
        private val LEXICON_FILES = listOf("lexicon-zh.txt", "lexicon-us-en.txt", "lexicon-gb-en.txt")

        /** 数字/日期归一化规则：让 "2015年4月" 整体转换，不逐字念 */
        private val RULE_FSTS = listOf("date-zh.fst", "number-zh.fst", "phone-zh.fst")

        /**
         * kokoro-multi-lang-v1_0：中英混合离线 TTS（tar.bz2 约 370MB）。
         * 来源：k2-fsa 官方 release（本机直连可达）。相比旧的 vits-melo-tts-zh_en
         * 体积翻倍，但英文走 espeak-ng 音素引擎、任意词都能发音——melo 版
         * 词典外英文一律逐字母拼读，技术题库没法听（2026-09-08 实测确认）。
         * 模型含 dict/ 与 espeak-ng-data/ 子目录，解包必须保留相对路径。
         */
        private const val MODEL_TAR_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-multi-lang-v1_0.tar.bz2"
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
