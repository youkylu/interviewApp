package com.interview.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.interview.app.data.seedIfNeeded
import com.interview.app.domain.repository.ChatEngine
import com.interview.app.domain.repository.ChatRepository
import com.interview.app.domain.repository.ChatSettingsStore
import com.interview.app.domain.repository.ModelDownloader
import com.interview.app.domain.repository.OnDeviceModelController
import com.interview.app.domain.usecase.SaveChatToBankUseCase
import com.interview.app.i18n.LocalStrings
import com.interview.app.i18n.ProvideStrings
import com.interview.app.ui.chat.ChatViewModel
import com.interview.app.ui.components.AppIcons
import com.interview.app.ui.navigation.ChatRoute
import com.interview.app.ui.navigation.QuestionHomeRoute
import com.interview.app.ui.navigation.SettingsRoute
import com.interview.app.ui.navigation.chatGraph
import com.interview.app.ui.navigation.questionGraph
import com.interview.app.ui.theme.InterviewTheme
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

/**
 * 应用壳：只做三件事——装配 DI、摆好底部 Tab、把各 feature 的导航图拼进 NavHost。
 *
 * 路由定义与页面跳转关系都在各 feature 自己的 `ui/navigation/` 下的 Nav 文件里，
 * 本模块对它们的了解仅限于「三个 Tab 根路由的名字」（用于底栏选中态判定），
 * 不知道任何二级路由，也不认识任何路由参数。
 */

@Composable
fun App() {
    InterviewTheme {
        // 语言选择 + 文案下发；切换语言会触发所有读取 LocalStrings 的 Composable 重组
        ProvideStrings { _, _, onChangeLanguage ->
            val nav = rememberNavController()
            val s = LocalStrings.current

            // 对话页 / 设置页共享同一个 ChatViewModel（端侧模型加载状态跨页一致）。
            // 依赖全部以接口形式从 Koin 解析（引擎用 named 限定远程/端侧）；
            // koinInject 是 @Composable 函数，必须先在组合作用域解析，再进 remember 缓存 VM。
            // VM 本身仍用根部 remember——跨 Tab 共享语义由它保证
            val chatRepo = koinInject<ChatRepository>()
            val settingsStore = koinInject<ChatSettingsStore>()
            val saveToBankUseCase = koinInject<SaveChatToBankUseCase>()
            val remoteEngine = koinInject<ChatEngine>(named("remote"))
            val onDeviceEngine = koinInject<ChatEngine>(named("on_device"))
            val onDeviceController = koinInject<OnDeviceModelController>()
            val downloader = koinInject<ModelDownloader>()
            val chatVm = remember(chatRepo, settingsStore, saveToBankUseCase, remoteEngine, onDeviceEngine, onDeviceController, downloader) {
                ChatViewModel(
                    chatRepo = chatRepo,
                    settingsStore = settingsStore,
                    saveToBankUseCase = saveToBankUseCase,
                    remoteEngine = remoteEngine,
                    onDeviceEngine = onDeviceEngine,
                    onDeviceController = onDeviceController,
                    downloader = downloader,
                )
            }

            // 启动时导入内置题库（中英文都会导入；已有数据则增量补录新题）
            LaunchedEffect(Unit) {
                seedIfNeeded()
            }

            val backStackEntry by nav.currentBackStackEntryAsState()
            val destination = backStackEntry?.destination

            // 底栏选中态与显隐：用 hasRoute 做类型安全判断（不依赖 route 字符串的生成格式）
            val isTopLevel =
                destination?.hasRoute<QuestionHomeRoute>() == true ||
                    destination?.hasRoute<ChatRoute>() == true ||
                    destination?.hasRoute<SettingsRoute>() == true

            // 键盘弹出时隐藏底栏：material3 的 NavigationBar 自带 IME 内边距会顶到键盘上方，
            // 再叠加 ChatScreen 自己的 imePadding 会产生一大段空白（聊天 App 的标准做法是
            // 键盘打开时收起底栏，让输入栏直接贴住键盘）
            val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

            Scaffold(
                bottomBar = {
                    if (isTopLevel && !imeVisible) {
                        NavigationBar {
                            NavigationBarItem(
                                selected = destination?.hasRoute<QuestionHomeRoute>() == true,
                                onClick = { navigateTab(nav, QuestionHomeRoute) },
                                icon = { Icon(AppIcons.Code, contentDescription = s.tabBank) },
                                label = { Text(s.tabBank) },
                            )
                            NavigationBarItem(
                                selected = destination?.hasRoute<ChatRoute>() == true,
                                onClick = { navigateTab(nav, ChatRoute) },
                                icon = { Icon(AppIcons.Chat, contentDescription = s.tabChat) },
                                label = { Text(s.tabChat) },
                            )
                            NavigationBarItem(
                                selected = destination?.hasRoute<SettingsRoute>() == true,
                                onClick = { navigateTab(nav, SettingsRoute) },
                                icon = { Icon(AppIcons.Settings, contentDescription = s.tabSettings) },
                                label = { Text(s.tabSettings) },
                            )
                        }
                    }
                },
            ) { padding ->
                NavHost(
                    navController = nav,
                    startDestination = QuestionHomeRoute,
                    modifier = Modifier.padding(padding),
                ) {
                    // 各 feature 自带导航图：新增页面不必再改本文件
                    questionGraph(nav, onChangeLanguage)
                    chatGraph(chatVm)
                }
            }
        }
    }
}

/** Tab 切换：保存各 Tab 自己的返回栈（saveState/restoreState），不重复压栈 */
private fun navigateTab(nav: NavHostController, route: Any) {
    nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
