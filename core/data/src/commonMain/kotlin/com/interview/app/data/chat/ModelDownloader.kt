package com.interview.app.data.chat

import com.interview.app.core.platform.DefaultDispatcherProvider
import com.interview.app.core.platform.DispatcherProvider
import com.interview.app.domain.model.DownloadProgress
import com.interview.app.domain.repository.ModelDownloader
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/**
 * 端侧模型文件下载器。
 *
 * 写 `.part` 临时文件、全部下完后原子改名——中途失败或取消都不会留下半截的「完整」文件，
 * 上层用「目标文件是否存在」判断模型是否就绪即可。
 * 不做断点续传：端侧模型是几百 MB 量级的一次性下载，失败重下的成本可接受。
 */
class HttpModelDownloader(
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
) : ModelDownloader {

    /**
     * 全进程共用同一个 HttpClient（见伴生对象里的 [sharedClient]）。
     * 写成 get() 而不是字段：下载器实例可以有很多个，网络栈只该有一套。
     */
    private val client get() = sharedClient

    /**
     * 下载 [url] 到 [targetFile]（绝对路径），产出进度流。
     * 完成后 Flow 正常关闭；出错抛异常且清理临时文件。
     * 取消 Flow 会中断下载并清理临时文件。
     *
     * 注意：**不要**在 flow 体内用 `withContext { ... emit(...) }` 包发射——
     * Flow 不允许从另一个协程上下文发射（即使调度器相同），会抛
     * "Flow invariant is violated"。线程切换全部交给末尾的 [flowOn](Dispatchers.IO)。
     */
    override fun download(url: String, targetFile: String): Flow<DownloadProgress> = flow {
        val fs = SystemFileSystem
        val target = Path(targetFile)
        val tmp = Path("$targetFile.part")
        // 父目录可能不存在（如首次创建模型目录）
        fs.createDirectories(target.parent ?: Path("/"), mustCreate = false)
        var lastEmitted = -1L
        var finalBytes = 0L
        try {
            client.prepareGet(url).execute { response ->
                val channel = response.bodyAsChannel()
                val total = response.headers["Content-Length"]?.toLongOrNull() ?: -1L
                // 拿到响应头立刻发一次 0 字节进度：UI 马上知道「已连上、开始下了」，
                // 不用等第一个 1MB（慢网络下这可能是十几秒的空白）
                emit(DownloadProgress(0L, total))
                val out = fs.sink(tmp).buffered()
                var downloaded = 0L
                try {
                    while (!channel.isClosedForRead) {
                        val packet = channel.readRemaining(CHUNK)
                        while (!packet.exhausted()) {
                            val bytes = packet.readByteArray()
                            out.write(bytes, 0, bytes.size)
                            downloaded += bytes.size
                        }
                        // 进度按块节流，避免每 64KB 一次 emit 刷爆重组
                        if (downloaded - lastEmitted >= NOTIFY_STEP || channel.isClosedForRead) {
                            lastEmitted = downloaded
                            emit(DownloadProgress(downloaded, total))
                        }
                    }
                    out.flush()
                } finally {
                    out.close()
                }
                finalBytes = downloaded
            }
            // 下载完成：临时文件改名为正式文件（同分区原子操作）
            if (fs.exists(target)) fs.delete(target)
            fs.atomicMove(tmp, target)
            emit(DownloadProgress(finalBytes, finalBytes)) // fraction = 1f，表示完成
        } catch (e: Throwable) {
            // 失败/取消都清掉半截临时文件
            runCatching { if (fs.exists(tmp)) fs.delete(tmp) }
            if (e is kotlinx.coroutines.CancellationException) throw e
            throw IllegalStateException("模型下载失败：${e.message}", e)
        }
    }.flowOn(dispatchers.io)

    companion object {
        private const val CHUNK: Long = 256 * 1024
        /** 至少每 1MB 发一次进度 */
        private const val NOTIFY_STEP: Long = 1024 * 1024

        /**
         * **进程级共享**的 HttpClient（惰性创建，用不到就不建）。
         *
         * 原来是实例字段 `by lazy`：于是「临时 new 一个 HttpModelDownloader 去下模型」
         * 就会多出一整套连接池与调度线程。Android 的 TTS / STT 兜底路径正是这么干的
         *（见 TtsPlayer.android / VoiceInput.android 的 ensureModelFiles），
         * 而那些临时实例没有任何人负责 close()，HttpClient 内部的 scope 就一直悬着，
         * 只能等空闲回收；下载失败重试还会不断叠加新的实例。
         *
         * 收到伴生对象后，无论谁 new 多少个下载器都复用同一套连接池——生命周期与进程
         * 一致，这正是网络栈该有的粒度，也就不存在「谁来 close」这个问题了。
         *
         * 超时策略：连接 15s、单次读空闲 30s 必须失败可见；总时长不限（模型几百 MB，
         * 慢网络合法地下载很久）。不设超时的话，连不通的地址会让请求无限挂着——
         * UI 上就是「点了没反应」。
         */
        private val sharedClient by lazy {
            HttpClient {
                expectSuccess = true
                install(HttpTimeout) {
                    connectTimeoutMillis = 15_000
                    socketTimeoutMillis = 30_000
                    requestTimeoutMillis = null
                }
            }
        }
    }
}
