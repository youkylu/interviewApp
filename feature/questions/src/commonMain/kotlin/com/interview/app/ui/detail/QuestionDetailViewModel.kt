package com.interview.app.ui.detail

import com.interview.app.core.mvi.MviViewModel
import com.interview.app.core.mvi.UiEffect
import com.interview.app.core.mvi.UiIntent
import com.interview.app.core.mvi.UiState
import com.interview.app.core.platform.currentTimeMillis
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import com.interview.app.domain.repository.ChatSettingsStore
import com.interview.app.domain.repository.QuestionRepository
import com.interview.app.domain.repository.TtsEngineFactory
import com.interview.app.domain.repository.TtsState
import com.interview.app.domain.usecase.DeleteQuestionUseCase
import com.interview.app.domain.usecase.SaveQuestionUseCase
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * 详情页状态。
 *
 * [base] 是数据库里打开的那一行；[counterpart] 是 pairKey 配对的另一种语言版本；
 * [viewLang] 非 null 且不同于 base.lang 时，页面展示 counterpart（中英对照切换）。
 * [draft] 是编辑模式的草稿，只在编辑态被 [QuestionDetailIntent.UpdateDraft] 修改。
 */
data class QuestionDetailUiState(
    val isNew: Boolean = false,
    val base: Question? = null,
    val counterpart: Question? = null,
    val viewLang: String? = null,
    val isEditing: Boolean = false,
    val draft: Question? = null,
    /** TTS 播放状态（仅查看态的顶栏播放按钮消费） */
    val ttsState: TtsState = TtsState.Idle,
) : UiState {

    /** 当前实际展示的题目（查看语言切换后的结果） */
    val shown: Question?
        get() = if (viewLang != null && viewLang != base?.lang) (counterpart ?: base) else base

    /** 是否显示「中文 | English」对照切换（编辑模式不显示，避免草稿被切走） */
    val canSwitchLanguage: Boolean
        get() = !isEditing && !isNew && counterpart != null

    /** 顶栏是否显示播放按钮：查看态且引擎可用 */
    val canPlay: Boolean
        get() = !isEditing && !isNew

    /** 是否正在播放/准备中（按钮显示为停止） */
    val isTtsBusy: Boolean
        get() = ttsState is TtsState.Speaking ||
            ttsState is TtsState.Preparing ||
            ttsState is TtsState.Downloading
}

/** 详情页意图 */
sealed interface QuestionDetailIntent : UiIntent {
    /** 进入编辑模式（草稿取当前展示内容） */
    data object StartEdit : QuestionDetailIntent

    /** 编辑草稿；null 字段表示不修改 */
    data class UpdateDraft(
        val title: String? = null,
        val summary: String? = null,
        val content: String? = null,
        val answer: String? = null,
    ) : QuestionDetailIntent

    /** 保存草稿（新建走 insert，编辑走 update） */
    data object Save : QuestionDetailIntent

    /** 确认删除（删除成功后发 [QuestionDetailEffect.Deleted]） */
    data object ConfirmDelete : QuestionDetailIntent

    /** 切换查看语言（zh / en） */
    data class SwitchLanguage(val lang: String) : QuestionDetailIntent

    /** 播放/停止切换：空闲→整题连播；播放中→停止 */
    data object TogglePlayback : QuestionDetailIntent

    /** 停止朗读（进编辑模式等场景被动触发） */
    data object StopPlayback : QuestionDetailIntent

    /** 关掉朗读失败提示：把状态机从 Error 拉回 Idle */
    data object DismissTtsError : QuestionDetailIntent
}

/** 详情页一次性副作用 */
sealed interface QuestionDetailEffect : UiEffect {
    /** 题目已删除，页面应返回上一页 */
    data object Deleted : QuestionDetailEffect
}

/**
 * 题目详情页的 MVI 状态机：数据库观察、编辑草稿、保存 / 删除、TTS 朗读全部收敛在此，
 * Screen 只负责把 State 渲染出来、把用户动作 dispatch 进来。
 */
class QuestionDetailViewModel(
    private val repo: QuestionRepository,
    private val saveQuestion: SaveQuestionUseCase,
    private val deleteQuestion: DeleteQuestionUseCase,
    private val ttsFactory: TtsEngineFactory,
    private val settingsStore: ChatSettingsStore,
    questionId: Long,
    category: Category,
) : MviViewModel<QuestionDetailUiState, QuestionDetailIntent, QuestionDetailEffect>(
    initialState = QuestionDetailUiState(
        isNew = questionId < 0L,
        isEditing = questionId < 0L, // 新建题直接进编辑模式
    ),
) {

    /** 页面级 TTS 引擎：进页面创建，onCleared 释放 */
    private val tts = ttsFactory.create()

    init {
        if (questionId < 0L) {
            // 新建：空壳题目（id 由数据库生成）
            setState { copy(base = Question.empty(category), draft = Question.empty(category)) }
        } else {
            viewModelScope.launch {
                repo.observe(questionId).collect { base ->
                    setState {
                        copy(
                            base = base,
                            // 非编辑态跟随数据库；编辑态保护用户草稿
                            draft = if (!isEditing) base else draft,
                        )
                    }
                }
            }
            viewModelScope.launch {
                observeCounterpart(questionId).collect { counterpart ->
                    setState { copy(counterpart = counterpart) }
                }
            }
        }
        // TTS 状态机：引擎回调线程 → StateFlow → 主线程 setState。
        // 下载进度每 1MB 上报一次，167MB 就是上百次 setState，而详情页带 Markdown
        // 渲染，全量重组会掉帧——这里按「百分比变化 + 最小间隔」双重条件收敛
        viewModelScope.launch {
            tts.state.throttleDownloading().collect { s -> setState { copy(ttsState = s) } }
        }
    }

    /** 中英对照流：按 base 的 pairKey / lang 联动切换查询 */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeCounterpart(questionId: Long): Flow<Question?> =
        repo.observe(questionId).flatMapLatest { base ->
            val pairKey = base?.pairKey.orEmpty()
            val otherLang = when (base?.lang) {
                "zh" -> "en"
                "en" -> "zh"
                else -> null // 自建题（lang=''）没有配对
            }
            if (pairKey.isNotBlank() && otherLang != null) {
                repo.observeByPairKey(pairKey, otherLang)
            } else {
                flowOf(null)
            }
        }

    override suspend fun handleIntent(intent: QuestionDetailIntent) {
        when (intent) {
            QuestionDetailIntent.StartEdit -> {
                tts.stop() // 编辑模式无播放按钮，朗读先停
                setState { copy(isEditing = true, draft = shown ?: base) }
            }

            is QuestionDetailIntent.UpdateDraft -> setState {
                val d = draft ?: return@setState this
                copy(
                    draft = d.copy(
                        title = intent.title ?: d.title,
                        summary = intent.summary ?: d.summary,
                        content = intent.content ?: d.content,
                        answer = intent.answer ?: d.answer,
                    ),
                )
            }

            QuestionDetailIntent.Save -> {
                val d = currentState.draft ?: return
                val wasNew = currentState.isNew
                saveQuestion(d)
                setState {
                    copy(
                        isEditing = false,
                        draft = d,
                        // 新建保存后把它当作 base 展示（id 已生成）
                        base = if (wasNew) d else base,
                        isNew = false,
                    )
                }
            }

            QuestionDetailIntent.ConfirmDelete -> {
                val base = currentState.base ?: return
                deleteQuestion(base)
                sendEffect(QuestionDetailEffect.Deleted)
            }

            is QuestionDetailIntent.SwitchLanguage -> {
                // 切语言：朗读内容跟着展示版本走，先停掉再切
                tts.stop()
                setState { copy(viewLang = intent.lang) }
            }

            QuestionDetailIntent.TogglePlayback -> {
                if (currentState.isTtsBusy) {
                    tts.stop()
                } else {
                    val question = currentState.shown ?: return
                    val segments = question.toSpeechSegments()
                    if (segments.isEmpty()) return
                    tts.speak(segments, settingsStore.load().ttsSpeed)
                }
            }

            QuestionDetailIntent.StopPlayback -> tts.stop()

            QuestionDetailIntent.DismissTtsError -> setState { copy(ttsState = TtsState.Idle) }
        }
    }

    override fun onCleared() {
        tts.shutdown() // 页面销毁释放引擎（停止下载 / 合成 / 发声）
        super.onCleared()
    }
}

/**
 * 下载进度节流：只收敛 [TtsState.Downloading]，其余状态立即下发。
 *
 * 双条件——百分比整数必须变化（避免同一个 1% 内重复刷新），且距上次下发
 * 至少 [periodMs]（避免快网下几十毫秒一次重组）。下载结束/切阶段时重置，
 * 保证「100% → Preparing → Speaking」这类终态不会被节流吞掉。
 */
private fun Flow<TtsState>.throttleDownloading(periodMs: Long = 200L): Flow<TtsState> = flow {
    var lastEmitAt = 0L
    var lastPercent = -1
    collect { state ->
        if (state !is TtsState.Downloading) {
            lastEmitAt = 0L
            lastPercent = -1
            emit(state)
            return@collect
        }
        val percent = (state.fraction * 100).toInt().coerceIn(0, 100)
        val now = currentTimeMillis()
        if (percent != lastPercent && now - lastEmitAt >= periodMs) {
            lastEmitAt = now
            lastPercent = percent
            emit(state)
        }
    }
}
