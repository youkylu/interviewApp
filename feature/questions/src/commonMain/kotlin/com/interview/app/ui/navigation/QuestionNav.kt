package com.interview.app.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.interview.app.domain.Category
import com.interview.app.i18n.AppLanguage
import com.interview.app.ui.detail.QuestionDetailScreen
import com.interview.app.ui.home.HomeScreen
import com.interview.app.ui.list.QuestionListScreen
import kotlinx.serialization.Serializable

// ---------- 路由：题库 feature 自己的对外契约 ----------

/** 题库 Tab 的根页面（分类首页）。 */
@Serializable
object QuestionHomeRoute

/** 某个分类下的题目列表。 */
@Serializable
data class QuestionListRoute(val categoryId: String)

/** 查看已有题目。 */
@Serializable
data class QuestionDetailRoute(val questionId: Long)

/**
 * 新建题目：新题还没落库，所以没有 questionId，只有它归属的 [categoryId]。
 * 与 [QuestionDetailRoute] 分开定义，就不用靠「负 id」这类魔法值区分两种意图。
 */
@Serializable
data class QuestionCreateRoute(val categoryId: String)

/** 未落库新题的哨兵 id，由 QuestionDetailViewModel 识别（questionId < 0 即新建）。 */
private const val NEW_QUESTION_ID = -1L

/**
 * 把题库 feature 的所有页面挂到 [nav] 上。
 *
 * 页面之间的跳转关系（首页→列表→详情/新建）由本模块自己描述，
 * 壳模块只调这一行，既不知道有哪些路由，也不认识任何路由参数。
 */
fun NavGraphBuilder.questionGraph(
    nav: NavHostController,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    composable<QuestionHomeRoute> {
        HomeScreen(
            onCategoryClick = { category -> nav.navigate(QuestionListRoute(category.id)) },
            onLanguageChange = onLanguageChange,
        )
    }

    composable<QuestionListRoute> { entry ->
        val route = entry.toRoute<QuestionListRoute>()
        QuestionListScreen(
            category = Category.fromId(route.categoryId),
            onBack = { nav.popBackStack() },
            onQuestionClick = { id -> nav.navigate(QuestionDetailRoute(id)) },
            onAddClick = { nav.navigate(QuestionCreateRoute(route.categoryId)) },
        )
    }

    composable<QuestionDetailRoute> { entry ->
        val route = entry.toRoute<QuestionDetailRoute>()
        QuestionDetailScreen(
            questionId = route.questionId,
            category = Category.fromId(""),
            onBack = { nav.popBackStack() },
        )
    }

    composable<QuestionCreateRoute> { entry ->
        val route = entry.toRoute<QuestionCreateRoute>()
        QuestionDetailScreen(
            questionId = NEW_QUESTION_ID,
            category = Category.fromId(route.categoryId),
            onBack = { nav.popBackStack() },
        )
    }
}
