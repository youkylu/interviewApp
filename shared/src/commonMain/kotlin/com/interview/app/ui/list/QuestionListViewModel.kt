package com.interview.app.ui.list

import com.interview.app.data.QuestionRepository
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import com.interview.app.i18n.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 列表页状态持有者（跨平台，无 Android ViewModel 依赖）。
 *
 * 分页方式：**滚动加载（无限滚动 / 增量分页）**，而不是传统页码分页。
 * 已加载数据累积在 [_items] 中，滚到接近底部时调用 [loadMore] 追加下一页；
 * [endReached] 为 true 表示没有更多数据（本页返回条数小于 pageSize）。
 *
 * 搜索做 300ms 防抖；关键字变化会清空列表并重新从第一页加载。
 *
 * 语言：按 [language] 过滤题目；若该分类还没有这一语言的题库
 * （英文题库分批上线的过渡期），自动回退到另一种语言，并通过
 * [usingFallback] 告知 UI 显示提示，而不是给用户一个空列表。
 */
class QuestionListViewModel(
    private val repo: QuestionRepository,
    private val category: Category,
    private val language: AppLanguage,
) {
    /** 每次加载的条数 */
    val pageSize = 20

    private val scope = CoroutineScope(SupervisorJob())

    private val _keywordInput = MutableStateFlow("")
    val keywordInput: StateFlow<String> get() = _keywordInput

    private val _items = MutableStateFlow<List<Question>>(emptyList())
    val items: StateFlow<List<Question>> get() = _items.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> get() = _isLoading.asStateFlow()

    private val _endReached = MutableStateFlow(false)
    val endReached: StateFlow<Boolean> get() = _endReached.asStateFlow()

    /** 实际用于查询的语言（可能与 [language] 不同，见类注释） */
    private var lang: String = language.code

    private val _usingFallback = MutableStateFlow(false)
    val usingFallback: StateFlow<Boolean> get() = _usingFallback.asStateFlow()

    /** 已加载到的偏移量（= 已加载条数） */
    private var offset = 0
    private var loadJob: Job? = null
    private var debounceJob: Job? = null

    init {
        scope.launch {
            lang = repo.resolveLang(category, language.code)
            _usingFallback.value = lang != language.code
            reload()
        }
    }

    fun setKeyword(input: String) {
        _keywordInput.value = input
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(300)
            reload()
        }
    }

    /** 关键字变化后重新加载（清空已有数据） */
    private fun reload() {
        loadJob?.cancel()
        offset = 0
        _items.value = emptyList()
        _endReached.value = false
        _isLoading.value = false
        loadMore()
    }

    /** 追加下一页；已在加载中或已到底时直接返回，避免重复触发 */
    fun loadMore() {
        if (_isLoading.value || _endReached.value) return
        _isLoading.value = true
        loadJob = scope.launch {
            val chunk = repo.observeChunk(category, _keywordInput.value, lang, pageSize, offset)
                .first() // 取当前快照，避免数据变更导致重复追加
            _items.value = _items.value + chunk
            offset += chunk.size
            if (chunk.size < pageSize) _endReached.value = true
            _isLoading.value = false
        }
    }
}
