package com.interview.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 内置扁平矢量图标（Material Design 24dp path 数据自绘），
 * 不依赖 material-icons 库（其 CMP 组版本与 compose 1.12 不匹配）。
 * 使用时通过 Image + ColorFilter.tint 着色，或 Icon(imageVector) 直接用。
 */

private fun buildIcon(name: String, pathData: String, fillType: PathFillType = PathFillType.NonZero): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = addPathNodes(pathData),
            fill = SolidColor(Color(0xFF000000)),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Miter,
            strokeLineMiter = 4f,
            pathFillType = fillType,
        )
    }.build()

/**
 * 惰性版 [buildIcon]：返回 `Lazy<ImageVector>` 供 `by` 委托。
 *
 * 图标**必须惰性构建**。`buildIcon` 里 `addPathNodes(pathData)` 要把 SVG 路径字符串
 * 解析成一棵 `PathNode` 树，而 `object AppIcons` 的初始化是全有或全无的 ——
 * 饿汉式写法的结果是：任何一处碰到 `AppIcons.X`（比如首屏顶栏取一个箭头），
 * 就一次性把 26 个图标的路径全部解析完，全压在第一帧上。
 * 这在 Android 上只是几十毫秒的冷启动成本，在 **Kotlin/Native（iOS）上没有 JIT**，
 * 代价要明显得多，而且全部发生在首帧渲染之前 —— 用户看到的就是「点开图标后白屏一下」。
 *
 * 改成 `by lazy` 后，每个图标在第一次被画出来时才构建，首屏只付它自己用到的那几个。
 * 线程安全由 `lazy` 默认的 `SYNCHRONIZED` 模式保证（图标只在主线程组合期访问，
 * 但没有理由为此选 unsafe 版本）。
 */
private fun lazyIcon(
    name: String,
    pathData: String,
    fillType: PathFillType = PathFillType.NonZero,
): Lazy<ImageVector> = lazy { buildIcon(name, pathData, fillType) }

object AppIcons {

    /** 语言切换（Material translate 图标） */
    val Translate: ImageVector by lazyIcon(
        "Translate",
        "M12.87 15.07l-2.54-2.51.03-.03c1.74-1.94 2.98-4.17 3.71-6.53H17V4h-7V2H8v2H1v2h11.17C11.5 7.92 10.44 9.75 9 11.35 8.07 10.32 7.3 9.19 6.69 8h-2c.73 1.63 1.73 3.17 2.98 4.56l-5.09 5.02L4 19l5-5 3.11 3.11.76-2.04zM18.5 10h-2L12 22h2l1.12-3h4.75L21 22h2l-4.5-12zm-2.62 7l1.62-4.33L19.12 17h-3.24z",
    )

    /** 返回箭头（AutoMirrored 效果：RTL 下需自行镜像，当前全中文场景可忽略） */
    val ArrowBack: ImageVector by lazyIcon(
        "ArrowBack",
        "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
    )

    /** 播放（实心三角形，Material play_arrow） */
    val Play: ImageVector by lazyIcon(
        "Play",
        "M8 5v14l11-7z",
    )

    /** 添加（+） */
    val Add: ImageVector by lazyIcon(
        "Add",
        "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
    )

    /** 搜索 */
    val Search: ImageVector by lazyIcon(
        "Search",
        "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
    )

    /** 左箭头（上一页） */
    val ChevronLeft: ImageVector by lazyIcon(
        "ChevronLeft",
        "M15.41 7.41 14 6l-6 6 6 6 1.41-1.41L10.83 12z",
    )

    /** 右箭头（下一页 / 列表项指示） */
    val ChevronRight: ImageVector by lazyIcon(
        "ChevronRight",
        "M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z",
    )

    /** 编辑 */
    val Edit: ImageVector by lazyIcon(
        "Edit",
        "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34a.9959.9959 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
    )

    /** 删除 */
    val Delete: ImageVector by lazyIcon(
        "Delete",
        "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
    )

    /** 保存（对勾） */
    val Check: ImageVector by lazyIcon(
        "Check",
        "M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z",
    )

    /** 关闭 */
    val Close: ImageVector by lazyIcon(
        "Close",
        "M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z",
    )

    /** 恢复 / 刷新 */
    val Refresh: ImageVector by lazyIcon(
        "Refresh",
        "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z",
    )

    /** 前端：代码（</>) */
    val Code: ImageVector by lazyIcon(
        "Code",
        "M9.4 16.6 4.8 12l4.6-4.6L8 6l-6 6 6 6 1.4-1.4zm5.2 0 4.6-4.6-4.6-4.6L16 6l6 6-6 6-1.4-1.4z",
    )

    /** Android 机器人 */
    val AndroidRobot: ImageVector by lazyIcon(
        "AndroidRobot",
        "M6 18c0 .55.45 1 1 1h1v3.5c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5V19h2v3.5c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5V19h1c.55 0 1-.45 1-1V8H6v10zM3.5 8C2.67 8 2 8.67 2 9.5v7c0 .83.67 1.5 1.5 1.5S5 17.33 5 16.5v-7C5 8.67 4.33 8 3.5 8zm17 0c-.83 0-1.5.67-1.5 1.5v7c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5v-7c0-.83-.67-1.5-1.5-1.5zm-4.97-5.84 1.3-1.3c.2-.2.2-.51 0-.71-.2-.2-.51-.2-.71 0l-1.48 1.48C13.85 1.23 12.95 1 12 1c-.96 0-1.86.23-2.66.63L7.85.15c-.2-.2-.51-.2-.71 0-.2.2-.2.51 0 .71l1.31 1.31C6.97 3.26 6 5.01 6 7h12c0-1.99-.97-3.75-2.47-4.84zM10 5H9V4h1v1zm5 0h-1V4h1v1z",
    )

    /** iOS：手机 */
    val Smartphone: ImageVector by lazyIcon(
        "Smartphone",
        "M17 1.01 7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 19H7V5h10v14z",
    )

    /** 鸿蒙：芯片（分布式/万物互联意象） */
    val Chip: ImageVector by lazyIcon(
        "Chip",
        "M15 9H9v6h6V9zm-2 4h-2v-2h2v2zm8-2V9h-2V7c0-1.1-.9-2-2-2h-2V3h-2v2h-2V3H9v2H7c-1.1 0-2 .9-2 2v2H3v2h2v2H3v2h2v2c0 1.1.9 2 2 2h2v2h2v-2h2v2h2v-2h2c1.1 0 2-.9 2-2v-2h2v-2h-2v-2h2zm-4 6H7V7h10v10z",
    )

    /** 系统设计：枢纽（device hub） */
    val Hub: ImageVector by lazyIcon(
        "Hub",
        "M17 16l-4-4V8.82C14.16 8.4 15 7.3 15 6c0-1.66-1.34-3-3-3S9 4.34 9 6c0 1.3.84 2.4 2 2.82V12l-4 4H3v5h5v-3.05l4-4.2 4 4.2V21h5v-5h-4z",
    )

    /**
     * Git：分支图（左侧一条主线上的两个节点 + 右侧分叉出的一个节点）。
     * 自绘而非取 Material 的 account_tree —— 保证几何可控：
     * 三个圆用两段半圆弧拼成（起点终点相距 2r，正好各画半个），
     * 连接线用矩形。所有子路径都按顺时针绘制，NonZero 填充下自然求并集。
     */
    val GitBranch: ImageVector by lazyIcon(
        "GitBranch",
        "M6 2.5A2.5 2.5 0 0 1 6 7.5A2.5 2.5 0 0 1 6 2.5Z" +
            "M6 16.5A2.5 2.5 0 0 1 6 21.5A2.5 2.5 0 0 1 6 16.5Z" +
            "M18 3.5A2.5 2.5 0 0 1 18 8.5A2.5 2.5 0 0 1 18 3.5Z" +
            "M5.1 5H6.9V19H5.1Z" +
            "M6 8.3H18V9.7H6Z",
    )

    /** 空状态：无内容 */
    val Inbox: ImageVector by lazyIcon(
        "Inbox",
        "M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H5v-3h3.56c.69 1.19 1.97 2 3.44 2s2.75-.81 3.44-2H19v3zm0-5h-4.69l-.3.5c-.34.59-.98 1-1.71 1s-1.36-.41-1.71-1l-.3-.5H5V5h14v9z",
        PathFillType.EvenOdd,
    )

    /** 对话：聊天气泡 */
    val Chat: ImageVector by lazyIcon(
        "Chat",
        "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z",
    )

    /** 设置：齿轮 */
    val Settings: ImageVector by lazyIcon(
        "Settings",
        "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z",
    )

    /** 发送 */
    val Send: ImageVector by lazyIcon(
        "Send",
        "M2.01 21 23 12 2.01 3 2 10l15 2-15 2z",
    )

    /** 停止（方块） */
    val Stop: ImageVector by lazyIcon(
        "Stop",
        "M6 6h12v12H6z",
    )

    /** 远程大模型：云 */
    val Cloud: ImageVector by lazyIcon(
        "Cloud",
        "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96z",
    )

    /** 下载 */
    val Download: ImageVector by lazyIcon(
        "Download",
        "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z",
    )

    /** 麦克风（语音输入） */
    val Mic: ImageVector by lazyIcon(
        "Mic",
        "M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z",
    )
}
