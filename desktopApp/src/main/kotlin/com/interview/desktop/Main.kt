package com.interview.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.interview.app.di.AppContainer
import com.interview.app.ui.App
import java.awt.Dimension

fun main() = application {
    AppContainer.init()
    Window(
        onCloseRequest = ::exitApplication,
        title = "面试题库",
    ) {
        window.minimumSize = Dimension(360, 640)
        App()
    }
}
