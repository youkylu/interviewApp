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
    /**
     * 加载中。**初值必须是 true，不能图省事给 false。**
     *
     * VM 的 init 里第一件事是 `resolveLang`（一次 Room 查询），它在首帧渲染之前就挂起了：
     * `viewModel()` 在组合期构造 VM → init 的协程跑到 `resolveLang` 让出线程 → 组合继续往下走
     * 拿到**初始状态**渲染首帧。此时若 isLoading 为 false，`items 空 + 未加载` 会命中
     * [QuestionListScreen] 里的空状态分支，先画出「没有匹配的题目」和空收件箱图标，
     * 等 DB 查询回来才切成转圈 —— 每开一个分类都闪一下，慢设备上更明显。
     *
     * 置为 true 后首帧直接是转圈，全程不再出现「空」的中间态：
     * `reload()` 里 `items = emptyList()` 与随后的 `isLoading = true` 处在同一段**不挂起**的
     * 同步代码里，而 collector 的恢复必然是一次派发（StateFlow 本身也是合并的），
     * 所以 UI 观察不到中间那个 false。
     */
    val isLoading: Boolean = true,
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

    /**
     * 原地刷新已加载的页（保持滚动位置）。
     * 从详情页返回时派发：详情页可能改了标题 / 删了条目，列表要跟上，
     * 但不能像 [reload] 那样清空 items（那会让滚动位置丢失）。
     */
    data object Refresh : QuestionListIntent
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
            QuestionListIntent.Refresh -> refresh()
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

    /**
     * 重新拉取「已加载的那部分」数据并整体替换——条目数不变则 LazyColumn 的
     * 滚动位置不受影响。请求条数取已加载条数 [offset]，所以返回值比它少即代表到底。
     */
    private fun refresh() {
        val loaded = offset
        if (loaded == 0 || currentState.isLoading) return // 首屏还没数据 / 正在加载，交给 reload、loadMore
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val chunk = repo.observeChunk(category, currentState.keywordInput, lang, loaded, 0)
                .first()
            offset = chunk.size
            setState {
                copy(
                    items = chunk,
                    isLoading = false,
                    endReached = chunk.size < loaded,
                )
            }
        }
    }
}
