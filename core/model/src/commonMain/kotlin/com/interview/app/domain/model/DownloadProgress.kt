package com.interview.app.domain.model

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
