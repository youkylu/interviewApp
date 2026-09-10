package com.interview.app.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.interview.app.ui.chat.ChatScreen
import com.interview.app.ui.chat.ChatViewModel
import com.interview.app.ui.settings.SettingsScreen
import kotlinx.serialization.Serializable

// ---------- 路由：对话 feature 自己的对外契约 ----------

/** 底部 Tab：AI 对话。 */
@Serializable
object ChatRoute

/** 底部 Tab：设置。 */
@Serializable
object SettingsRoute

/**
 * 把对话 feature 的页面挂到当前 NavGraph 上。
 *
 * 对话页与设置页共用同一个 [ChatViewModel]（端侧模型的加载状态要跨 Tab 一致），
 * 所以实例由壳创建后传入，本图不负责它的生命周期。
 * 两个页面之间没有跳转关系，因此不需要 NavHostController。
 */
fun NavGraphBuilder.chatGraph(vm: ChatViewModel) {
    composable<ChatRoute> { ChatScreen(vm = vm) }
    composable<SettingsRoute> { SettingsScreen(vm = vm) }
}
