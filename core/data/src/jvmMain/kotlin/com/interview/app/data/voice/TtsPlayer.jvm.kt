package com.interview.app.data.voice

import com.interview.app.domain.repository.TtsState
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 桌面 JVM actual：系统自带 TTS 命令行（零依赖、离线）。
 *
 * - macOS：`say -r <速率> -f <临时文件>`——文本走临时文件，避开命令行参数
 *   长度限制；速率参数默认约 175 wpm，按 [speed] 线性缩放；
 * - Windows：PowerShell + System.Speech（SAPI）——命令行本身只传 ASCII 的
 *   临时文件路径，正文运行时以 UTF-8 读入，规避非 ASCII 参数编码问题。
 *
 * 无逐块音频回调，状态按「段」粒度上报（Speaking[i] → 下一段）。
 */
private val osName: String = System.getProperty("os.name", "").lowercase()

/** 桌面端靠系统命令行发声：macOS 有 say，Windows 有 SAPI；Linux 一律不支持 */
private val isMacOs: Boolean = osName.contains("mac")
private val isWindowsOs: Boolean = osName.contains("win")

actual val isTtsSupported: Boolean get() = isMacOs || isWindowsOs

actual class TtsPlayer actual constructor() {

    private val active = AtomicBoolean(false)
    private var worker: Thread? = null
    private var process: Process? = null

    /**
     * 当前这一段的脚本临时文件（say -f / PowerShell 读取）。
     * 由播放线程在每段播完后删除，[stop] / [shutdown] 也会兜底删一次。
     */
    private var scriptFile: File? = null

    actual val isSupported: Boolean get() = isTtsSupported

    actual fun speak(
        segments: List<String>,
        speed: Float,
        onState: (TtsState) -> Unit,
    ) {
        stop()
        if (segments.isEmpty()) return
        active.set(true)
        worker = Thread {
            try {
                segments.forEachIndexed { index, text ->
                    if (!active.get()) return@Thread
                    onState(TtsState.Speaking(index))
                    val p = startSpeaking(text, speed).also { process = it }
                    try {
                        p.waitFor()
                    } finally {
                        // 每段一个临时文件，播完立刻删掉。曾经只挂 deleteOnExit()：
                        // JDK 的 DeleteOnExitHook 是**只增不减**的静态 LinkedHashSet，
                        // 每朗读一段就多一条路径，磁盘上的文件也要等 JVM 退出才清 ——
                        // 桌面端长时间使用会缓慢堆积（路径串 + 文件双重累积）。
                        process = null
                        deleteScriptFile()
                    }
                    if (p.exitValue() != 0 && active.get()) {
                        onState(TtsState.Error("系统 TTS 命令退出码 ${p.exitValue()}"))
                        return@Thread
                    }
                }
                // 播完复位成 Idle：UI 的「忙碌」判定只看 Speaking/Preparing/Downloading，
                // 停在这里不动的话按钮会一直挂在停止态
                onState(TtsState.Idle)
            } catch (e: InterruptedException) {
                onState(TtsState.Idle)
            } catch (e: Throwable) {
                if (active.get()) onState(TtsState.Error(e.message ?: "TTS playback failed"))
            }
        }.also { it.start() }
    }

    actual fun stop() {
        active.set(false)
        runCatching { process?.destroy() } // say/PowerShell 都响应 SIGTERM/kill
        process = null
        // 进程已经不再读这个脚本了，顺手删掉，不必等 JVM 退出
        deleteScriptFile()
    }

    actual fun shutdown() {
        stop()
        worker?.interrupt()
        worker = null
    }

    /**
     * 删除当前这段的脚本临时文件。
     * 播放线程与 [stop] 都可能调到（删除本身幂等），所以这里做 null 保护。
     */
    private fun deleteScriptFile() {
        scriptFile?.delete()
        scriptFile = null
    }

    /** 启动一段朗读；进程阻塞到本段播完（调用方 waitFor） */
    private fun startSpeaking(text: String, speed: Float): Process {
        // 文本走临时文件：避开命令行长度限制，也避开非 ASCII 参数编码问题。
        // **不要** deleteOnExit()——它的登记表只增不减（见 speak 里的说明），
        // 删除时机改由播放方控制（播完 / stop / shutdown）。
        val tmp = File.createTempFile("interview_tts_", ".txt").apply {
            writeText(text, Charsets.UTF_8)
        }
        scriptFile = tmp
        return if (isMacOs) {
            // say 默认语速约 175 wpm
            val rate = (BASE_RATE_MAC * speed).toInt().coerceIn(80, 400)
            ProcessBuilder("say", "-r", rate.toString(), "-f", tmp.path).start()
        } else {
            // Windows SAPI：Rate 范围 -10..10，speed 1.0 → 0
            val rate = ((speed - 1f) * RATE_UNIT_WIN).toInt().coerceIn(-10, 10)
            // 命令行里只有 ASCII 路径；正文运行时用 UTF-8 读入，规避编码问题。
            // PowerShell 的 $ 在 Kotlin 字符串里用 ${'$'} 转义
            val path = tmp.path.replace("\\", "\\\\")
            val cmd = "Add-Type -AssemblyName System.Speech; " +
                "${'$'}s = New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                "${'$'}s.Rate = $rate; " +
                "${'$'}s.Speak([System.IO.File]::ReadAllText('$path', " +
                "[System.Text.Encoding]::UTF8))"
            ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", cmd).start()
        }
    }

    private companion object {
        private const val BASE_RATE_MAC = 175
        private const val RATE_UNIT_WIN = 5f
    }
}
