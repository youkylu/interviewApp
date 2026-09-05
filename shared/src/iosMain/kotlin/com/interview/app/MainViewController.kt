package com.interview.app

import androidx.compose.ui.window.ComposeUIViewController
import com.interview.app.di.initKoin
import com.interview.app.ui.App

fun MainViewController() = ComposeUIViewController {
    // iOS 入口随组合可能多次执行；initKoin 幂等，重复调用只生效一次
    initKoin()
    App()
}
