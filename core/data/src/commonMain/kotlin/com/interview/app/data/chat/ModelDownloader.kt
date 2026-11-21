package com.interview.app.data.chat

import com.interview.app.core.platform.DefaultDispatcherProvider
import com.interview.app.core.platform.DispatcherProvider
import com.interview.app.core.platform.currentTimeMillis
import com.interview.app.domain.model.DownloadProgress
import com.interview.app.domain.repository.ModelDownloader
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.readRemaining
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/**
 * 端侧模型文件下载器（断点续传 + 自动重试 + 前台保活）。
 *
 * 写 `.part` 临时文件、全部下完后原子改名——中途失败或取消都不会留下半截的「完整」文件，
 * 上层用「目标文件是否存在」判断模型是否就绪即可。
 *
 * **断点续传**：模型是几百 MB 量级，一次熄屏/断网就要从 0 重下，代价太高。这里做三件事：
 * 1. 失败/取消时**保留** `.part`（旧实现是直接删掉，等于每次都从头开始）；
 * 2. 下次用 `Range: bytes=N-` 从已有字节处续，服务器回 206 就追加写、回 200 就截断重写；
 * 3. `.part.meta` 记录 `URL / ETag / 总字节`，用于判断「这半截文件还能不能接」——
 *    下载地址在设置页**可编辑**，换了源就不能接着写，否则两个文件的字节拼在一起是不可救的损坏。
 *
 * 另外用 `If-Range` 兜住「同一个 URL、但服务器上的文件换了版本」：ETag 变了服务器会改回 200，
 * 我们随即从头写，不会拼出新旧混血的文件。
 *
 * **自动重试**：续传能力只有「用户再点一次」才发挥价值，而真实链路（HuggingFace 的
 * `us.gcp.cdn.hf.co` 在国内尤其如此）经常是「连上了、下了一段、然后连续几十秒一个字节都不来」，
 * 30s 读超时一到就整次失败。既然每一轮的字节都落在 `.part` 里，那这一轮失败完全不该让用户
 * 手动重来——这里在内部循环重试，接着断点续，只有「连续多轮一个字节都没多下」才真正报错。
 *
 * 判断「这一轮有没有进展」而不是「失败了几次」：慢而不稳的链路每轮都能多下一点，就该一直续下去；
 * 彻底断网则几轮原地踏步后快速失败。两者用同一个计数器区分，见 [download] 里的 `failures`。
 *
 * **前台保活**：前两条解决的是「重下太贵」，解决不了「熄屏后网络被冻住 ⇒ 永远下不完」。
 * 后者必须靠前台服务（Android 从 8.0 起对后台进程的冻结非常激进），见 [DownloadForeground]。
 * 保活用 `onStart` / `onCompletion` 包住整个下载流：成功、失败、取消三条出口都会撤掉通知。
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
     * 完成后 Flow 正常关闭；出错抛异常，但**保留** `.part` 以便下次续传。
     * 取消 Flow 会中断下载，同样保留 `.part`。
     *
     * 注意：**不要**在 flow 体内用 `withContext { ... emit(...) }` 包发射——
     * Flow 不允许从另一个协程上下文发射（即使调度器相同），会抛
     * "Flow invariant is violated"。线程切换全部交给末尾的 [flowOn](Dispatchers.IO)。
     */
    override fun download(url: String, targetFile: String): Flow<DownloadProgress> {
        // 保活句柄建在 flow 之外，onStart 拉起、onCompletion 收尾（见类注释最后一段）。
        // 放在 flow 体内用 try/finally 也行，但那样「取消」这条路径要靠 finally 兜，
        // onCompletion 语义上更准确，也不会让「提前 return@flow」悄悄绕过收尾。
        val foreground = DownloadForeground()
        return flow {
            val fs = SystemFileSystem
            val target = Path(targetFile)
            val tmp = Path("$targetFile.part")
            val metaPath = Path("$targetFile.part.meta")
            // 父目录可能不存在（如首次创建模型目录）
            fs.createDirectories(target.parent ?: Path("/"), mustCreate = false)

            // ---- 换源 ⇒ 半截文件作废 ----
            // URL 不同（用户在设置页换了下载源）就不能接着写：两个不同文件的字节拼起来
            // 可能是「大小恰好对得上、内容全错」的模型，加载时才炸，极难排查。
            val staleMeta = readMeta(fs, metaPath)
            if (staleMeta != null && staleMeta.url != url) {
                runCatching { if (fs.exists(tmp)) fs.delete(tmp) }
                runCatching { if (fs.exists(metaPath)) fs.delete(metaPath) }
            }

            // 进度节流基准；每轮续传时重置到本轮起点，避免续传后第一块就被吞掉
            var lastEmitted = 0L
            /** 连续「一个字节都没多下」的失败次数；有进展就归零 */
            var failures = 0
            /** 416 只修正一次，防止「清掉重来 ⇒ 又 416 ⇒ 再清」的死循环 */
            var rangeReset = false
            /** 上次把进度推给通知的时间戳（通知按秒收敛，见 [notifyForeground]） */
            var lastNotifiedAt = 0L

            /**
             * 把进度推给前台服务。**按秒收敛**：读循环是 1MB 一报，265MB 就有 265 次，
             * 而通知栏一秒刷一次人眼已经分辨不出差别，没必要让 Binder/渲染跟着跑。
             */
            fun notifyForeground(downloaded: Long, total: Long) {
                val now = currentTimeMillis()
                if (now - lastNotifiedAt < NOTIFY_INTERVAL_MS) return
                lastNotifiedAt = now
                foreground.update(downloaded, total)
            }

            while (true) {
                val meta = readMeta(fs, metaPath)
                val knownTotal = meta?.total ?: -1L
                // 续传点一律按**磁盘上的真实字节数**算，不信内存里的计数器：
                // 读超时是异步炸出来的，最后一小块可能已写进缓冲区却没落盘，按计数会越界。
                var resumeFrom = fs.metadataOrNull(tmp)?.size ?: 0L

                // 半截文件比总长还大 ⇒ 一定坏了，从头来
                if (knownTotal > 0 && resumeFrom > knownTotal) {
                    runCatching { fs.delete(tmp) }
                    resumeFrom = fs.metadataOrNull(tmp)?.size ?: 0L
                }
                // 上次其实已经写满、只是没来得及改名（进程被杀/断电/最后一字节时超时）：直接收尾。
                // 不处理的话会一直发 `Range: bytes=<size>-`，服务器回 416 把用户卡死。
                if (knownTotal > 0 && resumeFrom == knownTotal) {
                    finish(fs, tmp, target, metaPath)
                    emit(DownloadProgress(knownTotal, knownTotal))
                    return@flow
                }
                lastEmitted = resumeFrom

                var transferred = 0L
                var expectedTotal = -1L
                try {
                    client.prepareGet(url) {
                        if (resumeFrom > 0) {
                            header(HttpHeaders.Range, "bytes=$resumeFrom-")
                            meta?.etag?.takeIf { it.isNotBlank() }?.let {
                                header(HttpHeaders.IfRange, it)
                            }
                        }
                        // 注：HuggingFace 会 302 到签名 CDN，Ktor 的重定向插件
                        // （HttpRedirect 里的 takeFromWithExecutionContext）会整体复制请求头，
                        // 所以 Range / If-Range 能跟着跳过去 —— 续传在 HF 上是真的生效的。
                    }.execute { response ->
                        val channel = response.bodyAsChannel()
                        // 206 = 服务器接受 Range（可追加）；200 = 忽略 Range 或 If-Range 判定文件已变（必须截断重写）
                        val appending = response.status.value == HttpStatusCode.PartialContent.value
                        val startAt = if (appending) resumeFrom else 0L
                        val contentLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: -1L
                        // 总长：206 从 Content-Range 尾部取（此时 Content-Length 只是本次片段长度）；200 直接是 Content-Length
                        val total = parseContentRangeTotal(response.headers[HttpHeaders.ContentRange])
                            ?: if (contentLength >= 0) startAt + contentLength else -1L
                        expectedTotal = total
                        // 拿到响应头立刻发一次进度：续传场景下进度条会直接跳到已下载比例，用户能看出「不是从头来」
                        emit(DownloadProgress(startAt, total))
                        // 通知里的总长要立刻更新：否则熄屏时用户只看得到「正在下载…」看不到还剩多少
                        lastNotifiedAt = 0L
                        notifyForeground(startAt, total)
                        // ETag 与总长立刻落盘：下一次续传要靠它们判断「是不是同一份文件」
                        writeMeta(fs, metaPath, url, response.headers[HttpHeaders.ETag], total)

                        val out = fs.sink(tmp, append = appending).buffered()
                        var downloaded = startAt
                        try {
                            while (!channel.isClosedForRead) {
                                val packet = channel.readRemaining(CHUNK)
                                while (!packet.exhausted()) {
                                    val bytes = packet.readByteArray()
                                    out.write(bytes, 0, bytes.size)
                                    downloaded += bytes.size
                                }
                                // 进度按块节流，避免每 64KB 一次 emit 刷爆重组
                                if (downloaded - lastEmitted >= NOTIFY_STEP) {
                                    lastEmitted = downloaded
                                    emit(DownloadProgress(downloaded, total))
                                    notifyForeground(downloaded, total)
                                }
                            }
                            out.flush()
                        } finally {
                            // close 会把缓冲区里剩下的几 KB 刷下去：超时中断时，这几 KB 决定
                            // 下一轮从哪个字节续。close 自身失败（连接已废）不该盖掉真正的错误。
                            runCatching { out.close() }
                        }
                        transferred = downloaded
                    }
                    // 连接被静默掐断时不一定抛异常，只会少收字节；对不上就交给下一轮续
                    //（旧实现这里直接删半截文件重下，等于把续传能力白扔了）
                    if (expectedTotal > 0 && transferred != expectedTotal) {
                        throw IncompleteTransfer("已写入 $transferred / 应为 $expectedTotal 字节")
                    }
                    finish(fs, tmp, target, metaPath)
                    emit(DownloadProgress(transferred, transferred)) // fraction = 1f，表示完成
                    return@flow
                } catch (e: Throwable) {
                    // 用户主动取消：保留 `.part`，不重试（重试会让「取消」按不动）
                    if (e is CancellationException) throw e

                    val status = (e as? ResponseException)?.response?.status
                    // 416 = 服务端认为 Range 越界。本地元数据丢了但 `.part` 其实是完整的时会这样，
                    // 清掉重来一次即可（只修一次，见 rangeReset）。
                    if (!rangeReset && status == HttpStatusCode.RequestedRangeNotSatisfiable && resumeFrom > 0) {
                        rangeReset = true
                        runCatching { fs.delete(tmp) }
                        runCatching { fs.delete(metaPath) }
                        failures = 0
                        continue
                    }

                    if (!isRetryable(e)) throw toUserError(e)

                    // 「有进展就不算失败」：这一轮多下了字节 ⇒ 断点续传有效 ⇒ 计数归零。
                    // 于是「慢而不稳，但每轮都能多下一点」的链路可以一直续下去，
                    // 而彻底断网会在 MAX_RETRIES 轮原地踏步后失败，不会假装还在下。
                    val onDisk = fs.metadataOrNull(tmp)?.size ?: 0L
                    if (onDisk > resumeFrom) failures = 0 else failures++
                    if (failures > MAX_RETRIES) throw toUserError(e)
                    delay(backoffMillis(failures))
                }
            }
        }
            // 前台服务在这里拉起/收尾：晚于 flowOn 之外，两者都在 IO 上下文里执行。
            .onStart { foreground.start(-1L) }
            .onCompletion { foreground.stop() }
            .flowOn(dispatchers.io)
    }

    /**
     * 收尾：临时文件改名为正式文件（同分区原子操作），并清掉续传信息。
     * 改名失败（如目标被占用）时 meta 留着，下次还能接着判断。
     */
    private fun finish(fs: FileSystem, tmp: Path, target: Path, metaPath: Path) {
        if (fs.exists(target)) fs.delete(target)
        fs.atomicMove(tmp, target)
        runCatching { if (fs.exists(metaPath)) fs.delete(metaPath) }
    }

    /**
     * 这个错误值不值得再试一次。
     *
     * 4xx 是「请求本身不对」（路径写错、无权限），再试一百次也一样；
     * 5xx 是「服务器此刻不行」（CDN 抖动/过载），必须重试。
     * 其余（读超时、连接重置、DNS 抖动、字节数对不上）都属网络瞬断，全部重试。
     */
    private fun isRetryable(e: Throwable): Boolean = when (e) {
        is IncompleteTransfer -> true
        is ResponseException -> e.response.status.value >= 500
        else -> true
    }

    /** 连续 [failures] 轮没进展后的等待：2s → 4s → 8s → 15s（封顶） */
    private fun backoffMillis(failures: Int): Long =
        (1000L shl failures.coerceIn(1, 4)).coerceAtMost(15_000L)

    /** 把底层异常翻译成用户能看懂、且能照着做的一句话 */
    private fun toUserError(e: Throwable): IllegalStateException {
        val status = (e as? ResponseException)?.response?.status?.value
        val msg = when {
            // HF 等仓库对「不存在的文件」返回 404，异常 message 里夹着服务器原文（如 "Entry not found"）
            status == 404 || e.message?.contains("Entry not found", ignoreCase = true) == true ->
                "模型文件不存在（HTTP 404）：下载地址里的模型文件名在服务器上找不到。" +
                    "请到设置页「模型下载地址」处换成可用的 .litertlm 地址（不是 MediaPipe 的 .task）。"

            status != null && status in 400..499 ->
                "模型下载被服务器拒绝（HTTP $status）：下载地址可能已过期或无权限。" +
                    "请到设置页「模型下载地址」换一个可用的链接。"

            e is IncompleteTransfer ->
                "模型下载中断（数据不完整：${e.message}）。已下载部分已保留，" +
                    "网络恢复后再点一次「下载模型」会从断点继续。"

            else ->
                "模型下载失败：${e.message}。已下载的部分已保留，" +
                    "网络恢复后再点一次「下载模型」会从断点接着下，不必从头再来。"
        }
        return IllegalStateException(msg, e)
    }

    /** `.part.meta` 的三行内容；[total] 为 -1 表示服务器没给总长 */
    private class ResumeMeta(val url: String, val etag: String?, val total: Long)

    /** 这一轮收了字节数不对（连接被静默掐断），可续传重试 */
    private class IncompleteTransfer(message: String) : Exception(message)

    private fun readMeta(fs: FileSystem, path: Path): ResumeMeta? {
        if (!fs.exists(path)) return null
        // 读失败（文件损坏/权限）就当成「没有续传信息」，退回从头下载，绝不因为元数据坏掉而报错
        return runCatching {
            val source = fs.source(path).buffered()
            val text = try {
                source.readByteArray().decodeToString()
            } finally {
                source.close()
            }
            val lines = text.split('\n')
            ResumeMeta(
                url = lines.getOrNull(0).orEmpty(),
                etag = lines.getOrNull(1)?.takeIf { it.isNotBlank() },
                total = lines.getOrNull(2)?.toLongOrNull() ?: -1L,
            )
        }.getOrNull()
    }

    private fun writeMeta(fs: FileSystem, path: Path, url: String, etag: String?, total: Long) {
        // 写失败不影响下载本身：最坏结果是下次退化成从头下载
        runCatching {
            val bytes = "$url\n${etag.orEmpty()}\n$total".encodeToByteArray()
            val out = fs.sink(path).buffered()
            try {
                out.write(bytes, 0, bytes.size)
                out.flush()
            } finally {
                out.close()
            }
        }
    }

    /** 从 `Content-Range: bytes 100-199/1000` 里取最后那个总数 */
    private fun parseContentRangeTotal(header: String?): Long? {
        val slash = header?.lastIndexOf('/') ?: return null
        return header.substring(slash + 1).toLongOrNull()
    }

    companion object {
        private const val CHUNK: Long = 256 * 1024
        /** 至少每 1MB 发一次进度 */
        private const val NOTIFY_STEP: Long = 1024 * 1024
        /** 通知栏刷新间隔（毫秒）：人眼分辨不出更快的差别，但系统要为此付出渲染与 Binder 成本 */
        private const val NOTIFY_INTERVAL_MS = 1000L

        /**
         * 连续多少轮「一个字节都没多下」才放弃。
         * 取 4：配合 backoff 最坏约 4×30s(超时) + 29s(退避) ≈ 2.5 分钟后失败，
         * 用户不会对着一个假装在下的进度条干等太久。
         */
        private const val MAX_RETRIES = 4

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
         *
         * 读空闲 30s 现在是**可恢复**的：超时只结束当轮尝试，[download] 的循环会带着
         * `Range` 从断点重来（见类注释）。所以这里不需要为了「更容易成功」而放宽，
         * 短一点反而能更快察觉链路已死并重启连接。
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
