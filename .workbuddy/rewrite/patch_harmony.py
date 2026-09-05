# -*- coding: utf-8 -*-
PATCH = {
'harmony-001': ('ArkTS 与 TypeScript', """**一句话**：ArkTS 以 TypeScript 为基础做了「收紧 + 增强」——禁止 any/运行时改对象结构等动态特性换取 AOT 编译性能与运行稳定性，并加入声明式 UI 范式与状态装饰器，是 HarmonyOS 的官方开发语言。

- **收紧项**：禁 any/unknown 隐式宽化（强静态类型）；禁运行时增删对象属性/改布局（利于 AOT 优化与内存可控）；限制结构化类型交叉、不支持 call/apply 任意 this——换来更快的执行与更小的内存
- **增强项**：声明式 UI（@Component/@State 装饰器体系）、状态管理框架、TaskPool/Worker 并发原语、与 ArkUI 渲染引擎深度绑定
- **为什么选 TS 生态**：Web 前端开发者生态大、上手成本低；在 TS 基础上收紧比另造语言迁移成本低
- **迁移心智**：合法 ArkTS 大多是合法 TS；反向不成立——用了动态特性的 TS 代码要改写

**加分点**：能说出「禁运行时改对象布局」与 AOT 编译、GC 友好的因果链（类似 Dart/Java 的静态化路线），说明理解设计动机而非死记规则。"""),
'harmony-002': ('声明式 UI', """**一句话**：ArkUI 声明式开发用组件嵌套描述「状态 → 界面」的映射，状态变化自动触发关联组件重渲染——开发者不手动操作视图，只维护状态。

- **与命令式差异**：命令式（传统 View 体系）手动 findViewById、setText；声明式写 build() 函数描述 UI，状态是唯一事实来源，框架负责 Diff 与更新
- **数据绑定**：@State 等装饰器修饰的变量变化 → 框架标记依赖它的组件 → 重执行 build → 最小化更新渲染树
- **组件即函数**：build() 里 Column/Text/Button 都是配置型组件（构造参数 + 链式属性 .fontSize/.width），无回调式布局代码
- **心智迁移**：从「怎么改 UI」变成「状态是什么」；副作用收敛到生命周期回调（aboutToAppear 等），build 内保持纯净
- **性能要点**：build 重执行是轻量的（描述生成），真正开销在 Diff 与渲染提交；避免 build 内做重计算

**加分点**：能对比 SwiftUI/Compose 的同构性（声明式是行业共识）并讲出「状态装饰器决定依赖追踪粒度」这一 ArkUI 特色，体现跨框架的范式理解。"""),
'harmony-003': ('Stage 模型', """**一句话**：FA 是早期模型（config.json + PageAbility + 手动页面栈），Stage 是当前主推模型（module.json5 + UIAbility + WindowStage + 统一生命周期）——组件化、多窗口、生命周期边界都更清晰，官方已把新特性集中在 Stage。

- **FA 模型**：以 Page/Service/Data Ability 为单位；配置在 config.json；页面栈用 router 手工管理；历史包袱重，已停止演进
- **Stage 模型**：以 Ability 为单元、module.json5 声明；UIAbility + WindowStage 明确「能力」与「窗口」两层；应用级（AbilityStage）与模块级容器齐备；支持组件化（HSP/HAR 复用）
- **推荐理由**：生命周期完整（onForeground/onBackground 区分前后台）、多 HAP 协同、分布式与原子化服务的标准底座、官方工具链默认
- **迁移**：老项目 FA → Stage 有官方迁移指南；新项目一律 Stage

**加分点**：能说清 FA 与 Stage 中「Ability 含义的变化」（FA 里 Ability 即页面容器，Stage 里 Ability 是调度单元、页面交给 WindowStage/Navigation），体现模型演进的脉络。"""),
'harmony-004': ('Ability 与 UIAbility', """**一句话**：Ability 是 HarmonyOS 应用能力的抽象与调度最小单位——UIAbility 承载界面（绑定窗口，类似 Activity），ExtensionAbility 提供无界面的扩展能力（卡片、输入法、备份等），按类型由系统托管。

- **UIAbility**：有用户界面的能力单元——onWindowStageCreate 里 loadContent 加载页面；系统以实例/多实例模式调度（singleton 单例、multiton 多实例、specified 指定实例）
- **ExtensionAbility**：无独立 UI 的能力扩展，按场景细分——FormExtensionAbility（桌面卡片）、InputMethodExtensionAbility（输入法）、WorkScheduler/BackupExtension 等；宿主是系统或特定框架而非自身窗口
- **调度方式**：Want 拉起（显式/隐式匹配 skills）、跨应用调用（startAbility）；后台受任务中心与生命周期约束
- **与 Android 对照**：UIAbility ≈ Activity，ExtensionAbility ≈ 各类 Service/Provider 的场景化拆分——但 HarmonyOS 把扩展能力显式类型化，边界更清

**加分点**：能讲 singleton/multiton/specified 三种启动模式的实际含义（specified 允许按参数决定复用哪个实例，适合多账号窗口），是 Stage 模型的深度考点。"""),
'harmony-005': ('UIAbility 生命周期', """**一句话**：UIAbility 生命周期：onCreate → onWindowStageCreate（窗口就绪，loadContent 加载页面）→ onForeground → onBackground →（onWindowStageDestroy → onDestroy）；窗口在 onWindowStageCreate 阶段创建，页面加载放这里。

- **onCreate**：Ability 创建、Want 参数解析（冷启动路由）、全局一次性初始化；对应 onDestroy 释放
- **onWindowStageCreate/Destroy**：windowStage 就绪/销毁——loadContent 挂页面、订阅窗口事件、主窗口配置在此做；这是「能力」与「窗口」衔接的关键点
- **onForeground/onBackground**：前后台切换（可见性变化）——后台暂停动画/定位/网络轮询，前台恢复；比 Android 的 onResume/onPause 语义更粗（无可见性细粒度回调）
- **与页面生命周期配合**：页面级有 aboutToAppear/onPageShow/onPageHide/aboutToDisappear——Ability 生命周期管进程与窗口，页面生命周期管 UI
- **冷启动 vs 热切**：冷启动走全流程；热切回前台只触发 onForeground

**加分点**：能画出「Ability 生命周期 × 窗口生命周期 × 页面生命周期」三层时序图，并指出热启动不重走 onCreate 的路由恢复（onNewWant 处理）——生命周期体系的完整认知。"""),
'harmony-006': ('@State', """**一句话**：@State 修饰组件内部私有状态变量，值变化时框架自动刷新依赖它的 UI——普通成员变量没有观察机制，改了视图不更新。

- **机制**：@State 建立状态→组件的依赖绑定；赋值触发该组件 build 重执行，Diff 后最小更新
- **观察粒度**：对 class 对象观察整体赋值与第一层属性；嵌套更深层要 @Observed/@ObjectLink；数组观察元素增删与整体替换（元素内部属性另说）
- **使用约束**：必须本地初始化（或父组件传入）；仅限组件内部私有——父子共享用 @Prop/@Link，全局用 AppStorage
- **常见坑**：改嵌套对象深层属性不刷新（需整体赋值触发或换装饰器）；把引用赋给另一个变量后改动不触发（绕过装饰器）
- **心智**：状态是 UI 的唯一驱动源——所有会变化的 UI 相关数据都应进状态体系

**加分点**：能讲「@State 观察第一层属性、靠 setter 拦截」的实现机制，以及为什么整体赋值一定触发刷新——状态框架底层语义的准确度。"""),
'harmony-007': ('@Link 与 @Prop', """**一句话**：@Prop 是父→子的单向值拷贝（子改不影响父），@Link 是父子的双向绑定（子改父同步变）——只展示用 @Prop，需要子组件改父状态用 @Link。

- **@Prop**：深拷贝传值——父状态变化同步给子，子内部修改仅在子生效（不回传）；适合展示型子组件、子内部有独立编辑态；支持基础类型
- **@Link**：传引用语义——子组件直接读写父的 @State/@Link；父变子变、子变父变；传递时用 $this.stateVar 建立「引用」；要求父侧是状态变量
- **配合示例**：弹窗开关（@Link isVisible 双向）、列表选中项（@Link selectedIndex）；纯文案展示（@Prop title）
- **对比 @Provide/@Consume**：那是跨任意深度的隐式传递；@Prop/@Link 是直接父子——层级浅用后者（显式、可追踪）
- **性能注意**：@Prop 深拷贝大对象有成本；@Link 避免「子组件高频改父状态导致父整棵重渲染」，必要时状态下沉

**加分点**：能说出 @Prop 拷贝时机（初始化 + 父更新时同步）与 @Link 的实现（共享状态引用），并指出状态设计原则「谁拥有谁管理，子只借用」——状态流向的工程判断。"""),
'harmony-008': ('@Provide/@Consume', """**一句话**：@Provide 在祖先声明状态，任意深度的后代用 @Consume 同名消费——绕过中间层直接建立绑定，专治 prop drilling（逐层透传）。

- **机制**：按 key（变量名或指定别名）匹配——祖先 @Provide theme，后代 @Consume theme 即建立双向绑定（祖先变后代变，后代变也回传）
- **与 @Prop/@Link 对比**：无需中间组件参与（中间层零改动）；代价是隐式依赖——不看实现不知道数据来自哪层，可追踪性下降
- **适用**：主题、语言、用户信息等「多个深层后代都要」的跨层状态；2-3 层的浅传递仍用 @Prop/@Link 显式传
- **双向性**：@Consume 修改会同步回 @Provide 源头——注意源头组件的状态收敛与派生计算
- **选型层级**：组件内 @State → 父子 @Prop/@Link → 跨层 @Provide/@Consume → 应用级 AppStorage/全局单例

**加分点**：能指出 Provide/Consume 滥用的风险（依赖关系隐式化、调试困难），并给出「状态拥有者唯一 + 提供者即拥有者」的设计纪律——状态架构成熟度。"""),
'harmony-009': ('@Observed', """**一句话**：@State 只能观察对象的第一层属性，深层嵌套变化感知不到；@Observed 装饰 class + 子组件用 @ObjectLink 引用实例，让嵌套对象的变化也能被观察。

- **问题成因**：@State 的观察靠拦截第一层 setter——`user.address.city = 'x'` 改的是深层属性，没有触发 user 的 setter，UI 不刷新
- **解法**：`@Observed class Address { city: string }` + 子组件 `@ObjectLink address: Address`——@ObjectLink 建立对被 @Observed 包装实例的引用观察，实例属性变化即刷新该子组件
- **要点**：@Observed 只对 class 有效（struct 不行）；@ObjectLink 不能本地初始化（必须由父传入）；改属性须通过被观察实例（重新 new 再赋值也行）
- **替代方案**：整体赋值触发（this.user = {...this.user}）——简单但整组件重渲染；@Observed 更精准（只刷依赖该对象的子组件）
- **典型场景**：列表项内的嵌套对象编辑、多组件共享同一复杂对象

**加分点**：能对比 @Observed/@ObjectLink（对象级精准订阅）与整体赋值（粗粒度刷新）的性能差异，并说明两层装饰必须成对使用的机制——嵌套状态管理的完整闭环。"""),
'harmony-010': ('AppStorage', """**一句话**：AppStorage 是应用级全局单例 KV 存储（进程内任意组件可绑定），页面级共享用 LocalStorage（实例作用域）；持久化再叠 PersistentStorage。

- **AppStorage**：全局 KV（string/number/bool 等基础类型）；组件经 @StorageLink（双向）/@StorageProp（单向）绑定指定 key；适合登录态、全局主题、语言等
- **LocalStorage**：实例级状态共享——创建 LocalStorage 实例传入页面树（@Entry(storage)），树内组件用 @LocalStorageLink/@LocalStorageProp 绑定；适合单页面树内的跨组件共享，隔离性比 AppStorage 好
- **对比选型**：跨页面/全 App → AppStorage；单页面树内 → LocalStorage；父子 → @Prop/@Link；跨层但明确层级 → @Provide/@Consume
- **注意**：AppStorage 本质是「状态中心」不是数据库——只放轻量状态，复杂数据用单例类 + @Observed 或全局 VM；key 命名要全局规范
- **持久化**：AppStorage 里的 key 用 PersistentStorage.persistProp 持久化，启动自动恢复

**加分点**：能画清五类装饰器的作用域图（State/Prop+Link/Provide+Consume/AppStorage/LocalStorage）并给出按「作用范围 × 双向性」的选型矩阵——状态管理体系的系统性掌握。"""),
'harmony-011': ('HAP/HAR/HSP', """**一句话**：HAP 是可安装运行的能力包（entry 主模块 + feature 动态特性模块）；HAR 是静态共享库（编译期打进各使用方）；HSP 是动态共享包（运行时一份、多模块共享）——三者构成「可安装单元 vs 复用单元」的分层。

- **HAP**：Harmony Ability Package——独立安装/调度单元；entry HAP 含应用入口（唯一），feature HAP 承载动态特性（按需分发，减小首包）
- **HAR**：静态共享包——编译时复制进每个依赖它的 HAP（类似 jar/aar）；适合工具类、UI 组件库；多 HAP 引用会各带一份
- **HSP**：动态共享包——运行时单独存在一份，多 HAP 共享；减少包体积与重复资源；需要跟随应用整体安装（不能单独按需）
- **组合实践**：entry（入口）+ feature（业务模块）+ HAR（基础工具/UI 库）+ HSP（多模块共享的大块能力）；字节级考量：公共大依赖进 HSP，小工具进 HAR
- **发布形态**：多个 HAP + 描述文件打包成 APP Pack 上架

**加分点**：能讲清 HAR 与 HSP 的取舍（编译期复制 vs 运行时共享；启动性能 vs 包体积），以及 HSP 对组件化架构（多团队并行、按业务拆包）的意义——工程架构层面的理解。"""),
'harmony-012': ('应用包 APP 与多 HAP', """**一句话**：APP Pack（.app）是上架发布的聚合形态——entry HAP + feature HAP 们 + 签名与描述信息；应用市场按设备能力与用户按需分发对应 HAP，实现「按需加载、减小首包」。

- **结构**：APP = entry HAP（必含，应用入口）+ N 个 feature HAP（可选特性）+ pack.info 等元数据；上架前统一签名
- **按需分发**：用户先装 entry；feature HAP 可配置为「随包安装」或「按需下载」（免安装/动态特性）；市场按 deviceTypes 过滤匹配设备的包
- **好处**：首包小（转化率）、特性模块独立迭代、按设备裁剪（不同形态设备拿不同组合）
- **开发约束**：feature HAP 里的 Ability 通过 Want 跨 HAP 拉起；共享代码走 HSP/HAR 而非跨 HAP 依赖；免安装场景对包大小有更严限制
- **与调试差异**：本地调试装单个 HAP 即可；上架必须 APP Pack 全量签名

**加分点**：能讲 entry 与 feature HAP 的依赖规则（feature 不可依赖 entry 的资源）、按需分发的设备匹配机制（deviceTypes + 分发策略），体现对发布链路的完整理解。"""),
'harmony-013': ('module.json5', """**一句话**：module.json5 是 Stage 模型每个模块的核心配置——声明模块信息（name/type/deviceTypes）、Ability 清单（abilities/extensionAbilities 及启动模式）、权限（requestPermissions）与页面入口。

- **module 段**：name、type（entry/feature/har）、deviceTypes（phone/tablet/tv/wearable/car 支持的设备形态）、deliveryWithInstall（是否随包安装）
- **abilities 段**：每个 UIAbility 的 name、launchType（singleton/multiton/specified）、skills（隐式拉起匹配的 actions/entities/uris）、exported（是否可被外部拉起）
- **requestPermissions**：权限声明（name、reason、usedScene）——user_grant 权限必须写 reason 供弹窗展示
- **其他**：extensionAbilities（卡片、输入法等扩展）、routerMap/页面注册、metadata（元数据）
- **与 FA 差异**：取代 config.json；每个模块一份（多 HAP 各自有），应用级信息在 app.json5（bundleName、versionCode、签名配置）

**加分点**：能说出 launchType 三种模式的场景选择与 exported=false 的安全意义（防任意拉起），以及 skills 隐式匹配如何支撑 DeepLink——配置即能力清单的理解。"""),
'harmony-014': ('分布式软总线', """**一句话**：分布式软总线是 HarmonyOS 分布式能力的底座——自动发现附近可信设备、建立虚拟总线、屏蔽蓝牙/WiFi/USB 等物理传输差异，让跨设备调用像本地调用一样简单。

- **发现与认证**：同账号/就近设备自动发现；可信认证（账号绑定、扫码）后组网——设备虚拟成同一「逻辑网络」
- **传输抽象**：统一会话接口屏蔽底层链路选择（WiFi 直连优先、蓝牙兜底）；高带宽低时延的场景自适应
- **上层能力依托**：跨设备迁移（接续）、多端协同（分布式 UI/分布式数据）、分布式硬件共享（摄像头/麦克风跨设备调用）都跑在软总线上
- **开发接口**：分布式设备管理（设备列表）、connection/softbus API 建会话传数据；业务通常不直接摸底层
- **与常规通信差异**：无需自己写发现协议/配对逻辑——系统级解决「设备互联」这层，应用只管「传什么」

**加分点**：能讲「可信组网」的条件（同华为账号或授权）与传输链路的协商机制，并举一个跨设备投播的完整链路（发现→认证→会话→数据流）——分布式栈的全景理解。"""),
'harmony-015': ('分布式迁移', """**一句话**：应用接续（迁移）把当前任务跨设备延续——源端在 onContinue 回调打包状态（onSaveData/onRestoreData 通道），目标端拉起同应用恢复现场（如手机看视频转到平板续播）。

- **触发**：系统提供跨设备接续入口（任务中心的接续图标），用户点击发起；前提是两端都装了该应用且可信组网
- **实现**：① UIAbility 配置 supportContinuation；② 源端 onContinue(wantParam) 把关键状态序列化写入 wantParam；③ 目标端 onCreate/onNewWant 里读 restoreParam 恢复（页面路由到对应位置、恢复播放进度）
- **数据通道**：迁移数据有大小限制（约 500KB 级），大数据走分布式数据对象/文件先同步、迁移只传引用
- **条件与限制**：同 bundleName、版本兼容、网络可达；目标端冷启动场景居多——恢复逻辑要能独立于源端执行
- **扩展**：多端协同（不迁移、两端协同操作）是另一条路线（分布式 UI/流转），别混谈

**加分点**：能说清「接续 vs 协同」的语义差异（任务搬走 vs 多端同时参与），以及迁移数据的容量约束与兜底策略（大状态分片同步）——分布式场景的工程细节。"""),
'harmony-016': ('分布式数据管理', """**一句话**：HarmonyOS 多设备数据同步有两条标准路径——分布式键值库（DistributedKVStore，简单 KV 跨设备加密同步）与分布式数据对象（DistributedDataObject，把对象直接映射为跨端同步的状态），底层都经软总线。

- **DistributedKVStore**：按 storeId 创建、singleVersion/多设备同步策略、加密传输；适合配置、收藏、进度等简单结构；冲突以版本/策略收敛
- **分布式数据对象**：把 JS 对象声明为分布式对象，各端引用同一对象——属性修改自动跨端同步（含会话概念 session）；适合「多端协作编辑同一状态」的直观模型
- **选型**：结构简单、量大 → KVStore；对象语义、小状态高频变 → 数据对象；文件类 → 分布式文件系统（跨端访问同一路径）
- **前提**：可信组网（同账号/授权）+ 权限；离线写入后上线自动同步
- **一致性心智**：默认最终一致——强一致需求要在应用层加版本/确认机制

**加分点**：能对比两条路径的同步粒度（KV 条目 vs 对象属性）与冲突处理差异，并给出断网场景的行为预期——分布式数据的一致性判断力。"""),
'harmony-017': ('Preferences', """**一句话**：Preferences（@ohos.data.preferences）是轻量 KV 持久化——文件存储、进程内缓存、异步读写，适合用户设置、开关、小标志这类低频小数据；不适合大对象或结构化查询。

- **用法**：preferences.getPreferences(context, name) 拿实例（建议单例封装）→ get/put → put 后 flush() 落盘（异步）；监听变化用 on('change')
- **特性**：整文件加载进内存（快，但大文件浪费）；数据随文件持久化；支持多种基础类型
- **适用边界**：条目少、体积小、读写低频的偏好数据；几百 KB 的 JSON、列表数据应转 RDB/文件；高频写（每帧记录）会放大 flush 开销
- **坑**：忘记 flush 数据丢失（进程被杀）；多实例并发写同一文件的时序问题——统一封装单例 + 队列化写
- **对照**：iOS UserDefaults/Android SharedPreferences 的同类；结构化数据走 RDB（SQLite）

**加分点**：能讲「整文件内存加载」这一实现决定的使用边界，以及封装层应提供的接口（类型安全的 get/批量写合并 flush）——存储选型的工程克制。"""),
'harmony-018': ('关系型数据库 RDB', """**一句话**：RDB（@ohos.data.relationalStore）基于 SQLite 提供结构化持久化——RdbStore 建表执行 SQL、RdbPredicates 构建条件查询、ResultSet 读取；配合分布式能力可做跨设备同步表。

- **用法**：relationalStore.getRdbStore(context, config) 建库 → executeSql 建表 → insert/update/delete（配 RdbPredicates 或裸 SQL）→ query 返回 ResultSet（goToNextRow 遍历、getColumnIndex 取值）
- **RdbPredicates**：类型安全的条件构建器（equalTo/in/beginsWith/orderBy）——比拼 SQL 字符串更不易错
- **事务**：beginTransaction/commit/rollback 包批量写——批量导入必开事务（性能差数量级）
- **升级**：版本号 + onUpgrade 回调做表结构迁移；轻量变更用 ALTER，大改用新表搬迁
- **选型**：结构化、可查询、有关系的业务数据；简单偏好用 Preferences；跨设备同步需求用分布式 KV 或 RDB 分布式表（按设备过滤）

**加分点**：能讲谓词查询与裸 SQL 的取舍、事务对批量写性能的影响原因（减少 fsync 次数），以及ResultSet 游标管理的资源释放——数据库工程实践。"""),
'harmony-019': ('TaskPool 与 Worker', """**一句话**：ArkTS 后台并发两条路：Worker 是独立常驻线程（需单独文件、postMessage 通信、自己管生命周期，适合长任务）；TaskPool 是系统管理的任务池（函数粒度提交、自动调度与线程复用，适合短平快的耗时任务）——主线程都不能做长耗时操作。

- **Worker**：new worker.ThreadWorker('entry/ets/workers/worker.ets')——独立线程、独立上下文；onmessage/postMessage 序列化通信；适合常驻后台（音频处理、持续下载）
- **TaskPool**：taskpool.execute(func, args)——传入 @Concurrent 函数；系统自动创建/复用线程、优先级调度；返回 Promise；适合图片解码、JSON 解析、计算密集短任务
- **约束**：跨线程传参需可序列化（不能传带闭包/复杂 this 的对象）；@Concurrent 函数不能引用外部变量（纯函数约束）；TaskPool 任务有执行时长与数量限制
- **选型**：一次性耗时任务 → TaskPool（零管理成本）；长生命周期/需要常驻状态 → Worker；UI 更新必须回主线程
- **对照**：类似 iOS GCD vs Thread 的关系——TaskPool 是池化调度，Worker 是手工线程

**加分点**：能讲 Actor 模型下「线程间不共享堆、只传消息」的设计（防数据竞争），以及 TaskPool 与 Worker 的通信序列化成本对大数据量的影响——并发模型的底层认知。"""),
'harmony-020': ('Promise', """**一句话**：HarmonyOS 系统 API 大多返回 Promise，可用 then/catch 链式，更推荐 async/await 以同步写法表达异步——与 TS/Web 标准一致。

- **Promise**：pending → fulfilled/rejected；then 链处理、catch 统一收错；系统 API 如 http.request、preferences.get 都返回 Promise
- **async/await**：async 函数内 await 挂起等待——错误用 try/catch，逻辑线性不再嵌套；await 并行优化：互不依赖的请求用 Promise.all
- **回调风格 API**：部分老 API 同时提供回调与 Promise 双形态（可选参数区分）；新 API 以 Promise/异步为主
- **并发场景**：TaskPool.execute 也返回 Promise——后台任务结果用 await 接，形成「提交-等待-回主线程更新」的闭环
- **错误处理纪律**：async 函数的 await 都要覆盖错误路径（try/catch 或让调用方 catch），防未处理 rejection

**加分点**：能给出「Promise.all 并行 + 单个失败容忍（allSettled 思路）」的组合写法，并说明 ArkTS 异步模型与 Web 标准的同源性（学习成本低）——生态衔接的理解。"""),
'harmony-021': ('HTTP', """**一句话**：用 @ohos.net.http 发请求——createHttp() 建请求对象、request(url, options) 发 GET/POST（extraData 传 body、header 设头、expectDataType 定解析类型），结果经 Promise 返回；先声明 ohos.permission.INTERNET 权限。

- **基本流程**：http.createHttp() → request(url, {method, header, extraData, expectDataType, connectTimeout, readTimeout}) → Response（responseCode + result + header）→ destroy() 释放
- **POST**：extraData 传对象（自动 JSON）或字符串；header 设 Content-Type；expectDataType: http.HttpDataType.OBJECT 直接解析 JSON 对象
- **工程封装**：统一 ApiClient（baseURL、公共 header、token 注入、错误码映射、超时与重试）；多请求并发时每请求独立 createHttp（一个实例一次 request）
- **注意**：INTERNET 是 system_grant 权限（module.json5 声明即有）；HTTPS 证书校验默认强制；大文件下载用 http 的流式或 requestInStream
- **进阶**：WebSocket（@ohos.net.webSocket）做长连接；上传下载进度监听

**加分点**：能讲 createHttp 实例与请求的生命周期关系（一次 request 后需 destroy）、封装层的错误分级（网络错误 vs HTTP 状态码 vs 业务码）——网络层落地经验。"""),
'harmony-022': ('权限模型', """**一句话**：HarmonyOS 权限分 system_grant（安装即授予，如 INTERNET）与 user_grant（运行时动态弹窗授权，如位置/相机/麦克风）——后者要在 module.json5 声明 reason 与 usedScene，再用 requestPermissionsFromUser 动态申请。

- **system_grant**：声明即得——INTERNET、获取应用自身信息等低敏权限；module.json5 写 name 即可
- **user_grant**：必须填 reason（给用户看的申请理由）与 usedScene（使用场景/时机）；代码里 abilityAccessCtrl.requestPermissionsFromUser(context, [perms]) 弹窗；结果有授权/拒绝/永久拒绝
- **永久拒绝处理**：再次申请不再弹窗——引导用户去设置页开权限（应用信息页 deep link），检测 grantedPermissions 判断
- **最小化原则**：按需申请（用到再申请而非启动全要）、说明用途；过度申请影响上架审核与用户信任
- **特殊权限**：部分权限需 ACL（受限开放）或特定 Profile 才能申请（如读取其他应用数据类）；上架审核重点

**加分点**：能讲「申请时机设计」——在功能触发点申请而非启动时批量要（转化率高），以及 user_grant 授权的 token 机制（ GrantStatus 查询）——权限工程的最佳实践。"""),
'harmony-023': ('资源分类', """**一句话**：resources 目录按类型组织——element（字符串/颜色/浮点等 JSON）、media（图片/音频）、profile（配置）、rawfile（任意原样文件）；限定词子目录（zh_CN、dark、res-readable 等）按设备/语言/色深自动匹配。

- **element**：string.json/float.json/color.json——字符串、尺寸、颜色；代码用 $r('app.string.title') 引用；换语言自动生效
- **media**：图片媒体资源；多分辨率/暗色版本放对应限定词目录（dark）
- **rawfile**：保持原样的任意文件（JSON、字体、模型），经 resourceManager.getRawFileContent 读字节
- **限定词目录**：语言（zh_CN/en_US）、暗色（dark）、设备（phone/tablet）、分辨率密度（sdpi/mdpi/ldpi/xldpi）等组合命名，系统按当前环境自动选择最匹配
- **访问方式**：$r 编译期引用（资源 ID）；resourceManager 运行时管理（字符串格式化、获取媒体）；跨模块资源用 $r('app.xxx') 统一命名空间

**加分点**：能讲资源匹配的优先级规则（限定词命中优先于 base）与 $r vs $rawfile 的编译期/运行时差异，以及多模块下的资源归一策略——资源体系的工程化掌握。"""),
'harmony-024': ('布局组件', """**一句话**：ArkUI 基础布局：Column（纵向）/Row（横向）/Stack（层叠）/Flex（弹性）/Grid（网格）/List（列表）/Scroll（滚动）/WaterFlow（瀑布流）——Linear 布局用 Column/Row，滚动容器要注意内容尺寸与懒加载配合。

- **线性**：Column/Row——主轴 justifyAlign（justifyContent）与交叉轴 alignItems；space 参数直接分间距
- **层叠**：Stack——z 序与 alignContent（九宫格定位）；浮层/角标用 Stack 包裹
- **弹性**：Flex 支持换行与 wrap；一般 Column/Row + layoutWeight 分配剩余空间更常用
- **滚动/列表**：Scroll 包单个子组件；List/Listitem 列表（配合 LazyForEach）；Grid/GridItem 网格；WaterFlow 瀑布流——大数据集一律懒加载容器
- **尺寸**：width/height（vp）、aspectRatio、constraintSize 约束、layoutWeight 弹性占比；百分比相对父容器

**加分点**：能讲 layoutWeight 与 Flex 的差异（线性主轴占比 vs 完整弹性模型）、Scroll 里嵌 List 的滚动冲突处理（嵌套滚动 NestedScroll 模式）——布局细节的实战感。"""),
'harmony-025': ('List 与 ForEach', """**一句话**：List 内用 ForEach(arr, itemGenerator, keyGenerator) 渲染子项——第三个参数的 key 决定组件身份：key 稳定则增删移动时正确复用与动画，用默认 index 会导致状态错位与多余刷新。

- **ForEach 三参**：数据源、生成函数（item => ListItem）、key 生成器（item => item.id）——key 必须稳定唯一（数据 ID，别用 index）
- **key 的意义**：框架按 key 比对前后差异——key 对的增删只动对应项；index 做 key 时插入一条后面全部错位重建（状态丢失、性能浪费）
- **List 特性**：自带滚动、分割线（divider）、边缘效果、cachedCount 预加载、onScrollIndex 监听；配合 scroller 编程式滚动
- **更新联动**：数据变化 → 状态框架感知 → ForEach 按 key Diff——数据源要用状态装饰器修饰（@State 等）
- **注意**：itemGenerator 内避免闭包捕获旧数据；对象数组要 @Observed 才能观察元素属性变化

**加分点**：能讲 key 错误导致「输入框状态串行」的经典 bug（复用组件的内部状态跟着 index 跑），并给出 key 设计规则（业务唯一 ID）——列表渲染的底层语义。"""),
'harmony-026': ('LazyForEach', """**一句话**：ForEach 一次性构建全部子项（离屏也建），大数据集内存暴涨；LazyForEach 配合 IDataSource 只构建可视区及缓存的项、滚出即销毁——超长列表的标配。

- **ForEach 的问题**：1000 条数据 = 1000 个组件实例全部创建（不管可见否）；内存与首帧都崩
- **LazyForEach**：`(item) => ListItem` + IDataSource（实现 totalCount/getData/registerDataListener）——按需创建可视区 + cachedCount 条；滚出销毁（或按策略复用）
- **IDataSource**：数据变化时调 notifyDataAdd/Reload 等通知框架增量刷新——需自己实现监听分发（比 ForEach 的全自动多一步）
- **配合**：List/Grid/WaterFlow/Swiper 都支持 LazyForEach 子项；cachedCount 调节预渲染条数（滚动流畅 vs 内存平衡）
- **组件复用**：进阶用 @Reusable 装饰子组件实现复用池（类似 cell 复用），进一步降创建成本

**加分点**：能讲 LazyForEach + IDataSource + @Reusable 三件套如何对应「懒加载 + 数据监听 + 视图复用」，并给出 cachedCount 的调优经验——长列表性能的完整方案。"""),
'harmony-027': ('自定义组件', """**一句话**：@Component 修饰 struct 使其成为自定义组件（可复用、可传参、可含状态与生命周期）；@Entry 标记「页面入口」组件（分配路由、全屏根节点）——非页面组件一律不加 @Entry。

- **@Component struct**：成员变量即配置参数（父组件传入）、@State 等管理内部状态、build() 描述 UI、aboutToAppear/aboutToDisappear 生命周期
- **@Entry**：页面级根组件——被路由系统管理（onPageShow/onPageHide 额外生命周期）；一个页面文件最多一个 @Entry
- **封装要素**：对外参数用普通属性 + 可选回调（onXxx?: () => void）；内部状态收敛 @State；样式尽量由外部定制（@Styles/@Extend 或传入属性）
- **@Builder**：轻量 UI 片段复用（不是组件、无状态无生命周期）——纯结构复用比 @Component 更轻
- **@Reusable**：列表项复用池标记（配 aboutToReuse）——滚动性能优化
- **组合优先**：小组件组合而非巨石页面；参数收敛、事件上抛的标准父子协议

**加分点**：能讲 @Builder 与 @Component 的取舍（无状态片段用 Builder 避免组件实例开销）与 @Builder 按值传参不刷新的坑（引用传参 $$ 或包装对象）——组件体系的细节深度。"""),
'harmony-028': ('路由与页面跳转', """**一句话**：旧方案 @ohos.router——pushUrl/back/replaceUrl 管页面栈、params 传参、目标页 router.getParams 取；新方案 Navigation（NavPathStack + NavDestination）声明式管理，官方新项目推荐 Navigation。

- **router**：`router.pushUrl({url: 'pages/Detail', params: {id}})` → 目标页 aboutToAppear 里 router.getParams() 取参；返回 router.back()（可带参数回传）；replaceUrl 替换当前栈顶
- **限制**：命令式 API、页面必须在 main_pages.json 注册、传参弱类型、分栏/一多适配要自己拼
- **参数约束**：params 建议可序列化对象；复杂对象跨页传递注意拷贝语义
- **迁移方向**：router 仍可用但停止演进；Navigation 支持声明式栈管理、分栏（一多）、转场动画定制、路由表模块化
- **选型**：存量维护用 router；新项目直接 Navigation

**加分点**：能讲 router 与 Navigation 在「一多适配」（大屏分栏同栈）上的本质差距，以及跨页面回传数据的标准做法（back 带 params 或共享状态）——路由体系的演进认知。"""),
'harmony-029': ('Navigation', """**一句话**：Navigation 是官方推荐的声明式导航框架——NavPathStack 统一持有页面栈、NavDestination 声明每个目的地，原生支持分栏布局、转场定制与路由表模块化，替代 router 成为一多适配的基座。

- **结构**：外层 Navigation 组件（可配 NavPathStack）→ 根内容/目的地集合；每个目的地 NavDestination(.title) → 内容
- **NavPathStack**：pushPath/popPath/replacePath/replaceAll 管栈；栈可观察（跨组件操作路由）；传参在 push 时携带、目标页 onReady/路径参数获取
- **分栏能力**：mode 设置 Stack/Split——大屏自动分栏（列表+详情同屏），小屏栈式推入；一套代码适配多设备
- **路由表**：系统路由表（route_map.json）或自建注册表——模块化注册目的地，解耦页面间直接依赖
- **转场**：customNavContentTransition 自定义动画；NavDestination 模态能力（destination 内的弹窗式页面）

**加分点**：能讲 Navigation 的分栏模式如何响应断点自动切换（同一栈在小屏是 push、大屏是分栏填充），以及路由表与 HSP 模块化的配合——新导航体系的深度实践。"""),
'harmony-030': ('组件生命周期', """**一句话**：自定义组件生命周期：aboutToAppear（创建后、build 前做数据准备）→ aboutToDisappear（销毁前清理）；@Entry 页面额外有 onPageShow/onPageHide/onPageBackPress——副作用与监听必须成对清理。

- **aboutToAppear**：实例创建、成员初始化后、首次 build 前调用——加载数据、注册事件、启动定时器；不要做长耗时阻塞（影响首帧）
- **aboutToDisappear**：销毁前——取消定时器、注销监听、关闭流；遗漏导致回调打到已销毁组件（崩溃或幽灵刷新）
- **页面级**：onPageShow/onPageHide（页面可见性，router/Navigation 切换时触发）、onPageBackPress（拦截返回手势/按键，返回 true 表示已处理）
- **与 Ability 生命周期区分**：Ability 管「能力与窗口」（onForeground/onBackground），组件管「UI 生命周期」——页面 hide 时 Ability 可能仍在前台
- **资源纪律**：成对注册/注销（onAppear 注册 → onDisappear 注销），用统一 base 组件或工具收敛

**加分点**：能讲 onPageBackPress 拦截返回实现「弹窗先关再退页」的标准套路，以及组件销毁后异步回调到达的防御（isAlive 标志或取消机制）——生命周期的工程纪律。"""),
'harmony-031': ('状态管理框架（AppStorage/Persistence）', """**一句话**：PersistentStorage 配合 AppStorage 把指定 key 持久化到磁盘——启动时自动从盘恢复到 AppStorage，运行中变更自动写回；适合全局设置类状态的「声明式持久化」。

- **用法**：应用入口（AbilityStage/EntryAbility）调用 PersistentStorage.persistProp('theme', 'light')——该 key 进入 AppStorage 且落盘；组件照常用 @StorageLink('theme') 绑定，改值自动持久化
- **时机**：必须在访问该 key 前调用（一般应用启动最早处）；已存在值优先于默认值
- **适用**：主题、语言、开关等低频小状态；大对象/高频写不适合（每次变更都写盘）
- **与 Preferences 对比**：PersistentStorage 是「状态框架集成」的持久化（声明式、自动）；Preferences 是手动读写的 KV API——偏好类状态前者更省事，复杂场景后者更可控
- **注意**：只 persist 基础类型与小 JSON；敏感信息别落明文

**加分点**：能讲「persistProp 的 key 会永久跟随应用」（persist 后 AppStorage 与磁盘强绑定、删除需 deleteProp），并给出状态持久化的分层设计（UI 状态内存 / 偏好 PersistentStorage / 业务数据 RDB）——存储体系的清晰边界。"""),
'harmony-032': ('手势与事件', """**一句话**：ArkUI 手势用链式修饰符（onClick、gesture 绑定 TapGesture/PanGesture/LongPressGesture/PinchGesture 等）+ GestureGroup 组合（并行/互斥/优先级）；冲突靠 group 模式与 priorityGesture 处理。

- **基础事件**：onClick（点击）、onTouch（原始触摸 down/move/up，拿到 TouchEvent 位置与动作）
- **手势对象**：TapGesture（可数 count 点击）、LongPressGesture（长按 repeat）、PanGesture（拖拽，direction/distance 阈值）、PinchGesture（捏合缩放）、RotationGesture、SwipeGesture
- **组合与冲突**：GestureGroup(GestureMode.Parallel/Exclusive/Sequence, ...) 组合多个手势；priorityGesture/parallelGesture 调优先级——子组件手势与父容器滚动冲突（如横滑列表嵌横滑）用 parallel 或嵌套滚动配置
- **绑定方式**：.gesture(gesture)（普通优先级）、.priorityGesture（高于内置）、.parallelGesture（与内置并行）
- **回调**：onActionStart/Update/End/Cancel——Update 里拿增量数据驱动动画（拖拽跟手）

**加分点**：能讲 GestureGroup 的 Sequence 组合（双击后拖拽）与 Exclusive 互斥的判定顺序，以及 PanGesture 与 Scroll 嵌套滚动的冲突解法（nestedScroll 选项）——手势系统的实战深度。"""),
'harmony-033': ('动画', """**一句话**：ArkUI 三类动画——属性动画（animation() 链在可动画属性后，状态变自动补间）、显式动画（animateTo 包状态变更，控制更细）、转场动画（页面/组件出现消失 transition）——原理都是状态驱动的补间。

- **属性动画**：`.width(this.w).animation({duration, curve, delay})`——animation 之前的可动画属性被跟踪；状态变化自动插值；curve 用预设（Curves.friendlyEaseIn）或自定义曲线
- **显式动画**：animateTo({duration, curve}, () => { this.w = 200 })——闭包内的状态变更统一动画；适合一次动多个属性/复杂编排；keyframeAnimateTo 做关键帧
- **转场**：组件 if 出现消失配 .transition(TransitionEffect.OPACITY.animation(...))；页面路由转场可定制（Navigation customNavContentTransition）
- **可动画属性**：位置尺寸（width/position/translate）、外观（opacity/backgroundColor）、rotate/scale——非可动画属性（如文本内容）用 animateTo 无法补间
- **性能**：优先 transform/opacity 类（走合成），避免频繁触发布局的属性动画；粒子/复杂效果用 Animator/Canvas

**加分点**：能讲 animation() 的「只作用于链式顺序在其前的属性」这一易错点，以及弹簧曲线（springMotion）与手势跟手的配合（拖拽用 spring 回弹）——动效体系的准确细节。"""),
'harmony-034': ('自适应布局与折疊屏', """**一句话**：一多适配三板斧——栅格（GridRow/GridCol + 断点 xs/sm/md/lg 按屏宽换布局）、媒体查询（mediaquery 监听断点/横竖屏/折叠态）、窗口与折叠屏监听——同一套代码在不同屏形自动切换布局形态。

- **断点**：xs(<320) sm md lg xl xxl 按窗口宽划分；GridRow/GridCol 的 span/offset 按断点配置列数——最常用的响应式布局手段
- **媒体查询**：matchMediaSync('(min-width: 600vp)') 等条件监听，回调式切换布局逻辑；配合 Navigation 的分栏模式（大屏列表+详情、小屏推栈）
- **折叠屏**：display.on('foldStatusChanged') 监听折叠态——展开/半折/折叠切换布局（半折态做双栏/悬停适配）；窗口尺寸变化回调联动
- **自然适配**：弹性布局（Row/Column + layoutWeight）+ 相对单位（vp/fp）+ 百分比——先让布局天然弹性，断点只处理「结构重组」
- **资源适配**：限定词目录按设备/分辨率给不同资源；文字用 fp 跟随系统字号

**加分点**：能讲「断点粒度选窗口而非设备」（自由窗口/PC 平铺窗口）这一官方原则，以及 Navigation 分栏与栅格断点的协同（导航形态随断点切换）——一多的工程方法论。"""),
'harmony-035': ('像素单位 vp/fp', """**一句话**：vp 是密度无关像素（按屏幕 DPI 缩放，同 vp 不同设备物理尺寸一致，类似 dp）；fp 是字体像素（基于 vp 再乘系统字号缩放，跟随用户无障碍设置）——不用 px 是为了跨密度一致体验与无障碍缩放。

- **vp**：3.3vp ≈ 1mm 的视觉基准；系统按 dpi 换算物理像素——写布局一律 vp（或百分比），保证不同 PPI 设备观感一致
- **fp**：fontPoint = vp × 字体缩放系数——系统设置里调大字号，fp 单位的文本自动放大；文字/文本相关尺寸用 fp
- **px 的角色**：只在需要物理像素精确对齐（1px 细线、像素级对齐）时经 px2vp 换算；业务布局禁用裸 px
- **设计稿转换**：设计稿 px → vp 的换算工具/公式（按设计基准密度），DevEco 有转换辅助
- **无障碍关联**：fp 跟随「显示大小」设置，测试要覆盖最大字号下的布局（文本溢出换行）

**加分点**：能讲 fp 与系统字体缩放的联动机制及其对布局的连锁影响（固定高度容器 + fp 文字会溢出——用最小高度/弹性），体现无障碍与适配的联动意识。"""),
'harmony-036': ('应用签名', """**一句话**：HarmonyOS 所有 HAP 必须签名才能安装运行——调试用 DevEco 自动生成的调试证书 + 调试 Profile（绑定设备 UDID），发布用发布证书 + 发布 Profile（上架市场重签），保证来源可信与包完整性。

- **证书**：调试证书（AGC 平台签发、有效期短、绑定调试设备列表）与发布证书（上架用）；私钥 + CSR 生成，证书即身份背书
- **Profile（描述文件）**：绑定「证书 + bundleName + 设备列表（调试）+ 权限（受限权限的授权）」——安装时系统校验签名链与 profile 有效性
- **调试流程**：DevEco 登录账号自动签名（Automatically generate）——首次真机运行自动申请证书与 Profile、注册设备 UDID；手动模式用于 CI/受限权限
- **发布流程**：AGC 申请发布证书 + 发布 Profile → DevEco 签名出包 → 上架应用市场（市场侧会重签）
- **受限权限**：部分权限（如 restricted）需在 Profile 中申请授权（ACL）——Profile 不只是设备清单也是权限载体

**加分点**：能讲 ACL 受限权限与 Profile 的关系（默认 open 权限人人可申请，restricted 需要场景证明与 profile 授权），以及 CI 中手动签名的文件组成（p12 + cer + p7b）——发版工程化经验。"""),
'harmony-037': ('DevEco Studio', """**一句话**：DevEco Studio（基于 IntelliJ）是官方 IDE——工程模板、ArkUI 实时预览、本地/远程模拟器、HiLog 调试、签名打包一体；工程结构为 Project → 多 Module（entry/feature/HAR/HSP），依赖经 ohpm 管理。

- **IDE 能力**：ArkTS 语法检查（含 ArkTS 约束 lint）、Previewer 实时预览（组件级）、Inspector 查看布局、模拟器（本地镜像/远程真机）、DevTools（ArkWeb/性能）
- **工程结构**：AppScope（应用级配置 app.json5）+ 各模块（entry/feature 的 module.json5、HAR/HSP 库模块）——模块化边界清晰
- **包管理**：ohpm（OpenHarmony Package Manager）管三方依赖（oh-package.json5）；hvigor 构建系统（TS 编写构建脚本）
- **调试**：断点、HiLog 过滤、ArkUI 布局检查（Inspector）、ArkUI 状态_dump（StateTool 查看状态树）
- **多设备**：一键切换 deviceTypes 目标、远程真机（云真机）测试多形态

**加分点**：能讲 hvigor 与 Gradle 的定位类比、ohpm 与 npm 的关系，以及 Previewer 的状态热更新能力对开发效率的提升——工具链的熟练度。"""),
'harmony-038': ('ArkUI-X', """**一句话**：ArkUI-X 把 ArkUI 桥接到 Android 与 iOS——同一套 ArkTS UI 代码编译为各平台可运行的包，UI 与部分能力跨端复用；平台差异能力通过插件/桥接补齐，实现「一套代码，OpenHarmony + 安卓 + iOS」。

- **架构**：ArkUI 渲染与状态框架被移植到 Android/iOS（自带渲染栈或桥接平台渲染）；ArkTS 运行时跨平台——应用逻辑（非系统能力）天然可复用
- **复用边界**：UI 与纯逻辑全复用；系统能力（推送、支付、存储）分平台差异—— ArkUI-X 提供桥接层（platform channel 类似 Flutter）或用三方插件
- **工程**：ArkUI-X 项目结构含跨平台目录（android/ios 桥接工程）；DevEco 支持跨平台构建输出 APK/IPA
- **定位**：对已有 HarmonyOS 应用想低成本扩 Android/iOS 的团队；不是 Flutter/React Native 的完全替代（生态与能力面仍在成长）
- **约束**：性能与一致性依赖 ArkUI-X 版本成熟度；平台专属 UI（如 iOS 风格控件）需自行适配

**加分点**：能对比 ArkUI-X 与 Flutter/RN 的架构差异（ArkTS 运行时跨端 vs Dart/JS 引擎），并讲清系统能力桥接的模式（channel + 插件注册）——跨平台技术选型的判断力。"""),
'harmony-039': ('国际化', """**一句话**：HarmonyOS 国际化——文案放 resources/base/element/string.json（默认）+ 各语言限定词目录（zh_CN/en_US），系统按当前语言自动匹配；配合 intl 库做日期/数字/复数本地化。

- **资源组织**：base/element/string.json 默认文案 → resources/zh_CN/element/string.json 覆盖中文、en_US 覆盖英文——代码统一 $r('app.string.xxx')，运行时按系统语言命中
- **动态切语言**：应用内切换语言（不跟随系统）用 I18n/System.setAppLanguage 或重启生效（按 API 版本），文案需手动刷新
- **格式化**：intl.DateTimeFormat/NumberFormat 处理日期数字地区格式；PluralFormat 处理复数规则（俄语/阿拉伯语多复数形）
- **RTL**：阿拉伯语等 RTL 语言——布局方向镜像（direction 属性/组件自动支持）、图标方向语义检查
- **避免硬编码**：任何 UI 字符串进资源文件；拼接句式用占位符格式化（不同语序），不要字符串拼接

**加分点**：能讲「占位符 + 格式化」替代字符串拼接对语序差异的必要性（中文和英文语序不同拼不出来），以及 RTL 镜像下图标语义（播放键不镜像、返回键镜像）——国际化落地细节。"""),
'harmony-040': ('Want', """**一句话**：Want 是 HarmonyOS 的「意图对象」——描述拉起目标（bundleName/abilityName/moduleName）并携带 parameters 数据；显式 Want 指名道姓，隐式 Want 靠 skills 匹配（DeepLink/跳系统能力）。

- **显式 Want**：`{bundleName, abilityName, moduleName, parameters}`——应用内精确跳转；parameters 传可序列化数据（目标端 onCreate/onNewWant 解析）
- **隐式 Want**：只给 action/entities/uri/type——系统按各应用 skills 声明匹配（如打开网页、拨号、分享）；DeepLink（scheme://host/path）与 App Linking（域名校验防劫持）都靠它
- **onNewWant**：singleton 模式的 Ability 再次被拉起时走 onNewWant（不重建）——处理二次进入的路由参数
- **传参约束**：parameters 需可序列化（基础类型/字符串数组等）；大数据落盘传引用/ID
- **与 router 关系**：Want 是 Ability 级跳转；router/Navigation 是页面级——跨应用必须 Want，应用内页面用 Navigation

**加分点**：能讲 DeepLink 与 App Linking 的安全差异（后者经域名 https 校验防恶意抢注 scheme），以及 singleton 下 onNewWant 与冷启动 onCreate 的参数区分——拉起体系的完整链路。"""),
'harmony-041': ('后台任务', """**一句话**：HarmonyOS 为省电对后台严格管控——短时任务（申请几十秒宽限收尾）、长时任务（continuous task 挂后台模式：音播/导航/下载等，需常驻通知）、延迟任务（WorkScheduler 按条件调度）、transient 之外还有代理提醒/后台脉冲——按「时长 × 场景」选型。

- **短时任务**：backgroundTaskManager.requestSuspendDelay——约 3 分钟内（低电量更短）完成保存/上报；必须及时 exit，超时强杀
- **长时任务**：startContinuousTask 声明类型（AUDIO_PLAYBACK/LOCATION/BLUETOOTH/DOWNLOAD 等）+ 常驻通知栏告知用户——匹配已声明后台模式才放行
- **延迟任务**：WorkScheduler（workScheduler.startWork）按网络/充电/存储条件延迟执行——由系统调度唤醒（限制执行时长），适合同步、备份类
- **约束心态**：没有「万能后台」——所有后台执行都要声明用途、受系统审核与节流；滥用影响审核
- **对照**：iOS Background Modes/Task 的思路同源——系统托管调度、应用声明意图

**加分点**：能讲长时任务「类型与实际行为不符会被系统回收」的校验逻辑（如 AUDIO_PLAYBACK 必须真的在播放），以及 WorkScheduler 与长时任务的选型分界（条件触发 vs 持续执行）——后台策略的准确理解。"""),
'harmony-042': ('线程模型与并发安全', """**一句话**：ArkTS 采用 Actor 式并发——每个线程独立对象堆，禁止跨线程共享可变对象，通信只能靠序列化消息（postMessage/TaskPool 参数）——从语言层面消除数据竞争，代价是共享大状态要走序列化。

- **模型**：类 Dart/JS 的 isolate/thread 隔离——线程间不共享堆内存；跨线程传递的数据被序列化拷贝（Sendable 约束的例外：共享只读对象）
- **为什么禁止共享**：共享可变状态 + 多线程 = 数据竞争（锁负担与崩溃）；Actor 模型把同步问题变成消息时序问题——安全但需设计消息协议
- **Sendable**：标记可安全跨线程的类型（@Sendable 函数、Sendable 类）；共享冻结对象（@Sendable readonly）可避免序列化开销
- **影响**：大数据跨线程传参会有序列化成本——传 ID/句柄而非大对象；共享缓存用共享只读或主线程收敛
- **与 UI 线程关系**：所有 UI 操作在主线程——后台结果经消息/回调回主线程更新状态

**加分点**：能讲 Sendable 共享只读对象如何绕过序列化（同一份数据跨线程可见），以及 Actor 模型与「锁模型」的取舍对比（无竞争 vs 偶发共享的便利性）——并发设计的底层权衡。"""),
'harmony-043': ('UI 渲染管线与性能', """**一句话**：ArkUI 渲染管线：状态变化 → 标记脏组件 → 重执行 build 生成新描述 → Diff → 提交渲染服务（RS）合成上屏——优化围绕「缩小脏区、减轻 build、减少布局层级、避免主线程长任务」展开。

- **缩小更新范围**：状态拆细（小 @State 而非大对象）、组件拆小（build 重执行范围小）、@Reusable 复用列表项
- **build 轻量化**：build 内不做计算/IO/循环复杂逻辑——预计算放成员或 TaskPool；避免深层嵌套组件树（扁平化）
- **布局优化**：减少层级嵌套（Column 套 Row 套 Column）、用相对布局属性（position/alignRules）替代无效嵌套；绝对定位慎用（破坏自适应）
- **渲染提交**：动画优先 transform/opacity；长列表 LazyForEach + cachedCount；图片降采样（大图解码是隐形杀手）
- **工具**：DevEco 的 ArkUI Inspector（层级）、Profiler/帧率工具（掉帧定位）、HiTrace 打点分析管线阶段

**加分点**：能讲「RS 渲染服务」与 UI 后端分离的架构（应用侧只提交描述，合成在系统服务）对卡顿的分析意义（应用卡 vs RS 卡），以及状态最小化设计如何直接降低 build 频率——管线级的性能心智。"""),
'harmony-044': ('双向绑定', """**一句话**：ArkUI 输入框与状态双向绑定——@State 变量传给 TextInput 的 text 参数，onChange 回调回写状态；双向语义由「状态 → UI 渲染 + UI 事件 → 状态回写」两段组成，框架不提供魔法。

- **标准写法**：`@State text: string` + `TextInput({text: this.text}).onChange(v => this.text = v)`——外部改状态刷新输入框，输入改状态同步依赖
- **$$ 双向语法**：部分组件属性支持 $$ 内置双向绑定（如 TextInput({text: $$this.text})——系统组件级的快捷通道，框架自动回写）
- **与单向的取舍**：受控模式（状态是唯一来源）便于校验/格式化/外部重置；非受控（只读 onChange 不回写）适合一次性取值
- **联动场景**：输入实时校验（onChange 里 setState 错误态）、搜索防抖（onChange 节流后更新查询状态）、表单聚合（多输入收敛到一个 @State 对象——注意嵌套对象观察）
- **坑**：@State 嵌套对象属性变化的观察限制（用 @Observed）；onChange 与外部赋值互相触发的死循环（值未变不触发，天然防护但要小心格式化回写）

**加分点**：能讲格式化回写的循环风险（输入 1.5 → 格式化 1.50 回写 → 光标问题）与解决方案（比较后跳过/维护内部缓冲）——表单工程的实战坑。"""),
'harmony-045': ('弹窗', """**一句话**：ArkUI 弹窗分系统弹窗（AlertDialog 确认框、ActionSheet 操作表、PromptAction 的 Toast/Dialog）与自定义弹窗（@CustomDialog 组件、bindSheet/bindContentCover 半模态/全屏模态）——自定义内容用后两者最灵活。

- **系统弹窗**：AlertDialog.show（标题/内容/按钮组）、ActionSheet（底部选项列表）；promptAction.showToast（轻提示）——快捷但定制有限
- **@CustomDialog**：自定义弹窗组件（@CustomDialog struct + CustomDialogController 控制开关）——任意 ArkUI 内容、可传参与回调；controller.open/close
- **bindSheet**：半模态弹层（底部抽屉，多档高度 detents）——移动端交互主流；bindContentCover 全屏模态（自定义过渡）
- **选型**：简单确认 → AlertDialog；轻提示 → Toast；表单/列表选择 → bindSheet；全屏流程（登录、编辑）→ bindContentCover 或独立页面
- **注意**：弹窗内组件生命周期与父页面独立管理（onWillDismiss 拦截关闭）；返回手势/按键的关闭行为要确认（系统默认处理 + 自定义拦截）

**加分点**：能讲 @CustomDialog 的 controller 机制与数据传递坑（弹窗打开后更新内容的状态观察），以及 bindSheet 的多档高度与嵌套滚动配置——弹窗体系的工程选择。"""),
'harmony-046': ('资源限定词', """**一句话**：resources 下用限定词子目录让同一应用按环境取资源——语言（zh_CN/en_US）、暗色（dark）、设备类型（phone/tablet）、分辨率（sdpi~xldpi）、屏幕形态——系统按当前环境自动匹配最优，base 为兜底。

- **目录命名**：`resources/<限定词组合>/element|media|profile`——如 zh_CN（中文）、dark（暗色图）、xldpi（高分辨率图）；可组合（zh_CN-dark）
- **匹配规则**：系统收集当前环境（语言/色模式/设备/密度），在候选目录中按限定词优先级选最优；无命中回落 base——base 必须存在且完整
- **典型用法**：暗色模式下色值与图片切换（dark 目录放深色资源，代码引用不变）；多语言文案；不同设备形态的图（tablet 用大图）
- **运行时**：环境变化（切暗色/换语言）自动重载资源——UI 用 $r 引用即自动更新，无需手动刷新
- **纪律**：资源名全局唯一且语义化；同资源多环境版本要同步维护（漏一份回落 base 造成不一致）

**加分点**：能讲限定词匹配的优先级细节（更具体的组合优先）与「base 兜底」的完整性检查（CI 校验各限定词目录资源一致性）——资源工程的质量意识。"""),
'harmony-047': ('卡片（Form）能力', """**一句话**：HarmonyOS 桌面卡片由 FormExtensionAbility 提供数据（onAddForm 返回 FormBindingData）+ 卡片页面（ArkUI 声明式）展示，支持定时/主动/按需刷新与点击跳转——轻量信息直达，无需打开应用。

- **结构**：卡片配置（module.json5 的 extensionAbilities 声明 form 类型 + form_config.json 定义卡片名/尺寸/刷新策略）+ 卡片 UI（ArkUS 页面）+ FormExtensionAbility（数据供给）
- **生命周期**：onAddForm（创建返回初始数据）、onUpdateForm（刷新数据）、onRemoveForm、onFormEvent（卡片交互事件）
- **刷新方式**：定时刷新（scheduledUpdateTime/updateDuration）、按需刷新（formProvider.updateForm 主动推）、代理刷新（系统代理定时拉数据，应用不必常驻）
- **交互**：postCardAction 跳转应用指定页面（router/message/call 三种动作——call 可拉起后台能力执行）
- **形态**：2x2/2x4/2x6 等规格；卡片 UI 能力受限（ ArkUI 子集，静态展示 + 简单交互）

**加分点**：能讲 call 动作（卡片直接拉起后台执行而不打开 UI）的权限与场景，以及代理刷新对功耗的优化意义（系统统一批量刷新）——卡片体系的工程深度。"""),
'harmony-048': ('HiLog', """**一句话**：HarmonyOS 用 @ohos.hilog 打日志——hilog.info/debug/error（domain/tag/格式化字符串），DevEco 的 Log 窗口与 hdc shell hilog 命令查看；配合 HiTrace/HiAppEvent 做链路与事件埋点。

- **用法**：`hilog.info(0x0000, 'TAG', 'msg: %{public}s', value)`——domain（域）+ tag（标签）双过滤；格式化占位符 %{public}（明文）/ %{private}（脱敏，默认）——敏感信息自动脱敏是特色
- **级别**：debug/info/warn/error/fatal；debug 默认不落盘（需开调试开关）
- **查看**：DevEco Log 面板按 domain/tag/级别过滤；hdc shell hilog -T TAG 实时输出；落盘历史用 hilog -x
- **配套**：HiTrace 打点做跨模块/异步链路追踪（beginTrace/finishTrace 分析耗时）；HiAppEvent 记录崩溃/卡顿等应用事件供分析
- **纪律**：tag 规范统一（模块名）、线上关闭 debug、敏感数据 private 或不打印

**加分点**：能讲 %{private} 脱敏机制对隐私合规的价值与调试时的取舍（临时 public 但不落敏感值），以及 HiTrace 在异步链路耗时分析中的用法——可观测性体系。"""),
'harmony-049': ('包大小与应用优化', """**一句话**：HarmonyOS 包体积优化——拆多 HAP 让 feature 按需分发、公共代码/资源进 HSP 只存一份、资源裁剪（限定词只留必要、图片压缩/WebP）、代码混淆与无用依赖清理，多维压缩首包。

- **模块拆分**：低频功能放 feature HAP（按需下载）；共享库进 HSP（多 HAP 一份）——HAR 会复制进每个使用方，大库慎用 HAR
- **资源瘦身**：图片压缩/WebP 替代 PNG、按密度裁剪（限定词目录只留目标设备密度）、删除未引用资源（工具扫描）、大文件走云端/按需下载
- **代码**：release 开混淆（arkOptions 混淆配置）；清理无用依赖（oh-package）；so 库只留目标 ABI
- **度量**：DevEco 包分析工具（Build Analyzer/包大小报告）——先看构成再砍，避免盲裁
- **底线**：免安装/卡片场景对包大小有硬限制；首包大小直接影响转化与审核

**加分点**：能讲 HAR vs HSP 对包体积的影响（静态复制 vs 动态共享）如何指导库的归属决策，以及按需分发的设备过滤（deviceTypes）对实际分发体积的作用——包体工程的量化思维。"""),
'harmony-050': ('装饰器总览', """**一句话**：ArkUI 装饰器分三层——组件级（@Component/@Entry/@CustomDialog/@Reusable）、状态级（@State/@Prop/@Link/@Provide/@Consume/@Observed/@ObjectLink/@Watch）、工具级（@Builder/@Styles/@Extend/@Track）——记住「组件怎么建、状态怎么流、结构怎么复用」三条线就清晰了。

- **组件级**：@Component（自定义组件）、@Entry（页面入口）、@CustomDialog（弹窗）、@Reusable（复用池）
- **状态级**：组件内 @State；父子 @Prop（单向）/@Link（双向）；跨层 @Provide/@Consume；嵌套对象 @Observed + @ObjectLink；全局 AppStorage（@StorageLink/@StorageProp）与 LocalStorage；变化监听 @Watch
- **结构复用**：@Builder（UI 片段函数）、@Styles（样式集合）、@Extend（扩展原生组件样式）
- **性能辅助**：@Track（精确观察类属性、缩小刷新范围）
- **记忆框架**：按「作用域（内/父子/跨层/全局）+ 方向（单向/双向）」给状态装饰器定位——这是面试与实战的核心坐标系

**加分点**：能给出一棵「状态装饰器决策树」（先问作用域、再问方向、再问对象深度），并提 @Track 对大对象刷新性能的优化机制——体系化而非罗列。"""),
'harmony-051': ('Watch 装饰器', """**一句话**：@Watch('callback') 修饰状态变量——变量被赋值时自动调用回调，用于「状态变化的派生动作」（联动更新、持久化、打点）；与在事件里手动更新的区别是把响应逻辑集中声明、不遗漏赋值路径。

- **用法**：`@State @Watch('onCountChange') count: number = 0`——任何路径的赋值（用户事件、异步回写、其他组件改动 @Link）都触发 onCountChange
- **价值**：状态可能被多条路径修改（双向绑定、外部回调）——@Watch 保证「变了就响应」，避免每条路径都手动补逻辑
- **典型场景**：输入变化联动校验、选中项变化同步持久化、@StorageLink 全局状态变化的组件响应
- **细节**：回调不带新值参数（自己读变量）；对象第一层属性赋值才触发（嵌套需 @Observed）；回调内再改本变量要防死循环（条件守卫）
- **对比副作用模型**：SwiftUI onChange / React useEffect 的同位概念——声明式框架通用的「响应状态变化」机制

**加分点**：能讲 @Watch 与 @Observed 组合监听嵌套属性的写法，以及「回调里同步改其他状态引发链式刷新」的性能控制（合并/延迟）——状态联动的工程克制。"""),
'harmony-052': ('滑动返回', """**一句话**：HarmonyOS 页面返回由系统手势（左缘右滑）与导航栏返回键触发，页面栈（Navigation/Ability 栈）统一管理；自定义返回逻辑用 Navigation 的 popResult/拦截回调或 onPageBackPress（router 页面）实现「先关弹窗再退页」。

- **系统行为**：左缘右滑触发返回栈 pop——默认直接退页；Navigation 场景 NavPathStack.pop、router 场景 router.back
- **拦截**：@Entry 页面 onPageBackPress 返回 true 表示「我处理了」（关弹窗/确认框），false 走默认返回；Navigation 用 NavDestination 的 onWillDisappear/栈管理拦截
- **返回传值**：router.back({url, params}) 可带结果回上一页；Navigation 经 pop 时传 result，上一页在回调/状态中接收
- **体验细节**：返回手势的预览动画系统默认；全屏游戏/绘制场景可关闭手势（窗口 flags）但需谨慎（用户预期）
- **弹窗与返回**：bindSheet/@CustomDialog 默认响应返回关闭——onWillDismiss 可拦截做确认

**加分点**：能讲「返回链」的完整判定顺序（弹窗 → 页面拦截 → 默认 pop），以及返回传值与共享状态两种方案的选型（临时结果 vs 持久状态）——导航栈的行为细节。"""),
'harmony-053': ('AbilityStage', """**一句话**：AbilityStage 是模块级（HAP）的运行时容器——在该模块任意 UIAbility 实例创建前初始化（onCreate），持有模块级 context，用于模块级初始化、资源加载与语言/配置变化回调——是「应用级（Ability）/页面级」之外的中间层。

- **时机**：模块首次被使用（任一 Ability 创建）时创建——onCreate 做模块级一次性初始化（SDK 注册、全局服务装配）
- **配置**：module.json5 的 srcEntry 声明 AbilityStage 路径
- **回调**：onCreate（初始化）、onMemoryLevel（系统内存分级通知——清理缓存）、onConfigurationUpdate（语言/色模式/分辨率变化——运行时自适应）
- **context**：模块级 Context——资源管理、启动能力、目录访问；比 Ability context 生命周期长（跟随模块）
- **层次**：AbilityStage（模块）< Application 级初始化（可在 AbilityStage/入口 Ability）< UIAbility（能力）< 页面组件

**加分点**：能讲 onConfigurationUpdate 里「运行中切语言/暗色」的处理策略（资源自动刷新 vs 需要手动重建的状态），以及 onMemoryLevel 分级清理的缓存设计——应用级生命周期的工程化。"""),
'harmony-054': ('一次开发多端部署', """**一句话**：「一次开发，多端部署」靠四层支撑——声明式 ArkUI 自动适配、响应式布局体系（断点/栅格/媒体查询）、能力差异抽象（系统按设备提供一致 API + 可用性判断）、资源与交互的形态适配——一套工程产出多形态设备体验。

- **UI 层**：ArkUI 声明式组件自动适配各设备渲染；栅格断点（GridRow/GridCol）+ Navigation 分栏 + 媒体查询处理布局重组（大屏分栏、小屏推栈）
- **能力层**：系统 API 屏蔽设备差异；个别能力差异用 canIUse/@DeviceCapability 判断可用性——渐进增强而非硬依赖
- **资源层**：限定词目录按设备/分辨率/语言出资源；vp/fp 保证尺度一致
- **工程层**：多 HAP 按设备分发（deviceTypes 过滤）；一套代码库 + 形态差异化配置
- **体验层**：交互惯例适配（鼠标悬停/键盘焦点在 PC 平板、触控在手机）——输入方式差异要显式处理
- **效果**：同一 bundle 在 phone/tablet/PC(2in1)/车机/穿戴呈现合适形态——设备能力不同体验等价

**加分点**：能讲「断点以窗口为准而非设备」这一关键原则（自由窗口/分屏下同一设备也会跨断点），并给出「布局自适应 → 导航形态切换 → 交互增强」的分层适配清单——一多方法论的系统掌握。"""),
}
