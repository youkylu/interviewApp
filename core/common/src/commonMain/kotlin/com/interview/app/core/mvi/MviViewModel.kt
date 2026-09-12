package com.interview.app.core.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * MVI 架构三要素。所有页面的状态机都由这三类不可变对象描述：
 *
 * - [UiState]  ：页面唯一状态源（单数据类，UI = f(State)）
 * - [UiIntent] ：用户/系统意图（View → ViewModel 的唯一入口）
 * - [UiEffect] ：一次性副作用（导航、Toast 等，只消费一次，不进状态）
 */
interface UiState

interface UiIntent

interface UiEffect

/** 不需要副作用的页面统一用它占位 */
data object NoEffect : UiEffect

/**
 * MVI 基类：单向数据流（UDF）。
 *
 * ```
 * dispatch(Intent) → handleIntent → setState / sendEffect → State / Effect → UI
 * ```
 *
 * 约定：
 * - 状态只允许通过 [setState] 的纯函数 reducer 修改，禁止在 UI 层拼装状态；
 * - [handleIntent] 在单个协程里串行消费，意图之间天然互斥，不需要额外加锁；
 * - 耗时任务请在 handleIntent 里自行 launch 子协程（参考 ChatViewModel 的流式生成）。
 */
abstract class MviViewModel<S : UiState, I : UiIntent, E : UiEffect>(
    initialState: S,
) : ViewModel() {

    private val _state = MutableStateFlow(initialState)

    /** 页面状态的唯一数据源 */
    val state: StateFlow<S> = _state.asStateFlow()

    private val _effect = MutableSharedFlow<E>(extraBufferCapacity = 16)

    /** 一次性副作用流：导航、弹提示等只该发生一次的事件走这里 */
    val effect: SharedFlow<E> = _effect.asSharedFlow()

    private val intents = Channel<I>(capacity = Channel.UNLIMITED)

    /** 意图消费循环：串行处理，保证状态迁移的确定性 */
    private val intentLoop = viewModelScope.launch {
        for (intent in intents) {
            handleIntent(intent)
        }
    }

    /** View 层调用：派发一个意图（线程安全、任何时候都能调） */
    fun dispatch(intent: I) {
        intents.trySend(intent)
    }

    /** 仅供 flow 收集端监听（如需要原始 Channel 语义时） */
    val intentFlow get() = intents.receiveAsFlow()

    /** 子类实现：意图 → 状态迁移 / 副作用 */
    protected abstract suspend fun handleIntent(intent: I)

    /** 当前状态快照（reducer 之外只读访问） */
    protected val currentState: S get() = _state.value

    /** 唯一的状态修改入口：必须传纯函数 reducer */
    protected fun setState(reduce: S.() -> S) {
        _state.update(reduce)
    }

    /** 发射一次性副作用 */
    protected fun sendEffect(effect: E) {
        _effect.tryEmit(effect)
    }

    override fun onCleared() {
        // 先关入口，再停消费者，两步都要：
        // - close() 之后 dispatch 的 trySend 立即失败（isClosedForSend），
        //   意图不会静默堆在缓冲里等 GC；intentFlow 的收集方也能正常 complete
        // - cancel() 立刻终止消费循环，缓冲里未消费的意图直接丢弃。
        //   若只 close 不 cancel，for 循环会把积压意图**全部执行完**才退出——
        //   VM 已销毁还在跑 handleIntent，可能发出无主的副作用
        intents.close()
        intentLoop.cancel()
        super.onCleared()
    }
}
