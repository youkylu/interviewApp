# -*- coding: utf-8 -*-
"""按 key 批量重写 seed_android.json 的 answer 字段。
用法：python3 patch_android.py   （可分批追加 PATCH 后重复运行，幂等）
"""
import json

P = '/Users/youky/WorkBuddy/interview/shared/src/commonMain/composeResources/files/seed_android.json'

data = json.load(open(P, encoding='utf-8'))
by_key = {q['key']: q for q in data}
assert len(by_key) == len(data), 'key 有重复，中止'

PATCH = {}

PATCH['android-001'] = """**一句话**：Activity 从创建到销毁依次走 onCreate → onStart → onResume → onPause → onStop → onDestroy，被遮挡后返回还有 onRestart。

- **onCreate**：创建，setContentView + 初始化，只走一次
- **onStart**：变为可见；**onResume**：变为可交互，进入前台
- **onPause**：失去焦点但可能仍可见（如弹窗式 Activity）。必须快——它阻塞新界面展示，只做保存轻量状态、停动画
- **onStop**：完全不可见，适合停较重的操作
- **onDestroy**：销毁释放资源；**onRestart**：从 onStop 恢复时先走它再走 onStart

**加分点**：onPause 与 onStop 的核心区别是「是否还可见」；旋转屏幕等配置变更会走 onDestroy → onCreate 重建，数据应交给 ViewModel / SavedStateHandle 保存，而不是靠成员变量。"""

PATCH['android-002'] = """**一句话**：Fragment 比 Activity 多出 onAttach、onCreateView、onViewCreated、onDestroyView 等视图相关的回调，且整体生命周期跟着宿主 Activity 走。

- **onAttach**：与宿主 Activity 绑定
- **onCreateView / onViewCreated**：创建视图，ViewBinding 初始化放这里
- **onDestroyView**：视图销毁但 Fragment 实例还在（如加入返回栈）——这里必须置空 binding 引用，是 Fragment 经典内存泄漏点
- **联动关系**：宿主 onPause 时它所有 Fragment 一并 onPause；Fragment 永远不会比宿主「更活跃」

**加分点**：正因为视图与实例生命周期分离，官方推荐在 onViewCreated 观察 UI 数据、用 viewLifecycleOwner 而非 this 作为 LifecycleOwner，避免观察者挂在实例上造成泄漏或重复回调。"""

PATCH['android-003'] = """**一句话**：ViewModel 解决「配置变更导致数据丢失」和「异步回调持有 View 引发泄漏」两个问题，屏幕旋转后数据还在是因为它存在 ViewModelStore 里，不随 Activity 重建而销毁。

- **原理**：旋转时 Activity 销毁重建，但系统把旧的 ViewModelStore 转交给新实例，ViewModel 原样复用
- **边界**：只在配置变更中存活；用户主动退出或进程被杀（低内存）仍会丢——关键字段要用 SavedStateHandle 或 onSaveInstanceState 兜底
- **纪律**：ViewModel 不持有 Activity/View/Context 引用（需要 Context 用 AndroidViewModel 的 Application）

**加分点**：ViewModelStoreOwner 抽象让 Fragment 之间也能用 activityViewModelScope 共享同一个 ViewModel，做跨页面共享数据。"""

PATCH['android-004'] = """**一句话**：LiveData 是生命周期感知的黏性持有器但只能在主线程更新；StateFlow 是协程原生的状态流，能力更强，所以新项目更推荐 StateFlow。

| 维度 | LiveData | StateFlow |
| --- | --- | --- |
| 线程 | 只能主线程 setValue | 任意线程 emit |
| 操作符 | 无，需 MediatorLiveData 拼接 | map/filter/debounce/debounce 等全套 |
| 依赖 | androidx.lifecycle | 纯 Kotlin，多端通用 |
| 生命周期 | 自动感知 | 需 repeatOnLifecycle 手动收集 |

- LiveData 优势：UI 层零成本感知生命周期、新订阅者自动拿到最新值
- StateFlow 优势：可做复杂流式转换、类型安全、能与数据层 Flow 无缝衔接，不绑 Android

**加分点**：UI 状态用 StateFlow、一次性事件用 SharedFlow / Channel；收集时用 `repeatOnLifecycle(STARTED)` 防止后台浪费资源——这是 LiveData 转 Flow 最容易漏的一步。"""

PATCH['android-005'] = """**一句话**：协程是 Kotlin 提供的轻量级可挂起并发方案，suspend 函数在挂起点让出线程而不是阻塞它。

- **轻量**：一个线程可跑成千上万个协程，开销远低于线程
- **挂起 ≠ 阻塞**：遇到 delay、IO 等挂起点时，编译器把函数变成状态机，线程被释放去干别的活，完成后在原 dispatcher 恢复继续执行
- **结构化并发**：协程必须属于某个 CoroutineScope，父作用域取消时所有子协程一并取消，天然防泄漏
- **常用 Dispatcher**：Main（UI）、IO（阻塞读写）、Default（CPU 计算）

**加分点**：对比线程池回调式写法，协程用顺序代码表达异步（`val user = repo.getUser()`），异常也走正常的 try-catch，可读性和安全性都更好。"""

PATCH['android-006'] = """**一句话**：Main 跑 UI 线程、IO 是 64 线程的阻塞读写池、Default 是 CPU 核数大小的计算池，用错要么 ANR 要么浪费资源。

- **Dispatchers.Main**：只能做轻量 UI 更新，放耗时操作直接 ANR
- **Dispatchers.IO**：文件、数据库、网络这类阻塞调用，线程多（64）专为「等 IO」设计
- **Dispatchers.Default**：排序、解析、Bitmap 处理等 CPU 密集任务，线程数 = CPU 核数，跑阻塞 IO 会挤占计算线程
- 切换用 `withContext(Dispatchers.IO) { ... }`，结果自动带回原上下文

**加分点**：Room 和 Retrofit 的 suspend 函数内部已自行切到合适线程，调用方无需再包一层 IO；切错线程不一定会崩，但会造成主线程卡顿或线程池饥饿，属于典型的「隐形性能债」。"""

PATCH['android-007'] = """**一句话**：viewModelScope 绑定 ViewModel、lifecycleScope 绑定生命周期，它们会在对应组件销毁时自动取消协程；GlobalScope 永不取消，等于手动线程池，容易泄漏。

- **viewModelScope**：ViewModel.onCleared() 时取消。适合发起网络请求、加载数据等「结果归 UI 用」的任务
- **lifecycleScope**：Lifecycle destroyed 时取消。适合在 Activity/Fragment 里启动与界面相关的协程
- **repeatOnLifecycle(STARTED)**：让 Flow 收集只在界面可见时进行，退到后台自动挂起，回来自动恢复
- **GlobalScope**：任务和任何组件无关也要活（如上报日志）才考虑，且需自己管理异常与取消

**加分点**：一句话总结选型——跟 ViewModel 走的用 viewModelScope，跟界面可见性走的用 lifecycleScope + repeatOnLifecycle，两者都不沾再考虑 GlobalScope。"""

PATCH['android-008'] = """**一句话**：重组是 Compose 在可观察状态变化后，重新执行读取了该状态的可组合函数来更新 UI 的过程；优化的核心是「让重组范围尽可能小」。

- **状态下沉**：把可变状态放到最小需要它的子组件里，变化只触发那一片重组
- **稳定参数**：参数用不可变类型或 @Stable/@Immutable 标注的类，避免 Compose 判定「参数变了」而无效重组；Lambda 是天然稳定的
- **derivedStateOf**：从高频状态派生低频状态（如列表 offset → 是否显示回顶按钮），只在派生值变化时重组
- **remember**：缓存计算结果和大对象，别在组合期间反复创建

**加分点**：重组应当是幂等且无副作用的；读写分离（State<Path> 传 lambda 读取而非传整个状态对象）可以用 Layout Inspector 的重组计数来验证优化效果。"""

PATCH['android-009'] = """**一句话**：状态提升就是把可变状态从子组件移到调用方，子组件变成「参数进、事件出」的无状态组件，由此形成单向数据流。

- **典型签名**：`fun Counter(count: Int, onIncrement: () -> Unit)`——状态（count）向下传，事件（onIncrement）向上抛
- **好处**：状态只有一处可信来源、组件可复用可预览可测试、状态流转一目了然
- **提升到哪**：就近原则——只有一个组件用就提给它的父级；多个组件共享或需要跨配置变更存活，提到 ViewModel
- **单向数据流闭环**：UI 发事件 → ViewModel 处理业务 → 新状态流回 → UI 重组渲染

**加分点**：完全无状态的组件写起来更难出错，但也别教条——纯 UI 内部的临时状态（如动画进度）留在组件内部用 remember 就好。"""

PATCH['android-010'] = """**一句话**：Compose 的副作用 API 都是把「非组合期间才能做的事」挂到正确的时机上，区别在于触发时机和取消方式。

- **LaunchedEffect(key)**：进入组合启动协程，key 变化或离开组合时取消旧协程重启新的——适合参数驱动的请求、一次性动画
- **DisposableEffect**：进入组合注册、离开组合 onDispose 清理——适合监听器、广播这类需要成对注册/注销的资源
- **rememberCoroutineScope**：拿到组合外的回调（如 onClick）里可用的 scope，点击时启动协程
- **rememberUpdatedState**：让长生命周期的 effect 里始终能读到最新的回调/值，避免捕获旧值
- **SideEffect**：每次重组成功后执行，用于把状态发布给非 Compose 代码

**加分点**：最常考的坑是把请求直接写在组合体里（每次重组都发请求）——正确做法是放进 LaunchedEffect 并用业务参数作 key。"""

PATCH['android-011'] = """**一句话**：ViewBinding 生成类型安全的视图引用类，只解决 findViewById 的问题；DataBinding 在此之上支持 XML 表达式绑定，更重也更容易被滥用，所以一般推荐 ViewBinding。

- **ViewBinding**：编译期为每个布局生成 Binding 类，null 安全、类型安全、编译快、无运行时开销
- **DataBinding**：布局里写 `@{viewModel.name}` 表达式、双向绑定、@BindingAdapter；代价是编译变慢、逻辑散落 XML 难调试
- **推荐组合**：ViewBinding 管 View 引用，数据绑定交给 StateFlow + repeatOnLifecycle 在代码里做——逻辑可测试、可断点
- DataBinding 生成的类同样要在 onDestroyView 置空，否则泄漏

**加分点**：DataBinding 的双向绑定（@={field}）看起来省事，但把业务写进 XML 违反单向数据流，团队协作和排查问题时是负资产。"""

PATCH['android-012'] = """**一句话**：RecyclerView 靠 ViewHolder 复用避免重复 inflate 和 findViewById，长列表性能的关键是「复用 + 局部刷新 + 不在绑定里干重活」。

- **复用机制**：滑出屏幕的 ViewHolder 进入回收池，新位置直接拿来改数据，不再创建视图
- **onBindViewHolder 纪律**：只做数据到视图的赋值；不 new 对象、不解析、不做 IO，耗时内容提前在后台处理好
- **DiffUtil / ListAdapter**：用差量计算代替 notifyDataSetChanged，只刷新变化的 item，还自带 item 动画
- **多 ViewType**：复杂列表按类型拆分，配合稳定 id（setHasStableIds）进一步提升复用效率

**加分点**：滚动时不发起新的图片请求、监听 RecyclerView.OnScrollListener 暂停加载；prefetch（GapWorker）默认开启，自定义 LayoutManager 时别破坏它。"""

PATCH['android-013'] = """**一句话**：内存泄漏的本质是「短生命周期对象被长生命周期对象持有而无法回收」，Android 里最典型的就是 Activity 被各种全局东西抓住。

- **静态变量/单例持有 Activity 或 View**：需要 Context 时改传 applicationContext
- **非静态内部类**：Handler、Thread、AsyncTask 隐式持有外部实例——改成静态类 + WeakReference，或页面销毁时 removeCallbacksAndMessages
- **未注销的监听**：广播、EventBus、LocationListener、协程作用域都要在 onDestroy 成对注销
- **资源未关闭**：Cursor、Bitmap、流用完即关（use{}）

**加分点**：排查工具——LeakCanary 在 debug 包自动抓泄漏并给出引用链；Profiler 的 Heap Dump 看 Activity 实例数；Matrix/Koom 适合线上监控。预防大于排查：LeakCanary 常开 + code review 抓「内部类持有外部」模式。"""

PATCH['android-014'] = """**一句话**：Android 消息机制由 Looper、MessageQueue、Handler 三件套组成：Handler 往队列发消息，Looper 循环取出并在自己所在线程分发执行。

- **Looper**：一个线程只有一个，prepare() 创建、loop() 死循环取消息；主线程的 Looper 在 ActivityThread.main 里已默认准备好
- **MessageQueue**：Looper 持有的优先级队列，支持定时消息（uptimeMillis）
- **Handler**：sendMessage/post 后消息入队，loop 取出后回调到创建 Handler 的线程执行——这就是「切换线程」的本质
- **子线程用 Handler**：必须先 Looper.prepare() 再 loop()，否则报「Can't create handler inside thread that has not called Looper.prepare()」

**加分点**：主线程本质上就是一个消息循环——Activity 的生命周期回调、点击事件全是消息；HandlerThread 就是「自带 Looper 的子线程」，适合串行后台任务。同步屏障（SyncBarrier）则是 VSync 渲染消息优先执行的关键。"""

PATCH['android-015'] = """**一句话**：ANR 是主线程超过时限没处理完事情——输入事件 5 秒、前台广播 10 秒、前台 Service 20 秒；根因几乎都是主线程被耗时工作占住。

- **常见元凶**：主线程做 IO（读文件、SharedPreferences 首次加载、数据库）、同步锁等待、Binder 调用慢、复杂布局/过度绘制
- **预防**：主线程只做 UI 和轻量逻辑；耗时全部交给协程（Dispatchers.IO/Default）；Application 和 Activity 初始化做懒加载或异步
- **发现**：开发期开 StrictMode 抓主线程磁盘/网络操作；线下用 Systrace/Perfetto 看主线程长任务；线上监控 ANR 率并抓 /data/anr traces
- **注意**：onReceive（10s）里也别做耗时，接续工作交给 goAsync 或 JobScheduler

**加分点**：被追问「5 秒从哪来」可以答：输入事件超时是「从事件分发开始主线程没在 5 秒内处理完这一事件」，广播/Service 各有时限且前后台不同。"""

PATCH['android-016'] = """**一句话**：显式 Intent 直接指定目标组件类，用于应用内跳转；隐式 Intent 只声明 action/category/data，由系统匹配能处理的组件，用于拨号、分享、打开网页等跨应用协作。

- **显式**：`Intent(this, DetailActivity::class.java)`，明确、安全、应用内首选
- **隐式**：需目标在 manifest 声明 intent-filter；系统可能匹配到多个，弹出选择器；Android 11+ 起还要 <queries> 包可见性声明才能查到外部组件
- **能带的数据**：Bundle 里的基本类型、String、Parcelable/Serializable；URI 可配 flag 授予临时读权限（FLAG_GRANT_READ_URI_PERMISSION）
- **纪律**：大数据（Bitmap 等）不要塞 Intent——有 1MB 左右的 TransactionTooLargeException 风险，传 ID 让目标页自己查

**加分点**：PendingIntent 是「代表你的 App 稍后执行的 Intent」，通知和 Widget 常用；Android 12 起必须显式声明 immutability 或 mutability。"""

PATCH['android-017'] = """**一句话**：Serializable 是 Java 反射式序列化，慢且产生大量临时对象；Parcelable 是 Android 为 Binder 跨进程通信定制的手写序列化，快得多，所以 Android 内部传数据推荐 Parcelable。

- **Serializable**：实现简单（打个标记就行），但靠反射读类元数据，开销大，适合持久化到磁盘等跨 JVM 场景
- **Parcelable**：把字段按顺序 writeToParcel、从 CREATOR 读回，无反射、性能高；代价是样板代码多
- **@Parcelize**：Kotlin 插件一行注解自动生成实现，样板代码问题已不存在，没有理由再选 Serializable
- Intent/Bundle 传对象时两者都支持，但进程间（Binder）传输 Parcelable 明显更快

**加分点**：还有一个隐藏考点——序列化大小：Parcelable 输出更紧凑；另外版本兼容上 Parcelable 靠版本号字段（describeContents 一般返回 0），新增字段要注意读写顺序一致。"""

PATCH['android-018'] = """**一句话**：后台任务的选型逻辑是——「即使用户不在也要完成」的用 WorkManager，「即时且需要前台可见」的用前台 Service，纯页面内的用协程。

- **Service**：跑在主线程，耗时工作要自己开线程；Android 8+ 后台启动受限，startForegroundService 必须 5 秒内调 startForeground 挂通知
- **IntentService**：已废弃，用协程或 WorkManager 替代
- **WorkManager**：Jetpack 的可靠后台任务框架——支持一次性/周期任务、约束条件（网络、充电、存储）、进程死亡后仍保证执行，底层按系统版本自动选 JobScheduler/AlarmManager
- **职责区分**：音乐播放、运动追踪这类用户可感知的长任务 → 前台 Service；同步上传、日志上报、定时清理 → WorkManager

**加分点**：Android 14+ 对前台 Service 做了类型声明要求（foregroundServiceType），AndApp 后台限制越来越紧，「能不用 Service 就不用」是趋势。"""

PATCH['android-019'] = """**一句话**：广播有 manifest 静态注册和 registerReceiver 动态注册两种方式；LocalBroadcastManager 被废弃是因为官方认为应用内通信不该再走广播机制，直接用 Flow/LiveData 更好。

- **静态注册**：写在 manifest，App 没启动也能收（如开机广播），但 Android 8 起大部分系统广播已限制静态注册
- **动态注册**：代码里 registerReceiver，跟随组件生命周期，务必 unregisterReceiver 防泄漏
- **安全**：全局广播可被其他 App 收发，自定义广播要设 exported=false 或加权限保护
- **LocalBroadcastManager 废弃原因**：它只是进程内的解耦工具，用广播机制实现名不副实——官方建议应用内事件流直接用 LiveData/StateFlow/共享 Flow，语义更清晰还不受系统限制

**加分点**：Android 13+ 动态注册必须注明 RECEIVER_EXPORTED / RECEIVER_NOT_EXPORTED，否则直接崩溃——这是新的高频踩坑点。"""

PATCH['android-020'] = """**一句话**：普通权限安装即授予，危险权限（位置、相机、麦克风、通讯录等）必须在使用时向用户动态申请，这是 Android 6.0 起的隐私模型核心。

- **申请方式**：manifest 声明 + 运行时 ActivityResultContracts.RequestPermission（或 RequestMultiplePermissions）申请，注册回调拿结果
- **用户可能的选择**：允许 / 仅本次（Android 11+ 一次性权限）/ 拒绝 / 拒绝且不再询问——后者只能引导用户去系统设置打开
- **最佳实践**：在用户触发的上下文里请求（点拍照时才要相机），先弹说明再弹系统框，被拒后优雅降级而不是白屏
- **分组授权**：同组权限（如精确定位/粗略定位）授权一组生效；后台位置要单独二次申请

**加分点**：Android 13 起细粒度权限继续加码（通知 POST_NOTIFICATIONS 也变成运行时权限、媒体权限细分到照片/视频/音频），新 API level 适配要对照权限变更清单逐项过。"""

PATCH['android-021'] = """**一句话**：View 绘制分三步：measure 自顶向下确定每个 View 的尺寸，layout 确定位置，draw 按「背景→自身内容→子 View→前景」的顺序画出来。

- **measure**：父 View 通过 MeasureSpec（EXACTLY 精确值 / AT_MOST 不超过 / UNSPECIFIED 随意）把约束传给子 View，子 View 结合自身期望调 setMeasuredDimension 得出测量结果
- **layout**：父 View 根据子 View 的测量结果和布局规则，确定其 left/top/right/bottom 四个位置
- **draw**：drawBackground → onDraw（自身内容）→ dispatchDraw（子 View）→ 前景/滚动条
- **性能含义**：requestLayout 会触发重新 measure/layout（可能连锁整棵树），invalidate 只触发重绘——列表滚动卡顿常见原因就是布局层级过深导致重复测量

**加分点**：LinearLayout 双 weight 子 View 会测量两遍；自定义 View 时 onMeasure 必须处理 wrap_content（否则效果等于 match_parent），这是高频踩坑。"""

PATCH['android-022'] = """**一句话**：ConstraintLayout 用约束关系把多层级嵌套压成一层扁平结构，减少测量次数，复杂界面的性能和可维护性都更好。

- **问题背景**：嵌套的 LinearLayout/RelativeLayout 会让子 View 被反复测量（嵌套越深测得越多），层级深是卡顿和 XML 难维护的共同根源
- **核心能力**：约束对齐、链（chain）均分/加权、比例尺寸、Barrier 随内容对齐、Guideline 辅助线、Group 批量控制显隐
- **效果**：复杂界面通常一层 ConstraintLayout 就能摆平，单次测量完成布局
- **生态**：配合 MotionLayout 声明式做转场动画；Compose 时代对应 ConstraintLayoutCompose

**加分点**：客观补充——简单界面 LinearLayout 更轻更快，别为了用而用；它的价值在中高复杂度界面。另外 ConstraintLayout 2.x 的 Flow（流式布局辅助类）可以替代部分 Flexbox 场景。"""

PATCH['android-023'] = """**一句话**：大图 OOM 的根源是解码后的像素内存 = 宽 × 高 × 每像素字节数，远超控件显示所需；解法是先量后载、按需采样。

- **两步解码**：先用 inJustDecodeBounds=true 只读宽高不分配内存，再按目标 View 尺寸算 inSampleSize，第二次真正解码
- **inSampleSize**：取 2 的幂，宽高各缩为 1/n，内存降为 1/n²
- **其他手段**：inPreferredConfig 用 RGB_565 省一半内存（无透明）；Glide/Coil 自动按 View 尺寸采样和复用 Bitmap；列表里只加载缩略图
- **Android 8+**：像素数据存到 native 内存，Java 堆占用下降，但总内存依旧要省，大图仍会 OOM

**加分点**：超大图（长图、全景）用 BitmapRegionDecoder 分区域加载；排查 OOM 看 Profiler 的 Memory 里 Bitmap 项 + hprof 分析重复解码。"""

PATCH['android-024'] = """**一句话**：Glide/Coil 这类图片库把「下载、解码、缓存、复用、生命周期」全套脏活封装掉，开发者不该再手写 HttpURLConnection 加载图片。

- **多级缓存**：活动缓存（正在用的 Bitmap）→ 内存缓存（LRU）→ 磁盘缓存（原图/处理后的），命中顺序决定是否走网络
- **按 View 尺寸采样**：自动算 inSampleSize，避免全尺寸解码 OOM
- **生命周期感知**：页面销毁自动取消请求，列表快速滑动时正确复用/取消，不打架
- **解码与复用**：后台线程解码，Bitmap 复用池减少 GC 抖动；支持圆角、裁剪、占位图、淡入、GIF/WebP
- **选型**：Coil 纯 Kotlin + 协程 + Compose 原生（AsyncImage），体积小；Glide 生态更成熟、功能全，Java 项目或特殊需求多时仍常用

**加分点**：追问缓存 key——通常由 URL+尺寸+变换共同决定；追问「为什么列表图片会闪」多与不复用/重新解码有关，可从缓存策略和占位图入手。"""

PATCH['android-025'] = """**一句话**：OkHttp 是底层的 HTTP 客户端（连接池、拦截器、缓存、超时），Retrofit 在它之上把「接口注解」翻译成网络请求，让你用声明式接口写网络层。

- **分工**：Retrofit 负责把 @GET/@POST 接口 + 数据类转换成 OkHttp 的请求，响应再反序列化成数据类；真正的连接管理、重试、缓存都在 OkHttp
- **拦截器**：应用拦截器（addInterceptor）统一加 token/自定义头、打日志、mock 数据；网络拦截器（addNetworkInterceptor）看更底层的重定向与缓存细节
- **常见配置**：HttpLoggingInterceptor 打印请求、ConnectInterceptor 之外自定义重试/签名拦截器、超时与连接池调优
- **组合**：Retrofit suspend 函数 + kotlinx.serialization/Moshi 做解析，配合协程异常处理区分 IO 错误与业务错误

**加分点**：追问两者拦截器区别可答：应用拦截器只被调用一次（重定向合并），网络拦截器每次真实连接都调用；另外 OkHttp 的责任链模式本身就是高频考点。"""

for k, v in PATCH.items():
    assert k in by_key, f'未知 key: {k}'
    by_key[k]['answer'] = v.strip()

PATCH['android-026'] = """**一句话**：Room 是 SQLite 之上的 ORM 抽象层——用注解声明 Entity/Dao/Database，编译期校验 SQL 并生成实现，还能直接返回协程 Flow 做可观察查询。

- **三层结构**：@Entity 映射表、@Dao 写 SQL、@Database 单例入口；@Query 编译期就检查语法和表字段，写错了编不过而不是运行时崩
- **可观察查询**：Dao 返回 Flow<List<T>>，表一变自动重新发射，UI 层订阅即可
- **@Insert/@Update/@Delete**：简单操作自动生成，不用手写 SQL；冲突策略用 OnConflictStrategy 指定
- **注意**：@Query 结果字段名要与列名/列别名对应；大数据量分页用 PagingSource

**加分点**：Room 与协程的关系值得展开——suspend Dao 函数内部自动切到 Room 自己的查询执行器，调用方不需要 withContext(IO)。"""

PATCH['android-027'] = """**一句话**：schema 变更时 version 加一并提供 Migration 写 ALTER 语句保数据；fallbackToDestructiveMigration 是「迁不动就清库重建」，只适合容忍丢数据的场景。

- **标准做法**：addMigrations(MIGRATION_1_2, MIGRATION_2_3)，在 Migration 里 db.execSQL 建表/加列；exportSchema=true 把每版 schema JSON 存档，方便逐版 diff 校验
- **高频坑**：加列必须写 NOT NULL DEFAULT；新建表要 CREATE TABLE IF NOT EXISTS，且列定义必须和 Entity 生成的 schema 完全一致——迁移后 Room 会校验，不一致直接 IllegalStateException 崩溃
- **fallbackToDestructiveMigration**：缺迁移时销毁重建，用户数据全没，正式包慎用
- Room 2.x 还有 AutoMigration（指定版本自动推断），简单加列场景可以省手写

**加分点**：迁移失败不会自动降级，会每次启动都崩——上线前务必写针对 Migration 的测试（MigrationTestHelper）。"""

PATCH['android-028'] = """**一句话**：DI 的目的是把「对象怎么构造」和「对象怎么用」解耦——依赖从外面注入进来，换实现、写单测都不用改业务代码。

- **Hilt（Dagger 系）**：编译期生成代码，图错了编译报错、类型安全、运行零反射；@HiltAndroidApp/@AndroidEntryPoint/@HiltViewModel 一套注解自动绑定 Android 组件生命周期，官方推荐
- **Koin**：纯 Kotlin DSL 运行期解析，上手快、无代码生成，但依赖缺失要到运行时才炸、启动有反射开销
- **选型**：大团队/长期项目选 Hilt（编译期保障值回票价）；小项目或纯 KMP 场景 Koin 更轻
- 共同基础能力：单例 @Singleton、作用域、@Provides/@Inject 构造注入

**加分点**：DI 最大的实际收益是可测试性——单测 ViewModel 时直接注入 FakeRepository，不需要数据库和网络。"""

PATCH['android-029'] = """**一句话**：Navigation 组件用一张导航图集中声明页面和跳转关系，统一解决返回栈、传参、深链接、转场动画这些「每个项目都要重复踩」的问题。

- **核心三件**：NavGraph（声明目的地）、NavController（navigate/popBackStack）、NavHost（承载目的地）
- **safe-args**：编译期为目的地生成 Directions/Args 类，传参类型安全、不再手写 Bundle key；Compose 里用 Navigation-Kotlin DSL + 类型安全路由（2.8+ 的 @Serializable 路由）
- **深链接**：navDeepLink 声明 URI 模板，通知/浏览器直达指定页面
- 单 Activity 架构的地基：Fragment 或 Composable 作为目的地，共享转场、回退行为都由框架统一管

**加分点**：返回栈管理是高频追问点——popUpTo + inclusive 控制回退范围，launchSingleTop 防止重复入栈，「登录成功后清空返回栈」就是这三件套组合。"""

PATCH['android-030'] = """**一句话**：单 Activity 架构是把页面导航从「系统 Activity 栈」收回到应用内部管理，换来更快的转场、更清晰的 ViewModel 作用域和更简单的状态恢复。

- **多 Activity 的痛点**：每次跳转跨进程 Binder 走系统、转场生硬、Fragment 跨页共享数据困难、深链和状态恢复各自为战
- **单 Activity 的收益**：Navigation 进程内路由，转场流畅可定制；共享元素动画好做；ViewModel 作用域跟着 NavBackStackEntry 走，页面对应关系清晰
- **落地方式**：一个宿主 Activity + Navigation 组件（Fragment 目的地或 Compose 目的地）
- **代价**：所有状态集中在一处，需要靠 Navigation 的类型安全路由和严格的 ViewModel 作用域纪律来避免「上帝 Activity」

**加分点**：Google 官方现代架构指南明确推荐单 Activity；但「单 Activity」不等于「单 Fragment 堆所有页面」，页面间仍要独立目的地。"""

PATCH['android-031'] = """**一句话**：冷启动是从进程创建到首帧可交互的全链路，优化思路就三条：Application onCreate 少干活、首屏布局轻、首帧别等网络。

- **链路**：Zygote fork 进程 → Application.onCreate → 首屏 Activity 创建 → measure/layout/draw 出首帧
- **Application 瘦身**：三方 SDK 按需/延迟初始化，用 App Startup 统一调度依赖顺序；只留必须同步做的
- **首屏**：布局层级扁平（ConstraintLayout）、避免过度绘制；网络数据先出缓存骨架屏再刷新；SplashScreen API 规范启动画面，消除白屏感
- **度量**：adb shell am start -W 看 totalTime；Macrobenchmark + Perfetto 定位首帧前的长任务；线上用启动耗时打点分位数监控

**加分点**：区分冷/温/热启动——温启动（Activity 重建）和热启动（回前台）瓶颈不同；报告数据时用 P90 而不是平均值更有说服力。"""

PATCH['android-032'] = """**一句话**：R8 是 ProGuard 的替代品，在 release 构建时做代码压缩、混淆和优化——包更小、逆向更难、启动更快。

- **三项工作**：shrink（从入口可达性分析，删无用类/方法/字段）、obfuscate（改名 a.b.c）、optimize（内联、去虚化等）；资源收缩配合 tools:shrink
- **必须 keep 的类**：所有「不走常规调用」的代码——反射创建的（JSON 模型、Room Entity）、接口代理（Retrofit 的 API 接口）、JNI 调用的 native 方法、WebView 的 JS 桥、序列化类
- **配置**：proguard-rules.pro 写 keep 规则，主流库自带 consumer rules；@Keep 注解最省事
- **风险**：keep 漏了 → 运行时 NoSuchMethod/解析失败；所以混淆包必须全量回归

**加分点**：R8 还能做全模式（full mode）更激进收缩；查线上混淆崩溃要靠上传 mapping.txt 到崩溃平台做反混淆。"""

PATCH['android-033'] = """**一句话**：AAB 是上传到 Google Play 的发布格式，Play 按用户设备动态生成精简 APK 下发——用户只下载自己需要的 ABI、语言和密度资源。

- **APK**：完整包，装到设备；一个包里往往塞了四种 ABI 的 so + 全部语言，用户为用不到的资源买单
- **AAB + Dynamic Delivery**：上传一个 .aab，Play 云端按设备配置拆分出 base + configuration APK，国内不上架 Play 时一般仍直接发 APK
- **附带能力**：Play Feature Delivery（功能模块按需下载/即时体验）、Asset Delivery（大资源按需下发）
- **实测收益**：通常下载体积比通用 APK 小 20%~40%

**加分点**：本地分渠道也可以用 APK Splits（按 ABI/密度拆包）达到类似效果；签名上 AAB 必须走 Play App Signing。"""

PATCH['android-034'] = """**一句话**：五个作用域函数按「上下文对象是 it 还是 this、返回对象本身还是 lambda 结果」两个维度区分。

| 函数 | 上下文 | 返回 | 典型场景 |
| --- | --- | --- | --- |
| let | it | lambda 结果 | 判空处理 `obj?.let{}` |
| run | this | lambda 结果 | 计算变换 |
| with | this | lambda 结果 | 对同一对象批量读（非扩展函数） |
| apply | this | 对象本身 | 初始化配置 builder |
| also | it | 对象本身 | 副作用：打日志、加链式处理 |

- **记法**：apply/also 返回自身 → 链式配置；let/run/with 返回结果 → 做变换
- **选型建议**：需要指代对象（嵌套里 this 混淆）用 it 系；整体配置属性用 this 系

**加分点**：最常用组合是 `?.let { }` 安全判空和 `apply {}` 初始化 Intent/Bundle；滥用会让调试栈可读性变差，别嵌套超过两层。"""

PATCH['android-035'] = """**一句话**：Kotlin 的类型系统把可空性带进编译期——可空类型 T? 不判空不能调用，把 NPE 从运行时提前到编译时。

- **工具箱**：安全调用 `?.`（null 就跳过）、Elvis `?:`（给默认值或 return/throw）、`let{}`（非空才执行）、lateinit（确定会初始化的字段）
- **!! 是反模式**：断言「我保证非空」，一旦为空照样抛 NPE——等于亲手关掉编译器保护，只在极少数边界处使用并注明原因
- **平台类型 T!**：Java 无空注解的返回值编译器不强管，最容易出现「以为安全其实可空」的 NPE，对接 Java API 要主动判空或加 @NonNull 注解
- **语义区分**：`String?` 表达「可能没有」，别用空字符串或 -1 冒充 null

**加分点**：可空性是 API 契约的一部分——公共函数参数尽量收非空类型，把判空责任留在调用边界做一次而不是散在各处。"""

PATCH['android-036'] = """**一句话**：data class 自动生成 equals/hashCode/toString/copy/componentN，解决「模型类样板代码」；sealed class 定义封闭的有限子类集合，解决「有限状态建模」。

- **data class**：值语义（按内容比较），适合 DTO、UI 状态；copy 方便不可变更新；注意它不业务校验、字段放主构造
- **sealed class/interface**：所有子类必须声明在同一包/模块内，编译器掌握完整子类集合 → when 分支可以穷举、不写 else，漏了新状态编译直接报错
- **经典组合**：`sealed interface UiState { object Loading; data class Success(val data); data class Error(val msg) }` + when 穷举渲染
- 对比枚举：enum 每个值是单例、不能带不同结构的数据；sealed 子类可以各自有字段

**加分点**：StateFlow<UiState> + sealed class 是如今 Compose/MVVM 事实标准的 UI 状态表达方式。"""

PATCH['android-037'] = """**一句话**：MVVM 的分工是 View 只管渲染和发事件、ViewModel 持有 UI 状态和业务调度、Model 负责数据，三者靠可观察状态单向流动解耦。

- **View**（Activity/Fragment/Composable）：观察 ViewModel 暴露的 StateFlow 渲染 UI，用户操作转成事件回调上去，自己不写业务
- **ViewModel**：持有可观察 UI 状态（StateFlow<UiState>），调用 Repository 处理业务，不持有 View 引用——旋转重建数据不丢，也没有泄漏
- **Model**：Repository 聚合远程/本地数据源
- **单向数据流**：UI 事件向上 → ViewModel 处理 → 新状态向下 → UI 重组，状态变化永远可追溯

**加分点**：和 MVP 对比——MVP 的 Presenter 要主动调 View 接口更新（View 和 Presenter 互相持有），MVVM 是状态驱动、View 被动响应，耦合更低；MVI 则把「单一状态 + Reducer」推得更极致。"""

PATCH['android-038'] = """**一句话**：Repository 是 ViewModel 和数据源之间的「唯一数据出口」——对上提供统一业务接口，对下编排远程 API、本地数据库、缓存，把数据策略细节封在里面。

- **解决什么**：没有它，ViewModel 直接调 API 和 DB，「先本地再网络」「缓存多久」这些策略散落每个页面
- **职责**：单一可信数据源（SSOT）——比如本地库是唯一 UI 数据来源，网络结果只写库、UI 自动收到刷新（离线优先架构）
- **收益**：换数据源不影响上层、多页面共享同一份数据逻辑、单测时注入 Fake Repository 即可
- **粒度**：通常按业务域拆（UserRepository、OrderRepository），不搞一个上帝仓库

**加分点**：可以提「Repository 返回 Flow，ViewModel 用 map/catch 转成 UiState」——数据层不感知 Android，纯 Kotlin 可复用到多端。"""

PATCH['android-039'] = """**一句话**：冷流 flow{} 被收集时才执行、每个收集者各自跑一遍；热流 StateFlow/SharedFlow 独立于收集者常驻，新收集者接上后从当前状态开始收。

- **冷流**：`flow{}` 声明即编码、collect 才执行；适合一次性异步序列（数据库查询、网络流），操作符是惰性的
- **StateFlow**：必须有初始值、黏性（新订阅者立刻拿到最新值且值不变不重发）、conflate 语义，天然适合 UI 状态
- **SharedFlow**：无初始值，可配 replay（重放最近 n 个）和 extraBufferCapacity；做一次性事件（Toast、导航）要 replay=0 防止重放旧事件
- **冷转热**：shareIn(scope, SharingStarted.WhileSubscribed(5000), 1) 把数据层冷流变成可共享热流

**加分点**：WhileSubscribed(5000) 的 5 秒缓冲是应对旋转重建的经典配置——订阅断了 5 秒内上游不重启。"""

PATCH['android-040'] = """**一句话**：SharedPreferences 的问题是同步 API + 无法感知错误 + 主线程读写可能 ANR；DataStore 用协程 + Flow 重做了键值存储，还提供强类型的 Proto 版本。

- **Preferences DataStore**：键值对用法接近 SP，但读写全是挂起函数/Flow，不阻塞主线程；整存整取原子性有保证
- **Proto DataStore**：自定义 protobuf schema，类型安全、结构清晰，适合复杂配置
- **SP 的老毛病**：getString 同步读（首载可能卡主线程）、apply 写盘失败静默、commit 阻塞、不能跨进程（MMKV 是另一条多进程路线）
- **迁移**：官方提供 SharedPreferences → DataStore 的一次性迁移 API

**加分点**：DataStore 数据变更用 Flow 暴露，可以和 UI 状态用同一套响应式管道；文件损坏会抛 IOException，收集时要 catch 处理。"""

PATCH['android-041'] = """**一句话**：WorkManager 用于「必须保证执行、可以延迟」的后台任务——进程被杀后系统仍会找机会跑完，这是 Handler/AlarmManager 不具备的承诺。

- **典型场景**：日志/图片上传、周期性同步、离线消息补发、数据清理——共同点：结果重要，但不要求立刻
- **可靠性**：任务持久化到数据库，应用被杀、设备重启后由系统恢复；自动尊重 Doze 模式与电池优化
- **能力**：OneTime/Periodic（最小 15 分钟）、约束条件（联网、充电）、任务链（then 串联）、重试退避策略、输入输出 Data
- **对比**：AlarmManager 精确闹钟（闹钟类场景）；Handler/协程只活在进程内；前台 Service 是用户可感知的长任务

**加分点**：PeriodicWork 不能保证「整点执行」——最小间隔 15 分钟且实际会受系统省电策略影响，要求准时的需求要另想方案。"""

PATCH['android-042'] = """**一句话**：三种 Context 生命周期不同——Application 随进程、Activity 随界面、Service 介于其间；单例持有 Activity Context 就是内存泄漏的根源。

- **Application Context**：进程级单例，适合单例库、长生命周期对象；不能 inflate 带主题的布局、不能直接启动 Activity（要 NEW_TASK flag）
- **Activity Context**：带界面主题，UI 相关操作（对话框、inflate 布局、启动 Activity）必须用它，用完随界面回收
- **Service Context**：近似 Application，但有自己的生命周期
- **误用后果**：静态变量、单例、长活线程持有 Activity Context → Activity 销毁后无法回收，一整棵 View 树泄漏

**加分点**：判断标准一句话——「这个引用活多久？」比 Context 短就随便用，比它长就换 applicationContext；View.getContext 在 View 已挂载时通常就是 Activity。"""

PATCH['android-043'] = """**一句话**：notifyDataSetChanged 是全量重绑又丢动画；DiffUtil 对比新旧列表算出最小变更集，只刷新真正变化的 item。

- **DiffUtil 原理**：Eugene Myers 差分算法，输出增/删/移/改四种操作，配合 payload 可做到只更新 item 里变化的那个控件
- **ListAdapter**：内置 AsyncListDiffer，diff 在后台线程算，主线程只应用结果——现在基本是标配写法
- **实现要点**：areItemsTheSame 比 id（身份）、areContentsTheSame 比内容（用 data class 的 equals 就行）；id 不稳定时结果会错乱
- **常见坑**：每次传入「同一份列表对象被原地修改」会让 diff 失效——必须提交新列表（不可变副本）

**加分点：**payload 重载（onBindViewHolder VH, payloads）是性能细节的加分项；Compose 里对应 LazyColumn 的 key + contentType。"""

PATCH['android-044'] = """**一句话**：dp 是密度无关像素——系统按屏幕密度把 1dp 换算成不同数量的物理 px，从而让同一尺寸在不同设备上物理大小接近；适配就是围绕「用 dp/sp + 弹性布局 + 资源限定符」展开。

- **单位选择**：布局用 dp，字体用 sp（还跟随用户系统字号）；别用 px 写死
- **弹性布局**：ConstraintLayout 约束/百分比/链自适应各种宽度，避免按机型写死尺寸
- **限定符**：values-sw600dp（最小宽度）为平板提供不同布局；多密度图（mdpi~xxxhdpi）或直接用 Vector/WebP 一图多密
- **进阶**：刘海屏/挖孔用 WindowInsets 适配；大屏（折叠屏、平板）考虑两栏列表-详情布局（sliding pane）

**加分点**：可以提「为什么要弃用 ldpi/hdpi 目录思维转向 sw 限定符」——按最小宽度适配比按物理密度适配更贴近「屏幕能用多大空间」的真实诉求。"""

PATCH['android-045'] = """**一句话**：不能替代，是互补——ViewModel 活过配置变更但活不过进程被杀；onSaveInstanceState 活过进程被杀但只能存少量数据。两者按数据大小分工。

- **ViewModel**：存「大而可重建或不必跨进程」的 UI 状态（列表数据、滚动位置对应的数据源），配置变更时无缝保留
- **SavedStateHandle / onSaveInstanceState**：存少量关键、可序列化的数据（选中 id、滚动位置、输入草稿）进 Bundle，进程被杀重建后由系统恢复；Bundle 有约 1MB 限制且会拖慢启动，别塞大对象
- **配合范式**：SavedStateHandle 里的恢复参数交给 ViewModel，由它去仓库重新拉全量数据；大数据永远可重建
- Compose 里 rememberSaveable 对应 onSaveInstanceState 粒度

**加分点**：一句话总结——「旋转找 ViewModel，进程死亡找 SavedStateHandle，长期存储找 DataStore/数据库」，四个层级别混用。"""

PATCH['android-046'] = """**一句话**：Binder 是 Android 的跨进程通信（IPC）机制，基于内核驱动实现，一次拷贝、自带身份校验，是整个系统服务的通信底座。

- **为什么是 Binder**：性能——传统 IPC（管道/Socket）要两次拷贝，Binder 借助内核空间与用户空间共享物理内存只拷一次；安全——内核层附加 UID/PID，调用方身份不可伪造，天然支持权限校验；易用——面向对象，像调本地方法一样调远程
- **工作方式**：客户端拿到服务端的代理对象（Proxy），调用经驱动转发到服务端 Binder 线程池执行；AIDL 是描述跨进程接口的语言工具
- **无处不在**：startActivity、getSystemService 底层都是 Binder 调用 AMS/WMS 等系统服务；四大组件、ContentProvider 的跨进程能力都建立在它之上

**加分点**：内存限制——每个进程的 Binder 缓冲区约 1MB，Intent 传大图崩溃（TransactionTooLargeException）的根因就在这。"""

PATCH['android-047'] = """**一句话**：ContentProvider 是向其他应用暴露结构化数据的标准组件（URI + CRUD），系统级数据如通讯录、媒体库都是通过它共享的。

- **用途**：跨应用共享数据（通讯录、SMS、MediaStore）；应用内部也可用它做「独立于生命周期的数据层」，但通常没必要
- **要素**：manifest 声明 authority 与 exported；UriMatcher 路由不同 URI；按需加 readPermission/writePermission；对单个 URI 可用 grantUriPermission 临时授权（配合 FileProvider 分享文件）
- **为什么现在不常用**：应用间数据共享需求少且多有替代（deeplink、FileProvider、系统 API）；应用内数据共享被 Room + Repository 取代；ContentProvider 本身重（启动即初始化、Binder 开销）
- **仍必须掌握的场景**：FileProvider 分享文件、读取系统相册/通讯录、AndroidX App Startup 之前的 SDK 自动初始化

**加分点**：ContentProvider 的 onCreate 在 Application 之前跑，拖慢启动——AndroidX App Startup 就是为了治理这个。"""

PATCH['android-048'] = """**一句话**：互操作是双向的——XML 项目用 ComposeView 嵌入 Compose，Compose 里用 AndroidView 包回传统 View，可以逐页面、逐控件渐进迁移。

- **XML → Compose**：布局里放 <androidx.compose.ui.platform.ComposeView>，Activity 里 setContent 或在 Fragment 的 view 里放 ComposeView，外层套 MaterialTheme（主题桥接）
- **Compose → View**：AndroidView(factory = { TextView(it) }, update = { … }) 包传统 View，MapView/WebView/第三方控件都能用
- **主题桥接**：Material Components 的 XML 主题与 M3 的 Compose 主题各自独立，颜色/字体需要手工映射（可用官方 MDC-Android 主题适配库）
- **渐进策略**：新页面直接 Compose，存量页面按「新控件 → 整页 → 整模块」推进；导航层两者可共存于同一 NavHost

**加分点**：互操作时的 CompositionLocal 与 View 体系的状态同步、ViewCompositionStrategy（Fragment 视图销毁时释放组合）是深入追问点。"""

PATCH['android-049'] = """**一句话**：LazyColumn/LazyRow 是 Compose 的长列表组件，内部只组合可见项并自动回收离屏项，定位与 RecyclerView 等同，但按内容（组合）而非按 ViewHolder 复用。

- **基本用法**：items(list) { item -> ... }、item{} 单条目、itemsIndexed 带下标、stickyHeader 吸顶
- **性能要点**：给 items 传稳定的 key（item 的 id），避免内容变化导致整表重组；contentType 标记同类 item 帮助复用；列表项内容别做重计算
- **与 RecyclerView 差异**：没有 View 复用池的概念，复用的是「组合结果」；嵌套滚动、双向联动反而更简单（同一 LazyList 体系）
- **数据驱动**：配合 derivedStateOf 监听滚动位置（如 firstVisibleItemIndex），避免每帧读滚动偏移引发重组

**加分点**：可提「LazyColumn 嵌套同方向滚动必须给定高度或用 Modifier.height」——这是新手最常见的布局崩溃来源。"""

PATCH['android-050'] = """**一句话**：produceState 把挂起/异步计算的结果「翻译」成 Compose 状态：组合期间启动协程、结果写进 State、离开组合自动取消。

- **签名语义**：`produceState(initialValue, key) { value = someSuspendingWork() }`——key 变化时旧协程取消、重启新的
- **适用**：包装非 Compose 的异步源（外部 SDK 回调、SharedPreferences 监听、动画值）接入组合
- **更推荐的主路线**：业务数据放 ViewModel 的 StateFlow，UI 层 collectAsStateWithLifecycle——produceState 适合「纯 UI 层的异步」，别拿它替代 ViewModel
- 事件→状态的另一路是 LaunchedEffect + mutableStateOf 手写，produceState 本质是它的封装

**加分点**：collectAsState 与 collectAsStateWithLifecycle 的区别是经典追问——后者在界面不可见时停止收集，省资源，UI 层应该默认用它。"""

PATCH['android-051'] = """**一句话**：全面屏适配就是别让内容画进状态栏/导航栏/刘海/键盘底下——用 WindowInsets 拿到系统栏占位，再决定「让谁沉浸、给谁让位」。

- **获取**：WindowInsetsCompat（View 体系）/ WindowInsets（Compose）提供 statusBars、navigationBars、displayCutout、ime 各方向尺寸
- **让位方式**：对根布局加 insets padding；工具条类（底栏、输入栏）用 windowInsetsPadding + consumeWindowInsets 消费避免重复让位
- **沉浸式**：WindowCompat.setDecorFitsSystemWindows(window, false)（或 enableEdgeToEdge）让内容延伸到系统栏后面，再自己处理让位——现代 App 默认走 edge-to-edge，Android 15 起强制
- **键盘**：imePadding() 或 WindowInsets.ime，配合 WindowCompat.setDecorFitsSystemWindows 才生效

**加分点**：三个 padding 区别是高频坑——fitsSystemWindows（老）、OnApplyWindowInsetsListener（View）、Modifier.windowInsetsPadding（Compose）；叠加使用会导致双重让位出现大空白。"""

PATCH['android-052'] = """**一句话**：测试分三层——不依赖设备的本地单测（快，主力）、跑在设备/模拟器上的插桩测试、跨应用的 UI 自动化；测 ViewModel 主要靠本地单测 + 协程测试库。

- **本地单测（test/）**：JUnit + MockK/turbine，测 ViewModel、Repository、工具类；ViewModel 测试用 Dispatchers.setMain 换测试 dispatcher、turbine 验证 StateFlow 序列、Fake Repository 注入
- **插桩测试（androidTest/）**：Espresso 测 View 体系、composeTestRule 测 Compose（onNodeWithText、assertIsDisplayed）、HiltAndroidRule 注入测试模块
- **UI Automator**：跨应用、系统层面的黑盒自动化
- **金字塔原则**：单测数量最多、UI 测试少而精；CI 上跑单测 + 编译，插桩跑真机回归

**加分点**：Composable 测试要点——用 testTag 定位、mainClock 控制 Recomposer 时间（动画）、StateFlow 用适度的 fake 而非真网络。"""

PATCH['android-053'] = """**一句话**：协程取消是协作式的——cancel() 只是设置取消标记，协程要跑到挂起点才会真正停下来抛 CancellationException；没有挂起点的死循环永远不会响应取消。

- **机制**：cancel 修改 Job 状态 → 下次到达挂起点（delay、yield、withContext…）时检查并抛 CancellationException → 协程结束
- **反例**：`while(isActive){ 纯 CPU 计算 }` 中间没挂起点——要主动 yield() 或 ensureActive()；这才是「取消不生效」的真正原因
- **超时**：withTimeout / withTimeoutOrNull，超时同样通过取消机制抛 TimeoutCancellationException
- **纪律**：捕获 CancellationException 必须重新抛出（catch (e: Exception) 会吞掉它破坏取消语义）；清理资源用 finally + NonCancellable

**加分点**：可以延伸到结构化并发——子协程取消会传播、父取消子全取消，把「取消正确性」交给作用域而不是人肉管理。"""

PATCH['android-054'] = """**一句话**：体积优化三板斧——代码用 R8 收缩、资源换矢量/WebP + 只留必要语言、so 按 ABI 拆分（上架 AAB 让 Play 自动下发）。

- **代码**：开 R8 shrink + 混淆；resConfigs 只保留支持的语言；审视依赖，一个大库拖一堆传递依赖时考虑精简或替换
- **资源**：png 全换 WebP（通常省 25%+）或 VectorDrawable；无用资源用资源收缩移除；大文件走 Asset Delivery/动态下发
- **Native**：ndk.abiFilters 只编 arm64-v8a（+x86_64 供模拟器）；上架 AAB 时 Play 按设备拆分 so，本地直发 APK 可用 splits 拆包
- **度量**：APK Analyzer（Android Studio）看体积大头，按 so/资源/classes 排序逐项治理；盯「下载体积」而非「磁盘体积」

**加分点**：能举实例更佳——如「接入一个 on-device 模型后 APK 从 124MB 涨到 189MB，通过只保留 2 个 ABI 的 so 和按需下载模型文件控制体积」。"""

PATCH['android-055'] = """**一句话**：用 MaterialTheme(colorScheme, typography, shapes) 统一管控设计基调，暗色模式靠 lightColorScheme/darkColorScheme 成对定义、跟随系统或手动切换。

- **结构**：自定义 AppTheme 包裹根组件；子组件一律从 MaterialTheme.colorScheme/typography 取值，禁止写死 Color(0xFF…)
- **暗色模式**：`val dark = isSystemInDarkTheme()` 选择 darkColorScheme/lightColorScheme；图像和自绘元素用 surface/onSurface 语义色而非固定色
- **动态取色**：Material3 dynamicColorScheme（Android 12+ 从壁纸取色），注意提供品牌色兜底
- **扩展语义色**：自定义扩展色（如 errorContainer）通过 CompositionLocal 或 colorScheme 扩展属性下发，保证全局一致

**加分点**：提「语义色」思想——UI 代码里只应出现 primary/surface 这类角色，而不是 hex 值；这样切换主题、品牌换肤都是零成本。"""

PATCH['android-056'] = """**一句话**：inline 把函数体（连同 lambda 参数）在调用处展开，消除高阶函数的对象创建和方法调用开销；reified 让内联函数的泛型参数在运行时「实体化」，可以做 `T::class`、`is T` 判断。

- **inline 的价值**：普通高阶函数每个 lambda 都要生成 Function 对象；内联后就是普通代码，forEach/repeat 这类高频小函数才不心疼。Kotlin 标准库里 let/run/with 全是 inline
- **代价与限制**：函数体会被复制到每个调用处，大函数别 inline；lambda 参数里的非局部 return 需要 crossinline/noinline 控制
- **reified**：JVM 泛型运行时被擦除，但内联函数知道实参类型——于是 `inline fun <reified T : Activity> Context.startActivity()`、Gson `fromJson<T>(json)` 这类 API 才写得出来
- 注意 reified 依赖内联，普通函数的泛型做不到

**加分点**：追问「inline 有没有性能魔法」要冷静——它优化的只是 lambda 开销，业务大函数 inline 反而膨胀字节码。"""

PATCH['android-057'] = """**一句话**：白屏是系统已经开窗、但应用首帧还没画出来的空窗，解法是「给窗口一个像样的启动背景」+「把首帧尽快画出来」，Android 12+ 直接用 SplashScreen API。

- **旧方案**：启动 theme 里设 windowBackground 为品牌色/Logo，首帧就绪后切回正常主题——视觉上消除白屏但启动耗时不变
- **新方案（Android 12+，compat 库向下兼容）**：系统统一出「图标 + windowSplashScreenBackground」的启动画面，支持图标动画与退出转场（installSplashScreen()），还可以 setKeepOnScreenCondition 托住直到首屏数据就绪
- **根本解法仍在启动耗时**：Application 瘦身、首屏布局轻、避免首帧前同步初始化

**加分点**：区分「白屏」与「黑屏」——取决于启动窗口背景取的是主题背景色还是 windowBackground；低于 Android 12 的适配仍是 theme 兜底为主。"""

PATCH['android-058'] = """**一句话**：List 的 map/filter 是急切求值，每步都新建一个中间集合、遍历一遍；asSequence() 转成惰性序列，元素逐个流过整条管道，末端操作才真正计算。

- **急切**：`list.filter{...}.map{...}` 产生两个中间 List，两次遍历——数据量小无所谓，可读性还好
- **惰性（Sequence）**：每个元素依次走完整条链，不产生中间集合；`first`/`take(n)` 可短路提前结束
- **适合**：大数据量、多步变换、可能提前终止的场景
- **不适合**：小集合（序列的迭代器开销反而更高）以及需要多次遍历/随机访问的场景

**加分点**：Java Stream 与 Sequence 同源思想；Kotlin 里还有个细节——Sequence 管道里放有副作用或无限生成器（generateSequence）时要小心没有末端操作就永不执行。"""

PATCH['android-059'] = """**一句话**：给组件配置 android:process 让它跑进独立进程，核心动机是隔离——崩溃隔离、内存隔离（最典型是把 WebView 或推送进程从主进程分出去）。

- **常见用法**：`:web` 进程跑 WebView（释放也不拖累主进程）、`:push` 进程保活推送、大文件处理进程
- **坑一**：每个进程启动都会重新走一遍 Application.onCreate——初始化要按进程名分流，别重复初始化
- **坑二**：内存完全隔离——静态变量、单例、SP 跨进程不一致（MODE_MULTI_PROCESS 早已不可靠），通信必须走 IPC（Binder/AIDL/Messenger/ContentProvider/MMKV）
- **代价**：多进程 = 多份内存基础开销 + 更快的进程上限触发 LMK，别滥用

**加分点**：还能提「多进程下的 Application 判断 currentProcessName 分发初始化」是必踩工程点；Android 9+ 默认禁止非主进程访问 WebView 数据目录需单独设置。"""

PATCH['android-060'] = """**一句话**：防重复点击的通用思路是「时间窗 + 状态位」：点击后短时间内的再点视为无效，或者用流式操作符做节流。

- **时间戳法**：记录上次点击时间，间隔小于阈值（如 500ms）直接 return，最简单可靠
- **标志位法**：点击后 isClickable=false，请求结束/定时器恢复——注意必须有恢复路径，否则按钮永久失效
- **协程/Flow 法**：MutableSharedFlow + throttleFirst/debounce，或点击事件先过 `debounce(300)` 再处理
- **封装**：统一封装 OnClickListener 或 Compose 的 Modifier.clickable 扩展，全局生效，别每个点击各写一遍

**加分点**：真正稳的方案是「业务层幂等」——防抖只能挡手抖，服务端/本地对重复提交要有幂等保护，两层配合才算完整。"""

PATCH['android-061'] = """**一句话**：自适应图标把图标拆成前景和背景两层（两层都是 108dp，安全区只有中间 66dp），系统按设备形状（圆形、圆角方等）去裁切，保证任意 launcher 上观感一致。

- **结构**：mipmap-anydpi-v26/ic_launcher.xml 里 <adaptive-icon> 引 foreground + background drawable，可用 vector
- **为什么做**：Android 8 之前各厂商形状随意，图标在不同桌面被裁得残缺；自适应后系统统一处理，还支持Launcher 视差/开启动画
- **设计要点**：重要内容放中央安全区，四周留被裁切的余量；避免带透明度的背景层
- **Android 13+**：还支持 themed icon（单色主题图标）；Android 12+ 启动画面的图标也取自自适应图标

**加分点**：多品牌 ROM（小米/OPPO 等）有自己的形状规则，上线前用各种 launcher 实测裁切效果是标配流程。"""

PATCH['android-062'] = """**一句话**：把回调式 API 桥接成协程的标准工具是 suspendCancellableCoroutine——挂起当前协程，在回调里 resume 结果，取消时反注册回调。

- **模板**：`suspendCancellableCoroutine { cont -> api.call(callback = { cont.resume(it) }, onError = { cont.resumeWithException(it) }) ; cont.invokeOnCancellation { api.cancel() } }`
- **必须做的两件事**：保证 resume 只被调用一次（回调可能多次触发）；invokeOnCancellation 里释放资源/取消底层任务，否则取消协程了底层请求还在跑
- **更省事的替代**：能改造成「数据流」的监听型 API 用 callbackFlow / channelFlow（awaitClose 反注册）；一次性结果才用 suspendCancellableCoroutine
- Kotlin 官方还有 coroutineScope.future() / CompletableDeferred 可用于跨线程回调桥接

**加分点**：强调「回调在别的线程触发也没关系」——resume 是线程安全的，会正确恢复到原协程上下文。"""

PATCH['android-063'] = """**一句话**：敏感数据绝不明文落盘——标准方案是 Android Keystore 硬件密钥 + 加密后存储，token 这类凭据还可以放 EncryptedSharedPreferences 或账号体系（AccountManager）。

- **Android Keystore**：密钥生成在 TEE/StrongBox 里不可导出，只能指定用途（加密/解密、认证绑定），即使 root 也难拿走密钥
- **封装**：Jetpack Security 的 EncryptedSharedPreferences / EncryptedFile 用 Keystore 主密钥做 AES 加密，明文只在内存
- **分层策略**：短命 token 放内存 + EncryptedPrefs 持久化；高敏操作用 BiometricPrompt（生物认证）二次确认；银行类场景考虑 KeyChain/证书绑定
- **反面教材**：SP 明文存 token、数据库不加密（可配 SQLCipher）、日志打印敏感信息

**加分点**：可提安全基线——allowBackup 关掉、 exported 组件收紧、网络安全配置（networkSecurityConfig）禁明文流量、证书锁定防中间人。"""

PATCH['android-064'] = """**一句话**：Compose 靠比较参数决定「跳过重组」，参数是 stable 类型才可能被安全跳过；不稳定类型每次都强制重组，这是重组过多的头号原因。

- **stable 的定义**：值不可变，或可变但「变更可被 Compose 感知」（如 MutableState）；基本类型、String、全 val 且字段也 stable 的 data class 自动推断为 stable
- **常见不稳定**：含 var 字段的类、List/Map 接口（实现可能可变，编译器不敢假设）、外部库无标注的类
- **后果**：不稳定参数会让所在组件「永远重组」，列表大时明显卡顿
- **解决**：@Immutable/@Stable 注解声明契约；集合改用 kotlinx.collections.immutable 的 ImmutableList；把可变字段抽出去

**加分点**：用编译器报告验证——Kotlin 编译器选项加 `stabilityConfigurationPath` 或 Compose Compiler Metrics 看 skippable/restartable 状态，比拍脑袋靠谱。"""

PATCH['android-065'] = """**一句话**：Doze 和 App Standby 是系统的省电闸门——设备静止息屏后延迟网络、Job、Alarm（精确闹钟除外），少用的 App 被限制更狠，后台任务设计必须考虑这点。

- **Doze**：息屏且静置后进入，维护窗口期才放行网络/任务；setExactAndAllowWhileIdle / setAndAllowWhileIdle 可穿透（有频率限制）
- **App Standby**：按用户使用频率把 App 分桶（活跃/常用/常用度低/极少用），限制逐级加严；用户主动打开就回活跃桶
- **对业务的影响**：推送延迟（国产厂商另说，走厂商通道）、同步延迟、周期任务被拉长
- **适配**：WorkManager 自动兼容 Doze；高优推送用高优先级 FCM（国产走厂商推送）；别滥用前台服务绕限制，会被电量优化反面提示

**加分点**：Battery Historian 分析耗电、adb shell dumpsys deviceidle 控制Doze 测试是工程细节加分点。"""

PATCH['android-066'] = """**一句话**：Flow 的背压就是上游 emit 快于下游处理时的「挤压」问题；Flow 用挂起式 emit 天然做了协作式背压——下游没处理完，emit 就挂起等它。

- **默认行为**：emit 是挂起函数，收集端慢会自动拖慢发射端——正确但吞吐低
- **buffer(n)**：给上下游之间加缓冲区，发射不等收集，提高吞吐；配合 onBufferOverflow 策略
- **conflate**：只保留最新值、丢弃中间值（= buffer(CONFLATED)），UI 状态类场景最合适
- **collectLatest**：新值到来取消上一个未完成的处理块（旧请求作废），搜索、预览类场景标配
- **源头治理**：debounce/sample 从源头降频，比事后缓冲更治本

**加分点**：对比 RxJava 需要显式 onBackpressure 系列算子，Flow「默认挂起」的语义更安全——不会悄悄丢数据，丢不丢、怎么丢由你显式选。"""

PATCH['android-067'] = """**一句话**：Flow 是基于协程的异步数据流，支持 map/filter/flatMap 等操作符；冷流按需生产、热流持续广播，选型看「数据是随取随算还是持续推送」。

- **冷流**：`flow{}`、`asFlow()`——有收集者才开始执行，每个收集者独立跑一遍生产逻辑；适合一次性查询、网络请求
- **热流**：StateFlow/SharedFlow——独立于收集者存在，新订阅者从当前状态/重放缓冲接入；适合 UI 状态与事件
- **互转**：stateIn/shareIn 把冷流共享化；asFlow/asLiveData 跨体系桥接
- **特性**：emit 挂起式背压、异常显式处理（catch）、结构化并发取消

**加分点**：一句话归纳工程分工——数据层（Room/Retrofit/DataStore）产冷流，ViewModel 用 stateIn 转热流，UI 层 collectAsStateWithLifecycle 收集，三层各司其职。"""

PATCH['android-068'] = """**一句话**：StateFlow 是「永远有值的最新状态」（必须给初始值、默认去重、新订阅者拿当前值），SharedFlow 是「事件广播器」（无初始值、可配重放和缓冲策略）。

- **StateFlow**：value 随时可读、equals 相等不发射（天然去重）、replay 恒为 1、黏性——订阅即收到最新状态；UI 状态唯一选择
- **SharedFlow**：replay 配历史重放条数、extraBufferCapacity 配缓冲、onBufferOverflow 配溢出策略；replay=0 时新事件只发给在线订阅者——Toast、导航这类一次性事件用它防「重放旧事件」
- **常见事故**：把一次性事件放 StateFlow → 转场回来又弹一次旧 Toast；放 SharedFlow(replay=0) 就没这个问题
- StateFlow 可以理解成 replay=1 + 去重 + 必须有初值的特殊 SharedFlow

**加分点**：工程惯例——状态走 StateFlow、事件走 Channel(replay=0)/SharedFlow，两套管道分清职责，UI 层的诡异重放 bug 大都源于混用。"""

PATCH['android-069'] = """**一句话**：replay 决定新订阅者能收到多少条历史事件，extraBufferCapacity 是历史之外的「突发缓冲」，onBufferOverflow 决定缓冲满时丢数据还是挂起发送。

- **replay = n**：新订阅者立刻补收最近 n 条；注意这会让「一次性事件」被重放，事件流一般设 0
- **extraBufferCapacity = m**：在 replay 之外再加 m 个槽位吸收突发流量，emit 在总缓冲未满时不挂起
- **onBufferOverflow**：SUSPEND（默认，慢消费者拖慢生产者）/ DROP_OLDEST（丢最旧，适合「只关心最新」）/ DROP_NEWEST（丢最新，慎用——丢的往往是刚发生的那条）
- **总缓冲**= replay + extraBufferCapacity；SharedFlow 无订阅者时不缓存（除非 replay>0）

**加分点**：踩坑场景——高频发射 + SUSPEND + 收集端做重活 → 发射端被拖慢甚至泄漏，此时 DROP_OLDEST 或 collectLatest 才是对的方向。"""

PATCH['android-070'] = """**一句话**：stateIn/shareIn 把冷流「提升」成共享热流——上游只跑一份、结果共享给所有收集者；WhileSubscribed(5000) 的意思是「有订阅者才启动上游，最后一个订阅者走掉后等 5 秒再停」。

- **三参数**：scope（上游跑在哪个作用域，通常 viewModelScope）、started（启动策略）、replay/initialValue
- **started 三选**：Eagerly 立即启动（不管有没有人订阅）；Lazily 首个订阅者出现才启动且不再停；WhileSubscribed 无订阅自动停
- **为什么是 5000ms**：旋转屏幕时 UI 重建约 1 秒内重新订阅，5 秒缓冲避免上游停止重启、重新请求——「订阅间隙」的业界惯例值
- **stateIn vs shareIn**：stateIn 产出 StateFlow（带初值，做 UI 状态）；shareIn 产出 SharedFlow（做事件或单纯共享）

**加分点**：能答出「WhileSubscribed 同时解决了后台上游空转和旋转重复请求两个问题」就是满分；数据层仍保持冷流，转换发生在 ViewModel 是标准分层。"""

PATCH['android-071'] = """**一句话**：flowOn(Dispatchers.X) 改变的是它**上游**（发射端）的执行上下文，下游收集不受影响；withContext 是把一段代码块整体切到别的调度器执行完再回来，不是 Flow 专用。

- **用法**：`flow { emit(ioWork()) }.flowOn(Dispatchers.IO)`——发射跑在 IO，collect 留在调用方（通常 Main）
- **语义**：flowOn 之后的操作符属于「下游」，仍在原上下文；可以在流的不同段多次 flowOn
- **withContext 对比**：它是协程级切换，用于 suspend 函数内部切线程拿结果；Flow 内部逻辑统一交给 flowOn 更声明式
- **别混用**：在 emit 周围直接 withContext 切线程会触发「Flow invariant」异常——Flow 禁止从不同上下文发射，线程切换交给 flowOn

**加分点**：实际项目里 Room/Retrofit 的 suspend 接口已自带线程调度，flowOn 常用于包装第三方回调或本地文件 IO。"""

PATCH['android-072'] = """**一句话**：三者都在处理「生产快于消费」，区别是：buffer 排队不丢值、conflate 丢中间只留最新、collectLatest 来新值就取消旧处理。

- **buffer(n)**：发射与收集并行，值先进缓冲区排队——**不丢数据**，只是解耦提速；适合要处理全部数据的场景
- **conflate**：收集端来不及就丢中间值，保证拿到的是最新值——适合状态刷新（UI 只在乎最新）
- **collectLatest**：新值到达直接取消上一个还没跑完的 collect 块再开始处理新值——适合搜索联想、预览渲染（旧请求自动作废）
- **选型口诀**：数据都不能丢 → buffer；只关心最新值 → conflate；处理本身要被最新值打断 → collectLatest

**加分点**：collectLatest 的「取消」发生在处理块内的挂起点，块里纯 CPU 代码一样不会被中断——想立即断还要配合 ensureActive。"""

PATCH['android-073'] = """**一句话**：callbackFlow/channelFlow 把「注册回调式」的 API 转成冷流：flow 体内注册监听、trySend 发射、awaitClose 里反注册；区别是 callbackFlow 只能在单线程发射（设计为配合主线程回调），channelFlow 支持多线程并发发射。

- **模板**：`callbackFlow { val l = object: Listener { onEvent = { trySend(it) } }; api.register(l); awaitClose { api.unregister(l) } }`
- **awaitClose 必须写**：它保证流取消/完成时释放资源；漏掉 = 监听器泄漏
- **回调在子线程**：callbackFlow 会 fail fast 要求切换（ConflatedCallbackFlow 语义），子线程回调先切到单线程或直接用 channelFlow
- **冷流语义**：每个收集者独立注册/注销一次监听——多订阅场景记得 stateIn/shareIn 共享

**加分点**：典型落地——定位、蓝牙、传感器、Firebase 监听全部转 Flow 后，UI 层可以用统一的 repeatOnLifecycle 收集，生命周期安全。"""

PATCH['android-074'] = """**一句话**：Channel 的 capacity 参数决定 send 什么时候挂起、缓冲满时怎么办——从「必须握手」到「无限缓冲」到「丢旧/丢新」一整套策略。

- **RENDEZVOUS（默认 0）**：无缓冲，send 必须等到 receive 握手才返回
- **BUFFERED（默认 64）**：固定缓冲，满了 send 挂起
- **UNLIMITED**：无限缓冲，send 永不挂起——生产远快于消费时有 OOM 风险
- **CONFLATED**：容量 1 且新值覆盖旧值，只保留最新
- **DROP_OLDEST / DROP_NEWEST**：固定容量 + 溢出丢最旧/最新，send 不挂起

**加分点**：Channel 是「一次投递、单个消费者」语义（元素只被消费一次），多播要 SharedFlow；事件一次性消费（如导航）用 Channel(receiveAsFlow()) 反而更防重放。"""

PATCH['android-075'] = """**一句话**：三个 flatMap 决定「上游每个值触发的内层流」之间是排队、并发还是互相顶替——串联用 Concat、并发合并用 Merge、只要最新用 Latest。

- **flatMapConcat**：内层流串行——前一个完成才开始下一个，保序但慢；适合「必须按顺序执行」的链式请求
- **flatMapMerge(concurrency)**：内层流并发跑、结果按完成顺序交错发射，吞吐高、乱序；适合批量独立查询
- **flatMapLatest**：新上游值到来时取消上一个内层流，只保留最新——搜索框输入变化取消旧请求的标准答案
- 命名规律与 collectLatest/conflate 一脉相承：「Latest = 顶替旧任务」

**加分点**：面试常追场景题——「搜索联想用哪个？」答 flatMapLatest + debounce + distinctUntilChanged 组合，再补一句「切换分页/Tab 也同理」。"""

PATCH['android-076'] = """**一句话**：combine 是「各取最新值重算」（任一流更新就触发），zip 是「一一配对等待」（像拉链），merge 是「同类流按时序汇合」（不做配对）。

- **combine**：保留每个流的最新值，任一流发射就用全体最新值调一次 transform；典型：关键字 Flow + 筛选 Flow 组合成查询请求
- **zip**：第 n 个值配第 n 个值，谁快谁等；任一流结束整体结束；适合两个天然成对的序列
- **merge**：多个同类型流合成一个流，值按到达顺序原样通过；典型：合并多个事件源（多个按钮的点击流）
- 记忆：combine 重在「组合状态」、zip 重在「对齐序列」、merge 重在「汇合来源」

**加分点**：combine 多流场景有 combine(f1,f2,f3…){} 重载；需要注意 combine 初次发射要等所有流都至少发过一个值。"""

PATCH['android-077'] = """**一句话**：debounce 是「安静一会儿才发最后那个值」（防抖）、sample 是「固定周期取最新值」（节流）、distinctUntilChanged 是「和上次一样就不发」（去重）。

- **debounce(timeout)**：值到来重置计时器，窗口内没有新值才发射最后一个——搜索框每敲一个字都请求的天敌
- **sample(period)**：每 period 取窗口内最新值发射，中间值丢弃——传感器、进度条这类高频流的降频器
- **distinctUntilChanged**：equals 相等的连续值只发第一个——常与 StateFlow（本身去重）配合用于普通 Flow，防止无意义刷新
- **组合拳**：`input.debounce(300).distinctUntilChanged().flatMapLatest { search(it) }` 是搜索场景标准模板

**加分点**：区分 debounce 与 sample 的语义——debounce「等你停下」、sample「按拍子采样」；前者适合离散输入，后者适合连续信号。"""

PATCH['android-078'] = """**一句话**：catch 只捕获它**上游**的异常，onCompletion 相当于 finally，retry 是「捕获上游异常后重订上游」；下游和 collect 里的异常它们都管不着。

- **catch{}**：放在流末尾捕获之前所有操作符的异常，可换成发射错误占位值；想连 collect 的异常也处理 → 用 try/catch 包 collect，或把 collect 逻辑挪到 onEach 并把 catch 放最后
- **onCompletion{}**：成功/失败都回调（cause 参数区分），资源收尾用；类似 try/finally 而非 catch
- **retry/retryWhen**：异常时重新从头订阅上游（网络抖动重试场景），可配 delay 重试退避；无限 retry 要给次数
- **大坑**：catch 吞掉 CancellationException 会破坏取消——rethrow 是底线

**加分点**：能画出「异常只向下游传播、catch 靠位置决定管辖范围」这张图，基本就把 Flow 异常模型讲透了。"""

PATCH['android-079'] = """**一句话**：背压是上游产出快于下游消费导致的数据积压；Flow 的 emit 是挂起函数，天然是「协作式背压」——下游没处理完，上游自动等，需要吞吐或允许丢值时再上缓冲算子。

- **默认（无缓冲）**：emit 等待 collect 处理完才继续——安全不丢数据，吞吐低
- **提吞吐**：buffer(n) 排队解耦；flowOn 换调度器本身也引入缓冲
- **允许丢**：conflate 只留最新；collectLatest 取消旧处理；sample/debounce 源头降频
- **溢出策略**：buffer 配 onBufferOverflow（SUSPEND/DROP_OLDEST/DROP_NEWEST）

**加分点**：和 RxJava 对比是加分题——RxJava 默认「无背压直接爆」（MissingBackpressureException），要显式选 onBackpressureBuffer/Drop/Latest；Flow 默认挂起等待，语义更安全。"""

PATCH['android-080'] = """**一句话**：Flow→LiveData 用 asLiveData()，LiveData→Flow 用 asFlow()，桥接都能通，但注意生命周期语义差异。

- **Flow → LiveData**：`flow.asLiveData()` 内部开协程收集，默认超时 5 秒无活跃观察者就停上游（近似 WhileSubscribed）；适合存量 LiveData 页面逐步接 Flow 数据层
- **LiveData → Flow**：`liveData.asFlow()` 得到冷流；View 体系里收集记得配合 flowWithLifecycle(lifecycle, STARTED) 或 repeatOnLifecycle 防后台空转
- **注意**：LiveData 的「主线程 setValue」约束在转 Flow 后消失，但原始值仍来自主线程；distinctUntilChanged 对应 LiveData 的去重行为不完全一致
- **方向建议**：新代码统一 Flow/StateFlow，LiveData 只做迁移期的兼容层，最终目标删掉桥接

**加分点**：能说出 asLiveData 的 timeoutInMs 参数（默认 5000）和它与 stateIn WhileSubscribed(5000) 的对应关系，说明真理解了两套体系。"""

PATCH['android-081'] = """**一句话**：冷流每次 collect 都从头执行一遍生产逻辑——两个收集者就是两次数据库查询/网络请求；要共享就让 stateIn/shareIn 把它转成「上游只跑一份」的热流。

- **为什么**：`flow { query() }` 的生产代码属于每个收集者，Flow 本身只是「执行配方」
- **解法**：`flow.stateIn(viewModelScope, WhileSubscribed(5000), initial)`——上游在 ViewModel 作用域单例运行，收集者只是订阅结果
- **判别**：上游是「有副作用的昂贵操作」（请求、写库）必须共享；纯内存变换无所谓
- **顺带收益**：stateIn 后即使页面重建重复收集，上游也不会重启（配置 5 秒缓冲的话）

**加分点**：Room 的 Flow 查询是特例——它监听的是表失效追踪，多个收集者共享同一个失效监听，重复收集的开销主要在重映射而非重新查询。"""

PATCH['android-082'] = """**一句话**：`flow.onEach { }.launchIn(scope)` 是「在这个作用域里启动协程收集流」的简写；它和直接 collect 的本质区别是 launchIn 不挂起当前协程，返回的 Job 还能单独取消。

- **collect**：挂起函数，collect 之后的代码要等流结束——在同一个协程里 collect 两条流就串行了
- **launchIn**：等价于 `scope.launch { flow.collect() }`，立即返回 Job；多条流并行收集就各 launchIn 一个
- **onEach**：对每个值做副作用（打日志、埋点），不改变流的内容；把处理逻辑写在 onEach 再 launchIn，链条更清晰
- **惯例**：`flow.onEach(::handle).launchIn(viewModelScope)` 放 init 块里是 ViewModel 收集事件流的标准姿势

**加分点**：提醒 collect 阻塞语义的坑——init 里顺序 collect 两条流，第二条永远收不到；要么 launchIn，要么 launch 包裹。"""

PATCH['android-083'] = """**一句话**：结构化并发要求协程必须在明确的作用域里启动、形成父子 Job 树——父取消则子全取消、父要等子都完成才算完成、异常按树传播；GlobalScope 脱离这棵树，所以不推荐。

- **解决什么**：回调时代的「孤儿任务」——页面销毁了请求还在跑、结果回来操作已回收的 View 崩溃、任务失控没人取消
- **三保证**：层级取消（cancel 向下级联）、生命周期绑定（scope 销毁清干净所有子协程）、父等待子（coroutineScope 块结束前子协程全部完成）
- **GlobalScope 的问题**：与进程同寿、不随组件销毁取消、异常没人管——除了真·全局任务（进程级日志）外都是泄漏风险
- **工程实践**：viewModelScope/lifecycleScope/自定义 scope，按生命周期选作用域

**加分点**：可以补充 SupervisorJob 打破「一子失败全树崩」的默认语义，用于列表项并行加载这种「单点失败可容忍」的场景。"""

PATCH['android-084'] = """**一句话**：cancel() 只是把 Job 标记为「取消中」，协程要在挂起点或主动检查处才会真正停下——所以可取消代码的关键是「让出检查机会」。

- **自动响应点**：delay、yield、withContext、ensureActive() 等挂起点都会抛 CancellationException
- **CPU 密集循环**：没有挂起点就永不响应——循环里周期性 `ensureActive()` 或 `yield()`
- **catch 纪律**：捕获 CancellationException 必须重新抛出；catch(Exception) 一把梭会吞掉取消导致「取消不掉」
- **收尾**：finally 里做清理；清理时还要挂起（如关流）用 `withContext(NonCancellable)`
- **检测状态**：isActive 查询、ensureActive() 查询+抛出二合一

**加分点**：提一句 Job.cancelAndJoin()——先取消再等它真正结束，是等待后台任务收尾的标准组合。"""

PATCH['android-085'] = """**一句话**：两者都「等所有子协程完成」，区别在异常传播：coroutineScope 一个子失败全家陪葬；supervisorScope 子失败互不牵连，每个子协程自己兜异常。

- **coroutineScope**：默认语义——任一子协程异常就取消其余兄弟并向上传播，适合「必须整体成功」的任务组（如同时拉三份数据拼一屏）
- **supervisorScope**：SupervisorJob 语义——子协程失败只影响自己，其他照常跑；子协程必须自己 try/catch 或在 launch 时配 handler，否则异常没人接
- **经典误用**：supervisorScope 里以为异常会自动传播到父级——不会；async 在 supervisorScope 里要用 await 拿结果再处理
- **衍生**：SupervisorJob() 用在自定义 scope（如 Application 级）让单个任务崩溃不废掉整个 scope

**加分点**：一句话记忆——「coroutineScope 是一荣俱荣一损俱损，supervisorScope 是各自安好、自生自灭（但要自担异常）」。"""

PATCH['android-086'] = """**一句话**：CoroutineExceptionHandler 只对「未被嵌套的根协程」里未捕获的异常生效——子协程异常默认上抛给父协程处理，给它加 handler 是无效的。

- **生效范围**：scope 顶层 launch 的未捕获异常；装在 CoroutineContext 末尾兜底，防止进程崩溃
- **不生效的典型**：子 launch、async（异常存在 Deferred 里，await 时抛）、已被 try/catch 的
- **与 try/catch 分工**：能局部处理的用 try/catch（业务错误）；想全局兜底防崩的用 handler（日志上报 + 静默或重启策略）
- **async 特例**：async 的异常不立即抛，await 才抛；但在普通作用域里第一个失败的 async 仍会立刻取消整个作用域——要看结果必须配 supervisorScope

**加分点**：工程实践——Application 级 scope 装 CoroutineExceptionHandler 做统一上报，业务协程内部再精细 try/catch，两层别混。"""

PATCH['android-087'] = """**一句话**：launch 发射「不返回值的任务」拿 Job；async 发射「要返回值的任务」拿 Deferred，await 取结果；异常行为差别是最大陷阱。

- **选型**：开个火不用管（写库、刷缓存）→ launch；并发两个请求再合并结果 → 两个 async + await
- **异常差异**：launch 未捕获异常立即传播并取消作用域；async 的异常存在 Deferred 里等 await 抛，但注意——默认作用域里 async 失败的瞬间就会取消兄弟协程，哪怕你还没 await
- **规范用法**：并发取多个结果用 supervisorScope + async，await 处各自 try/catch
- **避免**：async 不 await（结果和异常都没人接）、launch 里塞需要返回值的逻辑

**加分点**：经典题「并行两个请求怎么写」的满分答案：supervisorScope { val a = async{api.a()}; val b = async{api.b()}; combine(a.await(), b.await()) }。"""

PATCH['android-088'] = """**一句话**：withContext 是「把当前协程切到指定调度器执行、拿到结果再回来」，串行一步到位；async 是「另开协程并行跑」，要多任务同时进行才用它。

- **withContext**：不新建并发、开销小、顺序代码好读——`val user = withContext(IO){ dao.get() }` 后自动回原上下文；绝大多数「切线程拿结果」场景的标准答案
- **async**：真正并行——两个 IO 任务同时跑，总耗时取 max；串行场景用 async 是浪费（还引入 await 的异常复杂度）
- **经验法则**：单个耗时操作 withContext；n 个独立操作要提速才 async
- **共同点**：都挂起当前协程等待结果，都不阻塞线程

**加分点**：能答「withContext 结束后恢复到原来的 dispatcher，所以 UI 层调用它之后直接更新视图是安全的」就体现了对协程调度恢复机制的理解。"""

PATCH['android-089'] = """**一句话**：runBlocking 阻塞当前线程直到协程块跑完，是「挂起世界」与「阻塞世界」的桥——只该出现在 main 函数和测试里，Android 业务代码禁用。

- **合法用途**：JVM main 函数里调 suspend、单测里桥接、平台胶水代码（极少）
- **主线程灾难**：主线程 runBlocking = 卡 UI 等 ANR，等待期间主线程被占死
- **死锁风险**：在协程里再 runBlocking 同一线程的调度器，互相等待直接死锁
- **正确替代**：业务里等结果 → 挂起函数 + withContext；顶层启动 → scope.launch；测试 → runTest

**加分点**：追问「为什么测试推荐 runTest 而不是 runBlocking」——runTest 会跳过 delay 的真实等待（虚拟时间）并检测泄漏的子协程，跑得快还能抓「协程没跑完」的 bug。"""

PATCH['android-090'] = """**一句话**：Main 跑 UI、IO 跑阻塞读写、Default 跑 CPU 计算，Main.immediate 是「已在主线程就立刻执行、不再切一次」的优化版 Main。

- **Main**：Android 主线程调度器，只放轻量 UI 操作；耗时直接 ANR
- **Main.immediate**：不做「切回主线程」的额外调度——如果已经在主线程，代码就地执行；适合避免不必要的帧延迟（viewModelScope 默认就是它）
- **IO**：为阻塞 IO 设计的弹性线程池（核心 64），网络/文件/数据库
- **Default**：线程数 = CPU 核数，排序、JSON 解析、Bitmap 处理等 CPU 密集任务
- **纪律**：IO 池跑 CPU 重活会饿死真正的 IO 任务；用错通常不崩，但性能债看不见地累积

**加分点**：可补充 LimitedParallelism（IO.limitedParallelism(1)）做单线程串行队列，是协程里替代「单线程 HandlerThread」的正规姿势。"""

PATCH['android-091'] = """**一句话**：资源释放放 finally（或 use{}），但 finally 里若要执行挂起的清理动作，必须包 withContext(NonCancellable)——否则协程已取消，挂起函数一进来就抛异常，清理根本跑不完。

- **标准写法**：`try { doWork() } finally { withContext(NonCancellable) { stream.flush(); stream.close() } }`
- **use{}**：Closeable.use 内部就是 try/finally，同步资源首选
- **为什么 NonCancellable**：cancel 之后协程处于取消态，普通挂起函数立即抛 CancellationException；NonCancellable 建立一个「永不取消」的上下文让清理跑完
- **其他路径**：invokeOnCancellation（suspendCancellableCoroutine 场景）、监听器反注册放 awaitClose（callbackFlow）

**加分点**：注意区分「取消后不能做新工作」与「清理必须完成」——finally 里的非挂起清理（置空引用）不需要 NonCancellable。"""

PATCH['android-092'] = """**一句话**：协程里用 Mutex 做互斥、Semaphore 做并发限流——它们都是挂起式（等待时不占线程），synchronized 是线程阻塞锁，在挂起函数里会卡死线程还保护不住跨挂起点的临界区。

- **Mutex**：`mutex.withLock { 临界区 }`——lock 时挂起排队、unlock 唤醒下一个；可跨挂起点持有；要公平可用 fair 参数
- **Semaphore(n)**：`semaphore.withPermit { }` 限制最多 n 个协程同时进——并发下载限速、限流并发请求的标准工具
- **synchronized 的问题**：它是阻塞式线程锁，挂在 IO 线程上等锁会浪费线程；且协程在临界区里挂起恢复后可能换了线程，锁的语义直接错乱
- **更高层选择**：能不用共享可变状态就不用——Actor/StateFlow/Channel 把并发收敛到单点

**加分点**：能提「Mutex 保护的是逻辑临界区而不是线程」这一句，基本就把协程并发和线程并发的心智差异讲清楚了。"""

PATCH['android-093'] = """**一句话**：lifecycleScope.launch 里直接 collect 会一直收到 DESTROY 才停——App 退到后台还在白白收集、刷新；repeatOnLifecycle(STARTED) 让收集随「界面可见」启停。

- **问题**：后台收集浪费流量/电量，还可能对不可见 UI 做操作；STARTED 以下本不该处理 UI 数据
- **正确写法**：`lifecycleScope.launch { repeatOnLifecycle(STARTED) { flow.collect { } } }`——进入 STARTED 开始收集、退到 STOPPED 自动挂起、回来恢复
- **flowWithLifecycle(lifecycle, STARTED)**：单流收集的便捷写法，多条流时 repeatOnLifecycle 更省协程
- **对比 launchWhenStarted**：它只是挂起协程不取消，上游仍在跑，已被官方标记不推荐

**加分点**：这段代码可以封装成项目统一扩展（如 collectWithLifecycle），把生命周期纪律固化成团队默认，避免每个人各写各的。"""

PATCH['android-094'] = """**一句话**：collectAsState 在组合期间永不停歇地收集（后台也在收）；collectAsStateWithLifecycle 基于 repeatOnLifecycle，界面不可见自动停止收集、可见自动恢复，是 UI 层的默认选择。

- **collectAsState**：等价于一直 collect——后台推送状态照样触发重组，浪费资源，还可能在后台做无意义副作用
- **collectAsStateWithLifecycle**：跟随 STARTED 启停收集；androidx.lifecycle:lifecycle-runtime-compose 提供
- **行为差异场景**：App 退后台来了 10 条状态更新——前者重组 10 次（虽然看不见），后者 0 次，回前台拿最新值
- **注意**：停止收集 ≠ 停止上游；上游还在 stateIn/WhileSubscribed 的 5 秒缓冲内，超时后上游也停——两层配合才是完整省电链路

**加分点**：能顺着说出「collect → repeatOnLifecycle → WhileSubscribed 三级生命周期闸门各自管哪一段」就是这条知识链的完全体。"""

PATCH['android-095'] = """**一句话**：协程测试用 runTest（虚拟时间、自动等待子协程、检测泄漏）+ TestDispatcher 替换 Main，Flow 测试用 Turbine 把断言写成一行行 awaitItem()。

- **runTest**：delay 被虚拟时间瞬间跳过（测 1000ms 超时逻辑零等待）；测试结束前会等待未完成子协程，残留协程直接报错
- **替换 Main**：@Before 里 `Dispatchers.setMain(StandardTestDispatcher())`，@After resetMain；否则 viewModelScope 的代码在测试里炸
- **Turbine**：`flow.test { assertEquals(1, awaitItem()); awaitComplete() }`——把「订阅→逐值断言→等完成」封装得清清楚楚，还自带超时防挂死
- **注入调度器**：ViewModel 构造接收 Dispatcher 提供者，测试注入 TestDispatcher、生产注入真 Dispatcher——可测试性的关键一步

**加分点**：能提 advanceTimeBy() 控制虚拟时间推进（测 debounce）和 runCurrent() 手动推进任务，说明真写过协程测试。"""

PATCH['android-096'] = """**一句话**：viewModelScope 是 ViewModel 自带的作用域（SupervisorJob + Dispatchers.Main.immediate），在 onCleared() 时自动取消全部子协程——「请求跟着 ViewModel 活」的默认容器。

- **线程**：默认 Main.immediate——启动协程的代码若已在主线程就立即执行；做 IO 要自己 withContext(IO) 或调 suspend 数据层接口
- **取消时机**：onCleared()——Activity 真正销毁（非旋转）或 Fragment 被移除时；配置变更不触发，所以请求能活过旋转
- **SupervisorJob**：一个请求失败不会取消 scope 里其他请求——多请求并行互不拖累
- **纪律**：别把 viewModelScope 传给脱离 ViewModel 生命周期的对象（单例、static），否则取消链断裂

**加分点**：扩展知识——自定义 AndroidViewModel 场景外的 scope 可用 Closeable + coroutineScope（2.5+ 的 viewModelScope 实现），KMP 项目里没有 AndroidX 时可自己组装等价物。"""

PATCH['android-097'] = """**一句话**：SavedStateHandle 是 ViewModel 专属的键值容器，数据随系统的 saved instance state 持久化，进程被杀重建后自动恢复；但它走 Bundle 通道，只适合存少量简单数据。

- **能存**：基本类型、String、Parcelable/Serializable 等可入 Bundle 的对象；总体积受 Bundle ~1MB 限制，还影响启动耗时
- **适合**：筛选条件、当前选中 id、滚动位置、导航参数——「重建后能据此恢复体验」的关键少量数据
- **不适合**：列表全量数据（交给仓库重新拉）、二进制大对象（落文件/数据库）
- **配合 StateFlow**：`handle.getStateFlow(key, initial)` 返回可写 StateFlow，赋值自动持久化——旋转和进程死亡都不丢
- **恢复链路**：进程死亡重建 → 系统重建 Activity → ViewModelProvider 用SavedStateHandle 恢复 → ViewModel 据此重新加载数据

**加分点**：能区分三个恢复层次（内存内配置变更→ViewModel；进程死亡→SavedStateHandle；永久→DataStore/DB）并说出各自承载的数据量级，就是完整答案。"""

PATCH['android-098'] = """**一句话**：ViewModel 必须经过 ViewModelProvider 创建才会被纳入 ViewModelStore 存活于配置变更——直接 new 出来的就是个普通对象，没有生命周期加成；需要参数就走 Factory 或 Hilt 注入。

- **为什么不能 new**：ViewModel 的「旋转存活」来自 Activity 重建时从 ViewModelStore 里取回同一实例；自己 new 的新实例和 store 毫无关系
- **Factory 方式**：实现 ViewModelProvider.Factory，在 create(Class) 里手动构造 `MyViewModel(repository)`——无 DI 框架时的标准做法
- **Hilt 方式**：构造函数 @Inject constructor + 类上 @HiltViewModel，参数（Repository、SavedStateHandle）自动注入，零手写 Factory
- **CreationExtras**（现代 Factory）：从 extras 里拿 Application/SavedStateHandle，比继承 AndroidViewModelFactory 干净

**加分点**：能说出「ViewModelProvider(this).get(MyViewModel::class.java) 内部：store 取 → 没有则 Factory 创建 → 存入」这条链路更佳。"""

PATCH['android-099'] = """**一句话**：新项目默认 StateFlow——协程生态、多平台可复用、操作符全；LiveData 的价值只剩「生命周期自动感知」和存量 Java/View 体系的兼容。

- **StateFlow 优势**：纯 Kotlin 可跑 KMP、map/combine/debounce 等全套操作符、测试无需 InstantTaskExecutorRule、初始值显式（编译期就要求你想清楚初态）
- **LiveData 残余价值**：自动感知生命周期（UI 零成本）；Java 项目/老代码低成本维护；DataBinding 只认它
- **迁移策略**：数据层全面 Flow 化；ViewModel 对内 StateFlow、存量 View 页面用 asLiveData 过渡；新 UI 一律 Compose + collectAsStateWithLifecycle
- **注意**：StateFlow 需 repeatOnLifecycle/collectAsStateWithLifecycle 补上生命周期这一课，这是迁移最容易漏的

**加分点**：一句话总结——「LiveData 是 Android 专属过渡品，StateFlow 是跨平台终局方案；选型跟着团队技术栈走，别为改而改」。"""

PATCH['android-100'] = """**一句话**：Lifecycle 用 Event（ON_CREATE…ON_DESTROY，一次性时间点）驱动 State（INITIALIZED→CREATED→STARTED→RESUMED，可停留的当前状态）；自定义组件实现 LifecycleEventObserver 或 DefaultLifecycleObserver 即可感知。

- **Event vs State**：Event 是「发生时回调一次」，State 是「现在处于哪一档」——isAtLeast(STARTED) 这类状态判断比事件回调更适合做「当前是否活跃」的判定；repeatOnLifecycle 的参数就是 State
- **DefaultLifecycleObserver**：onCreate/onStart/… 一组回调，Java8 风格，注册观察用
- **LifecycleEventObserver**：onStateChanged(source, event) 统一收事件，适合需要区分事件的通用组件
- **自定义感知**：组件构造时 owner.lifecycle.addObserver(this)；库组件（如 CameraX、PlayCore）都是这个模式
- **(LifecycleOwner/LifecycleObserver)**：Activity/Fragment 天生 Owner，ViewModel 2.5+ 也实现了 LifecycleOwner（可观察 ViewModel 销毁）

**加分点**：能说清「ON_PAUSE 后 State 回到 STARTED，ON_STOP 后回到 CREATED」的映射规则，以及 ProcessLifecycleOwner 监听整个 App 前后台，是进阶细节。"""

PATCH['android-101'] = """**一句话**：WorkManager 管「可延迟、必须可靠完成」的任务，协程管「随页面存亡的即时任务」，前台服务管「用户可感知的长任务」——三者按可靠性要求和存活需求选。

- **WorkManager 定位**：任务持久化入库，进程被杀/设备重启后系统补跑；支持约束、重试退避、任务链；代价是调度不精确（最快也是秒级，周期最小 15 分钟）
- **协程**：进程死了任务就没了——页面内请求、即时计算用它，别拿来做「必须完成」的事
- **前台服务**：音乐播放、运动导航这类用户明确感知、需要持续运行的任务；Android 14 起要声明类型且后台启动限制更严
- **共同点**：WorkManager 的 Worker 内部跑的也是协程（CoroutineWorker）——不是对立关系，是调度层与执行层的关系

**加分点**：选型口诀「立刻做且页面内→协程；可靠且可延迟→WorkManager；持续且可见→前台服务」几乎可以回答所有这类问题。"""

PATCH['android-102'] = """**一句话**：Constraints 声明触发条件（网络、充电、空闲、存储），beginWith/then 串任务链，enqueueUniqueWork/PeriodicWork 用唯一名字防重复入队。

- **Constraints**：NetworkType（CONNECTED/UNMETERED 仅 WiFi）、setRequiresCharging、setRequiresDeviceIdle、setRequiresStorageNotLow——条件不满足时任务挂起，满足后自动执行
- **任务链**：`WorkManager.beginWith(a).then(b).then(c).enqueue()`——前一个成功才跑下一个，失败按重试策略退避；并行分支用 combine/AllOf
- **防重复**：ExistingWorkPolicy（REPLACE/KEEP/APPEND）+ enqueueUniqueWork(name, policy, request)；周期任务用 enqueueUniquePeriodicWork
- **重试**：Worker 返回 Result.retry() + BackoffPolicy（LINEAR/EXPONENTIAL）设定退避

**加分点**：APPEND 策略可以做「前序失败后续跳过」的链式语义； expedited 加急任务（短时、可被系统降级）是 Android 12+ 的新考点。"""

PATCH['android-103'] = """**一句话**：Room = @Entity（表）+ @Dao（访问接口）+ @Database（持有者）三层，编译期校验 SQL 和映射，把 SQLite 的运行时错误提前到编译期。

- **@Entity**：字段映射列，@PrimaryKey/@ColumnInfo/@Index/@ForeignKey 声明约束；索引在编译期建好
- **@Dao**：@Query 手写 SQL（编译期检查语法、表列存在性、返回类型匹配）、@Insert/@Update/@Delete 自动生成、@Transaction 包原子操作
- **@Database**：abstract class 继承 RoomDatabase，声明 entities + version + abstract dao 访问器，单例构建
- **相对 SQLiteOpenHelper 的优势**：不用手写 Cursor↔对象映射；SQL 错误编译期爆而不是运行期爆；直接返回 Flow/LiveData/suspend；自带迁移框架与测试工具

**加分点**：编译期校验是最大差异化卖点——能举例「@Query 里写错列名/返回不匹配的字段，IDE 当场标红」，说明你真被 raw SQLite 折磨过。"""

PATCH['android-104'] = """**一句话**：version 加一并提供 Migration（写 ALTER/CREATE SQL），Room 执行后校验 schema 一致性；fallbackToDestructiveMigration 是缺迁移时清库重来，正式环境等于删用户数据。

- **流程**：改 Entity → version+1 → addMigrations(MIGRATION_n_m)；Migration 里只能用 db.execSQL，操作完 Room 对比 exportSchema 的 JSON 校验，不一致直接崩
- **高频坑**：加列必须 `ADD COLUMN x TEXT NOT NULL DEFAULT ''`（SQLite 的 ADD COLUMN 不能不带默认值加 NOT NULL）；建新表要完整 CREATE TABLE 且与 Entity 生成的 schema 逐列一致
- **AutoMigration**：Room 2.4+，简单变更（加列、加表）声明 autoMigrations 即可自动推断，复杂变更仍需手写 + @RenameColumn 等规格说明
- **destructive 风险**：只在 debug/数据可丢场景用；线上缺迁移 = 老用户数据全清 + 差评

**加分点**：工程保障——MigrationTestHelper 写每条迁移的自动化测试 + schema JSON 入库随版本 diff，是防线上崩库的标准护栏。"""

PATCH['android-105'] = """**一句话**：原子性用 @Transaction（DAO 方法级）或 db.withTransaction{}（代码块级）；一对多查询用 @Relation + 中间 POJO，或 @Embedded 展平嵌套。

- **@Transaction**：标在 DAO 方法上，方法内多个操作（先删后插、批量写）包成一个事务，要么全成要么全不动；suspend DAO 里也生效
- **withTransaction**：room-ktx 提供，任意代码块包事务，逻辑复杂时比注解灵活
- **@Relation**：定义 POJO 含主实体 + `@Relation(parentColumn, entityColumn)` 子列表，Room 自动跑两次查询并拼装（需 @Transaction）
- **@Embedded**：把另一个对象字段平铺进当前表（组合存储）
- **多查询单返回**：一个 @Query 方法返回多个 Flow 时，任一相关表变化都会重新发射

**加分点**：提醒性能细节——@Relation 是 N+1 的官方化解法，但拼接发生在内存，超大列表配合分页用；跨表 join 用 @Query 直接写 SQL 反而更快。"""

PATCH['android-106'] = """**一句话**：Room 返回 PagingSource 即可接入 Paging 3（表变化自动失效刷新）；预装 db 把文件放 assets，构建时用 Room.databaseBuilder(...).createFromAsset() 或 createFromFile() 打开。

- **分页接入**：DAO 写 `@Query(...): PagingSource<Int, Entity>`；Pager(PagingConfig(pageSize, prefetchDistance, placeholder), pagingSource = dao.xxx()) 产 PagingData，UI collectAsLazyPagingItems
- **网络+数据库缓存分页**：RemoteMediator 里「页边界触发网络请求 → 写库 → PagingSource 自动重新加载」——数据库是 SSOT，UI 只看 Room
- **预装**：`createFromAsset("databases/seed.db")` 要求 schema 与 Entity 定义完全一致；版本升级照常走 Migration
- **注意**：pageSize 别拍脑袋——列表项重（复杂布局）就小，轻就大；jumpThreshold 处理跳页

**加分点**：能说出「为什么写库后 UI 自动刷新」的原理（Room 表失效追踪 → PagingSource.invalidate → 重新加载）就是深度答案。"""

PATCH['android-107'] = """**一句话**：SharedPreferences 是同步 API、无错误信号、主线程有卡顿风险；DataStore 全异步（协程 + Flow）、事务性、类型安全，是官方指定的替代品。

- **SP 的具体问题**：getXXX 可能同步等待首次异步加载（主线程卡顿）；apply 丢写盘结果无回调；commit 阻塞；cannot 跨进程可靠工作；类型不安全
- **DataStore 优势**：读写全挂起/Flow 化，Dispatchers.IO 执行不卡主线程；单文件事务写（rename 原子替换），崩溃不会写坏；数据异常会以 IOException 显式抛给你处理；Flow 化后可无缝进响应式管道
- **迁移**：`prefsDataStore(name){...}` + SharedPreferencesMigration 一次性搬旧数据
- **两个实现**：Preferences（键值）与 Proto（强类型），见下题

**加分点**：可补充——DataStore 不支持多进程（官方明确），多进程配置要么收敛到单进程访问，要么用 MMKV 这类跨进程方案；这是选型时常被忽略的边界。"""

PATCH['android-108'] = """**一句话**：Preferences DataStore 是「升级版 SP」——键值对、免 schema、适合开关和偏好设置；Proto DataStore 用 protobuf 定义结构，类型安全、可演进，适合结构化配置。

- **Preferences DataStore**：`preferencesDataStore(name)`，stringPreferencesKey("token") 这类键 + 各类型读写；上手零成本，缺点是键容易写散、无编译期约束
- **Proto DataStore**：定义 .proto 文件 + Serializer，读写整个强类型对象；改字段可演进（protobuf 的兼容性机制），数据结构复杂时收益明显
- **共同纪律**：一个文件一个 DataStore 单例（顶层属性 + by preferencesDataStore 委托防重复创建）；读取永远走 Flow（首帧有值），写入 updateData{} 事务
- **选型经验**：几个布尔/字符串开关用 Preferences；带版本演进诉求的配置（如主题体系、同步策略）上 Proto

**加分点**：能提「Proto DataStore 读写的是不可变数据类，天然配合 StateFlow 暴露配置状态」，说明把存储和状态管理串起来了。"""

PATCH['android-109'] = """**一句话**：Navigation 的返回栈控制靠 navigate 参数组合：popUpTo 弹到指定目的地、inclusive 决定是否连它一起弹、launchSingleTop 防同页重复入栈。

- **popUpTo(id)**：导航时顺带把返回栈弹到 id 处；`inclusive=true` 连 id 自己也弹掉；`saveState/restoreState` 配合可实现「离开 Tab 保存状态、回来复用」
- **launchSingleTop**：目标已在栈顶就不新建实例——防连点重复开页
- **经典组合**：登录成功跳主页：`navigate(Home){ popUpTo(Login){ inclusive=true } }` 清空登录栈；Tab 切换：popUpTo(startDestination){saveState=true} + launchSingleTop + restoreState
- **BackStackEntry**：返回栈每个条目有自己的 Lifecycle/ViewModelStore，页面级 ViewModel 挂在 entry 上

**加分点**：能解释「restoreState 必须配 saveState 才生效」以及为什么底部 Tab 切换用这套组合（状态不丢 + 不叠栈），说明真调过导航。"""

PATCH['android-110'] = """**一句话**：Single Activity 让导航收回进程内，换来转场速度、状态一致性和清晰的 ViewModel 作用域；Compose Navigation 2.8+ 用 @Serializable 路由类 + toRoute() 实现编译期类型安全的传参。

- **为什么单 Activity**：跨 Activity 跳转走系统 Binder 开销大、转场受限、数据传递靠 Bundle 易错；单 Activity 下导航是进程内函数级切换
- **类型安全路由**：`@Serializable data class Detail(val id: Long)` 作为目的地，navigate(Detail(id))，目标页 `backStackEntry.toRoute<Detail>()` 拿参数——不用手写字符串路由和 Bundle key，参数类型编译期检查
- **迁移路径**：旧字符串路由项目可共存，逐页替换成类型路由
- **配套**：NavBackStackEntry 级 ViewModel 作用域 + 返回栈控制（popUpTo/restoreState）构成完整导航体系

**加分点**：可对比老 safe-args 插件（Fragment 场景生成 Directions 类）与新类型路由的关系——思想相同（编译期安全），实现从注解处理器变成了 kotlinx.serialization。"""

PATCH['android-111'] = """**一句话**：Paging 3 三件套——PagingSource（从数据源按页取）、RemoteMediator（网络+数据库分层）、Pager/PagingConfig（组装参数），UI 层 collect 成 LazyPagingItems 渲染。

- **PagingSource**：`load(params): LoadResult.Page(data, prevKey, nextKey)`；Room DAO 直接返回 PagingSource，写库自动失效重载
- **PagingConfig**：pageSize、prefetchDistance（提前预取距离）、initialLoadSize、enablePlaceholders（占位条优化滚动）
- **RemoteMediator**：列表触底 → LoadType.APPEND → 请求网络 → 写入 Room → PagingSource 自动刷新，实现「数据库为 SSOT 的分页缓存」
- **UI**：`pagingFlow.collectAsLazyPagingItems()` + LazyColumn items(items)；处理 loadState（刷新中/追加中/错误重试 footer）
- **CachedIn**：`Pager(...).flow.cachedIn(viewModelScope)` 共享 PagingData，防多次收集重复加载

**加分点**：能说出「为什么分页要经过数据库而不是直接网络」（SSOT + 离线可用 + 自动失效）以及 placeholders 的取舍，就是有实战的答案。"""

PATCH['android-112'] = """**一句话**：Hilt 通过 @HiltAndroidApp/@AndroidEntryPoint/@Inject/@Module/@InstallIn 这组注解构建编译期依赖图；@Singleton 和 @ActivityScoped 的区别是「活多久」——绑定在组件树上不同层级的作用域。

- **基础注解**：@HiltAndroidApp（生成根组件）、@AndroidEntryPoint（可注入的 Android 组件）、@Inject constructor（构造注入）、@HiltViewModel
- **@Module @InstallIn(SingletonComponent::class)**：声明提供方式；@Provides 提供实例、@Binds 接口绑实现
- **作用域**：@Singleton ↔ SingletonComponent（Application 级、全进程一份）；@ActivityRetainedScoped（活过旋转）、@ActivityScoped（每个 Activity 一份）、@ViewModelScoped；未标注 = 每次注入新实例
- **规则**：作用域注解必须与 InstallIn 的组件对应，低层组件不能注入高层作用域实例

**加分点**：能答「@Singleton 在 Hilt 里对应 SingletonComponent 而不是 javax 的单例注解」以及「ActivityRetainedComponent 活过配置变更靠的是 ViewModel 机制」，就摸到实现原理了。"""

PATCH['android-113'] = """**一句话**：同一接口多实现用 @Qualifier 自定义限定符（或现成的 @Named("xxx")）——在 @Provides 处打标、在注入处声明同名标，Hilt 按标匹配。

- **自定义 Qualifier**：`@Qualifier @Retention(BINARY) annotation class AuthOkHttpClient`；提供处 `@Provides @AuthOkHttpClient fun ok(): OkHttpClient`，注入处 `@AuthOkHttpClient private val ok: OkHttpClient`
- **@Named**：懒得自定义时 `@Named("cache")` 字符串打标，代价是没有编译期拼写检查（字符串写错运行时才炸）
- **典型场景**：两个 OkHttpClient（带 token/不带）、两个 Dispatcher（IO/Main）、不同环境的 Retrofit
- **进阶**：限定符同样适用于 @Binds；Dispatcher 类推荐封装成注解（@IoDispatcher）注入而非直接依赖 Dispatchers 全局对象，方便测试替换

**加分点**：能补一句「Qualifiers 参与依赖图的 key，所以是编译期解析的一部分；写错会在编译时报 missing binding」说明理解了 Hilt 的解析机制。"""

PATCH['android-114'] = """**一句话**：Hilt 适合中大 Android 项目（编译期安全 + Jetpack 深度集成），Koin 适合轻量/KMP 项目（DSL 简单、运行时解析），手写 DI 在小项目里永远没毛病——按团队规模和编译期保障需求选。

- **Hilt**：编译期生成、缺依赖/循环依赖编译报错、启动无反射；与 ViewModel/WorkManager/Compose 深度集成（@HiltViewModel、@HiltWorker）；代价：概念多、学习曲线陡、编译时间增加、KMP 支持弱
- **Koin**：纯 Kotlin DSL、模块即代码、上手十分钟、支持 KMP；代价：解析在运行时，缺绑定跑起来才炸、无编译期图校验
- **手写 DI**：一个 AppContainer 类 + 手动传参——小项目最透明、零框架成本，缺点是样板代码随规模线性增长
- **决策要素**：团队人数 × 项目寿命 × 是否 KMP；大而久选 Hilt，小/快/KMP 选 Koin 或手写

**加分点**：可以给个渐进策略——小项目手写 container，等 ViewModel 工厂样板开始碍事再迁 Hilt，迁移是增量的。"""

PATCH['android-115'] = """**一句话**：App Startup 把各家库「各自注册 ContentProvider 自动初始化」收敛成一个 Provider + 统一初始化器，还能声明依赖顺序、做延迟初始化，直接改善冷启动。

- **问题背景**：WorkManager、Lifecycle、Firebase 等库都靠 manifest 合并塞入自己的 ContentProvider 来自动初始化——每个 Provider 都是一次 IPC + 类加载，库越多启动越慢
- **机制**：StartupInitializer 单一 Provider 接管；Initializer<T> 声明 create() 和 dependencies()，框架按依赖拓扑排序执行
- **延迟初始化**：提供懒加载入口（AppInitializer 记录、首次使用时才 create），把非必需 SDK 挪出冷启动
- **收益**：Provider 数量从 N → 1；初始化顺序显式可查（不再是 ContentProvider 合并顺序的黑盒）

**加分点**：能结合实践说「我们自己把广告 SDK 从 Provider 自动初始化改成 App Startup 的 lazy 初始化，冷启动省 xx ms」这类量化案例，说服力最强。"""

PATCH['android-116'] = """**一句话**：CameraX 用「用例」抽象相机能力：Preview 出预览、ImageCapture 拍照、ImageAnalysis 逐帧分析、VideoCapture 录像，绑定到 Lifecycle 自动启停。

- **Preview**：Preview.Builder() → setSurfaceProvider 绑到 PreviewView；不用手写 Surface/TextureView 管理
- **ImageCapture**：takePicture(OutputFileOptions, executor, callback) 存文件，或 takePicture(callback) 拿内存 JPEG；闪光灯/旋转自动处理
- **ImageAnalysis**：setAnalyzer 拿 ImageProxy 逐帧（ML 人脸识别、扫码场景），记得 image.close() 防阻塞管线
- **绑定**：ProcessCameraProvider.getInstance → bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)；生命周期自动控制相机开关
- **兼容性**：CameraX 统一了 Camera2 的碎片化，自动适配各厂商；CameraSelector 选前后摄

**加分点**：多用例同时绑定（预览+分析+拍照）有分辨率/帧率协调，ImageAnalysis STRATEGY_KEEP_ONLY_LATEST 防积压是常见调优点。"""

PATCH['android-117'] = """**一句话**：Fragment 间结果回传用 Fragment Result API（setFragmentResultListener / setFragmentResult，经 fragmentManager 中转，支持生命周期感知），ViewBinding 相比 findViewById 的优势是编译期生成的类型安全 + null 安全引用。

- **Result API**：接收方 `parentFragmentManager.setFragmentResultListener(key, viewLifecycleOwner) { _, bundle -> }`；发送方 `setFragmentResult(key, bundleOf("x" to v))`；结果在接收方 STARTED 时才送达，还防泄漏
- **对比老方案**：onActivityResult（仅 Activity）、接口回调（要持有对方引用易泄漏）、共享 ViewModel（过重）——Result API 是官方推荐的轻量方案
- **ViewBinding**：编译期生成 Binding 类，字段类型和可空性与布局真实情况一致（<view> vs <View> 都处理对），编译快、零运行时开销
- **纪律**：Fragment 里 binding 在 onViewCreated 创建、onDestroyView 置 null，防视图销毁后仍引用

**加分点**：DialogFragment 回传结果到宿主是 Result API 最典型场景；childFragmentManager 与 parentFragmentManager 用错 key 作用域收不到，是常见坑。"""

PATCH['android-118'] = """**一句话**：RecyclerView 相比 ListView 是「组件化」重构——强制 ViewHolder、可插拔 LayoutManager/Animator/Decoration；ListAdapter + DiffUtil 让列表更新从「全量重刷」变成「最小差量刷新」。

- **RecyclerView 优势**：LayoutManager 解耦布局方式（Linear/Grid/StaggeredGrid 可换）、ItemDecoration 画分割线/间距、ItemAnimator 管动画、强制 ViewHolder 防不规范复用
- **ListAdapter**：继承后只需 submitList(newList)——内部 AsyncListDiffer 在后台线程跑 DiffUtil 算差量，主线程只应用增删移改，自带动画
- **DiffUtil 两个回调**：areItemsTheSame（比 id，判断是不是同一条目）与 areContentsTheSame（比内容，决定要不要重绑）；配合 payload 可局部刷新单个控件
- **纪律**：submitList 必须传新列表实例（数据类 copy 生成），原地修改旧列表 diff 会失灵

**加分点**：能说出 DiffUtil 的 Myers 算法 O((N+M)D) 复杂度以及「大列表 + 频繁刷新时后台 diff 不卡 UI」正是 ListAdapter 存在的意义，就相当完整。"""

PATCH['android-119'] = """**一句话**：Activity Result API 用 registerForActivityResult(contract, callback) 注册、launcher.launch(input) 触发——回调注册与解耦于生命周期，取代手写 requestCode 的 onActivityResult。

- **用法**：创建期（STARTED 之前）注册拿 ActivityResultLauncher；`launcher.launch("image/*")` 触发；回调里拿 ActivityResult（resultCode + data），契约类把 data 解析成结果对象
- **内置契约**：RequestPermission/RequestMultiplePermissions（权限）、TakePicturePreview、GetContent/OpenDocument（选文件）、StartActivityForResult（通用）
- **优于 onActivityResult**：requestCode 魔法数没了；契约封装解析逻辑（不用手抠 data.extras）；Fragment 间可独立注册互不干扰；注册期做生命周期校验防止泄漏
- **自定义契约**：实现 ActivityResultContract<I, O> 的 createIntent + parseResult，把任意跳转封装成语义化 API

**加分点**：能指出「必须在 STARTED 前注册，否则 IllegalStateException；Compose 里用 rememberLauncherForActivityResult」是两个高频实操细节。"""

PATCH['android-120'] = """**一句话**：Android 8.0 起通知必须挂在 NotificationChannel 上，没有渠道的通知直接被系统丢弃——这就是「升级后通知不显示」的原因。

- **创建渠道**：NotificationChannel(id, name, importance) → importance 决定是否弹头（HIGH 弹、DEFAULT 不弹但有声音、LOW 静默、MIN 不出现在状态栏）→ NotificationManager.createNotificationChannel
- **发通知**：NotificationCompat.Builder(context, channelId) 构建必须带渠道 id；否则 SDK 26+ 直接不显示
- **渠道特性**：用户可在设置里改渠道行为，App 创建后 importance 不可再改（只能引导用户或换新渠道 id）；渠道分组可做设置页归类
- **适配要点**：Android 13 起 POST_NOTIFICATIONS 是运行时权限，必须动态申请；App 顶层还可被用户整体关闭，发前检查 areNotificationsEnabled

**加分点**：工程实践——渠道 id 用常量统一管理；升级时想改渠道行为只能创建新 id 的渠道并把旧渠道 deleteNotificationChannel（历史设置一并失效，要谨慎）。"""

PATCH['android-121'] = """**一句话**：Android 12 起启动页由系统统一接管（SplashScreen API）：theme 配图标和背景，代码里 installSplashScreen() + setKeepOnScreenCondition 托住到首屏就绪；冷启动耗时优化仍落在「Application 瘦身、首屏轻、异步初始化」。

- **合规做法**：core-splashscreen 库向下兼容；主题设 windowSplashScreenBackground（背景色）+ windowSplashScreenAnimatedIcon（图标）；退出转场用 setOnExitAnimationListener 自定义
- **setKeepOnScreenCondition**：让系统启动画面停留到数据就绪（如首个 ViewModel 加载完），消除「启动画面→白屏→内容」的跳变
- **耗时优化清单**：Application.onCreate 只留必需同步初始化（其余 App Startup 懒加载/异步）；首屏布局扁平、避免主线程 IO；Baseline Profile 预编译热点路径
- **度量**：adb am start -W、Macrobenchmark 看冷启动 P50/P90；报告 timeToInitialDisplay 而不是拍脑袋

**加分点**：能说出「启动画面时长本身不是优化目标，timeToInitialDisplay/timeToFullyDrawn 才是」并配合 reportFullyDrawn() 打点，就是工程化答案。"""

PATCH['android-122'] = """**一句话**：ConstraintLayout 用约束把嵌套层级压平、减少测量次数，是复杂 XML 界面的性能解；MotionLayout 在其上加关键帧与转场描述，适合「手势驱动/可声明」的界面动画。

- **ConstraintLayout 优势**：嵌套 LinearLayout 每层都触发子 View 重复测量，ConstraintLayout 单层约束一次求解；支持 Guideline、Barrier、Chain、Group、百分比、gone margin 等约束语义
- **MotionLayout**：ConstraintLayout 子类，用 MotionScene XML 声明起止约束集 + 关键帧（KeyFrameSet）+ 过渡（Transition），支持手势拖拽跟随（onSwipe）；适合侧滑菜单、折叠工具栏、引导动效
- **边界**：帧级精细动画（Lottie/属性动画）和 Compose 动画体系仍是各自领域更强的工具；MotionLayout 最适合「布局状态之间的过渡」
- **现在**：新项目 XML 界面减少，Compose 对应的是 ConstraintLayout(Compose) + AnimatedContent/AnimateContentSize

**加分点**：能举例「嵌套三层 LinearLayout 触发 measure 两次的 weight 问题被 ConstraintLayout 一层化解」这类具体案例，比背功能列表有说服力。"""

PATCH['android-123'] = """**一句话**：Baseline Profiles 是随 APK 发布的「热点代码清单」，安装时系统提前对这些路径做 AOT 编译，跳过首次运行的解释/JIT 阶段，官方数据首次启动可快约 30%。

- **原理**：默认 Android 运行代码走「解释 → 热点 JIT → 后台 AOT」渐进过程，冷启动头几秒最慢；Baseline Profile 让启动路径、首帧渲染、关键交互在安装/更新时就预编译好
- **覆盖内容**：Application/Activity 启动路径、首屏 Compose 组合、常用库（Compose/Navigation）的热点方法—— androidx 库自带 profile 也参与
- **生成**：Macrobenchmark + baseline profile gradle 插件——写启动/UI 走查的 benchmark，跑出 profile 再打包进 release
- **验证**：对比开关 profile 的启动耗时（Macrobenchmark 的 StartupMode.COLD），关注 timeToInitialDisplay

**加分点**：能补充「profile 安装时机是 sideload/install 时 + Play 下发后后台 dexopt（Android 9+ cloud profiles）」以及「库作者也应发布带 profile 的版本」说明了解生态全貌。"""

PATCH['android-124'] = """**一句话**：@Composable 函数是「UI 的函数」——编译器改写它记录状态读写、插入可跳过的分组；当它读取的 State 变化时，Compose 重新执行该函数（重组），这比 View 的 invalidate 粒度细到「函数级」且自动发生。

- **编译期魔法**：Compose 编译器插件给函数加 Composer 参数、插入 startGroup/endGroup 与 P0/P1… 状态对象参数，实现「函数可中断、可跳过、可重排」
- **何时重组**：函数体读取的 MutableState/StateFlow 等被订阅状态变化 → 调度重组（下一帧）；只重执行受影响的函数子树
- **对比 invalidate**：View 是「对象 + 手动标记失效 + onDraw 重画」粒度粗且要自己管理；Compose 是「状态驱动 + 自动最小范围重组」，不用手写失效逻辑
- **纪律**：重组可能高频发生，函数要幂等无副作用；副作用进 LaunchedEffect/DisposableEffect；稳定类型才能被跳过优化

**加分点**：能说出「跳过（skippable）依赖参数稳定性和 equals 比较，不稳定参数会击穿跳过」以及用重组计数工具验证，就到性能章节的核心了。"""

PATCH['android-125'] = """**一句话**：mutableStateOf 创建可观察状态，remember 让它在重组间存活，状态提升把它移到调用方形成「参数进、事件出」的无状态组件。

- **mutableStateOf(x)**：读写自动追踪——组合里读取即订阅，写入触发重组；`by remember { mutableStateOf(0) }` 委托后像普通变量一样用
- **remember { }**：组合期间缓存对象，重组不重建；但 Activity 重建（旋转）就没了——要活过重建用 rememberSaveable
- **remember(keys)**：key 变化时缓存重算，是「随输入重置的内存」，不是简单缓存
- **状态提升**：`fun Counter(count: Int, onInc: () -> Unit)`——可变状态上移到父级/ViewModel，组件变无状态（stateless），可复用、可预览、可测试
- **提升到哪**：就近原则——单组件用提给父级，跨组件/跨重建提到 ViewModel

**加分点**：完全无状态组件的理想是「所有值走参数、所有变化走回调」；但纯视觉内部状态（动画进度）留在组件内 remember 反而是最佳实践。"""

PATCH['android-126'] = """**一句话**：remember 只活在「组合存续期」，旋转等重建会让它清零；rememberSaveable 把值写入 Bundle 走系统恢复通道，重建后自动回来。

- **remember 丢失场景**：配置变更（旋转、深色切换、语言切换）、进程被杀——组合树整个重建，缓存随之消失
- **rememberSaveable**：值经 SaveableStateRegistry 存入 saved instance state，Activity 重建时按位置自动恢复；要求值可入 Bundle，复杂对象配 Saver 自定义存取
- **listSaver/mapSaver**：把不可序列化的对象拆成基本类型字段存取的标准工具
- **代价**：写 Bundle 有成本，别把大数据塞 rememberSaveable；可重建的派生数据交给 ViewModel/SavedStateHandle

**加分点**：和 ViewModel 层次对照——UI 临时状态用 rememberSaveable（滚动位置、勾选），业务状态用 ViewModel，两者职责不重叠才算干净。"""

PATCH['android-127'] = """**一句话**：derivedStateOf 创建「只看结果」的派生状态——中间值高频变化但计算结果不变时，不触发多余重组。

- **典型场景**：`showTop = remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }`——滚动每帧都变，但布尔值只在过 0 那一刻变，回顶按钮只重组一次
- **不用它会怎样**：直接在组合里读 firstVisibleItemIndex，每帧滚动都让父级重组——性能杀手
- **和 remember(keys) 计算的区别**：remember(key){ a+b } 在 key 变化时整体重算并重组；derivedStateOf 追踪的是「计算结果」是否变化
- **适用判断**：高频原始状态 + 低频派生结果（布尔、少量分档）→ 用；结果本身也高频变 → 没收益

**加分点**：能说出「derivedStateOf 读的是它内部 lambda 订阅的状态，需要 remember 包住避免每次重组新建实例」这个双细节，就是实战派。"""

PATCH['android-128'] = """**一句话**：三种 Effect 的分工——LaunchedEffect 管协程（key 变或离开组合即取消）、DisposableEffect 管需要成对注册/注销的资源、SideEffect 管「每次重组成功后同步状态给非 Compose 代码」。

- **LaunchedEffect(key)**：进入组合启动协程；key 变化取消旧协程重启新的。请求首屏数据（key=id）、收集 Flow、一次性动画都放这
- **DisposableEffect(key)**：块内可调 onDispose——注册广播/监听器、定位回调这类资源在离开组合时注销
- **SideEffect**：无 key、每次成功重组后执行，适合把 Compose 状态写回分析器/第三方对象
- **共同纪律**：组合期间不许有副作用（不可重入），全部收进 Effect API；key 一定要选「业务语义」（id、query），别用 Boolean 恒真值骗系统

**加分点**：经典考题「页码变化重新请求」——LaunchedEffect(page){ load(page) } 一行替代手写取消逻辑，且旋转时自动重启请求，这就是 Effect 模型的价值。"""

PATCH['android-129'] = """**一句话**：onClick 不是挂起上下文，所以要用 rememberCoroutineScope 拿一个与组合绑定的 scope 在回调里 launch；produceState 则反过来——把异步结果「搬进」状态。

- **rememberCoroutineScope**：`val scope = rememberCoroutineScope()`；点击里 `scope.launch { sheetState.animateTo(...) }`——离开组合自动取消，不会泄漏
- **使用边界**：只用于「事件驱动的 UI 操作」（动画、滚动、弹层），业务请求仍归 ViewModel——scope 里发请求等于把数据层塞进 UI
- **produceState(initial, key)**：组合期间启动协程，结果写入 state；把回调式/挂起式数据源包装成 Compose 状态
- **关系**：produceState 内部就是 LaunchedEffect + mutableStateOf 的封装

**加分点**：能点出「onClick 里直接调 suspend 函数是编译错误，因为回调不是挂起函数」这个根本原因，以及「scope.launch 里抛异常没有 try-catch 会崩」这个实操坑。"""

PATCH['android-130'] = """**一句话**：snapshotFlow 把「状态的读取」变成冷流——块内任何 State 变化都会发射新值，从而可以套 Flow 操作符；rememberUpdatedState 让长生命周期 Effect 里始终读到最新回调，避免闭包捕获旧值。

- **snapshotFlow**：`snapshotFlow { listState.firstVisibleItemIndex }.debounce(200).collect { … }`——把组合状态接进 Flow 世界做防抖/过滤，适合滚动埋点、搜索联动
- **语义**：冷流、每次收集重新订阅、块内读取哪些 State 就追踪哪些；发射值发生 equals 变化才发（内置 distinctUntilChanged 语义）
- **rememberUpdatedState**：`val current by rememberUpdatedState(onEvent)`——LaunchedEffect(Unit) 的长协程里调用 current() 拿到的是重组后的最新 lambda
- **为什么需要**：LaunchedEffect(Unit) 不重启协程，闭包里捕获的是首次的旧值——参数变了但行为没变，这是隐蔽 bug 高发区

**加分点**：两者组合的典型题——「滚动到底自动加载」用 snapshotFlow 检测位置；「Effect 里回调要最新」用 rememberUpdatedState，各管一头。"""

PATCH['android-131'] = """**一句话**：Modifier 链是从外到内逐层包装的，顺序决定约束与绘制的先后——padding 在前 size 在后，内容区 100dp、整体 132dp；反过来就是先定 100dp 再在内部留白，内容只剩 84dp。

- **心智模型**：每个修饰符包住后面所有的修饰符与内容，像洋葱——外层先被约束、先绘制
- **padding().size() vs size().padding()**：前者 16dp 边距 + 100dp 内容（总 132）；后者 100dp 总尺寸里留 16dp 边距（内容 84）——数字相同效果完全不同
- **其他顺序差异**：background 在 padding 前后决定颜色是否覆盖边距区；clickable 在 padding 前后决定可点击区域是否包含边距
- **性能顺带**：同一个 Modifier 实例（如 val m = Modifier.padding(8.dp)）可在多处复用；链式每次调用都创建新实例，别在循环里构造复杂链

**加分点**：能讲出「Modifier = 布局装饰器的不可变链表，测量从外向内传递、绘制从外向内嵌套」的原理层次，属于 Compose 布局理解的加分项。"""

PATCH['android-132'] = """**一句话**：自定义布局用 Layout 可组合项——拿到 measurables 和 constraints，measure 每个子项、layout(width, height) 里 place 定位；IntrinsicSize 则让子项先报「想要多大」，解决「以最高子项为准对齐」这类先有鸡还是先有蛋的问题。

- **模板**：`Layout(content = { children() }) { measurables, constraints -> val placeables = measurables.map { it.measure(constraints) }; layout(w, h) { placeables.forEach { it.placeRelative(x, y) } } }`
- **职责**：measure 阶段决定每个子项的尺寸约束，layout 阶段决定位置；不 place 的子项不会被绘制
- **IntrinsicSize.Min/Max**：`Modifier.height(IntrinsicSize.Min)` 让容器先问子项「内容最少要多高」——左右两栏等高、气泡宽度自适应多行文本的标准解法
- **替代方案**：简单排列用 Row/Column + Arrangement；完全控制测量才手写 Layout

**加分点**：能提「measure 只能调一次、多次测量会抛异常（Compose 强制单遍测量保证性能）」，并知道 Modifier.layout() 用于给单个元素写布局修饰符。"""

PATCH['android-133'] = """**一句话**：Column + verticalScroll 会一次性组合并测量全部子项——10000 条数据直接卡死或 OOM；LazyColumn 只处理可见（及预取）条目，成本与数据量无关。

- **选型**：内容可能超出屏幕且条目多 → 必须 LazyColumn；内容固定且少（设置页十来行）→ Column+scroll 更简单
- **LazyColumn 能力**：contentPadding（内容边距，item 间距用 Arrangement.spacedBy）、item/items/itemsIndexed、stickyHeader 吸顶、animateItem 条目动画
- **性能配套**：稳定 key、contentType、避免 item 内做重计算；嵌套同方向滚动必须给定高度或用 Modifier.height 固定
- **双向滚动**：LazyVerticalStaggeredGrid 瀑布流；不同方向嵌套（横向 LazyRow 在纵向 LazyColumn 里）天然支持

**加分点**：能说出「Column+scroll 的问题本质是无懒加载的完全组合（eager composition），组合次数 = 数据条数」这个根因，而非只背现象。"""

PATCH['android-134'] = """**一句话**：key 让 Compose 在增删/重排时按「身份」而非「位置」处理条目，保住状态与动画的正确性；contentType 标记同类条目，帮助组合复用。

- **没有 key 的事故**：删除第 3 项后，原第 4 项滑到第 3 位——Compose 按位置复用，remember 的输入框内容、展开状态全串位；动画也对不上
- **key 的要求**：列表内稳定且唯一（数据库 id 最合适）；禁止用索引（等于没 key），禁止用会变的值（时间戳、随机数）
- **contentType**：`items(list, contentType = { it.type })`——多 ViewType 列表里告诉 Compose 哪些条目结构相同，复用组合时优先同类型，减少无效重建
- **配合**：key + contentType + 稳定 item 数据，是 Lazy 列表流畅的三件套

**加分点**：迁移视角——这对应 RecyclerView 的 setHasStableIds/getItemViewType；Compose 里不用写 ViewHolder，但「身份」概念一点没少。"""

PATCH['android-135'] = """**一句话**：rememberLazyListState() 是列表的「遥控器」——读 firstVisibleItemIndex/firstVisibleItemScrollOffset/layoutInfo 监听位置，调用 animateScrollToItem/scrollToItem 控制滚动。

- **回到顶部**：`scope.launch { listState.animateScrollToItem(0) }`——animate 带平滑动画，scrollToItem 直接跳
- **监听滚动**：`listState.isScrollInProgress`（是否在滚）、derivedStateOf { firstVisibleItemIndex > 0 } 派生「显示回顶按钮」；埋点用 snapshotFlow + distinctUntilChanged
- **滚动到指定项**：animateScrollToItem(index, scrollOffset) 支持像素级偏移
- **状态保存**：rememberLazyListState 的滚动位置自动可恢复（rememberSaveable 机制），旋转后回原位
- **性能**：监听只读派生值，别每帧读原始 offset 触发父级重组

**加分点**：能区分 animateScrollBy（像素级平滑滚动）与 animateScrollToItem（目标项定位）的适用场景，以及 interactionSource 拿触摸事件，是操作型加分。"""

PATCH['android-136'] = """**一句话**：网格用 LazyVerticalGrid（GridCells.Fixed 定数量 / GridCells.Adaptive 定最小宽自适应列数），瀑布流用 LazyVerticalStaggeredGrid，翻页用 HorizontalPager/VerticalPager。

- **LazyVerticalGrid**：columns = GridCells.Fixed(2) 或 Adaptive(120.dp)（塞得下几列算几列）；items/span 可让个别条目跨列（GridItemSpan）
- **StaggeredGrid**：条目高度不齐的瀑布流，各列独立排列；API 与 Lazy 系一致
- **Pager**：`HorizontalPager(state = rememberPagerState { pages.size })`——轮播、引导页、Tab 联动（配 TabRow + PagerState.currentPage）；beyondViewportPageCount 预渲染相邻页
- **共同注意**：都是懒加载容器，key/contentType 纪律相同；Pager 的 pageCount 必须稳定，动态改要用 state 重新计算

**加分点**：Tab 联动的完整写法——TabRow(selectedTabIndex = pagerState.currentPage) + pagerState.animateScrollToPage(tabIndex)，双向同步时注意防循环触发。"""

PATCH['android-137'] = """**一句话**：Scaffold 是 Material 页面骨架——topBar/bottomBar/FAB/snackbarHost 统一布局并自动处理内边距避让；Snackbar 用 SnackbarHostState.showSnackbar 挂起式弹出，结果（ActionClicked/Dismissed）可被读取。

- **基本结构**：`Scaffold(topBar = { TopAppBar(...) }, bottomBar = {…}, floatingActionButton = {…}, snackbarHost = { SnackbarHost(hostState) }) { padding -> Content(Modifier.padding(padding)) }`
- **padding 别丢**：Scaffold 的 contentWindowInsets 计算好的 padding 要用上，否则内容顶进 TopAppBar 底下
- **Snackbar 三步**：`val snackbar = remember { SnackbarHostState() }`；`scope.launch { val r = snackbar.showSnackbar(message, actionLabel, duration) }`；宿主 Scaffold 绑 snackbarHost
- **挂起语义**：showSnackbar 会挂起直到消失——串行排队弹多条是天然支持；r 是 Dismissed 或 ActionPerformed，可据此做事
- **一次性事件**：弹 Snackbar 属于事件不是状态——用 Channel/SharedFlow 事件流 + LaunchedEffect 收集再调 showSnackbar，防止旋转重弹

**加分点**：能指出「FAB 自动避开 bottomBar、内容自动避开系统栏」是 Scaffold 存在的意义——这些避让逻辑手写很繁琐。"""

PATCH['android-138'] = """**一句话**：MaterialTheme(colorScheme, typography, shapes) 通过 CompositionLocal 向子树下发主题，组件统一从 MaterialTheme.xxx 语义槽位取值；ColorScheme 的每个槽位是「角色」（primary、surface、error…）而不是具体颜色。

- **定义**：`AppTheme { MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = AppTypography, shapes = AppShapes) { content() } }`
- **角色思想**：UI 代码只写 colorScheme.primary/onPrimary/surfaceContainer 这类语义名，换主题、换品牌、暗色切换全部自动生效；写死 Color(0xFF…) 是反面教材
- **扩展槽位**：自定义语义色（如 success）用 CompositionLocal 或对 ColorScheme 做扩展属性封装，保持「只认角色」的纪律
- **Typography**：headline/body/label 等文字角色统一字号字重；单位用 sp 保证跟随系统字号
- **Shapes**：small/medium/large 圆角角色，卡片、输入框、弹层各取所需

**加分点**：能说出「M3 的 surfaceContainer 等新增槽位是分层 surface 体系（背景/卡片/悬浮逐级提亮）」，并落实到 GroupCard 的实现，就是用过 M3 的证据。"""

PATCH['android-139'] = """**一句话**：深色模式在主题入口按 isSystemInDarkTheme()（叠加用户手动设置）选择 lightColorScheme/darkColorScheme；动态取色（Android 12+）用 dynamicDarkColorScheme/dynamicLightColorScheme 从壁纸提取色板。

- **标准骨架**：`val dark = isSystemInDarkTheme(); MaterialTheme(colorScheme = when { dynamic && S+ -> if (dark) dynamicDark… else dynamicLight…; dark -> DarkColors; else -> LightColors })`
- **细节配套**：状态栏/导航栏颜色跟 enableEdgeToEdge 默认适配；图片、自绘内容用 onSurface/surface 语义色而不是黑白硬编码；深色下的图片亮度、阴影（暗色用色调代替阴影）要专门调
- **App 内手动切换**：用户偏好存 DataStore，主题入口先读偏好、无偏好再跟系统；切换用 AppCompatDelegate.setDefaultNightMode 或自定义 isDark 状态下发
- **动态取色取舍**：品牌感强的 App 提供开关关闭 dynamic，否则壁纸一换品牌色全变

**加分点**：能提「深色模式 QA 重点：对比度（WCAG）、Material You 取色兜底、WebView/广告 SDK 内容颜色不跟随」这类落地细节。"""

PATCH['android-140'] = """**一句话**：Compose 动画 API 按场景分层——单属性变化用 animate*AsState，多属性联动用 updateTransition，布局尺寸变化用 animateContentSize/AnimatedContent，出现消失用 AnimatedVisibility，逐帧自定义用 Animatable。

- **animate*AsState**：`val h by animateDpAsState(if (expand) 200.dp else 56.dp)`——目标值一变自动补间，最常用的「隐式动画」
- **updateTransition**：多个属性/多个状态（如「展开/收起」同时动画高度、颜色、内容）共享一个 Transition，保证同步
- **AnimatedContent(targetState)**：内容切换 + 进出动画（slide/fade 组合），配合 transitionSpec 定义方向感
- **AnimatedVisibility**：visible 参数控制出现/消失，enter/exit 可分别指定 fade+expand 组合
- **Animatable**：`remember { Animatable(0f) }` + animateTo/animateTo 链式/中断续动，做手势跟随、进度条这类需要精细控制的动画
- **无限动画**：rememberInfiniteTransition 循环（打字点、脉冲呼吸）

**加分点**：能说「AnimationSpec（tween/spring/keyframes/snap）与 AnimationVector 的关系」以及「spring 默认带物理手感、 interruption 中断续接是 Compose 动画的核心优势」，就到原理层了。"""

PATCH['android-141'] = """**一句话**：基础手势用现成 Modifier（clickable/combinedClickable/draggable），复杂组合用 pointerInput + detectXxxGestures，嵌套滚动用 NestedScrollConnection 协调父子。

- **clickable**：自带涟漪、无障碍语义；配置 indication = null 可去涟漪、role 语义化
- **combinedClickable**：onClick + onLongClick + onDoubleClick 一体
- **draggable / swipeable→anchoredDraggable**：单轴拖动（滑块）；锚点吸附型手势（底部抽屉）用 anchoredDraggable
- **pointerInput(keys)**：detectTapGestures（onTap/onLongPress/onPress——微信式「点按开始、长按说话」就靠它）、detectDragGestures（自由方向拖动）、detectTransformGestures（捏合缩放）；keys 变化时重启手势检测
- **NestedScrollConnection**：onPreScroll/onPostScroll 参与父子的滚动分配——折叠工具栏（内容滚完头才滚）的标准实现

**加分点**：pointerInput 的协程语义（手势检测是挂起函数、随 key 取消重启）和 awaitPointerEventScope 精细事件流，是手势题的深水区。"""

PATCH['android-142'] = """**一句话**：轻量自绘用 drawBehind/drawWithContent（画在内容之后/前），完全自主绘制用 Canvas(modifier) 可组合项——内部都是 DrawScope，提供 drawCircle/drawPath/drawImage 和 Brush 渐变。

- **drawBehind**：在内容背景层画（描边、进度环）；**drawWithContent**：`drawContent(); drawXxx()` 控制前后叠加顺序
- **Canvas**：`Canvas(modifier) { drawRoundRect(brush = Brush.linearGradient(…)); drawPath(…) }`——尺寸从 size 属性取，别写死
- **Brush**：linearGradient/verticalGradient/radialGradient/sweepGradient，着色器级别渐变
- **动画联动**：进度值用 Animatable/animateFloatAsState 驱动，draw 块每帧读取重绘——记得读的是 State 才会触发重绘
- **性能**：绘制对象（Path、Brush）尽量 remember 缓存；大图自绘考虑 graphicsLayer(alpha/rotation) 走 GPU 层避免每帧重算

**加分点**：能提「drawWithCache { onDrawBehind { } } 把构建与绘制分离、依赖变化才重建」这个 API，说明自绘已用到优化层。"""

PATCH['android-143'] = """**一句话**：CompositionLocal 是组合树里的「隐式上下文」——上层提供、任意深度下层读取，不用逐层传参；MaterialTheme、LocalContext 都是它。默认用于真正的全局性、低频变化数据。

- **定义与提供**：`val LocalAppBg = staticCompositionLocalOf { Color.White }`；上层 `CompositionLocalProvider(LocalAppBg provides gray) { content() }`；下层 `val bg = LocalAppBg.current`
- **三种实现的选择**：staticCompositionLocalOf（值基本不变，读快、变更整棵树重组）；compositionLocalOf（常变，只重组读取它的部分）；dynamicCompositionLocalOf（介于之间）
- **适用判断**：主题、语言、登录用户这类「树级上下文」适合；业务参数（列表 item 数据）一律传参——隐式传递让依赖不可见、难测试，是反模式重灾区
- **调试**：current 在无提供者时抛异常（有默认值除外），提供范围要覆盖所有读取者

**加分点**：能答「为什么 MaterialTheme 用 staticCompositionLocalOf——主题切换等于换整棵主题子树，本来就是全局重组」这种取舍，说明真懂。"""

PATCH['android-144'] = """**一句话**：@Stable/@Immutable 是给编译器的稳定性契约——参数稳定且值未变才能「跳过重组」；不稳定的参数（含 var 的类、裸 List 等）让组件每次都跟着父级重组。

- **自动稳定**：基本类型、String、全 val 且字段也稳定的 data class、@Stable 标注的类
- **视为不稳定**：含 var 字段、List/Map/Set 接口（实现可能可变）、第三方未标注类——编译器不敢假设 equals 可靠
- **@Immutable**：承诺「值永不变化」，可以放心跳过；**@Stable**：承诺「equals 可靠、可变性可观察（如 State）」
- **修复手段**：data class 全 val 化；集合换 kotlinx.collections.immutable 的 ImmutableList；外部类包一层 stable Wrapper；或显式 @Stable 注解
- **验证**：Compose Compiler Metrics 报告每个函数的 skippable/restartable 状态，别靠猜

**加分点**：能回答「为什么跳过重组依赖 equals」——跳过的本质是比较参数相等则不重新执行，不稳定类型的 equals 不可信，就只能放弃优化。"""

PATCH['android-145'] = """**一句话**：重组优化的总原则是「缩小范围、降低频率、提高稳定性」——状态下沉、函数拆分、参数稳定、延迟读取四板斧，再用工具验证。

- **状态下沉/延迟读取**：把 State 读取挪到最小需要它的组件（传 lambda/state 对象而不是读完再传值），滚动 offset 这类高频状态配合 derivedStateOf 降频
- **拆分重组单元**：频繁变化的部分抽成独立小 Composable，重组波及面变小
- **稳定化**：不可变数据类 + @Immutable，集合用 ImmutableList，消除「不稳定参数击穿跳过」
- **列表三件套**：key + contentType + 稳定数据模型
- **减少无谓状态**：能用 derivedStateOf 的别存两份状态；remember(keys) 避免陈旧缓存
- **验证工具**：Layout Inspector 重组计数（找高频重组点）、编译器指标报告（找不稳定参数）、Perfetto/JankStats 找掉帧

**加分点**：给量化结论更佳——如「回顶按钮场景未用 derivedStateOf 时每秒重组 60 次，用后只在布尔翻转时重组 1 次」。"""

PATCH['android-146'] = """**一句话**：互操作是双向的——Compose 里用 AndroidView 嵌传统 View（WebView/地图/三方控件），XML 里用 ComposeView 嵌 Compose 内容；迁移按「新控件→新页面→整模块」渐进推进。

- **Compose 嵌 View**：`AndroidView(factory = { ctx -> WebView(ctx).apply{…} }, update = { it.loadUrl(url) }, onRelease = { it.destroy() })`——factory 创建一次，update 在状态变化时刷新，onRelease 清理
- **XML 嵌 Compose**：布局放 ComposeView，代码里 `composeView.setContent { AppTheme { MyScreen() } }`；Fragment 中注意 ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed 防过早销毁
- **主题桥接**：XML 的 Material 主题与 Compose 主题是两套，颜色/字体需要映射（MDC 适配库可自动部分桥接）
- **状态互通**：Compose 状态驱 View 更新走 update 回调；View 事件回调回 Compose 走构造参数传入的 lambda

**加分点**：能说出「AndroidView 的 update 与重组的关系（重组时调用，不是每帧）」以及 ViewBlocking/PreComposeView 等新 API，属于前沿加分。"""

PATCH['android-147'] = """**一句话**：BackHandler(enabled) { … } 在组合存续期间接管系统返回（基于 OnBackPressedDispatcher）；弹窗用 AlertDialog/Dialog，底部抽屉用 ModalBottomSheet。

- **BackHandler**：`BackHandler(enabled = showDeleteConfirm) { showDeleteConfirm = false }`——enabled=false 时完全放手给系统；多个 BackHandler 后注册的优先（组合顺序）；不传回调的 BackHandler(enabled=true) 直接吞掉返回
- **典型用法**：弹层打开时第一次返回先关弹层、有未保存内容时弹确认
- **AlertDialog**：`AlertDialog(onDismissRequest, confirmButton = { TextButton… }, title/text)`——onDismissRequest 就是点遮罩/返回的回调
- **ModalBottomSheet**：M3 的 `ModalBottomSheet(onDismissRequest) { content() }`，内部走 SheetState（rememberModalBottomSheetState）控制展开度与部分展开（PartialExpand）
- **区分**：Dialog/ModalBottomSheet 是模态（遮罩 + 抢焦点），普通 BottomSheet（非 Modal）嵌在页面布局里不挡返回键

**加分点**：能解释 BackHandler 与 predictive back（Android 14+ 预测式返回手势动画）的兼容——系统返回需要 opt-in 才能在预览阶段被应用拦截，是新版考点。"""

PATCH['android-148'] = """**一句话**：沉浸式布局 = 内容延伸到系统栏后 + 用 WindowInsets 精确让位；键盘避让用 imePadding()/windowInsetsPadding(WindowInsets.ime)，关键是「消费链」别重复让位。

- **启用**：Activity 里 enableEdgeToEdge()（等价于 WindowCompat.setDecorFitsSystemWindows(window,false)），内容画到状态栏/导航栏后面；Android 15 起强制 edge-to-edge
- **让位工具**：Modifier.windowInsetsPadding(WindowInsets.safeDrawing)（总安全区）、statusBarsPadding/navigationBarsPadding/displayCutoutPadding（单项）
- **键盘**：Modifier.imePadding() 或 windowInsetsPadding(WindowInsets.ime)；配合调整 resize 模式（manifest 的 windowSoftInputMode=adjustResize）才生效
- **消费链**：父级消费过 insets 后要 `Modifier.consumeWindowInsets(padding)`，子级再取 safeDrawing 就不会重复加 padding——否则出现「键盘上方大空白」这类经典 bug
- **嵌套结构**：Scaffold 已处理 topBar/bottomBar 的 insets，内容层记得用 Scaffold 给的 padding

**加分点**：能画出「App 布局 insets（Scaffold padding）→ 子组件 windowInsetsPadding」的消费传递图，并说出底部输入栏场景「底栏 navigationBarsPadding + imePadding 自动取 max」的正确姿势，就是实战派。"""

PATCH['android-149'] = """**一句话**：Compose 里首选 Coil 的 AsyncImage——协程原生、状态即 Compose 状态、与生命周期天然集成；Glide 也能用但需要额外桥接。

- **AsyncImage 基本用法**：`AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, placeholder/error painter)`——model 支持 String/Uri/ImageRequest
- **进阶 ImageRequest**：`ImageRequest.Builder(ctx).data(url).crossfade(true).size(size)` 自定义尺寸、内存/磁盘策略、转换（圆角、模糊）
- **预加载**：`context.imageLoader.enqueue(ImageRequest.Builder(url).build())` 列表滑到前预热
- **订阅加载状态**：SubcomposeAsyncImage 或 `rememberAsyncImagePainter` 的 state（Loading/Success/Error）自绘占位与错误 UI
- **Glide 在 Compose**：GlideImage（第三方 bridge）或走 AndroidView；新 Compose 项目没必要引入
- **纪律**：contentDescription 语义必须给（装饰图给 null 并配合 semantics 隐藏）；列表 key 稳定防止图片错位闪烁

**加分点**：能讲 Coil 的「imageLoader 全局单例 + 请求级内存缓存 key（url+size+transform）」以及大图 downsize 防止 OOM，说明图片系统完整。"""

PATCH['android-150'] = """**一句话**：把 ViewModel 的 StateFlow 转成 UI 状态就用 collectAsStateWithLifecycle()——只在界面 STARTED 以上收集，是 collectAsState 的生命周期安全版，默认选它。

- **写法**：`val uiState by viewModel.uiState.collectAsStateWithLifecycle()`——State 变化触发重组，界面销毁自动取消订阅
- **对比 collectAsState**：后者组合期间一直收（后台也收），后台推送白耗资源；前者基于 repeatOnLifecycle(STARTED)
- **依赖**：androidx.lifecycle:lifecycle-runtime-compose；Compose Multiplatform 下同名 API 可用
- **配套纪律**：ViewModel 侧 `stateIn(viewModelScope, WhileSubscribed(5000), initial)`——三层生命周期闸门（collect 停→5 秒上游缓冲→超时停上游）各管一段
- **单次事件**：事件（导航、Toast）不要塞进 uiState 一起收集，用 Channel/SharedFlow 收集后消费，防旋转重放

**加分点**：能说出「为什么初始值必要（StateFlow 语义）+ initial 常配 Loading 态」以及「多次 collect 同一 StateFlow 默认拿最新值不重放历史」这两点，算把状态流讲圆了。"""

PATCH['android-151'] = """**一句话**：Compose UI 测试用 createComposeRule：setContent 加载界面，onNodeWithText/onNodeWithContentDescription/onNodeWithTag 定位节点，assert/assert/performXxx 断言与操作；testTag 基于 semantics 体系。

- **基本流**：`composeTestRule.setContent { AppTheme { MyScreen(fakeVm) } }` → `onNodeWithText("登录").assertIsDisplayed().performClick()` → 验证状态/回调
- **定位三选**：onNodeWithText（文案）、onNodeWithContentDescription（图标类必备）、onNodeWithTag（Modifier.testTag("id")）——语义定位优先于 tag
- **断言**：assertIsDisplayed/Exists、assertTextEquals、assertHasClickAction；列表用 onAllNodesWithText 断言条目
- **同步**：ComposeTestRule 自动同步重组与空闲（Idle sync）；动画/协程用 mainClock.advanceTimeBy 推进，网络用 fake 仓库
- **语义树**：semantics 是无障碍与测试共用的一套——测试写得好，无障碍大概率也好
- **隔离**：页面级测试注入 fake ViewModel/仓库，跑得快且稳定

**加分点**：能提「waitUntil 等待异步条件 + composeTestRule.waitUntilAtLeastOneExists」处理网络异步断言，以及 unreachable node 时打印语义树（printToLog）调试法，属于实战细节。"""

PATCH['android-152'] = """**一句话**：Compose 无障碍的核心是「语义树」——给图标写 contentDescription、给可交互元素声明 role/onClickLabel/状态描述，TalkBack 读到的信息就完整。

- **图标/图片**：有含义的给 contentDescription（「返回」），纯装饰给 null 并可加 Modifier.semantics { invisibleToUser() } 隐藏
- **可交互**：Modifier.clickable 自带点击语义；附加 onClickLabel（「展开详情」比「双击激活」友好）、role = Role.Button/Switch 让读屏器播报正确类型
- **状态**：semantics { stateDescription = "已选中" }；开关类控件用 Role.Switch 自动播报开/关
- **结构**：Heading 语义（semantics { heading() }）支持按标题跳转；merged semantics（clearAndSetSemantics）处理「一容器一焦点」
- **视觉**：最小点击目标 48dp、字体支持系统缩放（sp）、内容与背景对比度达标

**加分点**：能说「Compose 测试与 TalkBack 共用 semantics 树——测试跑通的元素大概率可被读屏」这个双赢结构，并提到 AccessibilityScanner/无障碍检查工具做验收。"""

PATCH['android-153'] = """**一句话**：焦点控制三件套——FocusRequester（请求焦点）、focusProperties（焦点导航规则）、KeyboardOptions（IME 动作），配合 FocusManager 移动焦点、收起键盘。

- **自动弹键盘**：`val f = remember { FocusRequester() }; TextField(Modifier.focusRequester(f)); LaunchedEffect(Unit) { f.requestFocus() }`（配 KeyboardOptions 或 SoftwareKeyboardController.show）
- **输入框间跳转**：完成键设 ImeAction.Next + keyboardActions { onNext = { next.requestFocus() } }——每个框一个 FocusRequester 或用 focusRequester 链
- **收起键盘**：LocalSoftwareKeyboardController.current?.hide() 或 focusManager.clearFocus()
- **focusProperties**：`Modifier.focusProperties { enter/exit { … }; next = f2 }` 自定义焦点顺序，处理布局顺序≠焦点顺序的场景
- **陷阱**：requestFocus 必须等组合完成（放 LaunchedEffect，别在组合体直接调）；focusable() 没加的元素抢不到焦点

**加分点**：能提 KeyboardType 数字键盘、imePadding 联动键盘避让、以及登录表单「最后一个输入框 ImeAction.Done + 触发提交」的完整闭环，说明表单细节都踩过。"""

PATCH['android-154'] = """**一句话**：Material3 用 PullToRefreshBox（1.3+）：isRefreshing 状态 + onRefresh 回调，内容作尾随 lambda；内容自身要可滚动才能触发下拉手势。

- **写法**：`PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = { vm.refresh() }) { LazyColumn { … } }`
- **状态流**：VM 把 refreshing 放进 uiState；刷新完成（数据回来）置 false，指示器自动收起——「指示器跟随状态」而非手动控制动画
- **旧 API 演进**： accompanist-swiperefresh 已废弃 → material3 的 PullToRefresh（indicator 参数自定义指示器）；同方向手势与 LazyColumn 天然协同（列表在顶部时才触发）
- **注意**：onRefresh 里防重入（已在刷新直接 return）；空内容页（不可滚）要包一个可滚容器否则下拉无效

**加分点**：能提「刷新与分页并存时，refresh 重置分页 key」以及「指示器颜色走 MaterialTheme 语义色」这类产品级细节。"""

PATCH['android-155'] = """**一句话**：Compose 卡顿排查三步走——工具定位（重组计数/编译器指标/JankStats）、对号入座（不稳定参数/高频状态读取/过度绘制/大列表）、改完量化验证。

- **定位**：Layout Inspector 的 Recomposition Counts 找高频重组组件；Compose 编译器指标报告找不稳定参数（nonskippable）；JankStats/Perfetto 记录掉帧与长任务
- **常见根因→修复**：不稳定参数 → @Immutable/ImmutableList；滚动 offset 每帧读 → derivedStateOf/snapshotFlow 延迟读取；列表无 key → 加稳定 key；重组里做重计算/新建对象 → remember 缓存
- **渲染层**：graphicsLayer 让 alpha/rotation/offset 变化不再触发重组（走渲染属性）；过度绘制用开发者选项检查
- **数据层连坐**：上游 Flow 高频发射 → debounce/conflate/distinctUntilChanged 源头降频
- **闭环**：每次优化前后用同一 benchmark（Macrobenchmark）量化对比，别凭感觉说变快了

**加分点**：能讲「重组本身不慢，慢的是重组里连带的工作（测量、分配、绘制）」这个本质，优化判断就从背清单升级成了推理。"""

PATCH['android-156'] = """**一句话**：Compose Multiplatform（CMP）由 JetBrains 维护，把 Compose 运行时与 UI 库移植到桌面 JVM、iOS（Skiko 渲染）与 Web，与 Google 的 Jetpack Compose 共享大部分 API——Android 端写法不变，差异集中在平台能力与渲染层。

- **共享结构**：commonMain 放共享 UI 与逻辑；androidMain/jvmMain/iosMain 放 expect/actual 平台实现（文件、权限、剪贴板、键盘等）
- **渲染**：桌面/iOS 走 Skia（Skiko），不是各平台原生控件——外观与原生略有差异但跨端一致
- **常见差异点**：WindowInsets/安全区、导航（Android Navigation 不可用，用 NavigationMultiplatform 或自管）、生命周期语义、文件选择与权限 API、字体加载
- **依赖注意**：material3 版本要与 CMP 版本配对；Android 专用库（Room/ViewModel 有 KMP 版，CameraX 没有）需要找替代或 expect/actual
- **策略**：业务 UI 共享 + 平台能力隔离，iOS 侧也可以只共享局部页面渐进接入

**加分点**：能说出「CMP 的 ViewModel/Navigation/Lifecycle 已由 JetBrains 提供 KMP 版本，与 AndroidX 保持 API 兼容」以及本项目就是 CMP（shared 多端 + androidApp/desktopApp）工程结构的实例，说明有实战。"""

PATCH['android-157'] = """**一句话**：Lazy 列表条目动画用 Modifier.animateItem()（1.7+，旧名 animateItemPlacement）——增删触发出现/消失动画，位置变化触发平滑移动；前提是 items 传了稳定 key。

- **用法**：`items(list, key = { it.id }) { item -> Box(Modifier.animateItem(fadeInSpec = …, placementSpec = spring())) { … } }`
- **动画三类**：fadeInSpec/fadeOutSpec（出现/消失）、placementSpec（位置移动，默认 spring 带物理回弹）
- **没有 key 会怎样**：Compose 按位置复用，删除中间项只会「后面内容一变」，没有任何移动动画，还可能状态错位
- **交互场景**：拖拽排序（拖动中交换列表数据 → placement 动画自动呈现位移）、删除滑动消失
- **边界**：动画作用于「可见项的布局位置变化」；内容本身的变化动画（数字滚动）是另一套 animate*AsState

**加分点**：能补「删除条目的收起动画需要保留 item 到动画结束（或用 animateContentSize 过渡）再真正移除数据」这个工程细节，说明做过真实删除体验。"""

PATCH['android-158'] = """**一句话**：Compose 状态恢复靠 SaveableStateRegistry——rememberSaveable 的值、Lazy 列表滚动位置等在重建（旋转/进程死亡）时按「组合路径」自动找回。

- **机制**：组合树每个可恢复节点有唯一 key 路径，值序列化进 saved instance state（Bundle）；Activity 重建后 Compose 按相同路径还原——所以列表结构变化时 key 稳定性很重要
- **rememberSaveable**：存基本类型自动；自定义对象配 listSaver/mapSaver/customSaver 拆字段存取
- **Lazy 状态**：rememberLazyListState/rememberPagerState 内部就是 saveable 的，旋转回原位
- **进程死亡**：Bundle 走系统恢复链路（Activity recreation + SavedStateHandle），rememberSaveable 值照样回来；数据太大（>1MB）直接 TransactionTooLarge 崩
- **与 ViewModel 分层**：UI 局部状态（勾选、展开、滚动）→ rememberSaveable；业务数据 → ViewModel + SavedStateHandle 重新加载

**加分点**：能解释「为什么rememberSaveable 的对象必须可序列化/配 Saver——恢复走的是 Bundle 而不是内存」并给过大对象翻车案例，就是实战级答案。"""

PATCH['android-159'] = """**一句话**：SharedFlow/Channel 可以做事件总线，坑集中在三点：订阅前事件丢失（replay=0）、配置变更重放旧事件（replay>0 或缓冲未清）、多订阅者重复消费——解法是按事件语义选 replay/缓冲策略，或干脆用「状态 + 消费标记」替代纯事件。

- **丢事件**：replay=0 且无订阅者（页面后台未收集）→ 事件蒸发。缓解：SharedFlow 加 extraBufferCapacity + SUSPEND；或接收方常驻（Activity 级收集）
- **重放**：replay>0 时旋转重建重新订阅 → 旧 Toast 再弹一次。缓解：事件流 replay=0 + extraBuffer；或事件带 id/一次性标记，消费端去重
- **多消费者**：SharedFlow 广播给所有订阅者（每人一份）；Channel 一条消息只给一个消费者——导航事件要「谁都没错过」就别用 Channel 单消费
- **更稳的替代**：把「一次性动作」建模为状态（UiEvent 带 eventId，消费后置 handled）或用 ViewModel 内 Channel + UI 侧 collectAsEffect 封装，统一处理时机
- **全局总线**：跨模块事件总线尽量收敛（单例 SharedFlow + 明确的事件类型层级），否则订阅关系失控难排查

**加分点**：能给出「状态优于事件」的架构观点——能用 uiState 表达的（是否显示提示）就用状态，真正不可重放的动作（导航、震动）才走事件流，并统一封装消费时机。"""

PATCH['android-160'] = """**一句话**：Room 的可观察查询靠 InvalidationTracker——编译期记录 @Query 涉及哪些表，写事务提交后标记对应表失效，触发 Flow 重新执行查询发射新结果；多表查询任一表变化都会刷新。

- **机制链**：DAO 返回 Flow 的查询在生成代码里注册进 InvalidationTracker → 任何 insert/update/delete 事务提交后，Tracker 按表名通知观察者 → 查询重跑、新 List 发射
- **多表**：JOIN 涉及的所有表都进失效监听，任一表写入都触发重查——写频繁的表会让联动查询频繁刷新
- **性能含义**：重查是「重新执行 SQL + 重新映射」，不是增量 diff；大列表高频写入时可观察查询可能抖动——配合 Paging（PagingSource 同样走失效机制）或降低写入频率
- **跨事务**：失效通知是事务提交后才发（不是每条语句），批量写在单事务里只触发一次刷新
- **liveData 版**：返回 LiveData 的查询同机制，只是订阅生命周期由 LiveData 管

**加分点**：能对比「Room 可观察查询 vs 手动刷新」并指出用「数据库为 SSOT + Flow 联动」后，多入口写入（同步、用户操作、WorkManager 后台写）UI 都自动一致，是架构级收益。"""

PATCH['android-161'] = """**一句话**：WorkManager 的加急任务用 setExpedited(OutOfQuotaPolicy)——用户显式触发的短任务尽快执行，配额不足时按策略降级；超过 10 分钟的加急任务必须转成前台服务（getForegroundInfo），普通任务超时则中断重试。

- **加急**：`OneTimeWorkRequestBuilder<T>().setExpedited(RUN_AS_NON_EXPEDITED_WORK_REQUEST)`——系统按配额（quota）调度，近似立即；OUT_OF_QUOTA 的两个策略决定配额耗尽时「降级为普通任务」还是「直接放弃」
- **10 分钟规则**：加急任务运行超 10 分钟会被要求提供 ForegroundInfo——Worker 里 override getForegroundInfo() 返回通知（SDK 31 前必须真调 setForeground），否则任务失败
- **普通任务超时**：默认 stop 后按重试策略再次入队；长任务靠 CHECK 约束分段
- **实践**：消息补发、文件导出这类「用户在等、短平快」用加急；大文件同步老老实实普通任务或前台服务
- **限制**：Doze/电池策略仍可能延后加急任务，加急 ≠ 立刻

**加分点**：能讲清「Expedited 底层在 Android 12+ 走 setForeground 的豁免通道，12 以下用 JobScheduler 的加急位」并给出 getForegroundInfo 的兼容实现要点，就是完整答案。"""

PATCH['android-162'] = """**一句话**：hiltViewModel() 默认绑定当前 NavBackStackEntry——每个目的地独立实例；跨页共享要么提升作用域到父 entry（Activity 或父导航图），要么挂在父图 entry 上。

- **默认**：`vm: DetailVm = hiltViewModel()` = `hiltViewModel(backStackEntry)`——返回栈条目销毁时 ViewModel 一起 onCleared
- **提升到 Activity**：Activity 级调用 hiltViewModel()（或 viewModel(LocalContext.current as ComponentActivity)）——全局共享，慎用（寿命太长）
- **父导航图共享**：子图（nested graph）级别创建，图内页面共享——「登录流程三页共享 LoginVm」的标准做法：在 navGraph 的 entry 上创建，子页传入
- **手写法**：`hiltViewModel(parentEntry)`（backStackEntry = 记住父 entry 的变量）；或通过 SavedStateHandle 传递而不是共享
- **选型**：能共享到子图就别提到 Activity；跨图又非全局的数据走仓库/单例，而不是硬提 ViewModel 作用域

**加分点**：能讲「ViewModel 作用域 = NavBackStackEntry 的 ViewModelStore」这条原理，并指出「返回栈弹出即销毁」与「Tab 保活需 saveState/restoreState 配合」的关系，就到位了。"""

PATCH['android-163'] = """**一句话**：无限滚动的标准姿势——LazyListState + derivedStateOf 判断「最后可见项接近列表末尾」，条件为真时 LaunchedEffect 触发 loadMore，配合加载中/无更多状态防重复请求。

- **模板**：`val shouldLoad = remember { derivedStateOf { layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 >= total - 3 } }; LaunchedEffect(shouldLoad) { if (shouldLoad) vm.loadMore() }`
- **防重入**：加载中标志放 uiState；没有更多数据（endReached）就不再触发；失败给重试入口
- ** Paging 版**：直接 collectAsLazyPagingItems，预加载由 PagingConfig.prefetchDistance 自动完成，无需手写触发逻辑
- **占位体验**：底部 footer（加载中转圈/「没有更多了」/重试按钮）作为 list 末尾 item
- **注意**：derivedStateOf 只在布尔翻转时重组；把判断放 LaunchedEffect 里读 layoutInfo 每帧重组是反面教材

**加分点**：能提「total 数量来自 uiState 而不是 listState（后者不知道数据总量）」以及「手动方案 vs Paging 的取舍（简单接口手写够用，复杂缓存场景 RemoteMediator）」。"""

PATCH['android-164'] = """**一句话**：富文本用 AnnotatedString：buildAnnotatedString 组装普通文本 + SpanStyle 样式区间 + StringAnnotation 语义标注（链接/点击区间），配合 LinkAnnotation 或 clickable 自定义点击；字体缩放天然跟随 sp 与系统 fontScale。

- **组装**：`buildAnnotatedString { append("同意"); withStyle(SpanStyle(color = Primary, fontWeight = Bold)) { append("《用户协议》") }; pushStringAnnotation("URL", "https://…"); … pop() }`
- **点击区间**：新版用 LinkAnnotation.Clickable(tag, linkInteractionListener) 挂在 Text 的 linkStyle；旧版 detectTapGestures + getStart/End 按偏移命中——要点是「标注区间 + 偏移查询」
- **内嵌图标**：InlineTextContent——`appendInlineContent("icon")` 占位 + InlineTextContent map 提供 Composable（小图标、徽标混排）
- **字体适配**：字号用 sp，TextUnit.em 相对字号；极端 fontScale（1.3+）下限高、行数、marquee 策略要专门检查
- **样式层级**：SpanStyle 管字符样式（颜色/粗细/下划线），ParagraphStyle 管段落（行高/对齐），区分使用

**加分点**：能讲「AnnotatedString 是数据、Text 是渲染——同一串可同时用于无障碍语义与点击命中」以及协议弹窗「部分文字可点」这个高频落地场景。"""

PATCH['android-165'] = """**一句话**：限制并发用 Dispatchers.IO.limitedParallelism(n)（从共享 IO 池划出一个最多 n 并发的「视图」），而不是 newFixedThreadPoolContext——后者创建独立线程池，线程不共享、用完不回收，还因泄漏风险被标记过时。

- **limitedParallelism**：`val dbDispatcher = Dispatchers.IO.limitedParallelism(4)`——同一个底层 IO 池，只是给数据库任务限流 4 并发；与网络任务互不抢占，资源利用率高
- **语义**：返回的是 Dispatcher 视图，withContext(dbDispatcher) { … } 时最多 4 个任务同时在跑，其余挂起排队（不占线程）
- **其他限流方式**：Semaphore(n).withPermit { } 控制任意协程块并发；协程池思路（Worker 分片）适合任务队列场景
- **newFixedThreadPoolContext 的问题**：另起炉灶的专用池——线程数固定、上下文切换开销、忘记 close 泄漏线程；标准库已加 @ObsoleteCoroutinesApi
- **典型布局**：IO（默认阻塞）+ DB 限流视图 + Default（CPU）+ Main，各任务按性质取用

**加分点**：能补「limitedParallelism(1) 即协程版单线程串行队列，可替代 HandlerThread/单线程 Executor」并说明它挂起排队不阻塞线程的本质优势。"""

PATCH['android-166'] = """**一句话**：ViewModel 活过旋转是因为它存在 ViewModelStore 里，而 ViewModelStore 被塞进 Activity 的 NonConfigurationInstances，由系统在重建时原样转交给新 Activity——直到 Activity 真正 finishing 才清空并回调 onCleared。

- **链路**：旋转 → 旧 Activity 销毁前 onRetainNonConfigurationInstance 把 ViewModelStore 打包 → 新 Activity onCreate 里 getLastNonConfigurationInstance 取回 → ViewModelProvider 从同一 store 拿到同一实例
- **onCleared 时机**：store 真正清除时——isFinishing 且非配置变更重建；Fragment 则在其从返回栈永久移除时（NavBackStackEntry 销毁同理）
- **进程被杀**：NonConfigurationInstances 是内存态，进程死就没了——所以要 SavedStateHandle（Bundle 通道）补位
- **验证方式**：旋转前后打印 ViewModel hashCode 相同、onCleared 只在退出时打印
- **含义**：「ViewModel 无泄漏」的前提是 store 生命周期受控——自己 new 的 ViewModel 或把 ViewModel 引用塞给更长命对象都会打破这个保障

**加分点**：能区分「NonConfigurationInstances（配置变更通道）vs SavedInstanceState（进程死亡通道）vs PersistableBundle（跨重启）」三层机制并各举一个承载物，就是系统级理解。"""

with open(P, 'w', encoding='utf-8') as f:
    json.dump(data, f, ensure_ascii=False, indent=2)
    f.write('\n')

print(f'已更新 {len(PATCH)} 题 / 共 {len(data)} 题')
