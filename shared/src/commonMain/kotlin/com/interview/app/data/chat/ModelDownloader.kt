package com.interview.app.data.chat

import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/** 端侧模型下载进度 */
data class DownloadProgress(
    /** 已下载字节数 */
    val bytesDownloaded: Long,
    /** 总字节数，服务端未返回 Content-Length 时为 -1 */
    val totalBytes: Long,
) {
    /** 0..1 的进度；总量未知时为 -1f */
    val fraction: Float
        get() = if (totalBytes > 0) bytesDownloaded.toFloat() / totalBytes else -1f
}

/**
 * 端侧模型文件下载器。
 *
 * 写 `.part` 临时文件、全部下完后原子改名——中途失败或取消都不会留下半截的「完整」文件，
 * 上层用「目标文件是否存在」判断模型是否就绪即可。
 * 不做断点续传：端侧模型是几百 MB 量级的一次性下载，失败重下的成本可接受。
 */
class ModelDownloader {

    private val client by lazy { HttpClient { expectSuccess = true } }

    /**
     * 下载 [url] 到 [targetFile]（绝对路径），产出进度流。
     * 完成后 Flow 正常关闭；出错抛异常且清理临时文件。
     * 取消 Flow 会中断下载并清理临时文件。
     */
    fun download(url: String, targetFile: String): Flow<DownloadProgress> = flow {
        val fs = SystemFileSystem
        val target = Path(targetFile)
        val tmp = Path("$targetFile.part")
        withContext(Dispatchers.IO) {
            // 父目录可能不存在（如首次创建模型目录）
            fs.createDirectories(target.parent ?: Path("/"), mustCreate = false)
            var lastEmitted = -1L
            var finalBytes = 0L
            try {
                client.prepareGet(url).execute { response ->
                    val channel = response.bodyAsChannel()
                    val total = response.headers["Content-Length"]?.toLongOrNull() ?: -1L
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
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        private const val CHUNK: Long = 256 * 1024
        /** 至少每 1MB 发一次进度 */
        private const val NOTIFY_STEP: Long = 1024 * 1024
    }
}
