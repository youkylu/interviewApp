package com.interview.app.ui.list

import com.interview.app.data.QuestionRepository
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * 列表页状态持有者（跨平台，无 Android ViewModel 依赖）。
 * 搜索做 300ms 防抖；搜索变更会把页码重置为 0。
 */
class QuestionListViewModel(
    private val repo: QuestionRepository,
    private val category: Category,
) {
    val pageSize = 10

    private val _keywordInput = MutableStateFlow("")
    val keywordInput: StateFlow<String> get() = _keywordInput

    private val _page = MutableStateFlow(0)
    val page: StateFlow<Int> get() = _page

    private val effectiveKeyword: Flow<String> = _keywordInput.debounce(300)

    val questions: Flow<List<Question>> = combine(effectiveKeyword, _page) { kw, p -> kw to p }
        .flatMapLatest { (kw, p) -> repo.observePage(category, kw, p, pageSize) }

    val totalPages: Flow<Int> = effectiveKeyword.flatMapLatest { kw ->
        repo.observeCount(category, kw).map { count -> maxOf(1, (count + pageSize - 1) / pageSize) }
    }

    fun setKeyword(input: String) {
        _page.value = 0
        _keywordInput.value = input
    }

    fun gotoPage(target: Int) {
        if (target >= 0) _page.value = target
    }
}
