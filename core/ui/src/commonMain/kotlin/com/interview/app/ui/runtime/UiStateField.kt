package com.interview.app.ui.runtime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy

/**
 * 把 `State<UiState>` 的**单个字段**切成一条独立订阅。
 *
 * ## 为什么需要它
 *
 * Compose 的订阅粒度是「`State` 对象」，不是「字段」。写成
 *
 * ```kotlin
 * val state by vm.state.collectAsState()   // 取出值
 * val keyword = state.keywordInput         // 顺手读一个字段
 * ```
 *
 * 之后，读取 `state` 的那个作用域就订阅了**整份 UiState** —— 之后任何字段变化都会
 * 重新执行该作用域。在页面根部这么写，代价是「搜索框每敲一个字 → 整页重组，
 * Scaffold / 顶栏 / FAB 全部重建」。
 *
 * 改成按字段取：
 *
 * ```kotlin
 * val uiState = vm.state.collectAsState()          // 只持有 State 对象，不读值
 * val questions by stateField(uiState) { it.items } // 只有 items 变化才重跑本作用域
 * ```
 *
 * ## 为什么「值没变就不会重组」
 *
 * 快照系统在决定「要不要让读过这条 derived 的作用域失效」时，比较的是
 * **derived 当前值与上次被读时记下的值**：
 *
 * ```kotlin
 * // SnapshotStateObserver.kt —— Invalidate only if currentValue is different than observed on read
 * val policy = derivedState.policy ?: structuralEqualityPolicy()
 * if (!policy.equivalent(derivedState.currentRecord.currentValue, previousValue)) {
 *     valueToScopes.forEachScopeOf(derivedState) { scope -> invalidated.add(scope) }
 * } else {
 *     statesToReread.add(derivedState)   // 值相等：不失效，只把依赖补读一遍
 * }
 * ```
 *
 * 也就是说：依赖变了、derived 重算了，**只要结果相等就不会波及下游**。
 * 配合 `UiState.copy()` 的语义 —— 没被 copy 到的字段仍是**同一个对象引用** ——
 * `it.items` 拿到的还是那个 List，`structuralEqualityPolicy` 的比较走
 * `AbstractList.equals` 开头的 `if (o == this) return true` 短路，**O(1)**。
 *
 * ## 两个约束
 *
 * 1. **`selector` 必须是纯选择器**，不能捕获会变化的外部变量。本函数用
 *    `remember(source)` 缓存 derived，`source` 不变时不会重建，被捕获的旧变量
 *    会一直留着。不捕获外部变量的 lambda 由编译器做记忆化（每次重组同一实例），
 *    天然满足这个约束。
 * 2. **不要在 `derivedStateOf { }` 的 calculation 之外**（也就是组合作用域里）
 *    再直接读 `source.value`，否则订阅又回到外层，白拆。
 */
@Composable
fun <S, T> stateField(source: State<S>, selector: (S) -> T): State<T> =
    remember(source) {
        // 显式给 structuralEqualityPolicy：`derivedStateOf { }` 的 policy 默认是 null，
        // 其 KDoc 写明 "Derived states without mutation policy trigger updates on each
        // dependency change"。虽然上面那段观察者代码会用 structuralEqualityPolicy 兜底，
        // 但那是 SnapshotStateObserver 的实现细节 —— 显式写出来，语义才自足、不依赖兜底。
        derivedStateOf(structuralEqualityPolicy()) { selector(source.value) }
    }
