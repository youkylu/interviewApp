package com.interview.app.ui.list

import com.interview.app.core.mvi.MviViewModel
import com.interview.app.core.mvi.NoEffect
import com.interview.app.core.mvi.UiIntent
import com.interview.app.core.mvi.UiState
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import com.interview.app.domain.repository.QuestionRepository
import com.interview.app.i18n.AppLanguage
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 列表页状态（唯一状态源，UI = f(State)）。
 */
data class QuestionListUiState(
    /** 已加载条目（增量分页累积） */
    val items: List<Question> = emptyList(),
    /** 搜索框输入（未防抖的即时值） */
    val keywordInput: String = "",
    val isLoading: Boolean = false,
    /** 没有更多数据（本页返回条数小于 pageSize） */
    val endReached: Boolean = false,
    /** 英文题库未覆盖该分类、回退显示另一种语言时为 true */
    val usingFallback: Boolean = false,
) : UiState

/** 列表页意图 */
sealed interface QuestionListIntent : UiIntent {
    /** 输入搜索关键字（内部做 300ms 防抖） */
    data class SetKeyword(val text: String) : QuestionListIntent

    /** 滚动加载下一页 */
    data object LoadMore : QuestionListIntent
}

/**
 * 题目列表页的 MVI 状态机。
 *
 * 分页方式：**滚动加载（无限滚动 / 增量分页）**——已加载数据累积在 [QuestionListUiState.items]，
 * 滚到接近底部时派发 [QuestionListIntent.LoadMore] 追加下一页。
 * 搜索做 300ms 防抖；关键字变化会清空列表并重新从第一页加载。
 */
class QuestionListViewModel(
    private val repo: QuestionRepository,
    private val category: Category,
    language: AppLanguage,
) : MviViewModel<QuestionListUiState, QuestionListIntent, NoEffect>(QuestionListUiState()) {

    /** 每次加载的条数 */
    val pageSize = 20

    /** 实际用于查询的语言（可能与传入语言不同，见 usingFallback） */
    private var lang: String = language.code

    /** 已加载到的偏移量（= 已加载条数） */
    private var offset = 0
    private var loadJob: Job? = null
    private var debounceJob: Job? = null

    init {
        viewModelScope.launch {
            lang = repo.resolveLang(category, language.code)
            setState { copy(usingFallback = lang != language.code) }
            reload()
        }
    }

    override suspend fun handleIntent(intent: QuestionListIntent) {
        when (intent) {
            is QuestionListIntent.SetKeyword -> setKeyword(intent.text)
            QuestionListIntent.LoadMore -> loadMore()
        }
    }

    private fun setKeyword(input: String) {
        setState { copy(keywordInput = input) }
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch {
            delay(300)
            reload()
        }
    }

    /** 关键字变化后重新加载（清空已有数据） */
    private fun reload() {
        loadJob?.cancel()
        offset = 0
        setState { copy(items = emptyList(), endReached = false, isLoading = false) }
        loadMore()
    }

    /** 追加下一页；已在加载中或已到底时直接返回，避免重复触发 */
    private fun loadMore() {
        val s = currentState
        if (s.isLoading || s.endReached) return
        setState { copy(isLoading = true) }
        loadJob = viewModelScope.launch {
            val chunk = repo.observeChunk(category, currentState.keywordInput, lang, pageSize, offset)
                .first() // 取当前快照，避免数据变更导致重复追加
            offset += chunk.size
            setState {
                copy(
                    items = items + chunk,
                    isLoading = false,
                    endReached = chunk.size < pageSize,
                )
            }
        }
    }
}
