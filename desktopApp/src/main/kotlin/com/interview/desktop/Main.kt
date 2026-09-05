package com.interview.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.interview.app.di.initKoin
import com.interview.app.ui.App
import java.awt.Dimension

fun main() = application {
    // 启动 Koin 依赖注入容器（在任何 UI 组合之前）
    initKoin()
    Window(
        onCloseRequest = ::exitApplication,
        title = "面试题库",
    ) {
        window.minimumSize = Dimension(360, 640)
        App()
    }
}
