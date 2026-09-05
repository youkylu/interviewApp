package com.interview.app.domain.model

/**
 * 语音输入的中间状态（模型下载等准备工作），UI 据此显示提示文案。
 */
sealed interface VoiceStatus {
    /** 正在检查/准备离线识别模型 */
    data object Preparing : VoiceStatus

    /** 正在下载离线识别模型 */
    data class DownloadingModel(val bytesDownloaded: Long, val totalBytes: Long) : VoiceStatus
}
