package com.interview.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.interview.app.data.seedIfEmpty
import com.interview.app.di.AppContainer
import com.interview.app.domain.Category
import com.interview.app.ui.detail.QuestionDetailScreen
import com.interview.app.ui.home.HomeScreen
import com.interview.app.ui.list.QuestionListScreen
import com.interview.app.ui.theme.InterviewTheme
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
data class ListRoute(val categoryId: String)

@Serializable
data class DetailRoute(val questionId: Long, val categoryId: String = "")

@Composable
fun App() {
    InterviewTheme {
        val nav = rememberNavController()

        // 首启动导入内置题库（仅空库时执行）
        LaunchedEffect(Unit) {
            AppContainer.init()
            seedIfEmpty()
        }

        NavHost(navController = nav, startDestination = HomeRoute) {
            composable<HomeRoute> {
                HomeScreen(
                    onCategoryClick = { category -> nav.navigate(ListRoute(category.id)) },
                )
            }
            composable<ListRoute> { entry: NavBackStackEntry ->
                val route = entry.toRoute<ListRoute>()
                QuestionListScreen(
                    category = Category.fromId(route.categoryId),
                    onBack = { nav.popBackStack() },
                    onQuestionClick = { id -> nav.navigate(DetailRoute(id)) },
                    onAddClick = { nav.navigate(DetailRoute(-1L, route.categoryId)) },
                )
            }
            composable<DetailRoute> { entry: NavBackStackEntry ->
                val route = entry.toRoute<DetailRoute>()
                val category = if (route.questionId < 0) Category.fromId(route.categoryId) else Category.fromId("")
                QuestionDetailScreen(
                    questionId = route.questionId,
                    category = category,
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
