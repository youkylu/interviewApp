# -*- coding: utf-8 -*-
PATCH = {
'ios-001': ('UIViewController 生命周期', """**一句话**：生命周期顺序是 loadView → viewDidLoad → viewWillAppear → viewDidAppear → viewWillDisappear → viewDidDisappear → dealloc；viewDidLoad 做一次性初始化，viewWillAppear 做每次出现前的状态同步。

- **loadView**：构建 view 层级；用 storyboard/xib 时不需要重写，纯代码自定义根视图时重写
- **viewDidLoad**：视图载入内存只调用一次——绑数据源、建子视图、一次性配置都在这里；但此时 frame 可能未定（依赖布局的读取放 viewDidLayoutSubviews）
- **viewWillAppear/DidAppear**：每次出现都调——刷新即将展示的数据、启动动画/定时器、注册通知；didDisappear 配对清理（停定时器、注销通知）
- **常见坑**：在 viewDidLoad 里读 frame 拿到的是 storyboard 里的值或零值；依赖真实布局的逻辑要放 viewDidLayoutSubviews

**加分点**：能讲清「一次性 vs 每次出现」这条分界线，以及 SwiftUI 时代生命周期由 onAppear/task 机制接管、思维从「回调时机」转向「状态驱动」。"""),
'ios-002': ('IBOutlet', """**一句话**：IBOutlet 把代码属性与 storyboard/xib 视图绑定，IBAction 把方法绑定到控件事件；IBOutlet 用 weak 是因为视图的所有权已在视图层级（superview 强持有子视图），不需要 VC 再强引用一份。

- **IBOutlet**：连接 XIB 里的视图到代码；**IBAction**：连接用户事件到方法（签名可有 sender 参数用于区分来源）
- **weak 的原因**：加入视图层级后 superview 强持有子视图；VC 再用 strong 会造成「vc 持有 view、view 持有子视图、VC 又持有子视图」的多余强链——虽然不必然泄漏（VC 释放整棵树跟着释放），但 weak 语义最准确
- **例外**：顶层未加入层级的视图、需要主动控制生命周期的用 strong；连到 File's Owner 的顶层 view 一般是 strong
- **常见坑**：XIB 改名/删除后 outlet 悬空，运行时 KVC 崩溃（this class is not key value coding compliant）

**加分点**：能说清「weak 本质是 zeroing-weak 引用表 + 不增加引用计数」，以及为什么 SwiftUI 用 @IBOutlet/@State 等属性包装器取代了这套手动绑定。"""),
'ios-003': ('Auto Layout', """**一句话**：Auto Layout 用约束描述视图间几何关系，布局引擎解方程组算出 frame；约束不足（Ambiguous）或冲突（Unsatisfiable）时靠控制台日志与可视化管理排查。

- **原理**：约束是线性等式/不等式（视图属性间关系：edge/size/center/比例），Cassowary 引擎求解；优先级 1-1000（required=1000 不可破）实现「尽量满足」的弹性需求
- **冲突日志**：控制台打印 Unsatisfiable constraints 列出冲突约束对与视图身份（用 identifier 命名视图便于定位）；直接删掉多余约束或调低优先级
- **Ambiguity（歧义）**：约束不足以唯一确定 frame（如只有宽度没有位置），用 Debug View Hierarchy 或 _autolayoutTrace 查看；补全 x/y/width/height 的组合
- **实践**：intrinsicContentSize 驱动的自约束（label/button）+ 外部位置约束是常见组合；更新约束用公共变量/identifier 存引用

**加分点**：能说出约束求解在 layout pass 中触发、改约束立即重算可能引起性能问题（列表 cell 内大量约束），以及 UIStackView 本质是自动管理约束的容器。"""),
'ios-004': ('Optional', """**一句话**：Optional<T> 是 enum none/some(T) 的包装，把「可能为空」显式纳入类型系统，编译器强制解包判断，从语言层面消灭了 ObjC 式的空指针野调用。

- **本质**：`enum Optional<Wrapped> { case none; case some(Wrapped) }`——nil 就是 .none；可用 if let、guard let、??、switch 模式匹配处理
- **不建议 ! 强制解包**：值为 nil 时直接崩溃，且崩溃点可能在千里之外的执行路径上；只在「逻辑上证明不可能为 nil」时可用（如 IBOutlets、测试断言）
- **解包阶梯**：if let（局部作用域）→ guard let（提前返回、后半段作用域）→ ?? 默认值 → 可选链 opt?.method（整链短路返回 Optional）→ map/flatMap 函数式处理
- **隐式解包 IUO（T!）**：声明时 Optional、使用时自动解包；接口桥接遗留场景才用，滥用等于关掉安全检查

**加分点**：能解释「Optional 嵌套 T?? 的成因」（flatMap 合并、map 不合并）和 nil-coalescing 的短路特性，说明真懂枚举语义而非背语法。"""),
'ios-005': ('值类型与引用类型', """**一句话**：struct/enum 是值类型——赋值传参即拷贝、互不影响、天然线程安全；class 是引用类型——共享实例、ARC 管理、可继承。Swift 标准库和苹果自己的建议都是默认 struct，需要共享可变状态或 ObjC 互操作才用 class。

- **值类型优势**：复制独立（改一份不影响另一份）；多线程访问天然安全（各持副本）；没有引用循环泄漏问题；== 语义直观
- **引用类型优势**：继承与多态；共享同一实例（多个地方改同一份）；身份比较（===）；与 ObjC 类互操作
- **COW（写时复制）**：Array/Dictionary/String 等标准库值类型赋值时并不立刻复制内存，修改时才真正拷贝——兼顾值语义与性能；自定义 struct 想要 COW 需手动用 class 实现 isKnownUniquelyReferenced
- **选择经验**：Model 数据、坐标/尺寸、配置用 struct；ViewModel 若需被多处观察（class + ObservableObject）；Controller/Delegate 场景用 class

**加分点**：能讲出 COW 的实现原理（引用计数为 1 时直接改，>1 时先复制）并举例说明「值类型也不一定便宜」的边界，是区分背概念与真理解的题。"""),
'ios-006': ('ARC', """**一句话**：ARC 在编译期自动插入 retain/release，强引用计数归零时释放对象；泄漏的根因几乎都是强引用循环——两个及以上对象互相强持有，计数永不归零。

- **工作方式**：编译器在赋值/传参处插 retain（+1）、作用域结束插 release（-1）；不是运行时 GC，无 STW 开销，但需要开发者管理引用关系
- **循环引用典型**：A.delegate = B（strong）且 B.parent = A；闭包被对象属性持有且闭包内强捕获 self；Timer/NotificationCenter 的 target 强持有
- **排查手段**：Instruments 的 Leaks（直接报泄漏）与 Memory Graph Debugger（Xcode 暂停看对象引用图，找「预期已释放还在」的对象）；weak 反向引用验证
- **解决思路**：一方改 weak/unowned；闭包加捕获列表；Timer 用 block 版本 + [weak self] 或 iOS 10+ 的 block API 自动处理
- **注意**：ARC 只管 class 实例与闭包，struct/enum 不参与计数

**加分点**：能讲 retain cycle 挂着大资源的实际案例（VC 里 Timer 强持 self 导致整个 VC 连同 view 层级不释放），并用 Memory Graph 现场定位的流程——这是排查能力的直接证明。"""),
'ios-007': ('weak 与 unowned', """**一句话**：weak 是可选引用，对象释放后自动变 nil（安全，但要解包）；unowned 是非可选、假设对象始终存活，释放后访问直接崩溃——确定「被引用者不会先于引用者消失」才用 unowned。

- **weak**：计数不 +1、对象释放后置 nil；适合生命周期不确定的关系：delegate、异步闭包中的 self（任务可能在 self 释放后才执行）
- **unowned**：计数不 +1、访问时直接假定非 nil；适合「同时生死」的关系：如订单强持有折扣策略、闭包与持有它的对象生命周期严格一致
- **崩溃风险**：unowned 对象释放后再访问抛 dangling reference 崩溃（比野指针略好，有运行时检查但仅限非 unsafeUnowned）
- **实践倾向**：不确定时用 weak——多一次解包换安全；unowned 仅在明确不变式时使用
- **Swift 并发注意**：Task 里 [weak self] 后要处理 self 为 nil 的提前返回

**加分点**：能说清 unowned 有运行时崩溃检查（safe）而 unsafeUnowned 没有、以及 delegate 为何历史上都用 weak（视图可能先于对象释放），体现对内存语义的精度。"""),
'ios-008': ('闭包捕获', """**一句话**：闭包默认强捕获引用到的对象；当持有闭包的对象（属性/Timer）又被闭包捕获（self）时形成循环引用，双方永不释放——用捕获列表 [weak self] 打破。

- **形成条件**：① 闭包被 self 强持有（作为属性存储）；② 闭包体内又强引用 self——闭环成立。只用一次的临时闭包（UIView.animate 的回调）不构成循环
- **典型场景**：lazy 属性里的闭包、Timer.scheduledTimer 的 block、NotificationCenter block API、自定义 VM 属性闭包回调
- **捕获列表**：`{ [weak self] in guard let self else { return } ... }`——weak 捕获 + guard 解包是标准写法；多个捕获 `[weak self, weak view]`
- **细节**：捕获列表捕获的是「当时的值/引用」；Swift 5.8+ 的 guard let self 简化了旧写法 `guard let self = self`；async Task 里同样适用
- **验证**：deinit 打日志确认释放，或 Memory Graph 检查

**加分点**：能说清「UIView.animate 的闭包为什么不循环」（闭包执行完即释放，不被 self 持有），以及 escape 闭包与 noescape 闭包的捕获差异——理解成因而不只是背 [weak self]。"""),
'ios-009': ('GCD', """**一句话**：DispatchQueue 分串行（任务依次执行）与并发（任务可并行、由系统线程池承载）；主队列是特殊的串行队列且绑定主线程做 UI；sync 阻塞等待、async 提交即返回——sync 到当前串行队列会死锁。

- **队列类型**：串行队列（任务一个接一个，天然同步保护共享资源）；并发队列（多任务同时跑，如 global 队列）；主队列（串行 + 主线程，UI 唯一合法场所）
- **sync/async**：sync 阻塞当前线程直到任务完成（可用于读值的线程同步）；async 提交后立即返回；同步读值常用 `let v = queue.sync { self.value }`
- **死锁经典**：主线程里 `DispatchQueue.main.sync { }`——主队列正在执行「当前调用」，新任务排队等主队列空闲，但主队列被阻塞方占着 → 永久等待
- **QoS 与优先级**：.userInteractive/.background 影响调度优先级；global 队列是共享线程池，不要在里面放会互相阻塞的长任务
- **注意**：GCD 线程数量由系统管理，过度 async 仍可能线程爆炸

**加分点**：能区分「串行队列」与「主线程」（非主队列也可能跑到主线程？不——串行队列不保证特定线程，只有主队列绑定主线程），以及 DispatchQueue.concurrentPerform 并行迭代是高级用法。"""),
'ios-010': ('死锁', """**一句话**：dispatch_sync 会阻塞当前线程直到提交的任务完成；若目标是「当前正在执行的这个串行队列」，任务在队列里排队、队列却被阻塞方占住——互相等待，永久死锁。

- **过程拆解**：主线程正在执行 blockA（属于主队列）；此时 `main.sync { blockB }`——blockB 被加到主队列尾部等执行；而主队列必须等 blockA（即当前调用）结束才能跑 blockB；blockA 又在等 blockB 返回——循环等待
- **并发队列不会死锁**（sync 到并发队列时）：任务可直接被其他线程执行，不依赖当前调用结束
- **变体**：串行自定义队列内 sync 自己同样死锁；A 队列 sync B、B 队列 sync A 的交叉死锁
- **规避**：需要「提交到主线程更新 UI」时用 async；确需同步取值，确保目标队列不是当前队列，或用锁/actor 替代
- **信号量替代**：semaphore.wait/signal 在跨队列同步时也可能写出死锁，原理同样是「持有并等待」

**加分点**：能现场画出两个互相 sync 的队列时序图解释交叉死锁，或指出 Swift Concurrency 下 actor 重入语义（await 挂起不阻塞队列）如何消除了这类死锁——模型层面的理解。"""),
'ios-011': ('async/await', """**一句话**：Swift Concurrency 用 async/await 以同步写法表达异步、Task 组织任务、actor 保护可变状态——相比 GCD 回调地狱与手动线程管理，编译器帮你检查数据竞争。

- **async/await**：`try await fetchData()` 挂起当前任务而非阻塞线程；错误用统一的 throws 传递；消除嵌套回调与回调中的弱引用舞蹈
- **结构化并发**：async let 与 TaskGroup 建立父子任务关系——父任务等待/取消会传播给子任务，作用域结束保证全部完成，杜绝孤儿任务
- **Task**：Task { } 启动无结构任务（fire-and-forget）；Task.cancelled 协作式取消（自己检查丢弃）；@MainActor 里启动的 Task 继承主执行者
- **相比 GCD 优势**：取消传播、优先级自动继承、任务局部值、编译期数据竞争检查（Sendable/actor 隔离）；GCD 的「提交-忘记」模式没有生命周期管理
- **共存**：GCD 仍在（与旧 API 桥接 continuation），新代码优先 Swift Concurrency

**加分点**：能解释「协作式取消」与线程抢占的区别，以及 continuation 把回调 API 桥接成 async 的写法——说明迁移过真实项目。"""),
'ios-012': ('Actor', """**一句话**：actor 是一种引用类型，其可变状态的访问被编译器强制串行化——同一时刻只有一个任务能进入，跨 actor 调用必须 await，从语言层面消灭数据竞争。

- **原理**：actor 内部有串行执行器，对属性的访问进入「邮箱队列」排队处理；外部访问属性/方法必须 await（挂起排队，不阻塞线程）
- **与锁的区别**：锁是运行时手动约定（忘了加就出事）；actor 是编译器检查——非隔离代码直接访问 actor 状态会编译错误，把「数据竞争」提前到编译期
- **@MainActor**：全局主执行者，UI 更新专用；ViewModel/VC 标注后其方法自动主线程执行，替代 DispatchQueue.main.async
- **nonisolated**：不访问可变状态的成员可声明 nonisolated，允许同步调用；actor 的 let 常量（Sendable 类型）也可直接访问
- **代价**：await 挂起带来重入——actor 在 await 点可能先处理其他消息，可变状态要防「检查后失效」（重入性问题）

**加分点**：能讲 actor 重入导致的状态错位（await 后再读属性可能已变）与应对（await 前快照局部变量），这是 actor 最容易被忽视的坑——真用过才会知道。"""),
'ios-013': ('SwiftUI 基础与声明式', """**一句话**：UIKit 是命令式（手动创建/修改视图），SwiftUI 是声明式——View 协议的结构体描述「状态 → 外观」的映射，状态变化时框架自动重算 body 并差分更新真实视图。

- **View 协议**：`struct MyView: View { var body: some View { ... } }`——View 是值类型描述而非控件实例；body 是纯函数：给定状态输出视图树描述
- **声明式心智**：不写「把 label 文字改成 X」，而是「文字 = 状态的函数」；UI 永远是状态的投影，消除手动同步逻辑（命令式 UI 的一半 bug 来源）
- **更新机制**：@State 等状态变化 → 通知 SwiftUI → 重算该视图 body → 与上次描述 Diff → 最小化更新 UIKit/真实视图
- **性能心智**：body 可能被频繁调用，要轻量（别在 body 里做计算/副作用）；重逻辑放 ViewModel 或用 task/onAppear
- **互操作**：UIViewRepresentable 桥接 UIKit，存量项目渐进迁移

**加分点**：能类比 React/Compose（声明式跨平台共识）并说出 SwiftUI Diff 的粒度（依赖视图结构标识而非全局虚拟 DOM），体现范式层面的理解。"""),
'ios-014': ('@State 与 @Binding', """**一句话**：@State 是视图私有的可变状态源（变化触发重绘），@Binding 是对他人 @State 的读写通道——父拥有、子借用，保证单一数据源。

- **@State**：视图内部拥有的临时 UI 状态（开关、文本、选中项）；初始化用 private；视图结构体重建时 State 存储由框架持有、不丢失；外部不应直接改
- **@Binding**：`@Binding var isOn: Bool`，子视图可读写父级状态；传递用 `$stateValue` 取得 Binding；子改值 → 父 State 变 → 两者都重绘
- **配合模式**：父 @State + 子 @Binding 是标准的「状态下放、所有权上收」；反向数据流（子通知父）也通过 Binding 实现，无需回调
- **选型**：只在单视图用的状态 → @State；父子共享 → @Binding；跨多层/全局 → @EnvironmentObject 或 ObservableObject
- **注意**：@State 包 class 引用时只观察引用变化不观察内部属性（class 用 @ObservedObject）；@State 存的应是值语义

**加分点**：能解释「为什么 @State 要 private」（所有权约束）和 $ 前缀的 projectedValue 机制，并区分 @State 存 struct 的 mutating 问题——对属性包装体系有系统认识。"""),
'ios-015': ('@StateObject', """**一句话**：@StateObject 由视图「拥有并创建」对象（视图重建不重建实例），@ObservedObject 只「观察」外部传入的对象（所有者是谁创建谁负责），@EnvironmentObject 从环境注入全局共享实例。

- **@StateObject**：`@StateObject private var vm = ViewModel()`——初始化闭包只在视图首次出现时执行一次；视图因父级重绘而重建时实例保留；适合「视图创建自己的 ViewModel」
- **@ObservedObject**：对象由外部创建传入，视图只订阅其 objectWillChange；若视图重建时误用它「重新 init VM」会丢状态——这是最常见的坑
- **@EnvironmentObject**：祖先用 .environmentObject(obj) 注入，任意子孙 @EnvironmentObject var obj 直接取；适合用户会话、设置等全局数据；未注入直接崩溃
- **刷新范围**：三者都基于 objectWillChange 发布——任何 @Published 属性变化都会刷新整个订阅视图（粗粒度），列表类场景注意拆分
- **记忆**：StateObject=创建+观察，ObservedObject=只观察，EnvironmentObject=环境拿

**加分点**：能说出「@StateObject 的 wrappedValue 是懒初始化且视图 identity 不变时不重创建」，并给出误用 @ObservedObject 导致列表滚动丢状态的案例——高频真实 bug。"""),
'ios-016': ('ObservableObject', """**一句话**：让 ViewModel 遵守 ObservableObject、属性用 @Published 标注，属性变化自动发 objectWillChange；视图用 @StateObject/@ObservedObject 订阅即自动刷新。

- **机制**：@Published 属性包装器在 willSet 时通过 objectWillChange（ObservableObjectPublisher）广播；视图收到后重算 body
- **典型结构**：`final class VM: ObservableObject { @Published var items: [Item] = [] }` + 视图 `@StateObject var vm = VM()`——数据变 → 列表自动更新
- **手动发布**：不用 @Published 也可手动 `objectWillChange.send()`（如批量更新前先通知）；注意是 willSet 语义——视图刷新时属性已是新值
- **与 Combine 关系**：ObservableObject 是 Combine 协议，objectWillChange 可接 operator（debounce 节流刷新）；SwiftUI 不强依赖 Rx 式管道
- **注意**：objectWillChange 在属性变化「前」发出，订阅者读到的可能仍是旧值（willSet 时机坑）；复杂联动建议在 VM 内部完成再发布

**加分点**：能对比 @Published 的 willSet 时机坑（objectWillChange 发出时属性还没赋新值）并给出 set 后手动 send 的替代写法——细节深度。"""),
'ios-017': ('SwiftUI 视图更新', """**一句话**：SwiftUI 的 View 是轻量值类型结构体——body 只是「状态的视图描述」，重算极其便宜；状态变化触发 body 重算，框架对前后描述做 Diff，只把差异应用到真实渲染层。

- **为什么是 struct**：创建销毁零成本（栈上）、无引用循环、天然线程安全、可比较可组合；视图描述与真实控件解耦，框架掌握更新时机
- **更新流程**：@State/@Published 变化 → 标记依赖该状态的视图 → 重算 body → 与旧描述树 Diff（按视图 identity/结构位置）→ 最小化更新真实 UI
- **identity 的意义**：ForEach 的 id、if 分支、视图层级位置决定身份；身份不变做属性 Diff，身份变了整棵重建（动画配合 transition）
- **性能要点**：body 保持纯净（无副作用/重计算）；大列表用 Lazy 容器；EquatableView/自定义 == 减少无谓重算；拆小视图缩小刷新范围
- **与 UIKit 差异**：没有「手动 reload」，一切由状态驱动

**加分点**：能解释「结构体视图重算 ≠ 性能问题，Diff 后未变化的真实视图不会动」，以及 Equatable conformance 如何跳过重算——理解渲染管线的心智模型。"""),
'ios-018': ('LazyVStack 与 List', """**一句话**：长列表用 List 或 LazyVStack+ForEach：两者都懒加载只渲染可见项；List 是自带复用、分割线、编辑/选择等能力的成熟容器，LazyVStack 更轻量自由、不主动复用离屏视图。

- **List**：底层类似 UITableView——懒加载 + 离屏视图复用、分割线/边距/编辑/滑动删除内置；配 ListStyle 定制；适合标准列表型 UI
- **LazyVStack/LazyHStack**：只延迟创建可见项、不做视图复用（滚出即销毁）；布局自由（任意组合 modifier），适合非标准布局的滚动内容
- **ForEach**：数据驱动的子视图生成器，配合 id（Identifiable 或 keyPath）标识；本身不懒加载，要放进 List/Lazy 容器才懒
- **性能要点**：row 视图保持轻量、数据用 Identifiable 稳定 id（防错位动画）、复杂 cell 用固定高度提示（避免动态高度反复测量）
- **选型**：标准列表 → List；瀑布/卡片墙等自定义滚动布局 → LazyVStack；需要复用与编辑能力 → List

**加分点**：能说清「List 复用而 LazyVStack 重建」导致的滚动性能差异（大量重 body 的行建议 List），以及 ScrollViewReader 编程式滚动——工程选型有依据。"""),
'ios-019': ('协议（Protocol）与面向协议编程', """**一句话**：协议定义能力契约，Swift 用「协议 + 扩展默认实现」把 POP（面向协议编程）做成了比继承更灵活的多态方案——无单根继承限制、可组合、便于测试替身。

- **协议基础**：方法/属性/初始化器契约；作为类型使用（ existential any P）实现多态与依赖注入
- **协议扩展**：为协议提供默认实现——遵守者免写重复代码（标准库大量使用，如 map/filter 都在 Collection 扩展里）；条件扩展 `extension P where Self: Collection` 精准供给
- **POP vs 继承**：Swift 类不支持多继承，协议可同时遵守多个；值类型（struct/enum）也能参与多态（继承做不到）；扩展可给既有类型（含系统类型）补能力
- **测试价值**：网络/存储抽象成协议，生产注入真实实现、测试注入 Mock——依赖倒置的标准路径
- **注意**：协议扩展默认实现的动态分派陷阱——变量声明为协议类型时调用的是扩展实现（非具体类型实现），需要「正式协议要求」才有动态分派

**加分点**：能讲清「协议要求 vs 扩展默认实现」的分派规则（在协议声明里的走 witness table 动态分派，仅扩展里的走静态分派），这是 POP 最深的坑。"""),
'ios-020': ('Extension', """**一句话**：extension 给已有类型（含系统类型）追加方法、计算属性、下标和协议遵守——不能加存储属性；协议扩展还能给大批类型统一提供默认实现。

- **能加**：实例/类型方法、计算属性（computed）、下标、init 便利构造器、嵌套类型、协议遵守
- **不能加**：存储属性（底层布局固定；class 可用 objc_setAssociatedObject 桥接但属 hack）、deinit、可 override 的成员（extension 成员不能被子类 override，因为不是虚表成员）
- **典型用途**：按功能拆分大类（extension 分文件）、给系统类型补便捷 API（String.date、UIColor(hex:)）、回归到 retroactive conformance（给第三方类型补自己的协议）
- **协议扩展**：默认实现 + 条件扩展（where Self: ...）；标准库的 Sequence 算法全靠它
- **注意**：extension 里的 init 若未调用 designated init（struct 除外）需 convenience；retroactive conformance 冲突风险（未来系统版本也可能加同名成员）

**加分点**：能解释「为什么 extension 不能加存储属性」（类型内存布局在定义处固定）与 dispatch 方式差异（extension 方法静态分派、协议要求动态分派）——机制级理解。"""),
'ios-021': ('泛型', """**一句话**：泛型让函数/类型适配多种类型且全程类型安全（Array<T>、Result<S,F>），配合 associatedtype 定义「使用处才确定」的关联类型，where 子句施加约束。

- **函数泛型**：`func swap<T>(_ a: inout T, _ b: inout T)`——调用点推断 T，编译器保证类型一致；避免 Any + 强转的运行时风险
- **类型泛型**：`struct Stack<Element>`；约束 `<T: Comparable>` 限定能力；where 子句更灵活（`where T: Sequence, T.Element == Item`）
- **associatedtype**：协议里声明占位类型，遵守者指定具体类型（如 Collection 的 Element）；使用时经 typealias 或推断确定
- **some 与 primary associated types**：`some Collection<Int>`（Swift 5.7+）直接约束关联类型，写法大幅简化
- **类型擦除**：协议带关联类型不能直接作类型（any + 关联类型受限），需要 AnyCollection<T> 等擦除包装——理解这一层才算掌握泛型体系

**加分点**：能解释「为什么带 associatedtype 的协议不能直接当变量类型」（Self/关联类型未定导致类型系统无法确定内存布局）以及 some/any 的取舍（静态保类型 vs 动态换类型），这是泛型深水区。"""),
'ios-022': ('Codable', """**一句话**：遵守 Codable（Decodable + Encodable）后 JSONDecoder/Encoder 自动完成 JSON 与模型互转；字段名不一致用 CodingKeys 映射，类型/缺失用自定义 init(from:) 兜底。

- **基本用法**：`struct User: Codable { let name: String; let age: Int }` → `JSONDecoder().decode(User.self, from: data)`；嵌套类型自动递归
- **CodingKeys**：枚举映射 JSON key 与属性名（snake_case → camelCase）；也可只列部分 key 忽略多余字段
- **自定义解析**：init(from decoder) 处理——类型不匹配（服务端 Int/String 混发）、缺省值（decodeIfPresent + 默认值）、日期格式（decoder.dateDecodingStrategy）
- **常见策略**：dateDecodingStrategy（ISO8601 等）、keyDecodingStrategy .convertFromSnakeCase 一次性解决命名风格
- **局限**：标准方案对「多态/动态结构」乏力，复杂场景可上第三方（HandyJSON 时代已过，SwiftyJSON 退居辅助）；Swift 5.5+ 还支持 encode 跳过 nil 等

**加分点**：能手写一个兼容「Int 或 String 的 id 字段」的自定义 init(from:)（singleValueContainer 分支尝试），这是 Codable 灵活性的代表题。"""),
'ios-023': ('MVVM', """**一句话**：MVVM 三分——Model 管数据与业务，View 只渲染与转发事件，ViewModel 持有 UI 状态并转换数据；ViewModel 不 import UI 框架，靠 ObservableObject/@Published 等驱动视图，实现可测试的解耦。

- **Model 层**：实体 + 数据访问（网络、数据库）；纯 Swift，可独立测试
- **View 层**：SwiftUI View 或 VC——绑定 VM 状态、转发用户动作；不写业务判断
- **ViewModel**：持有展示状态（@Published 列表/loading/error）、把 Model 数据转成视图友好形态（格式化日期、拼显示字段）、暴露动作方法；对 View 无感知（无 UIKit/SwiftUI 依赖）
- **解耦手段**：VM 依赖协议化的服务（NetworkProtocol/StoreProtocol）而非具体实现——构造注入，单测直接传 Mock
- **SwiftUI 变体**：@StateObject VM + @Published 状态即天然绑定；UIKit 时代要手动 bind（Combine sink → 更新 UI）
- **边界**：VM 别变成「第二个 Massive VC」——纯展示转换，导航/弹窗等 UI 决策留 View 层或用独立路由

**加分点**：能给出一个 VM 的单测示例（注入 Mock 服务、断言 @Published 状态流转），证明「可测试」不是口号；再提导航状态也被装进 VM 的 Router 模式。"""),
'ios-024': ('Combine', """**一句话**：Combine 是 Apple 的响应式框架——Publisher 发布值/完成/失败，Subscriber 订阅，Operator（map/filter/debounce 等）做变换编排；声明式地表达「随时间变化的数据流」。

- **核心三件套**：Publisher（Output/Failure 类型化的发布者）、Subscriber（receive 订阅生命周期）、Subscription（背压控制 demand）
- **常用 Operator**：变换 map/flatMap、过滤 filter/debounce/removeDuplicates、合并 merge/combineLatest/zip、错误处理 catch/retry/replaceError
- **与 SwiftUI 集成**：@Published 就是 Publisher；.assign(to: &$publishedProperty) 直接绑定；ObservableObject.objectWillChange 也可操作
- **与 async/await 取舍**：简单异步链/一次请求 → async/await 更直观；持续事件流（输入防抖、多源组合、定时刷新）→ Combine 仍在；两者可互转（Future、AsyncPublisher）
- **内存管理**：AnyCancellable 存住订阅，否则立即取消；集合存储 .store(in: &cancellables)，VM deinit 时统一释放

**加分点**：能对比 Combine 与 RxSwift（概念几乎同构）、说出 combineLatest vs zip 的时序差异，以及为什么 Apple 官方方向上 async/await 正在吸收 Combine 的一次性场景。"""),
'ios-025': ('Delegate', """**一句话**：Delegate 是 iOS 最经典的回调契约——对象声明协议定义「哪些事件交给你处理」，持有 delegate 属性并在事件发生时调用；必须 weak 修饰，否则「对象 ← → 委托方」互持形成循环引用。

- **结构**：定义协议（如 UITableViewDelegate）→ 对象暴露 `weak var delegate: P?` → 委托方遵守协议实现方法 → 赋值 delegate = self
- **weak 的原因**：委托方（通常是 VC）往往同时持有该对象（tableView 属性），若 delegate 是 strong 则 A→B→A 循环，双双泄漏；weak 让对象不延长委托方生命
- **适用**：一对一、生命周期同步、可定制行为多的场景（UITableView、UITextField）；需要多播/跨层广播用 NotificationCenter，数据流绑定用 KVO/Combine
- **Swift 细节**：协议可加 class 约束（`protocol P: AnyObject`）才能 weak；方法常带默认实现（协议扩展）减少空实现
- **现代演进**：SwiftUI 用闭包与绑定替代大部分 delegate；delegate 仍在 UIKit 互操作与系统 API 中无处不在

**加分点**：能说清「为什么 delegate 协议要 AnyObject 约束」（只有类类型才能 weak），以及 dataSource 与 delegate 的职责拆分（数据 vs 行为）——对模式理解到位。"""),
'ios-026': ('NotificationCenter', """**一句话**：NotificationCenter 是一对多的进程内广播机制——addObserver 注册、post 发布、removeObserver 注销；注意 block 版观察者要持有 token、注销防重复回调，跨页传值优先考虑更可追踪的方案。

- **适用**：一对多广播、发送方不关心接收方（键盘事件、前后台切换、主题变化等系统通知）；解耦发送与接收
- **两种 API**：selector 版（selector 方法签名为 (Notification) -> Void）；block 版返回 observer token，token 释放即失效（iOS 9 后系统自动清理大部分场景，但显式 remove 仍最稳）
- **内存注意**：block 版闭包若捕获 self 且通知中心长期持有 block，注意 weak self；deinit 里 removeObserver 兜底（iOS 9+ VC/View 已自动，自定义对象仍需）
- **传值**：notification.userInfo 字典携带；类型安全差——大项目封装成强类型通知（自定义 Notification.Name + 解码扩展）
- **选型提醒**：点对点回调用 delegate/闭包；数据绑定用 Combine/@Published；NotificationCenter 滥用会让数据流「处处发射、无处可查」，调试困难

**加分点**：能说出 iOS 9 后通知中心对 observer 的自动清理边界（基于 unsafe_unretained 的历史坑），以及自定义强类型通知封装（name + Payload 结构体）的工程实践。"""),
'ios-027': ('App 生命周期', """**一句话**：UIKit 时代 AppDelegate 管进程级事件（启动、前后台、推送注册），iOS 13+ SceneDelegate 管窗口场景（多窗口/分屏）；SwiftUI 用 @main App + @Environment(\\.scenePhase) 声明式接管。

- **UIKit 状态机**：Not Running → Inactive → Active / Background → Suspended；关键回调 didFinishLaunching（初始化根配置）、applicationDidEnterBackground（存状态、停任务）、willEnterForeground（恢复）
- **SceneDelegate**：每个 window scene 独立生命周期（sceneWillResignActive、sceneDidBecomeActive 等），支持 iPad 多窗口；AppDelegate 保留进程级职责（推送 token、后台任务）
- **SwiftUI**：`@main struct App { var body: some Scene { WindowGroup { ... } } }`；@Environment(\\.scenePhase) 监听 active/inactive/background，onChange 响应
- **后台注意事项**：进入后台约 5 秒宽限完成收尾（beginBackgroundTask 可延至 ~30 秒）；存用户状态防被杀；前台恢复别忘刷新过期数据
- **挂起与终止**：Suspended 状态随时可能被杀且无回调——重要状态要在「进后台时」就持久化

**加分点**：能讲 scenePhase 在多 scene 下的粒度差异，以及 beginBackgroundTask/endBackgroundTask 的正确配对与超时处理——生命周期是线上事故高发区，经验值突出。"""),
'ios-028': ('URLSession', """**一句话**：URLSession 是 iOS 网络请求的标准层——构造 URLRequest、通过 dataTask/async data(for:) 发起请求、解析 Response 与 Data；生产代码用单例 session + delegate/配置统一管理。

- **发起方式**：`try await URLSession.shared.data(for: request)`（现代）；dataTask(with: completionHandler:)（传统回调）；上传/下载有专用 uploadTask/downloadTask
- **配置**：URLSessionConfiguration（timeout、缓存策略、HTTP 头、是否蜂窝）；自定义 delegate 处理鉴权质询、证书校验、重定向
- **解析**：data → Codable（JSONDecoder）；检查 HTTPURLResponse.statusCode 与 MIME；错误分传输错误（URLError）与业务错误（服务端码）
- **实践要点**：统一封装 APIClient（拼 baseURL、注入 token、错误映射）；超时合理设置；取消机制（task.cancel，页面销毁时）；重试与退避
- **安全**：ATS 默认强制 HTTPS；证书锁定（pinning）防中间人；日志脱敏

**加分点**：能讲 delegate 与 completionHandler 的互斥关系（同一 task 只能其一），以及用 URLSessionConfiguration.ephemeral 隔离敏感请求的缓存——网络层做过封装的人才知道。"""),
'ios-029': ('URLCache', """**一句话**：URLSession 内置 URLCache（内存 + 磁盘两层），按响应的 HTTP 缓存头（Cache-Control/ETag/Last-Modified）自动存储与复用；可用 URLRequest.cachePolicy 按请求粒度覆盖行为。

- **工作原理**：响应带缓存头 → 存入 URLCache；再次请求时按 cachePolicy 判断——.useProtocolCachePolicy（遵循 HTTP 语义，默认）、.reloadIgnoringLocalCacheData（强刷）、.returnCacheDataElseLoad（有就用）、.returnCacheDataDontLoad（纯离线）
- **配置**：URLCache.shared 的 memoryCapacity/diskCapacity；敏感接口可用 ephemeral 配置禁缓存
- **协商缓存**：带 ETag/Last-Modified 的响应过期后系统自动发 If-None-Match/If-Modified-Since，服务端 304 则本地复用——与 Web 同一套机制
- **业务缓存**：HTTP 缓存之上的数据层缓存（存 JSON/对象到磁盘、内存 LRU）——适合「先展示旧数据再刷新」的体验；与 URLCache 职责不同别混淆
- **排查**：抓包看请求是否发出（304 vs 200）、响应头是否含 Cache-Control；服务端没带头则客户端策略无从谈起

**加分点**：能说出「服务端不下发缓存头时 useProtocolCachePolicy 形同无缓存」这一常见踩坑，以及 GET 之外方法默认不缓存——真正调过缓存才答得出。"""),
'ios-030': ('Core Data 与 SwiftData', """**一句话**：Core Data 是 Apple 的对象图与持久化框架（SQLite 存储、关系、谓词查询、迁移），功能强但样板多；SwiftData（iOS 17+）是它的现代声明式封装——@Model 宏 + Swift 语法，同底层存储，上手快。

- **Core Data**：NSManagedObjectModel（.xcdatamodel 定义实体）→ NSPersistentContainer → NSManagedObjectContext（工作单元，save 落盘）；NSFetchRequest + NSPredicate 查询；支持关系/级联/轻量迁移
- **并发模型**：context 线程绑定——主队列 context 管 UI，后台 context 做导入，perform/performAndWait 跨线程；merge 冲突策略要显式
- **SwiftData**：`@Model class Item { var name: String }` + @Query 在 SwiftUI 视图直接查询并自动刷新；ModelContainer/ModelContext 对应原容器/上下文；与 CloudKit 集成简单
- **选型**：新项目 iOS 17+ 优先 SwiftData（少 80% 样板）；复杂关系/迁移/成熟需求或需兼容旧系统 → Core Data；轻量 KV 需求 → UserDefaults/文件
- **注意**：Core Data 对象不是线程安全的、NSManagedObject 跨 context 传引用会崩——传 objectID

**加分点**：能讲「SwiftData 底层就是 Core Data」的继承关系与两者混用边界，以及轻量迁移 vs 自定义迁移模型的场景差异——持久化选型的深度判断。"""),
'ios-031': ('UserDefaults 与 Keychain', """**一句话**：UserDefaults 存轻量偏好（plist 明文、进程级、随卸载删除）；Keychain 是系统级加密存储（安全、跨 App 组共享、卸载可保留）——凭据、token、生物识别相关的秘密一律 Keychain。

- **UserDefaults**：适合布尔开关、主题、语言、上次浏览位置；底层 plist 文件，明文可被越狱设备/备份提取；读写有进程内缓存，registerDefaults 提供默认值；synchronize 已不需要手动调
- **Keychain**：每条 item 带属性（service/account/accessGroup/kSecAttrAccessible 决定何时可读——如 unlockedThisDeviceOnly）；系统加密，备份数据仍加密；跨版本升级保留（App 删除可选择性保留）
- **访问**：Security 框架 C API 原始难用，实际用封装（KeychainAccess/SwiftKeychainWrapper）；数据保护 entitlement 与 accessGroup 支持同团队 App 共享
- **选型口诀**：用户能随便丢的设置 → UserDefaults；丢了会造成安全问题的（token、密码、刷新凭据）→ Keychain；大文件 → 沙盒文件/数据库
- **注意**：UserDefaults 不适合频繁大量写入（整个 plist 重写）；Keychain 写入比 UserDefaults 慢一个量级

**加分点**：能说出 kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly 与后台推送场景的匹配关系，以及「Keychain 数据卸载后仍存在」这个反直觉行为对测试的影响。"""),
'ios-032': ('离屏渲染', """**一句话**：离屏渲染是指图层不能直接在屏幕缓冲区合成、要先画到离屏缓冲区再提交——多一次上下文切换与内存分配，GPU 开销大，容易掉帧；圆角+裁剪、阴影、蒙版是三大元凶。

- **原理**：正常渲染在屏幕缓冲区逐层合成（无 intermediate buffer）；某些效果（如裁剪圆角下多个子层）需要先合成中间结果再上屏——即离屏
- **触发点**：layer.cornerRadius + masksToBounds 且内容非单层、shadowPath 未设置的阴影、mask 蒙版、group opacity、shouldRasterize（滥用）、边缘抗锯齿
- **危害**：离屏缓冲区的分配/释放与上下文切换每帧发生时，GPU 瓶颈 → 掉帧；用 Instruments 的 Core Animation（勾选 Color Offscreen-Rendered Yellow）直观检测
- **优化**：阴影用 shadowPath 指定路径（免离屏）；圆角内容简单时 UIHostingConfiguration/预合成图片；静态复杂内容 shouldRasterize 缓存成位图（注意缓存更新与尺寸限制）；能 PSD 切图就别运行时裁剪
- **澄清**：圆角本身不必然离屏——单层内容（纯色背景 label）cornerRadius 可直接上屏；「内容复杂 + 裁剪」才触发

**加分点**：能区分「GPU 离屏渲染」与 CPU 渲染（Core Graphics 画入位图）两种路径，并用 Color Offscreen-Rendered 与 Color Blended Layers 两个调试选项分别定位 GPU/CPU 瓶颈——图形栈的系统性理解。"""),
'ios-033': ('UITableView 性能', """**一句话**：核心是复用——dequeueReusableCell 取回收离屏 Cell 而非新建；卡顿优化围绕「cellForRowAt 里做少事、布局预计算、避免离屏渲染、图片解码异步」展开。

- **复用机制**：滚出屏幕的 Cell 进入复用池，dequeueReusableCell(withIdentifier:for:) 取出重置内容——创建成本只付一次；register(Class/NibName) 免去手动判空
- **cellForRowAt 原则**：只做「填充数据 + 简单配置」；不布局计算、不磁盘 IO、不同步网络；数据预处理放数据源加载阶段（Model→ViewModel 预格式化）
- **高度优化**：固定行高直接 rowHeight；动态高度预估（estimatedRowHeight）+ 缓存已算高度（避免重复算约束求解）
- **渲染优化**：避免离屏渲染（圆角/阴影，见离屏渲染题）；图片异步下载 + 解码放后台 + 缓存（SDWebImage/Kingfisher 自动处理）
- **刷新优化**：局部 reload（reloadRows vs reloadData）；Diffable DataSource 做最小化更新与动画

**加分点**：能讲「setNeedsLayout 与约束求解在滚动时的代价」和预计算高度缓存的具体实现，以及 System Preview/Instruments Core Animation 检测滚动帧率的流程——调过滚动的表才算真优化过。"""),
'ios-034': ('AutoreleasePool', """**一句话**：autorelease 是「延迟释放」标记，对象被加入最近的 AutoreleasePool，池 drain 时统一释放；主线程 RunLoop 每轮自动建池，手动加池主要用于大循环里批量创建临时对象，防内存峰值。

- **机制**：objc_autoreleaseReturnValue/autorelease 把对象交给当前池；@autoreleasepool { } 块结束时 drain（向池内对象发 release）；嵌套池遵循就近原则
- **RunLoop 集成**：主线程每轮事件循环自动 push/pop 一个池——事件处理中的临时对象在事件结束时释放；子线程没有自动池，长驻线程要自己管
- **手动场景**：`for` 循环里创建大量临时对象（解析大 JSON、批量生成图片），包一层 @autoreleasepool 让每轮及时释放，否则内存曲线持续爬升
- **ARC 关系**：ARC 下不用手写 retain/release，但 autorelease 机制仍在；编译器返回值优化（TLS）常消除 autorelease，实际影响多在 C/ObjC 交互与大对象循环
- **排查**：Allocations 里内存持续增长不回落 → 考虑池问题；「无法确定释放时机」的临时对象是主因

**加分点**：能讲 autorelease 的线程栈实现（每线程一个池栈）与编译器返回值优化（arcautorelease 省略）对实际行为的影响——内存管理底层理解分水岭。"""),
'ios-035': ('错误处理', """**一句话**：Swift 用 Error 协议 + throws/try/do-catch 做类型化错误处理——错误是枚举值非异常跳转；rethrows 表示「仅当传入的闭包会抛时本函数才可能抛」。

- **基本结构**：`enum NetworkError: Error { case timeout, badURL }`；`func fetch() throws -> Data`；调用 `do { try f() } catch { }`——catch 按类型匹配（catch NetworkError.timeout），默认隐式 error 绑定
- **相比 ObjC NSError**：类型安全（枚举可解构关联值）、强制处理（try 不接就编译错）、语法内聚；NSError 通过桥接兼容
- **rethrows**：`func map<T>(_ transform: (Element) throws -> T) rethrows -> [T]`——传入的闭包不抛则本函数不需要 try；是「条件性 throws」的编译期标注
- **try 变体**：try?（转 Optional，吞错误）、try!（断言不会抛，崩溃风险）、defer 配合清理
- **设计建议**：可恢复的错误用 throws；不可恢复用 fatalError/断言；异步用 async throws 组合，catch 后映射成统一的业务错误类型（Error 枚举分层）

**加分点**：能讲「try? 会丢失错误信息」的取舍与补救（Result 类型 / 自定义 catch 包装），以及 rethrows 的实际收益（调用侧免 try）——错误处理设计的成熟度。"""),
'ios-036': ('KVO', """**一句话**：KVO 基于键值观察属性变化（ObjC runtime 机制，Swift 需 @objc dynamic 修饰属性），observe(_:options:) 回调注册；因依赖 ObjC 动态特性、API 笨重，Swift 项目多用属性观察器/Combine/KVO 兼容宏替代。

- **原理**：isa-swizzling——注册后运行时把对象 isa 指向生成的子类，重写 setter 插入通知；所以只能观察 @objc dynamic 属性（Swift 属性默认静态分派，无法被 swizzle）
- **Swift 用法**：`@objc dynamic var progress: Double = 0`；`observe(\\.progress, options: [.new]) { obj, change in }` 返回 NSKeyValueObservation token，持有即活着
- **坑**：忘记移除观察（iOS 11+ 的 token 析构自动移除，老 API 需手动）；观察对象被释放后访问崩溃；多次注册重复回调
- **现代替代**：属性观察器 willSet/didSet（同类型内响应）、Combine @Published（类型化响应流）、KVO 宏（Objective-C 互操作场景）
- **适用残留**：监听系统类属性（AVPlayer.rate、NSOperation.progress 等公开 KVO 兼容属性）仍是官方途径

**加分点**：能讲 isa-swizzling 原理（动态子类替换 isa 插入通知）并对比 Combine 的 push 模型——知道机制才能判断何时该用/不该用。"""),
'ios-037': ('willSet/didSet', """**一句话**：willSet/didSet 是存储属性的观察器——赋值前后自动调用（newValue/oldValue 可用），用于响应属性变化；初始化器内的首次赋值不触发，且它们不拦截赋值（值照样被赋上）。

- **时机**：willSet（赋值前，参数 newValue）、didSet（赋值后，参数 oldValue）；任意访问级别；var 存储属性专属（let 不可变无意义，计算属性用 get/set）
- **典型用途**：didSet 同步 UI（UIKit 时代手动刷新）、维护派生状态（改 count 时更新标题）、触发动画；SwiftUI 里不建议（用 @State 驱动）
- **不触发场景**：初始化器中赋值、默认值赋值；「读取后修改」的 inout 场景会触发两次（旧值读新值写）
- **与 KVO 区别**：观察器是本类型内的代码钩子（编译期、无运行时开销），KVO 是外部观察（运行时机制）；观察器不能被外部订阅
- **陷阱**：didSet 里再赋值本属性会递归触发（死循环）；大计算放 didSet 会拖累每次赋值——轻量为主，复杂联动上响应式

**加分点**：能讲「didSet 中修改自身导致递归」的防法（条件分支/标志位），以及 SwiftUI 时代 didSet 大多应被 @State/.onChange( of:) 取代——新旧范式衔接。"""),
'ios-038': ('访问控制', """**一句话**：Swift 五级访问控制从小到大：private（声明作用域内 + 同文件 extension）、fileprivate（同文件）、internal（同模块，默认）、public（跨模块可见但不可继承重写）、open（跨模块可继承可重写）。

- **private**：限于声明及其同文件内的扩展（Swift 4+ 放宽）；最小暴露面
- **fileprivate**：同文件可见——同文件多个类型协作时用
- **internal**：模块内可见，默认级别——App target 内随意，框架外不可见
- **public vs open**：public 类型/成员跨模块可「使用」但不可「子类化/重写」；open 允许外部继承与重写——公开 API 设计要谨慎升级为 open（承诺子类化契约）
- **设计意义**：访问级别是 API 契约的一部分——收窄内部细节、明确扩展点；模块化架构（feature 分库）依赖 internal 隔离实现
- **组合**：`public private(set) var` 对外只读、内部可写；getter/setter 分级控制

**加分点**：能说清 open/public 的设计动机（library evolution 下「可继承性是 API 承诺」），以及模块化重构时 internal 默认隔离的价值——API 设计意识。"""),
'ios-039': ('单例', """**一句话**：Swift 单例 `static let shared = Manager()`——static let 惰性初始化且线程安全（dispatch_once 语义内建），配合 private init 防外部实例化；缺点是全局可变状态带来的耦合与测试困难，能用依赖注入就别滥用。

- **标准写法**：`final class Manager { static let shared = Manager(); private init() }`——static let 由 Swift 保证原子惰性初始化，无需 GCD once
- **为什么线程安全**：static let 的初始化由运行时以 once 语义执行（编译器生成 once token），并发首次访问只初始化一次
- **缺点**：全局可变状态（任何地方可改，数据流不可追踪）；隐藏依赖（函数内部直接用 shared，签名看不出）；测试难 mock（除非暴露协议注入点）；生命周期与 App 同步（无法按场景重建）
- **适用场景**：真正全局唯一且无状态差异的服务（日志、分析 SDK、蓝牙管理器）——Apple 自身大量使用（URLSession.shared、FileManager.default）
- **改良**：对外暴露协议 + 单例作为默认实现，使用者经构造注入——保持便捷又可测试

**加分点**：能给出「单例 + 协议注入」的改良代码，并说明为什么测试里替换 shared 是坏味道（全局状态污染测试隔离性）——架构成熟度标志。"""),
'ios-040': ('响应者链', """**一句话**：触摸事件先经 hit-test 从 window 向下找到「最合适的响应视图」，再沿响应者链（视图 → 父视图 → VC → window → UIApplication）向上传递，直到有人处理或丢弃。

- **hit-test 阶段**：UIWindow 发起 hitTest(point:with:)，递归子视图逐层判断 point(inside:)——被遮挡/关闭交互/alpha 过低的视图被跳过；命中最上层子视图成为第一响应者
- **响应者链顺序**：第一响应者 view → superview → ... → 根视图 → VC → VC 的 view superview（present 场景到 presenting VC）→ UIWindow → UIApplication → UIApplicationDelegate
- **传递机制**：touchesBegan 等默认实现调用 super 即向上传递；重写但不调 super 则截断事件
- **定制点**：重写 hitTest 命中扩大点击区；isUserExclusive 控制穿透；gesture recognizer 与触摸的竞争（simultaneous 识别、cancelsTouchesInView）
- **与应用**：自定义控件的事件兜底、keyboardDismiss 的 target 为 nil（沿链寻找处理者）、CoreMotion/远控事件同样走响应链

**加分点**：能讲 hitTest 与 point(inside:) 的重写场景（扩大热区、穿透层），以及手势识别器与响应链的交互时序（gesture 先候选、cancelsTouchesInView 触发 touchesCancelled）——事件系统的完整图景。"""),
'ios-041': ('frame、bounds 与 center', """**一句话**：frame 是视图在「父视图坐标系」中的位置与大小，bounds 是在「自身坐标系」中的大小与原点（默认 (0,0)）——改 bounds.origin 相当于平移自身坐标系内容（scrollview 滚动就是这样做的）。

- **frame**：相对父视图——定位用；旋转视图后 frame 是「包住旋转结果」的外接矩形（不再等于 bounds 尺寸）
- **bounds**：自身坐标系——内部子视图布局与绘制以它为参照；size 变化触发内部重排（autoresizing/约束）
- **bounds.origin 的妙用**：改 origin = 内容反向滚动；UIScrollView 的 contentOffset 本质就是 bounds.origin；「放大镜」效果也靠负 origin
- **使用准则**：外部定位/动画用 frame；内部布局（子视图、绘制）用 bounds；Auto Layout 时代直接改 frame 会被约束覆盖，动画时用 transform 或约束常量
- **center**：bounds 中心在父坐标系的位置——旋转动画的锚点操作常用

**加分点**：能解释「旋转后 frame 与 bounds 尺寸不一致」的具体数字（正方形旋转 45° 后 frame 变大 √2 倍），以及为什么动画推荐改 bounds 而非 frame——几何语义的精确掌握。"""),
'ios-042': ('Safe Area', """**一句话**：Safe Area 是系统划定的「不被状态栏、刘海、圆角、Home 指示条遮挡」的区域；布局一律基于 safeAreaLayoutGuide，让同一套约束适配所有机型与横竖屏。

- **来源**：UIView.safeAreaInsets（UIEdgeInsets）由系统按设备/状态栏/键盘变化自动计算；safeAreaLayoutGuide 是约束用的代理锚点
- **基本用法**：约束锚到 safeAreaLayoutGuide.topAnchor/bottomAnchor 而非 view 本身；内容自然避开刘海与 Home 条
- **动态变化**：竖横屏切换、键盘弹出、状态栏变化都改变 insets；系统自动重新布局（约束到 guide 的自动适配）；监听 safeAreaInsetsDidChange 做自定义响应
- **特殊场景**：全屏图片/背景希望延伸到安全区外（边缘到边缘约束直接锚 view）；scrollView 内容 inset 联动（contentInsetAdjustmentBehavior 自动处理）；键盘的 insets 融合
- **历史**：topLayoutGuide/bottomLayoutGuide（iOS 11 前）→ safeAreaLayoutGuide 统一取代

**加分点**：能讲 keyboard 与 safeArea 的叠加关系（键盘也算入 insets），以及 additionalSafeAreaInsets 让容器子视图自定义安全边距——布局系统细节。"""),
'ios-043': ('Instruments', """**一句话**：Instruments 是 Xcode 的性能剖析套件——Time Profiler 定位 CPU 卡顿热点，Allocations/Leaks 查内存分配与泄漏，Core Animation 看渲染帧率与离屏渲染；配合 Xcode 自带的 Memory Graph 与 Debug Navigator 使用。

- **Time Profiler**：定时采样调用栈——看主线程耗时函数、卡顿热点；注意「采样是统计不是全量」，关注聚合后的耗时占比；System Trace 看线程调度与系统调用
- **Allocations**：对象分配曲线与来源——找内存峰值场景、反复分配（循环里创建大对象）；配合 Mark Generation 对比增量定位「只增不减」的存活对象
- **Leaks**：检测无引用可达却未释放的对象（引用循环的直接证据）；循环引用往往 Leaks 直接报，若被系统持有则需 Memory Graph 人工分析
- **Core Animation**：帧率、离屏渲染标记（黄块）、混合层；配合 ColorDebug 选项定位 GPU 瓶颈
- **工作流**：先 Xcode Debug Navigator 粗看（CPU/内存/能耗概览）→ Instruments 深挖 → Memory Graph/断点验证结论 → 修复后回归对比

**加分点**：能描述一次完整排查案例（滚动卡顿 → Time Profiler 找到主线程图片解码 → 移后台解码 → 帧率恢复），并知道 os_signpost 埋点配合 Instruments 测区间耗时——工具链实战水平。"""),
'ios-044': ('数据竞争', """**一句话**：多个线程无保护地读写同一可变数据就是数据竞争（结果未定义）；手段按推荐度：Swift actor > 并发队列 barrier 读写 > 串行队列 > NSLock/os_unfair_lock > DispatchSemaphore——能从语言层面消除就别靠纪律。

- **判断**：同一数据至少一个写者 + 多线程无同步访问；症状是偶发崩溃（EXC_BAD_ACCESS）、数据错乱、难以复现——「偶发」本身就是数据竞争的签名
- **actor**（首选）：编译器强制串行化访问，await 排队；新代码一律优先
- **GCD barrier 模式**：并发队列 + 读 async 并发、写 barrier 独占——多读单写经典；串行队列则读写全排队（更简单但吞吐低）
- **锁**：os_unfair_lock（轻量首选）、NSLock（面向对象）、pthread_mutex；注意递归场景 NSRecursiveLock；锁粒度尽量小、避免嵌套锁（死锁）
- **Semaphore**：计数同步，也可做限流；误用 wait/signal 配对会产生死锁
- **检测**：Thread Sanitizer（TSan）静态运行检测；Xcode 16 的 Swift 6 严格并发检查把竞争变成编译错误

**加分点**：能说出 Swift 6 严格并发（Sendable 检查、默认 actor 隔离）如何把运行时事故变成编译期错误，以及 barrier 方案与读写锁的等价性——并发安全的现代化认知。"""),
'ios-045': ('启动优化', """**一句话**：启动分 pre-main（dyld 加载动态库、rebase/bind、ObjC 类注册、+load）与 main 之后（didFinishLaunching 到首帧渲染）——优化思路：减动态库、减类与 +load、延后非首屏任务、首帧只做必要的事。

- **pre-main 阶段**：动态库数量（每个 dylib 有加载/符号绑定成本，减少第三方动态库、合并自建库）；减少 ObjC 类/分类/+load（类注册耗时线性于数量）；静态初始化器少写
- **main 之后**：didFinishLaunching 里只留「首屏必需」——SDK 初始化延后/异步、启动任务分级（首帧前/首帧后/空闲时）；首页 VC 布局精简、数据本地预热
- **度量**：MetricKit 与 App Start Instrument；自己埋点（进程时间戳 → 首帧渲染完成）分阶段打点定位瓶颈；watchdog 超时（启动过长被杀）是底线红线
- **手段清单**：二进制重排（order file 优化 page fault，收益有限但面试爱问）、懒加载单例、避免启动时同步 IO/网络、启动图缓存首屏数据
- **多阶段启动框架**：任务依赖图（有向无环）调度启动任务（类似 AppLaunchEngine 思路）

**加分点**：能讲 dyld 2→3（懒加载→全量加载）、launch closure 缓存对启动的影响，以及「二进制重排为何能减少缺页中断」的原理——底层机制层面的深度。"""),
'ios-046': ('签名', """**一句话**：Apple 强制代码签名——用私钥签出证书证明开发者身份，Provisioning Profile（描述文件）把「证书 + App ID + 设备列表」打包授权安装；没有有效签名，真机装不上、上架进不去。

- **证书**：Xcode/账号中心生成 CSR → Apple 签发开发证书（真机调试）或分发证书（App Store/Ad Hoc/企业）；私钥在开发机 Keychain，证书是公钥背书
- **Provisioning Profile**：三种——Development（证书+设备 UDID 列表）、Ad Hoc（分发证书 + 设备列表、不经商店）、App Store（分发证书、无设备限制）；描述文件内嵌到 App 一起签名
- **签名校验链**：安装/启动时 iOS 校验描述文件有效、证书链到 Apple 根、代码哈希未被篡改；企业证书的信任流程同理
- **实践**：Xcode 自动管理签名（Automatic Signing）覆盖大多数场景；CI 需 match/fastlane 管理证书与描述文件；团队证书共享与过期是常见事故源
- **App Store 流程**：archive → 上传（App Store Connect）→ 重签（Apple 重签分发版）→ TestFlight/上架

**加分点**：能讲 entitlements 与描述文件的关系（能力授权嵌在 profile 内）、以及 why iOS 不像 Android 可侧载——平台安全模型的根因理解。"""),
'ios-047': ('App Thinning', """**一句话**：App Thinning 让 App Store 按用户设备下发精简包——Slicing 只给对应架构与分辨率资源、On-Demand Resources 按需下载资源、Bitcode（已废弃）曾让 Apple 重编译优化；目标是每个用户只下载「自己需要」的部分。

- **Slicing**：同一个 asset catalog 构建出多套变体（arm64 only、对应 scale 的图片），App Store 按设备下发对应切片——含 @3x 图的包不会发给 2x 设备
- **On-Demand Resources（ODR）**：资源打 tag 托管在 Apple CDN，首次用到再下载（关卡资源、皮肤），用完可清——首包显著变小
- **Bitcode**：上传中间码由 Apple 按设备重编译优化；Xcode 14 起废弃（App Store 签名链变化）
- **收益**：下载体积减小（用户转化率直接相关）、磁盘占用小；开发期无感（本地构建不 thinning），TestFlight/App Store 分发才生效
- **配合手段**：asset catalog 而非裸图、按架构裁剪第三方库、App 剪空（无用架构 strip）

**加分点**：能区分「下载体积 vs 安装体积 vs 运行内存」三个口径，并说出 ODR 的缓存策略与离线场景风险——发版工程化的细节认知。"""),
'ios-048': ('APNs', """**一句话**：远程推送链路：App 请求授权并从 APNs 拿 deviceToken → 上报业务服务端 → 服务端用证书/Auth Key 调 APNs 接口发负载 → APNs 推到设备 → 系统展示/回调 App 处理。

- **客户端**：requestAuthorization（alert/badge/sound）→ registerForRemoteNotifications → didRegisterForRemoteNotifications 拿 token（随环境变化需每次上报刷新）→ 处理 didReceive 前台呈现与点击响应
- **服务端**：HTTP/2 APNs API（p8 Auth Key 推荐替代 p12 证书，一年一换变长期有效）；负载 aps 字典（alert/badge/sound/content-available）；发错环境（sandbox/production）收不到
- **静默推送**：content-available=1 唤醒 App 做后台下载（受系统节流、电池策略约束，不可依赖）
- **通知扩展**：Notification Service Extension 可在展示前解密/下载富媒体附件；Content Extension 自定义展示 UI
- **注意**：token 是设备+App 维度、换设备/重装会变；点按冷启动的路由处理（userinfo → 深链）是常见 bug 点；iOS 通知授权率影响触达

**加分点**：能讲 APNs 的 QoS 语义（新消息可能挤掉旧的 coalescing）、以及 p8 key 的多 App 复用优势——推送系统运维级别的理解。"""),
'ios-049': ('GCD Barrier', """**一句话**：并发队列 + barrier 实现「多读单写」：读操作 async 并发执行互不阻塞，写操作 async(flags: .barrier) 排它——barrier 等前面任务全完成、自己执行期间后续任务全部等待。

- **模式**：`queue.async { read }` 并发读；`queue.async(flags: .barrier) { write }` 独占写——等价于读写锁但无锁开销
- **原理**：barrier 任务提交后，队列先等已提交任务跑完，barrier 独占执行，完成前新任务不启动（并发队列上 barrier 是队列级语义）
- **约束**：必须用自定义并发队列——global 队列是共享资源，barrier 会影响全系统任务（也可能不生效），禁止
- **对比方案**：串行队列（更简单，读写都串行、吞吐低）；os_unfair_lock/NSLock（同步阻塞，适合临界区很短）；actor（Swift 并发首选，语言级）
- **同步取值**：读需要返回值时 `queue.sync { value }`——注意别在 barrier 写内 sync 读同一队列（死锁）

**加分点**：能写出完整的多读单写容器封装（getter queue.sync / setter barrier async），并讨论「读多写少才划算、写多退化为串行」的性能边界——并发设计权衡能力。"""),
'ios-050': ('枚举与关联值', """**一句话**：Swift 枚举是一等类型——可带关联值（每个 case 携带不同数据）、原始值、方法与计算属性，配合 switch 模式匹配成为建模「有限状态」的首选工具。

- **关联值**：`enum NetworkResult { case success(Data, Int); case failure(Error) }`——不同 case 可携带不同类型与数量的数据（C 枚举/Java enum 都做不到）；switch 解构 `case .success(let data, _)`
- **原始值**：`enum Direction: String { case north = \"N\" }`——同类型默认值；rawValue/init(rawValue 可失败构造)
- **能力**：可加方法/计算属性/协议遵守（如自定义 Error 枚举、Codable 枚举）；递归枚举（indirect）建树结构
- **建模实践**：状态机（loading/loaded/failed 互斥状态）、API 结果、导航目标——比 bool 标志位 + 多个可选值更能防非法状态
- **与 Optional/Result 的关系**：Optional 和 Result 本身就是枚举——理解枚举就理解了 Swift 的错误与空值体系

**加分点**：能说出「关联值枚举 + exhaustive switch」的编译期防漏收益（加 case 全项目编译报错定位处理点），以及 indirect 枚举实现 AST 的例子——建模能力的体现。"""),
'ios-051': ('Swift 协议默认实现与面向接口', """**一句话**：把服务抽象成协议，使用者只依赖协议并通过构造函数接收实例——生产注入真实实现，测试注入 Mock，实现可测试的解耦（依赖倒置原则）。

- **步骤**：① 定义协议 `protocol UserService { func fetchUser(id:) async throws -> User }`；② 生产实现 URLSessionUserService；③ ViewModel 构造注入 `init(service: UserService)`；④ 测试传 MockUserService 返回固定数据
- **注入方式**：构造注入（首选，依赖不可变）、属性注入（可变场景）、环境注入（SwiftUI EnvironmentValues/@EnvironmentObject）
- **测试收益**：Mock 不发真实请求——快、稳定、可模拟错误与边界；配合 protocol Stub 断言调用次数
- **工程化**：组装根（composition root）集中创建依赖图；大项目用轻量 DI 容器或 Factory/Swinject；避免「协议泛滥」——只有一个实现且无测试需求的简单类不必抽象
- **SwiftUI 场景**：Environment + 协议类型注入，Preview 天然受益（预览注入假数据）

**加分点**：能现场写 ViewModel 单测（async Mock + 断言 @Published 状态），并说出「依赖注入 ≠ 需要 DI 框架」的克制观点——测试架构的务实认知。"""),
'ios-052': ('UIKit 与 SwiftUI 互操作', """**一句话**：SwiftUI 包 UIKit 用 UIViewRepresentable/UIViewControllerRepresentable（实现 makeUIView/updateUIView）；UIKit 包 SwiftUI 用 UIHostingController（或 iOS 16+ UIHostingConfiguration）——双向桥接让存量代码渐进迁移。

- **SwiftUI → UIKit**：`struct MapView: UIViewRepresentable`——makeUIView 创建、updateUIView 按状态更新（ Coordinator 处理 delegate 回调，避免闭包循环）；Coordinator 模式是关键
- **Coordinator**：中间人持有 delegate 实现，回传数据给 SwiftUI 状态（如 scrollViewDidScroll → Binding）——理解它是 Representable 的难点
- **UIKit → SwiftUI**：UIHostingController(rootView:) 把 SwiftUI 视图塞进 UIKit 层级（可整体页面或局部）；UIHostingConfiguration 让 UICollectionViewCell 直接渲染 SwiftUI 内容
- **数据流**：SwiftUI 的 ObservableObject 在 UIKit 里也能订阅（objectWillChange sink）；EnvironmentObject 跨桥接可用
- **迁移策略**：新页面 SwiftUI、复杂存量页 UIKit、混合页局部 Representable；不要为了用 SwiftUI 重写稳定的老代码

**加分点**：能讲 Coordinator 为什么必要（Representable 结构体不能当 delegate——值类型无法持有可变 delegate 契约），以及 NSHostingView 在 Mac 场景的对应物——桥接层的真实理解。"""),
'ios-053': ('状态管理选型', """**一句话**：SwiftUI 时代首选内置体系——局部 @State、父子 @Binding、页面级 @StateObject VM、全局 @EnvironmentObject；复杂异步流上 Combine/async；不必引入 Redux 类重型框架，按作用域分层选型。

- **局部**：@State（私有 UI 状态）、@Binding（父子共享）——覆盖大部分场景
- **页面/模块级**：@StateObject + ViewModel（ObservableObject + @Published）——业务状态、可测试
- **全局/跨模块**：@EnvironmentObject 或单例 ObservableObject——会话、设置；注意刷新粒度（所有订阅视图都会重绘，大对象拆分）
- **UIKit 存量**：MVVM + Combine（sink 绑定）或 RxSwift（存量项目）；MVC 简单页面依然合理
- **数据流心智**：单向数据流（状态 → 视图渲染 → 事件 → 修改状态）；避免双向散弹式修改（多处直改全局状态）
- **选型原则**：作用域越小越好、能内置不引库、刷新粒度可控、可测试性优先

**加分点**：能按「状态作用域 × 生命周期」给决策树，并指出 @EnvironmentObject 粗粒度刷新的拆分方案（多个小 ObservableObject / @Observable 宏的属性级追踪）——体系化选型能力。"""),
'ios-054': ('沙盒', """**一句话**：每个 App 有独立沙盒目录：Documents（用户数据、可备份）、Library/Caches（可重建缓存、不备份）、Library/Application Support（重要数据、可备份）、tmp（临时文件系统可清）——按「重要性 + 可重建性」选择存放位置。

- **Documents/**：用户创建或不可重建的数据；iTunes/iCloud 备份包含；路径 NSSearchPathForDirectoriesInDomains(.documentDirectory, …)
- **Library/Caches/**：可随时重新下载/生成的缓存（图片缓存、网络缓存）；不备份；系统磁盘紧张时可清除——缓存类一律放这
- **Library/Application Support/**：App 运行所需的持久数据（数据库文件、配置），可备份但用户不直接访问——Core Data 默认位置
- **tmp/**：临时文件，系统随时清理，不备份；用完即删
- **规则**：大于一定尺寸且可重建的文件应设置「不备份」标记（URLResourceValues.isExcludedFromBackup）避免备份审查问题；敏感文件考虑 NSFileProtection 加密
- **读自身沙盒无需权限**；访问其他 App/系统目录被拒——这就是「沙盒」的本义

**加分点**：能讲「App 沙盒 + entitlement 扩展访问」的安全模型，以及文件保护级别（NSFileProtectionComplete 与解锁可用性的权衡）——数据存储的安全视角。"""),
'ios-055': ('图片异步加载与缓存', """**一句话**：列表加载网络图片的核心是「异步下载 + 后台解码 + 两级缓存 + 复用错位处理」——主流库 SDWebImage/Kingfisher 已封装全套，理解每个环节才能调优。

- **异步下载**：主线程同步下载/解码必卡；URLSession 异步 + 完成回调回主线程赋值
- **后台解码**：UIImage 的 PNG/JPG 解码发生在首次渲染（主线程！），大图解码耗时是卡顿主因——强制解码（downsample/预解码）移到后台；大图先降采样到目标尺寸再解码
- **缓存**：内存缓存（NSCache/LRU，快速命中、低内存自动清）+ 磁盘缓存（按 URL 指纹存文件）；命中顺序 内存 → 磁盘 → 网络
- **列表复用问题**：Cell 复用导致慢请求的图错位显示——请求带 cell 身份校验、滚动时取消无关请求（Kingfisher 自动）、占位图过渡
- **附加**：下载失败重试与超时、动画图（GIF 帧缓存）、渐进式加载（渐进 JPEG/WebP）、预取（prefetchDataSource 提前加载即将滚入的图）

**加分点**：能讲「解码比下载更贵」的原因（PNG 解压到位图内存 = 宽×高×4 字节）与降采样方案（ImageIO 的 kCGImageSourceThumbnail），这是图片优化最深也最常被追问的一层。"""),
'ios-056': ('拷贝', """**一句话**：值类型赋值即逻辑拷贝（标准库类型有 COW 写时复制优化），class 是引用共享；让 class 支持拷贝需实现 NSCopying（copy 返回新实例）——Swift 新代码也可自定义 copy 方法。

- **值类型**：struct/enum/String/Array 等赋值传参产生独立副本；实际内存延迟到修改时复制（COW，isKnownUniquelyReferenced 实现）——值语义 + 性能兼得
- **引用类型**：class 赋值只复制引用（8 字节指针）；一处修改处处可见；需要独立副本时必须显式拷贝
- **NSCopying**：`class P: NSCopying { func copy(with zone:) -> Any { return P(field: self.field) } }`——浅拷贝字段；含引用字段需决定深/浅策略；ObjC 桥接类型（NSArray copy）遵循此协议
- **NSMutableCopying**：可变/不可变对（NSString/NSMutableString）的协议——copy 得不可变、mutableCopy 得可变
- **实践**：Swift 优先 struct（天然拷贝语义）；需要深拷贝的大对象考虑 COW 封装；别用 copy 伪装值语义——接口上直接用 struct 更清晰

**加分点**：能讲 COW 的实现手法（内部 class buffer + isKnownUniquelyReferenced 判断引用数），以及「浅拷贝嵌套引用导致意外共享」的经典 bug——内存语义细节。"""),
'ios-057': ('前后台切换', """**一句话**：进后台系统只给约 5 秒（可申请延长至 ~30 秒）收尾——保存状态、暂停动画/定时器/网络轮询、释放可再生的资源；未完成任务用 beginBackgroundTask 申请后台时间，长任务（音视频、定位、下载）需对应后台模式。

- **进后台清单**：didEnterBackground/scenePhase .background——持久化用户状态与草稿、停 UI 动画与 Timer、取消或暂停网络、释放图片缓存等可再生内存（降低被系统杀概率）
- **后台时间**：`beginBackgroundTask` 申请延长（expiration handler 里必须 endBackgroundTask，否则被强杀）；适合收尾上传/保存
- **回前台**：willEnterForeground——恢复被暂停的逻辑、刷新过期数据（后台期间数据可能已失效）
- **后台模式**（Capability）：audio（播放中）、location（持续定位）、fetch（系统调度取数）、remote-notification（静默推送触发）、processing（BGProcessingTask 长任务）——声明了才有权限，滥用拒审
- **挂起风险**：Suspended 后随时被杀且无回调——所有「必须保住」的状态都在进后台时就写盘

**加分点**：能讲 BGTaskScheduler（BGAppRefreshTask/BGProcessingTask）的系统调度模型与约束条件（充电/网络），以及「后台任务拿不到就丢数据」的防御性设计——生命周期工程化经验。"""),
'ios-058': ('some 与 any', """**一句话**：some T 是不透明类型——编译器与调用方都知道「某个固定具体类型」但不暴露名字（静态分派、零开销、支持关联类型约束）；any T 是存在类型——运行时装箱的「任意遵守者」（动态分派、有间接开销）；SwiftUI 的 body 用 some 是为了保留具体类型优化。

- **some**：`func make() -> some Shape`——所有返回路径同一具体类型（编译器推断），调用方拿到的是该具体类型（性能等同泛型）；Swift 5.7 后也可用于参数（`some Sequence<Int>`）写法更自然
- **any**：`var shape: any Shape`——可存任意遵守者并可换；内部是存在容器（装箱 + witness/类元数据动态分派）；换类型时才能用 any
- **SwiftUI 的选择**：body 返回 some View——每次 body 计算产生一个确定类型，框架可静态展开布局、无装箱开销；若返回 any View，每次都要动态分发且关联类型丢失
- **取舍口诀**：类型固定用 some（性能/类型信息），需要多态存储用 any（灵活性/开销）；Swift 6 对 any 有显式要求（提示写 any P）
- **关联类型**：some 保留关联类型（可 `some Collection<Int>`），any 下关联类型被擦除需访问受限

**加分点**：能讲「不透明类型 = 编译期泛型糖」与「存在类型 = 运行时协议值」的本质区别，以及 SwiftUI some View 在不同分支返回不同类型会编译错的原因（some 要求类型唯一）——类型系统的深水区。"""),
'ios-059': ('UITableViewDiffableDataSource', """**一句话**：UITableViewDiffableDataSource 用「快照（NSDiffableDataSourceSnapshot）」描述列表完整状态——apply 快照时框架自动 Diff 出增删移动并带动画，替代手写 indexPath 计算与 performBatchUpdates。

- **旧方案痛点**：numberOfRows/cellForRowAt + 手动增删行、计算 indexPath、批量更新错一步就崩溃（attempt to delete row X from section 0 which only contains Y）——常年事故源
- **新方案**：构建快照（appendSections/appendItems）→ apply(snapshot, animatingDifferences: true)；框架比较新旧快照的唯一标识自动算最小变更
- **要求**：Item 必须可标识（Hashable/Identifier 类型）；用稳定 id（数据库主键）而非 index——删除插入动画才正确
- **能力**：分区/条目移动（moveItem）、重载单条（reloadItems）、分区重排、异步 apply（并发安全）；UICollectionView 同款 API
- **配合**：与 Core Data（NSFetchedResultsController 变化 → 重建快照）、Diff 算法思想与 RecyclerView/React List 同源

**加分点**：能讲快照 apply 的线程语义（iOS 15+ 异步安全）与「reload 丢失 cell 状态」的细节差异（reloadItems 会重置 cell），以及为什么 id 稳定性决定动画正确性——现代 UIKit 列表开发的标志。"""),
'ios-060': ('属性包装器', """**一句话**：@propertyWrapper 把「读写逻辑」封装进独立类型——被标注的属性实际存为包装器实例，通过 wrappedValue 读写、projectedValue 暴露附加能力；@State/@AppStorage/@Published 都是它。

- **机制**：`@propertyWrapper struct Clamped<T> { var wrappedValue: T { get set } }`；使用 `@Clamped(0...100) var progress: Int`——赋值经包装器拦截（校验/转换/同步存储）
- **wrappedValue/projectedValue**：wrappedValue 是本体；projectedValue（$ 前缀）暴露衍生能力——@Published 的 $x 是 Publisher、@State 的 $x 是 Binding
- **系统实现**：@AppStorage 包装 UserDefaults 读写 + 变更刷新视图；@State 包装框架管理的存储；@Published 在 willSet 发 objectWillChange
- **自定义场景**：Clamped（范围钳制）、UserDefaultsBacked（本地持久化）、LazyLoading、格式化存储；构造参数用 init(wrappedValue:) 传入
- **限制**：不能用于 lazy/weak 语义混杂的怪场景；包装器自身状态要考虑值类型复制行为；多包装器叠加顺序有讲究

**加分点**：能手写一个带 projectedValue 的包装器（如 @UserDefault 返回 Publisher 用于绑定），并说出 @State 为什么必须由框架持有存储（视图结构体重建不能丢）——属性包装体系的通透理解。"""),
'ios-061': ('内存警告', """**一句话**：系统内存紧张时发 didReceiveMemoryWarning（VC）与 UIApplication.didReceiveMemoryWarningNotification——应释放可重建资源（图片缓存、临时数据、离屏预览），未响应警告的 App 会被 Jetsam 直接杀掉。

- **触发**：系统整体内存压力（不只本 App 高占用）；收到后若不释放，Jetsam 按内存水位优先级杀进程（后台 App 先杀）
- **该释放什么**：可重建/可重新加载的——图片内存缓存（SDWebImage 自动清）、非当前页面的数据缓存、预计算结果、动画资源；**不该释放**——用户正在编辑的内容、不可恢复的会话状态（先落盘再放）
- **响应方式**：VC 重写 didReceiveMemoryWarning；监听 Notification 做全局缓存清理；NSCache 天然「低内存自动清空」——缓存类首选它而非 Dictionary
- **排查**：Xcode 模拟内存警告（Debug → Simulate Memory Warning）；Instruments/Instruments-Allocations 看峰值；MetricKit 的内存事件报告线上真实压力
- **预防**：图片降采样（解码内存是大头）、autorelease pool 批量释放、限制缓存上限（cost 限制的 NSCache）

**加分点**：能讲 Jetsam 的内存水位与优先级机制（前台 > 后台、占用越大越先杀）、以及「收到警告时清掉用户输入数据」这种反面案例的防御设计——线上稳定性视角。"""),
'ios-062': ('MainActor', """**一句话**：@MainActor 是 Swift Concurrency 的全局主执行者——标注的类型/方法/属性被编译器保证在主线程执行；UI 更新（UIKit/SwiftUI）必须主线程，用它替代手写 DispatchQueue.main.async，把「跑错线程」变成编译错误。

- **用法**：`@MainActor class VM {}`（整个类型）、`@MainActor func reload()`（单方法）、Task { @MainActor in }（单个任务块）；SwiftUI View body 天然 MainActor
- **跨并发域**：非隔离代码调用 MainActor 方法必须 await（切到主线程执行）——await 是「线程切换」的显式信号
- **与 GCD 对照**：以前 `DispatchQueue.main.async { self.label.text = ... }`，现在 VM 标 @MainActor 后直接赋值——顺序更直白、遗漏更少
- **数据竞争防御**：UI 状态全部隔离在 MainActor，后台数据经 Sendable 检查后传入——编译期保证 UI 层无竞争
- **注意**：MainActor 里做重活同样卡 UI（隔离 ≠ 自动异步）；重计算仍要放后台 Task/actor，只在 UI 回包时切回

**加分点**：能讲 MainActor.run 的临时切换用法与 MainActor.assumeIsolated 桥接旧回调代码的场景，以及「await 切线程的调度成本」的性能意识——Swift 并发落地的真实细节。"""),
'ios-063': ('WKWebView', """**一句话**：原生→H5 用 evaluateJavaScript 执行 JS/传参；H5→原生 用 WKScriptMessageHandler（H5 调 webkit.messageHandlers.xxx.postMessage，原生接收）——双向桥接配合 URL Scheme 兜底。

- **原生→H5**：`webView.evaluateJavaScript(\"window.app.onNative(data)\")`——执行任意 JS 并取返回值；Swift 5.5+ 有 callAsyncJavaScript 支持参数对象与 await
- **H5→原生**：`webView.configuration.userContentController.add(self, name: \"bridge\")`；H5 侧 `webkit.messageHandlers.bridge.postMessage({...})`；原生在 userContentController(_:didReceive:) 收到（message.body 可传 JSON 字符串）
- **生命周期**：KVO 监听 estimatedProgress/title/url；WKNavigationDelegate 控制跳转（拦截 URL Scheme 做路由）；释放要清理 userContentController 的 handler（removeScriptMessageHandler，防泄漏）
- **与 UIWebView 差异**：WKWebView 独立进程（内存独立、更安全）、Nitro JS 引擎更快；UIWebView 已废弃
- **安全**：JS 注入面（慎用 evaluateJavaScript 拼接字符串）、allowFileAccess、Cookie 同步（WKHTTPCookieStore）、postMessage 数据校验

**加分点**：能讲 handler 泄漏的原因（userContentController 强持有 self）与 [weak self] + removeScriptMessageHandler 的标准解法，以及 H5 冷启动速度优化（离线包/预加载）——混合开发的实战深度。"""),
'ios-064': ('MVC 在 UIKit 中的演变', """**一句话**：Apple MVC 中 ViewController 同时干「控制 + 视图协调 + 数据源 + 布局」四份工，极易膨胀成 Massive VC；MVVM 把「展示逻辑与状态」抽给 ViewModel（可测试），View 只绑定渲染——本质是职责拆分而非银弹。

- **Massive VC 成因**：UIKit 的 VC 天然是「根协调者」——dataSource/delegate、网络回调、导航、布局、动画全堆进来；1k+ 行 VC 是常态
- **MVVM 拆法**：ViewModel 接管展示状态（格式化数据、列表模型、loading/error）与业务动作；VC/View 只剩绑定与转发；VM 不 import UIKit → 纯 Swift 单测
- **其他路线**：MVP（Presenter 接管逻辑、View 变被动接口）、VIPER（模块化拆 Router/Interactor/Presenter/Entity/Wireframe，重但清晰）、TCA（函数式单向数据流）
- **警惕**：架构迁移不等于变好——MVVM 的 VM 也会 Massive（把 VC 的活换个地方干）；关键是持续拆职责、依赖注入、状态收敛
- **SwiftUI 影响**：状态驱动天然削减「手动同步代码」，@State/@StateObject + 环境注入让轻架构重新够用

**加分点**：能讲「Massive VC 的根因是 UIKit API 设计把数据源/代理绑在 VC 上」而非 MVC 本身，并给出用子 VC/独立 DataSource 类先拆再上 MVVM 的渐进路径——架构演进的工程判断。"""),
'ios-065': ('defer 与 guard', """**一句话**：guard 提前退出处理非法条件（else 必须返回，成功变量在后续作用域可用），defer 在函数返回前逆序执行清理（无论正常/异常路径）——一个收敛错误路径，一个保证资源成对释放。

- **guard**：`guard let x = opt else { return }`——不满足就退出；解包后的变量在 guard 之后的整个作用域可用（if let 只在块内）；适合「先排除非法，主逻辑不缩进」的卫语句风格
- **defer**：`defer { file.close() }`——注册后函数任何出口（return、throw、break 出作用域）都执行，多个 defer 逆序（后注册先执行，与资源申请顺序对称）；成对操作（lock/unlock、begin/end）必配 defer
- **组合场景**：guard 提前 return 前，defer 保证已打开的资源照样关闭——两者一起消灭「多出口遗漏清理」这类 bug
- **细节**：defer 内不能 return/throw 影响函数结果；defer 在函数作用域（非块作用域）；Swift 并发里 defer 仍在 Task 函数边界生效
- **可读性**：guard 早退让主流程零缩进（Apple 官方推荐的「黄金路径」风格）；滥用 defer 超过两三个时考虑拆函数

**加分点**：能讲 defer 与 throw 的执行时序（错误抛出路径同样执行 defer，资源不泄漏）、以及 guard else 块中必须转移控制（return/throw/continue）的编译检查——语言细节的准确度。"""),
}
