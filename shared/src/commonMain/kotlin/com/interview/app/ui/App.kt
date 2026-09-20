package com.interview.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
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
import kotlin.reflect.KClass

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
            // koinInject 是 @Composable 函数，必须先在组合作用域解析，再进 factory 缓存 VM。
            //
            // **VM 必须经 viewModel(factory) 挂在根 ViewModelStoreOwner 上，不能用 remember。**
            // remember 造出来的 VM 不经过 ViewModelStore，项目里没有任何路径会调 clear()，
            // 于是 onCleared() 永不执行：CollectRoom 的观察协程、端侧模型、生成任务全都泄漏。
            // 而 MainActivity 未声明 configChanges，旋转屏幕 / 切深色模式都会重建 Activity，
            // 每重建一次就留下一个「GC 不到、且每次写库还会重查全表」的旧 VM。
            // 根部 owner 三端都现成：Android 来自 ComponentActivity（配置变更时保留、finish 时
            // clear），桌面 / iOS 由 CMP 的 ComposeContainer 提供 DefaultArchitectureComponentsOwner
            // （窗口销毁时 setLifecycleState(DESTROYED) → viewModelStore.clear()）。
            // 作用域是 Activity / 窗口级——跨 Tab 共享语义不变，但能跨配置变更存活。
            val chatRepo = koinInject<ChatRepository>()
            val settingsStore = koinInject<ChatSettingsStore>()
            val saveToBankUseCase = koinInject<SaveChatToBankUseCase>()
            val remoteEngine = koinInject<ChatEngine>(named("remote"))
            val onDeviceEngine = koinInject<ChatEngine>(named("on_device"))
            val onDeviceController = koinInject<OnDeviceModelController>()
            val downloader = koinInject<ModelDownloader>()
            // factory 的 remember key 必须覆盖它捕获的全部入参，否则依赖换了 VM 还拿着旧的
            val chatVmFactory = remember(chatRepo, settingsStore, saveToBankUseCase, remoteEngine, onDeviceEngine, onDeviceController, downloader) {
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
                        @Suppress("UNCHECKED_CAST")
                        return ChatViewModel(
                            chatRepo = chatRepo,
                            settingsStore = settingsStore,
                            saveToBankUseCase = saveToBankUseCase,
                            remoteEngine = remoteEngine,
                            onDeviceEngine = onDeviceEngine,
                            onDeviceController = onDeviceController,
                            downloader = downloader,
                        ) as T
                    }
                }
            }
            val chatVm: ChatViewModel = viewModel(factory = chatVmFactory)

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
            // 键盘打开时收起底栏，让输入栏直接贴住键盘）。
            //
            // 注意 WindowInsets.ime 在键盘弹出/收起动画期间是逐帧变化的，直接在这里读
            // 等于把整个 App()（Scaffold + 底栏 + NavHost）拉进每帧重组；用 derivedStateOf
            // 收窄成布尔量后，只在「可见 ⇄ 不可见」两个临界点各翻转一次。
            // WindowInsets.ime 的 getter 本身是 @Composable（内部读 WindowInsetsHolder.current()），
            // 非组合上下文（derivedStateOf 的 lambda）里不能调用，必须在组合作用域先取一次对象。
            // 取到的 AndroidWindowInsets 是个稳定对象，其 getBottom() 读的是内部 mutableStateOf，
            // 所以放进 derivedStateOf 后仍能被快照系统追踪，只在「可见 ⇄ 不可见」临界点翻转。
            val density = LocalDensity.current
            val imeInsets = WindowInsets.ime
            val imeVisible by remember(density, imeInsets) {
                derivedStateOf { imeInsets.getBottom(density) > 0 }
            }

            // 壳层**不负责顶部内边距**：五个页面各自都带 TopAppBar，而 TopAppBar 会自己
            // 应用一次状态栏内边距。若壳层按 Scaffold 默认值（systemBars）再算一遍，状态栏
            // 高度就被叠加两次 —— 表现为「顶栏标题上方凭空多出一条状态栏高度的空白」。
            // 所以这里剔除 Top 侧，只保留左右（横屏 / 刘海）与 Bottom。
            //
            // Bottom 必须留着：有底栏时 Scaffold 取的是底栏高度本身（其中已含导航栏内边距），
            // 无底栏的二级页（列表 / 详情）则取导航栏高度 —— 两种情况壳层都得给。
            //
            // WindowInsets.systemBars 的 getter 与下面的 WindowInsets.ime 一样是 @Composable
            // （@NonRestartableComposable），不能写进 remember 的 lambda，必须先取对象再进去。
            val systemBars = WindowInsets.systemBars
            val shellContentInsets = remember(systemBars) {
                systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            }

            Scaffold(
                contentWindowInsets = shellContentInsets,
                bottomBar = {
                    if (isTopLevel && !imeVisible) {
                        Column {
                            // 分割线 + 去掉 tonalElevation：
                            // NavigationBar 默认 tonalElevation 是 3dp，M3 会据此把
                            // surfaceTint（默认 = primary，本项目是靛蓝）混进底色 ——
                            // 底栏因此泛紫，和上方的白卡放在一起显得脏。
                            // 自己画一条 1px 分割线，层次清楚且颜色可控。
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 0.dp,
                            ) {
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
