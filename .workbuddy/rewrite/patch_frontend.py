# -*- coding: utf-8 -*-
PATCH = {
'frontend-001': ('闭包', """**一句话**：闭包是函数与其定义时词法环境的组合——内部函数即使在外层函数返回后，仍能访问外层的变量。

- **本质**：JS 的作用域链在函数创建时就确定了；内层函数持有对外层变量的引用，只要闭包活着，这些变量就不会被回收
- **典型用途**：模块模式/私有变量（IIFE 保护）、函数柯里化、防抖节流（闭包持有 timer）、缓存与记忆化、回调中保持上下文
- **内存问题**：闭包会延长变量生命周期，若意外持有大对象或 DOM 节点（如事件监听器里引用了已移除的元素），会造成内存泄漏；不用时及时置 null 或解绑监听
- **经典陷阱**：for 循环里用 var 声明循环变量，所有闭包共享同一个变量（输出 5 个 5）；改用 let 形成块级作用域即可解决

**加分点**：面试官追问「闭包一定内存泄漏吗」——答案是只有当闭包被长期持有且引用了不再需要的对象时才是泄漏；V8 会做逃逸分析，未被引用的变量会被优化掉。"""),
'frontend-002': ('事件循环', """**一句话**：JS 单线程靠事件循环调度——每轮先执行同步代码，再清空全部微任务，然后取一个宏任务执行，如此往复。

- **微任务**：Promise.then/catch/finally、queueMicrotask、MutationObserver——当前宏任务结束后立刻全部清空
- **宏任务**：setTimeout/setInterval、I/O、UI 渲染、事件回调——每轮只取一个，取完后先清微任务
- **执行顺序**：同步代码 → 微任务队列清空 → 一个宏任务 → 微任务清空 → …；所以 `setTimeout(fn,0)` 排在 `Promise.then` 之后
- **要点**：await 后面的代码等价于 .then 回调，属于微任务；浏览器事件循环还穿插渲染时机（宏任务之间可能 requestAnimationFrame → 样式计算 → 绘制）

**加分点**：能写出一个混合 setTimeout/Promise/await 的代码片段并准确报出输出顺序，基本稳过；再提 Node 的 libuv 分阶段（timers/poll/check）是锦上添花。"""),
'frontend-003': ('var、let、const', """**一句话**：var 是函数作用域、有变量提升、可重复声明；let/const 是块级作用域、有暂时性死区、不可重复声明。

- **提升差异**：var 声明提升并初始化为 undefined（声明前访问不报错）；let/const 也提升但不初始化，声明前访问抛 ReferenceError（暂时性死区 TDZ）
- **const**：声明时必须初始化，绑定不可重新赋值；但对象内容仍可修改（const 锁的是引用不是值）——需要冻结用 Object.freeze
- **实践**：默认用 const，需要重新赋值用 let，不再用 var（var 的提升和函数作用域容易埋坑）
- **经典题**：循环计数用 let 而非 var，避免闭包共享变量的问题

**加分点**：能讲清「let/const 其实也提升，只是不初始化」这一点，说明对规范理解到位；顺带提全局下 var 会挂到 window，let/const 不会。"""),
'frontend-004': ('this', """**一句话**：this 由调用方式决定，优先级：new 绑定 > 显式绑定（call/apply/bind）> 隐式绑定（谁调用指向谁）> 默认绑定（严格模式 undefined，否则 window）。

- **隐式绑定**：`obj.fn()` 中 this 指向 obj；常见的隐式丢失——`const f = obj.fn; f()` 退化为默认绑定，回调传参同理
- **显式绑定**：call 逐个传参立即执行、apply 数组传参、bind 返回绑定后的新函数（可预设参数）
- **箭头函数**：没有自己的 this，沿用定义时外层作用域的 this，且 call/apply 无法改变；也没有 arguments、不能 new
- **new 绑定**：构造函数中 this 指向新建的实例

**加分点**：箭头函数修复了「回调里 this 丢失」，但在对象方法、原型方法、DOM 事件处理（需要 e.currentTarget）场景不能用箭头；bind 的 polyfill 与 new 的调用关系（bind 后的函数 new 时 this 指向新实例）是进阶考点。"""),
'frontend-005': ('原型', """**一句话**：每个对象都有 __proto__ 指向其构造函数的 prototype；访问属性时沿这条链逐层向上查找，直到 null，这就是原型链。

- **关系**：函数有 prototype（作为实例的父对象）；实例的 __proto__ === 构造函数.prototype；prototype 本身也是对象，继续有 __proto__，最终指向 Object.prototype → null
- **属性查找**：先查自身 → 沿原型链向上 → 找到返回，找不到返回 undefined；写入永远写自身（除非原型上有 setter）
- **instanceof 原理**：沿右侧构造函数的 prototype 链与左侧对象的原型链比对，能在原型链上找到该 prototype 即返回 true
- **继承实现**：ES6 class/extends 底层就是组合继承（原型链继承方法 + 借用构造函数继承属性）

**加分点**：能区分 constructor、prototype、__proto__ 三者关系，并说出 `Object.create(null)` 创建无原型对象（没有 hasOwnProperty，适合做干净字典）体现深度。"""),
'frontend-006': ('盒模型', """**一句话**：标准盒模型（content-box）的宽高只含内容区，IE 盒模型（border-box）的宽高包含 content + padding + border。

- **总宽计算**：content-box 下总宽 = width + padding×2 + border×2，写布局时容易撑破容器；border-box 下 width 就是盒子的最终宽度，padding 往内挤
- **实践**：全局 `*, *::before, *::after { box-sizing: border-box }` 是现代项目的标配，尺寸直觉更准
- **margin 不算在盒模型宽高内**，但它参与布局（外边距折叠等）
- **切换影响**：box-sizing 改变的是 width/height 的解释方式，不影响渲染性能，纯粹是布局心智模型的选择

**加分点**：能说出 display:table/flex 等下的默认行为差异、以及老项目引入 border-box 全局重置可能造成的回归问题，体现工程经验。"""),
'frontend-007': ('Flex', """**一句话**：Flex 是一维弹性布局——容器控制主轴/交叉轴的分配，项目用 flex 属性决定伸缩。

- **容器属性**：flex-direction（主轴方向）、justify-content（主轴对齐）、align-items（交叉轴对齐）、flex-wrap（换行）、gap（间距，现代方案替代 margin hack）
- **项目属性**：flex-grow（剩余空间分配）、flex-shrink（超出收缩）、flex-basis（基准尺寸）；`flex: 1` 等价于 1 1 0%，等分剩余空间
- **水平垂直居中**：父容器 `display:flex; justify-content:center; align-items:center` 两行搞定
- **常见坑**：flex-basis 与 width 的优先级（flex-basis 优先）；min-width:auto 导致 flex 子项内容撑破不收缩，需设 min-width:0

**加分点**：能解释 flex:1 与 flex:auto 的区别（basis 0% 按比例分、auto 按内容大小分），以及为什么长文本列表要用 min-width:0，是真用过的信号。"""),
'frontend-008': ('Grid', """**一句话**：Flex 管一维（一行或一列），Grid 管二维（行列同时规划）；页面骨架用 Grid，组件内部排列用 Flex。

- **Grid 优势**：grid-template-areas 命名区域、行列轨道定义、跨行跨列（span）、gap 天然支持；适合仪表盘、杂志式布局、卡片网格
- **Flex 优势**：内容驱动的自动伸缩、对齐控制细腻，适合导航栏、按钮组、列表项等一维排列
- **可混用**：外层 Grid 划分页面区域，区域内再套 Flex 排内容——这是最常见的组合
- **区别要点**：Grid 先定布局再放内容（布局驱动），Flex 由内容撑开（内容驱动）；Grid 子项可重叠，Flex 不行

**加分点**：提到 subgrid（子网格对齐父网格轨道）和 masonry（瀑布流）等演进方向，或用 grid-template-areas 画出响应式布局重排的例子。"""),
'frontend-009': ('BFC', """**一句话**：BFC（块级格式化上下文）是一块独立渲染区域，内部布局不影响外部；触发后能解决 margin 塌陷、浮动高度塌陷等问题。

- **触发条件**：根元素、float 非 none、position:absolute/fixed、display:inline-block/flex/grid/flow-root、overflow 非 visible（hidden/auto）
- **解决的问题①**：父元素高度塌陷——子元素浮动后父元素包不住，父元素触发 BFC（推荐 display:flow-root，语义就是「建立 BFC」且无副作用）即可包含浮动
- **解决的问题②**：相邻块级元素 margin 合并——把其中一个包进 BFC 容器即可阻断
- **解决的问题③**：文字环绕浮动元素——给文字块设 overflow:hidden 触发 BFC，形成不与浮动重叠的区域

**加分点**：知道 overflow:hidden 做「清除浮动」的副作用（裁剪溢出内容、无法用于下拉阴影场景），所以现代方案首选 display:flow-root。"""),
'frontend-010': ('选择器优先级', """**一句话**：浏览器按特异性（specificity）比较优先级——id 数 > 类/属性/伪类数 > 标签/伪元素数，逐级比较，高者胜出。

- **权重记法**：(a, b, c)：a=ID 选择器个数、b=类/属性选择器/伪类个数、c=标签/伪元素个数；如 `#nav .item a` 是 (1,1,1)
- **层级关系**：行内 style 的特异性高于一切选择器；`!important` 优先级最高（能覆盖行内），但也最应该避免——破坏级联、难以调试
- **同级平局**：后出现的规则覆盖先出现的；外部样式与内联样式按引入顺序
- **注意事项**：通配符 * 和组合符（>、+、~）不增加权重；继承的样式没有特异性，任何直接命中的规则都覆盖继承

**加分点**：能讲「为什么少用 !important」——权重战升级后只能用更多 !important 对抗；正确做法是降低选择器特异性（如 BEM 命名扁平化），让层叠自然工作。"""),
'frontend-011': ('重排（reflow）与重绘（repaint）', """**一句话**：重排（reflow）是几何变化引起布局重新计算（开销大），重绘（repaint）是仅外观变化重画像素；重排必然触发重绘，反之不然。

- **触发重排**：改几何属性（width/height/top/margin）、增删 DOM、读布局属性（offsetWidth、getBoundingClientRect）可能强制同步布局、窗口 resize
- **仅重绘**：改颜色（color/background-color）、visibility；**不重排不重绘**：transform、opacity（走合成器，最快）
- **优化手段**：动画用 transform/opacity；批量读写分离（避免读写交替导致多次强制重排）；用 class 一次性改样式而非逐条改 style；脱离文档流改完再放回
- **进阶**：will-change 提升合成层；虚拟列表减少长列表 DOM 数量

**加分点**：能说出浏览器有渲染队列做重排合并，但读布局属性会 flush 队列（强制同步布局），这是「布局抖动 layout thrashing」的根源——是性能优化的核心考点。"""),
'frontend-012': ('防抖（debounce）与节流（throttle）', """**一句话**：防抖是「停止触发 N 毫秒后才执行最后一次」，节流是「每 N 毫秒最多执行一次」——一个削尾，一个限频。

- **防抖 debounce**：每次触发都重置定时器，停止 N ms 后执行；适合搜索输入联想（等用户停手再请求）、表单实时校验、resize 结束后的重算
- **节流 throttle**：固定频率执行（时间戳或定时器实现）；适合 scroll/resize/touchmove 等高频事件、按钮防连点、拖拽跟随
- **实现要点**：闭包保存定时器；防抖可选立即执行（leading）选项；节流注意 trailing 保证最后一次触发也有响应
- **选型口诀**：只关心最终状态用防抖，关心过程频率用节流；搜索联想用防抖是因为要「停止输入」这个信号

**加分点**：能手写两者实现并说清区别；提到 Lodash 的 debounce 支持.leading/.trailing/maxWait 配置，或 React 场景下防抖要配合 useRef 保存定时器避免重渲染重置，是实战加分。"""),
'frontend-013': ('Promise', """**一句话**：Promise 代表一个异步操作的最终结果，状态只有 pending → fulfilled / pending → rejected，一旦变更不可逆；async/await 是它的语法糖。

- **三种状态**：pending（等待）、fulfilled（成功，触发 then）、rejected（失败，触发 catch）；状态凝固后不可再变，then 多次调用都会收到同一结果
- **async/await 优势**：以同步的写法表达异步，避免 then 链层层嵌套；try/catch 统一捕获错误；调试断点、条件逻辑、循环中的顺序异步都更自然
- **错误处理**：.then(onFulfilled, onRejected) 的第二参数不能捕获自己抛的错，链式处理推荐 .catch；await 的错误必须 try/catch 或外层 .catch，否则变成 unhandledrejection
- **静态方法**：Promise.all（全成才成，一败即败）、allSettled（全量结果）、race（首个定生死）、any（首个成功）

**加分点**：说清 await 并不阻塞主线程（挂起的是当前 async 函数，事件循环继续跑）；以及 Promise.all 里一个失败全部 reject 的坑与 allSettled 的补救。"""),
'frontend-014': ('ES Module', """**一句话**：CommonJS 运行时同步加载、导出值的拷贝；ES Module 编译期静态分析、异步加载、导出实时的绑定引用。

- **加载时机**：CJS 的 require 在运行时按需同步 require（Node 阻塞式）；ESM 的 import 在编译阶段解析依赖图，顶层 await 也不阻塞解析
- **导出语义**：CJS 的 module.exports 是值快照——导出后外部拿到的是副本（基本类型改了不影响）；ESM 导出的是「活的绑定」，模块内变量变化外部可见
- **静态性带来的能力**：编译期可做 Tree-shaking（剔除未用代码）、循环引用更可控、import() 动态加载返回 Promise
- **环境差异**：CJS 是 Node 事实标准（this 指向 module），ESM 是语言标准（浏览器原生支持，this 为 undefined）

**加分点**：能解释 Tree-shaking 只对 ESM 有效的原因（静态结构可在编译期确定依赖），以及为什么动态路径 require 无法静态分析——这直接关联打包优化。"""),
'frontend-015': ('跨域', """**一句话**：同源策略限制不同源（协议+域名+端口任一不同）的脚本读取对方资源，防 CSRF/数据窃取；CORS 是服务端用响应头显式放行跨域的标准机制。

- **简单请求**：GET/POST/HEAD 且无自定义头、Content-Type 有限制，直接发送，服务端返回 Access-Control-Allow-Origin 放行
- **非简单请求**：先发 OPTIONS 预检（Preflight），询问是否允许该方法/头；服务端须响应 Allow-Methods/Allow-Headers/Max-Age，通过后才发真实请求
- **带凭据**：跨域携带 cookie 需前端 withCredentials=true，且服务端 Allow-Origin 不能是 *，必须回显具体源 + Allow-Credentials:true
- **其他方案**：开发环境用 devServer 代理（proxy 转发同源）、Nginx 反向代理、JSONP（仅 GET，历史方案）

**加分点**：能说清「跨域是浏览器行为，服务端互调不受限」这个本质；预检请求影响性能，可用 Max-Age 缓存预检结果优化。"""),
'frontend-016': ('XSS', """**一句话**：XSS 是把恶意脚本注入页面执行（攻击代码在受害者浏览器跑），CSRF 是借用用户已登录身份伪造请求（攻击者不发代码，借刀杀人）——防御思路完全不同。

- **XSS 分类**：存储型（入库后人人中招）、反射型（URL 参数带回）、DOM 型（前端 JS 直接插入不可信内容）；防御：输出编码/转义、CSP 白名单、HttpOnly cookie 让脚本读不到凭据、避免 innerHTML 拼接
- **CSRF 原理**：用户在 A 站登录，访问恶意 B 站时 B 偷偷向 A 发请求，浏览器自动带 cookie；防御：SameSite=Lax/Strict cookie、CSRF token（请求须带服务端下发的随机 token）、校验 Origin/Referer
- **共同底线**：不要信任何用户输入；敏感操作二次确认
- **记忆口诀**：XSS 防「执行」（转义+CSP），CSRF 防「冒用」（token+SameSite）

**加分点**：能举一个具体的存储型 XSS 案例（评论区插 <script>）并给出完整防御链条，说明安全不是单点而是纵深防御。"""),
'frontend-017': ('本地存储', """**一句话**：cookie 约 4KB 且随每个请求自动携带（适合鉴权），localStorage 5MB 持久化（适合偏好设置），sessionStorage 会话级，IndexedDB 大容量结构化存储（适合离线数据）。

- **cookie**：4KB 上限、每次 HTTP 请求自动附带（浪费带宽）、可设过期时间/域/路径/HttpOnly/Secure/SameSite；现代用途收窄为服务端会话标识
- **localStorage**：约 5MB、持久保存、同源共享、纯字符串 KV 同步 API；适合主题、语言、未提交草稿；注意同步阻塞与 XSS 可读
- **sessionStorage**：同 localStorage 但生命周期为当前标签页会话，关闭即清；适合一次性流程状态（多步表单）
- **IndexedDB**：异步事务型、容量大（可达数百 MB）、支持索引与二进制；适合离线缓存、大文件 Blob、PWA 数据层

**加分点**：能按「容量、生命周期、是否随请求发送、API 同步/异步」四个维度列表对比，并说出服务端渲染场景下 localStorage 不能用于首屏数据（无请求上下文）。"""),
'frontend-018': ('虚拟 DOM', """**一句话**：虚拟 DOM 用 JS 对象描述页面结构，状态变化后先在内存里 Diff 出最小变更，再批量更新真实 DOM——用可预期的计算换取昂贵的直接 DOM 操作。

- **解决的问题**：直接操作真实 DOM 开销大且容易产生碎片化更新；VDOM 提供声明式编程模型（state → render），把「怎么更新」交给框架
- **Diff 策略**：同层比较（不跨层移动）；不同类型节点直接销毁重建子树；同类型靠 key 标识复用与移动（React 对子列表做带 key 的最小编辑距离优化）
- **key 的意义**：稳定唯一的 key 让 Diff 识别节点身份，避免状态错位；用数组下标做 key 在插入/删除/排序时会出错
- **再进一步**：VDOM 不是零成本，所以有 Svelte（编译时跳过 VDOM）、Solid、Vue 的编译时优化（静态提升、patch flags）等演进

**加分点**：能说出「React Fiber 把同步 Diff 切成可中断的时间片」——调度层面的演进；以及 key 为什么不能用随机数（每次都重建）。"""),
'frontend-019': ('受控组件', """**一句话**：受控组件的值由 React state 驱动（value + onChange 成对出现），非受控组件把数据源交给 DOM，用 ref 取值。

- **受控**：`<input value={state} onChange={...}>`，数据流单向、即时校验/联动/条件渲染都好做；缺点是每个按键都触发重渲染，高频输入场景需节流
- **非受控**：`<input defaultValue>` + onSubmit 用 ref 读值；不重渲染、实现简单，适合一次性提交表单、第三方 DOM 库集成（如地图、编辑器）、file input（其值本就只读）
- **选型**：复杂表单（联动、校验、动态字段）用受控 + 表单库（React Hook Form 默认非受控性能更好，Formik 受控思路）；简单表单非受控足够
- **混合态**：受控组件把 value 设 undefined 会悄悄变非受控，React 会警告——初始化用 defaultValue，受控后不要改回 undefined

**加分点**：能解释 React Hook Form 为什么选择非受控（uncontrolled + ref 注册，输入不触发 React 重渲染）来说明两者在真实工程里的取舍。"""),
'frontend-020': ('useEffect', """**一句话**：useEffect 处理渲染后的副作用：无依赖数组每次渲染后执行，空数组只在挂载/卸载时执行一次，有依赖则变化时重跑；返回的清理函数在重跑前和卸载时调用。

- **三种形态**：`useEffect(fn)` 每次渲染后跑；`useEffect(fn, [])` 仅挂载后跑一次（卸载时跑清理）；`useEffect(fn, [a, b])` 依赖变化才跑
- **清理函数**：取消订阅、clearTimeout/clearInterval、removeEventListener、中断请求——防止内存泄漏和旧回调篡改新状态
- **常见坑**：依赖里漏写变量导致闭包读到旧值（陈旧闭包）；把对象/数组/函数直接放依赖（每次渲染引用都变，无限重跑）——用 useMemo/useCallback 稳定引用
- **替代思考**：能用渲染期计算（直接算）就别用 effect；事件驱动的跨组件逻辑考虑抽自定义 Hook

**加分点**：能说出 useEffect 与 useLayoutEffect 的时机差异（前者异步不阻塞绘制，后者在浏览器绘制前同步执行，适合测量 DOM），以及 React 18 严格模式故意双执行 effect 来暴露副作用不干净的问题。"""),
'frontend-021': ('useMemo', """**一句话**：useMemo 缓存计算结果，useCallback 缓存函数引用——都是渲染间的缓存优化，不是默认必加的保险。

- **useMemo**：依赖不变时复用上次计算值；适合昂贵计算、生成大对象/数组、稳定依赖数组里对象或数组的引用
- **useCallback**：等价于 `useMemo(() => fn, deps)`；适合传给被 memo 包裹的子组件的回调、作为其他 Hook 的依赖项
- **不要滥用**：每次缓存本身有成本（保存依赖、比较、内存）；简单计算 + memo 包裹反而更慢；只在确认有性能问题（profile 过）或语义需要稳定引用时用
- **正确心智**：先让渲染变便宜（组件拆小、状态下放），再谈 memo；memo 只挡住 props 浅比较相同的重渲染

**加分点**：能说出两者与 React.memo 的配合关系（memo 的子组件必须收到稳定 props 才有效，所以父组件的函数 props 要 useCallback），以及 useMemo 不能保证语义上的「记住」（React 可能丢弃缓存），不能替代模块级缓存。"""),
'frontend-022': ('合成事件', """**一句话**：React 合成事件是对原生浏览器事件的跨浏览器封装，统一 API 与行为；事件并不绑定在元素本身，而是委托到根容器统一分发。

- **事件委托**：React 17 起所有事件统一挂到 root 容器（之前是 document），利用冒泡分发——监听器数量不随节点增长，性能稳定
- **跨浏览器**：合成事件抹平各浏览器差异（preventDefault、stopPropagation 语义统一），无须自己写兼容代码
- **与原生事件关系**：e.nativeEvent 拿到原生事件对象；原生事件（如addEventListener 在 document 上）先于合成事件到达，需要时用 stopPropagation 注意层级
- **注意点**：React 17 起移除了事件池（不再需要 e.persist()）；合成事件里 e.target 是实际目标、e.currentTarget 是绑定 React 处理器的元素

**加分点**：能讲出 React 17 事件挂载点从 document 移到 root 的动机（多版本 React 共存、微前端场景事件隔离），属于深度细节。"""),
'frontend-023': ('Vue3 响应式', """**一句话**：Vue3 用 Proxy 代理整个对象，天然拦截属性的读/写/新增/删除/数组索引，弥补了 Vue2 defineProperty 的诸多硬伤。

- **Vue2 的局限**：defineProperty 只能劫持已存在的属性——新增/删除属性要靠 $set/$delete，数组下标和 length 变化监听不到（重写 7 个数组方法 hack），初始化需递归遍历整棵对象
- **Proxy 的能力**：13 种拦截器（get/set/has/deleteProperty 等）；惰性代理——访问到嵌套对象时才转深层 reactive，初始化开销小；数组、Map/Set 都能响应
- **代价**：Proxy 无法 polyfill 到 IE11（Vue3 放弃 IE）；嵌套对象返回的还是 Proxy，直接 === 原对象会不等
- **配套 API**：ref 处理基本类型（Proxy 拦不了原始值），effect 依赖收集 + track/trigger 的发布订阅

**加分点**：能解释「为什么 Vue2 需要 Vue.set 而 Vue3 不需要」——本质是劫持粒度从「属性」升级到「整个对象操作」；再提 reactive 解构丢响应式的坑，就是完整闭环。"""),
'frontend-024': ('ref 与 reactive', """**一句话**：ref 用 .value 包装任意类型（重点是基本类型）实现响应式，reactive 用 Proxy 代理对象/数组；reactive 直接解构会丢失响应式，要用 toRefs。

- **ref**：内部是 { value } 的 RefImpl，模板中自动解包（顶层）；赋新值整个替换，触发更新；适合基本类型、需要整体替换的对象、组合函数返回值
- **reactive**：Proxy 代理，属性级响应，用法接近原生对象；但直接赋值替换整个对象（如 list = 新数组）会断开代理，且解构/传参后丢失响应式
- **解构问题**：`const { name } = reactiveObj` 拿到的是当时的普通值；用 `toRefs(obj)` 把每个属性转成 ref 再解构可保持响应
- **最佳实践**：基本类型一律 ref；组合式函数统一返回 ref（调用方可以安全解构）；对象内部状态多且不整体替换时用 reactive

**加分点**：能说出 ref 内部对对象值会自动包一层 reactive、unref/toRef/toValue 的语义区分，说明对响应式系统 API 有体系化理解。"""),
'frontend-025': ('Vue 组件通信方式', """**一句话**：父子用 props 向下、emit 向上；跨层用 provide/inject；跨组件/全局用 Pinia（或模板 ref 直取实例）。

- **父子**：props 单向数据流（子组件不应直接改 prop，用 emit 通知父级改）；v-model 本质是 props+emit 的语法糖；子组件暴露方法用 defineExpose + 模板 ref
- **跨层**：provide/inject 适合祖先给深层后代注入（主题、当前用户）；注意 provide 的响应性——传 reactive/ref 而非普通值
- **兄弟/无关组件**：Pinia 全局 store（推荐，DevTools 支持好、类型友好）；事件总线 mitt 可用于轻量解耦但难追踪
- **双向绑定**：defineModel（Vue 3.4+）简化子组件 v-model；复杂表单不硬塞进 props，交给状态库

**加分点**：能按「关系远近 + 数据复杂度」给选型矩阵（父子 props/emit → 跨层 provide/inject → 全局 Pinia），并说明 provide/inject 滥用会让数据流不可追溯。"""),
'frontend-026': ('SPA 路由', """**一句话**：SPA 路由靠监听 URL 变化渲染对应组件而不刷新页面——hash 模式监听 hashchange，history 模式用 pushState/replaceState + popstate。

- **hash 模式**：URL 带 #，# 后的变化不触发请求，监听 hashchange 即可；服务端零配置、兼容好；缺点是 URL 不美观、SEO 弱、锚点功能被占用
- **history 模式**：pushState 改路径不发请求，地址干净；但刷新/直达/分享链接时服务端会真的请求该路径，必须配置 fallback 到 index.html（Nginx try_files）
- **共同核心**：路由表（path → 组件）+ 当前路径匹配 + 组件渲染；进阶能力：嵌套路由、动态参数、导航守卫、懒加载
- **Vue Router / React Router**：本质一致，都是对这两种模式 + 路由匹配的状态机封装

**加分点**：能说出 history 模式下 404 的处理（服务端 fallback + 前端兜底路由），以及两种模式的 SEO 差异引出 SSR/预渲染，体现全局视角。"""),
'frontend-027': ('SSR', """**一句话**：CSR 浏览器拉 JS 渲染（首屏慢、SEO 差），SSR 每次请求由服务端吐完整 HTML（首屏快、SEO 好、服务端压力大），SSG 构建时预生成静态 HTML（最快但内容更新需重新构建）。

- **CSR**：只下发空壳 + JS，浏览器执行渲染；交互流畅、开发简单；但白屏时间长、爬虫抓不到内容
- **SSR**：服务端执行组件渲染出 HTML 先到屏（用户立刻看到内容），客户端再水合（hydration）接管交互；适合内容型站点、需要 SEO 的页面；代价是服务端计算成本与开发复杂度（生命周期双端兼容）
- **SSG**：构建时把页面渲染成静态文件，CDN 直出，性能极致；适合博客、文档、营销页；内容频繁变化时可增量再生（ISR/SSR 混合）
- **选型**：营销页/文档 → SSG；内容实时且需 SEO → SSR；后台管理系统 → CSR 足够

**加分点**：能提 hydration mismatch 与选择性水合（React 18 流式 SSR）、 islands 架构（Astro 按需水合）等演进方向。"""),
'frontend-028': ('URL 到渲染', """**一句话**：输入 URL 到页面显示经历：DNS 解析 → TCP/TLS 连接 → HTTP 请求响应 → HTML 解析建 DOM → CSS 建 CSSOM → 合成渲染树 → 布局 → 绘制 → 合成显示。

- **网络阶段**：DNS（缓存→递归查询）→ TCP 三次握手 → TLS 握手（HTTPS）→ 发请求 → 服务器处理响应（期间可谈缓存：强缓存直接返回本地）
- **解析阶段**：HTML 流式解析建 DOM；遇 CSS 构建建 CSSOM（阻塞渲染但不阻塞解析）；遇 JS 默认阻塞解析（defer 异步下载按序执行、async 下载完即执行）
- **渲染阶段**：DOM + CSSOM → 渲染树（排除 display:none）→ Layout 算几何 → Paint 画像素 → Composite 分层合成
- **关键优化点**：DNS 预解析/preconnect、关键 CSS 内联、JS defer/async、首屏资源优先

**加分点**：能解释为什么 CSS 阻塞渲染（避免 FOUC 无样式闪屏）、JS 为什么默认阻塞解析（脚本可能改 DOM），以及 HTTP/2 下减少请求数不再是重点。"""),
'frontend-029': ('HTTP 缓存', """**一句话**：强缓存（Cache-Control/Expires）未过期直接用本地不发请求；协商缓存（ETag/Last-Modified）过期后问服务端资源是否变了，没变返回 304 继续用。

- **强缓存**：Cache-Control 优先于 Expires；max-age 秒数 + no-cache（可用但要协商）/ no-store（彻底不存）/ immutable（绝不重新验证）；命中时浏览器不发网络请求
- **协商缓存**：过期后带 If-None-Match（对应 ETag）或 If-Modified-Since（对应 Last-Modified）询问；资源没变返回 304（无 body，省流量），变了返回 200 + 新内容；ETag 优先且更可靠（能感知秒级内的修改）
- **实践策略**：HTML 不强缓存（保证入口最新）；带 hash 的静态资源（app.a1b2.js）设长 max-age + immutable；资源更新靠改文件名使缓存失效
- **缓存位置**：Memory Cache（快但关页就没）→ Disk Cache → Service Worker → 网络请求

**加分点**：能讲 ETag 的弱校验器 W/ 与集群下 Last-Modified 不一致问题，或用 Service Worker 做离线缓存分层，是缓存体系的完整答案。"""),
'frontend-030': ('TCP', """**一句话**：三次握手确认双方收发能力并同步序列号，防止历史连接造成资源浪费；四次挥手是因为 TCP 全双工，ACK 与对方的 FIN 不能合并（可能还有数据要发）。

- **三次握手**：客户端 SYN → 服务端 SYN+ACK → 客户端 ACK；前两次确认「我能发你能收」，第三次确认「客户端能收」——少一次无法确认对方收包能力，多一次无必要
- **为什么不能两次**：若旧的 SYN 迟到抵达，两次握手服务端就会建立无效连接白白占用资源；第三次握手让客户端有机会否决历史连接
- **四次挥手**：主动方 FIN → 被动方 ACK（先确认，自己可能还有数据）→ 被动方发完再 FIN → 主动方 ACK + TIME_WAIT（等 2MSL 确保最后的 ACK 送达）
- **TIME_WAIT 的意义**：若最后一个 ACK 丢失，对方会重传 FIN，主动方要能重发 ACK；同时让旧报文在网络中自然消亡

**加分点**：能答「为什么握手三次挥手四次」的本质——握手时 SYN+ACK 可以合并，挥手时被动方可能还有数据，ACK 必须先回；再提 SYN Flood 攻击与 TCP Fast Open 是加分。"""),
'frontend-031': ('GET 与 POST', """**一句话**：语义上 GET 安全幂等可缓存、用于获取；POST 非幂等、用于提交；技术上 GET 参数在 URL、POST 在 body——但本质都是 TCP 上的 HTTP 报文，没有谁比谁更安全的绝对说法。

- **语义**：GET 获取资源、幂等（重复请求结果一致）、可被缓存/收藏/预取；POST 改变服务端状态、不幂等、不可缓存
- **参数位置**：GET 在 URL query（长度受浏览器限制、会进历史/日志/Referer，敏感信息不能用 GET）；POST 在 body（可传大文件、二进制、编码自由）
- **「POST 更安全」的辨析**：只是参数不暴露在地址栏，抓包照样可见；安全靠 HTTPS，不靠方法选择
- **TCP 层真相**：GET 产生一个 TCP 包（header+data 一起），POST 部分浏览器/框架分两包（先发 header）——这是实现细节不是标准

**加分点**：能说清「幂等」的定义（一次和 N 次的副作用相同）并对比 PUT/DELETE；RESTful 风格里按语义选方法而不是全用 POST，体现设计能力。"""),
'frontend-032': ('TypeScript 类型推断与泛型', """**一句话**：类型推断让 TS 在未显式标注时自动确定类型，但在函数参数、返回值链路等处会失效；泛型用 <T> 让代码适配多种类型的同时保留类型信息与约束。

- **推断失效场景**：函数参数默认 any（须显式标注）、上下文不足时推断为过宽类型、赋值 any 后污染、对象字面量深层嵌套推断不准——这些地方要手动标注
- **泛型解决的问题**：`identity<T>(arg: T): T` 输入输出类型联动——用 any 会丢失返回类型信息，用 union 会丢精确性；泛型两全其美
- **泛型约束**：`<T extends { id: number }>` 限定形状；keyof 约束（`<K extends keyof T>`）实现类型安全的属性访问（如 getProperty）
- **常见应用**：Array<T>、Promise<T>、React.FC<Props>、useState<string | null>(null)——标准库与框架 API 全是泛型

**加分点**：能写一个泛型工具（如把对象属性全变 readonly 的映射类型）并解释 extends/keyof/infer 的组合用法，属于 TS 熟练度的高分信号。"""),
'frontend-033': ('工具类型', """**一句话**：内置工具类型是对类型的「高阶函数」——Partial/Required/Readonly 改可选性，Pick/Omit 做字段筛选，Record 构造映射，Exclude/Extract/ReturnType 做类型运算。

- **可选性**：Partial<T>（全可选，适合 patch 更新）、Required<T>（全必填）、Readonly<T>（只读）
- **字段筛选**：Pick<T, K>（挑字段）、Omit<T, K>（去字段）——如从完整 User 派生 PublicUser、CreateUserInput
- **映射构造**：Record<K, V>（键到值的映射类型）、NonNullable<T>（排除 null/undefined）
- **联合类型运算**：Exclude<T, U>（剔除）、Extract<T, U>（保留交集）；ReturnType<T> / Parameters<T>（取函数返回值/参数类型）、Awaited<T>（解 Promise）

**加分点**：能说出这些工具类型的实现套路都是映射类型 + 条件类型（如 `Partial<T> = { [K in keyof T]?: T[K] }`），并现场手写一个 Omit，体现不是背名词而是真懂原理。"""),
'frontend-034': ('性能优化', """**一句话**：前端优化沿「网络 → 加载渲染 → 运行时代码」三层展开：网络省传输、渲染少阻塞、代码少计算。

- **网络层**：HTTP/2 多路复用、CDN 就近、gzip/brotli 压缩、强缓存 + 文件 hash、域名预解析（dns-prefetch/preconnect）、图片格式升级（WebP/AVIF）与懒加载
- **渲染层**：关键 CSS 内联、JS defer/async、首屏路由懒加载与代码分割、虚拟列表、防抖节流、动画只用 transform/opacity、避免强制同步布局
- **代码层**：Tree-shaking、按需引入组件库、长任务切片（requestIdleCallback/Scheduler）、Web Worker 处理重计算、包体积分析与重复依赖治理
- **度量先行**：Lighthouse、Performance 面板、Core Web Vitals（LCP/CLS/INP）——先量化瓶颈再优化，避免盲改

**加分点**：能结合真实案例讲「先测出 LCP 慢在图片还是 JS」，给出针对性手段；顺带说 bundle 分析（source-map-explorer）定位大依赖，体现方法论而非背清单。"""),
'frontend-035': ('Webpack 与 Vite', """**一句话**：Webpack 开发时全量打包成 bundle 再起服务，项目越大启动越慢；Vite 开发用浏览器原生 ESM 按需编译单文件，冷启动秒级；生产构建两者殊途同归都要完整打包。

- **开发差异**：Webpack 从入口递归打包全部模块（哪怕没访问）；Vite 只在浏览器请求某模块时才即时编译该模块（esbuild 预打包依赖、按需提供源码），启动与热更新几乎不随项目规模劣化
- **HMR 差异**：Webpack HMR 粒度是模块 + 依赖链重编译；Vite 精确到文件级失效，速度稳定
- **生产构建**：Vite 生产也用 Rollup（新版 Rolldown）完整打包，因为浏览器裸 ESM 在 HTTP/1.1 下请求数过多、无 Tree-shaking；所以「开发不打包、生产必须打包」
- **生态**：Webpack 插件/loader 生态最全、老项目兼容性好；Vite 配置简单、Vue/React 官方脚手架默认

**加分点**：能说出 Vite 依赖预打包用 esbuild（Go，快 10-100 倍）解决 CommonJS 转 ESM 的问题，并理解生产回退到 Rollup 的原因，说明理解架构而非跟风。"""),
'frontend-036': ('代码分割', """**一句话**：代码分割把单一大 bundle 拆成多个 chunk，首屏只加载必要代码，其余按需（动态 import）或并行加载，直接降低首屏时间。

- **为什么需要**：单包 1MB+ 的 JS 下载解析执行都拖慢首屏，而大部分代码（低频页面、管理端功能）首屏根本用不到
- **动态 import**：`import('./module')` 返回 Promise，打包器据此自动拆出独立 chunk；配合 React.lazy(() => import(...)) + Suspense、Vue defineAsyncComponent 实现组件级懒加载
- **路由级分割**：路由配置里用动态 import，每个页面一个 chunk——这是收益最大、最常见的切分点
- **其他手段**：splitChunks 提取公共依赖（vendor）、魔法注释 /* webpackPrefetch: true */ 空闲预取、手动按第三方库拆包控制缓存

**加分点**：能讲分包粒度权衡——拆太细导致请求数暴涨（HTTP/1.1 伤害大）与 waterfall 加载链，一般按「路由 + 大依赖 + 公共代码」三个维度切，是实战经验。"""),
'frontend-037': ('Service Worker', """**一句话**：Service Worker 是运行在页面之外的脚本，充当网页与网络间的可编程代理，能拦截请求、管理缓存，是 PWA 离线可用、可安装的核心。

- **生命周期**：register → installing（install 事件预缓存核心资源）→ waiting（旧 SW 还在控制页面时等待）→ activating（activate 事件清理旧缓存）→ activated；此后接管作用域内页面
- **请求拦截**：fetch 事件中自定义策略：Cache First（静态资源）、Network First（API）、Stale-While-Revalidate（图片等可容忍旧版的资源）
- **PWA 角色**：离线访问、后台同步、推送通知（配合 Push API）、配合 manifest 实现「添加到主屏」
- **注意**：必须 HTTPS（localhost 除外）；更新需要关闭旧页面或 skipWaiting 接管，版本管理要谨慎（缓存没更新是经典事故）

**加分点**：能说出「双删缓存」更新策略（新 SW activate 时 caches.delete + clients.claim）或用 Workbox 把手写策略工程化，说明真做过 PWA。"""),
'frontend-038': ('箭头函数', """**一句话**：箭头函数没有自己的 this/arguments/prototype，不能 new——它继承定义处外层的 this，适合回调，不适合需要动态 this 或作为构造器的场景。

- **差异清单**：无自身 this（词法继承）、无 arguments（用 rest 参数替代）、不能作构造函数（无 [[Construct]]）、没有 prototype、不能当 generator、不能改变 this（call/apply 只传参）
- **适合场景**：回调/数组方法（保持外层 this）、简短的函数式传参、React 函数组件
- **不适合场景**：对象方法（this 不指向对象而是外层）、原型方法、DOM 事件处理（需要 e.currentTarget）、需要 arguments 的变参函数
- **书写差异**：隐式返回值（单表达式省略 return）、不可命名（利于 tree-shaking 与调试栈可读）

**加分点**：能举出「对象字面量里用箭头函数 this 指向 window」这个经典错误，并给出 class 方法 / bind 的替代方案，说明理解 this 语义而不只是语法。"""),
'frontend-039': ('深拷贝', """**一句话**：浅拷贝只复制一层引用，深拷贝递归复制所有层级；现代首选 structuredClone，经典方案有递归 + WeakMap 处理循环引用和 JSON 序列化（局限多）。

- **浅拷贝**：Object.assign、扩展运算符、Array.prototype.slice——嵌套对象仍共享引用，改内层会互相影响
- **structuredClone**：原生 API，支持循环引用、Date、RegExp、Map/Set、TypedArray；不支持函数、DOM 节点、原型链（拷成普通对象）
- **JSON.parse(JSON.stringify)**：最常见但硬伤多——丢 undefined/函数/Symbol、Date 变字符串、NaN/Infinity 变 null、不支持循环引用、丢原型
- **手写要点**：递归 + 类型分派（Date/RegExp/Map/Set 特判）+ WeakMap 缓存已拷贝对象解决循环引用
- **工程实践**：复杂场景用 lodash.cloneDeep 或 immer（不可变数据范式）

**加分点**：能现场手写支持循环引用的深拷贝并解释 WeakMap 的作用（弱引用不阻止 GC），或者指出真正的深拷贝边界问题（函数该不该拷、原型怎么办）——这是拉开差距的题。"""),
'frontend-040': ('事件委托', """**一句话**：事件委托利用冒泡，把子元素的监听统一挂到父元素上，通过 event.target 判断真实来源，省内存且对动态子元素天然生效。

- **原理**：事件冒泡机制让子元素事件逐层传到祖先；父元素一个监听器处理所有后代事件
- **优点**：监听器数量从 N 降为 1（1000 个列表项只绑一次）；动态新增/删除子项无需重新绑定；内存占用小
- **适用性**：只适用于冒泡传播的事件——focus/blur、load、scroll（部分不冒泡）不能直接委托（focus 可用捕获或 focusin 替代）
- **注意事项**：event.target 可能是子元素内部的更深层节点，需 closest() 找到目标容器；阻止中间层继续处理可用 stopPropagation；React 的合成事件本身就是全局委托

**加分点**：能解释 React 17 前委托到 document 导致的坑（如与原生 stopPropagation 的冲突），或指出委托在超高频列表下的 target 判定成本，体现细节功底。"""),
'frontend-041': ('class 继承', """**一句话**：ES6 class 是原型继承的语法糖——底层仍是函数 + prototype 链，但强制 new 调用、方法不可枚举，语义更严格清晰。

- **extends 本质**：子类原型 __proto__ 指向父类（静态方法继承），子类.prototype.__proto__ 指向父类.prototype（实例方法继承）——两条链同时建立
- **super 的两个身份**：super() 作为函数调用父类构造器（子类 constructor 必须先调 super 才能碰 this，因为实例由父类构造）；super.method 作为对象访问父类原型上的方法
- **class vs 传统**：class 必须 new（直接调用报错）、内部默认严格模式、方法不可枚举、不存在提升（TDZ）——修正了传统构造函数的宽松行为
- **static 与私有**：static 静态成员挂类本身；#field 私有字段是语言级真私有（vs 传统的 _ 约定）

**加分点**：能解释「为什么子类构造器必须先 super()」——new.target 与实例创建顺序的规范设计；或说出 class 与老式寄生组合继承的等价转换，体现原理级理解。"""),
'frontend-042': ('call、apply、bind', """**一句话**：call/apply 立即执行并指定 this（传参形式不同：call 逐个、apply 数组），bind 不执行而是返回一个永久绑定 this 的新函数。

- **call(thisArg, a, b)**：参数逐个展开，立即调用；适合参数确定的场景（如 Object.prototype.toString.call(x) 精确判型）
- **apply(thisArg, [args])**：参数以数组传入；经典用途 Math.max.apply(null, arr)（现代用展开运算符替代）、借用数组方法
- **bind(thisArg, ...preset)**：返回新函数，this 被永久绑定，可预设参数（偏函数）；常用于事件回调固定 this
- **手写考点**：polyfill bind——返回闭包 + 若被 new 调用则 this 指向新实例（new 优先于 bind）

**加分点**：能现场手写三者实现（call 用临时属性挂函数再删除），并说清「bind 后再 call 无法再改 this」与 new 绑定优先级高于 bind 这两个规则，是高频手写题的满分路径。"""),
'frontend-043': ('new 操作符', """**一句话**：new Fn() 做四件事：创建空对象 → 原型指向 Fn.prototype → 以该对象为 this 执行 Fn → 构造函数没返回对象就返回新对象。

- **步骤分解**：① `const obj = Object.create(Fn.prototype)`（一步完成创建 + 原型链接）；② `Fn.call(obj)` 执行构造逻辑；③ 若构造函数 return 了一个对象（引用类型），则返回它，覆盖默认的新对象；返回基本类型则被忽略
- **为什么返回值有这个规则**：允许构造函数返回单例/池化对象等特殊场景，但基本类型返回值无意义故忽略
- **手写实现**：`function myNew(Fn, ...args) { const obj = Object.create(Fn.prototype); const res = Fn.apply(obj, args); return res instanceof Object ? res : obj }`
- **instanceof 的关系**：新对象的原型链上有 Fn.prototype，所以 `obj instanceof Fn` 为 true

**加分点**：能手写 myNew 并解释 Object.create 的等价展开（临时构造函数桥接原型），以及 new.target 在 class 中的强制 new 校验用法。"""),
'frontend-044': ('CSS 居中', """**一句话**：现代首选 flex（justify-content + align-items）或 grid（place-items: center）两行搞定；绝对定位 + transform 是不定尺寸元素的经典兜底。

- **flex**：父 `display:flex; justify-content:center; align-items:center`——最通用，子元素尺寸任意
- **grid**：父 `display:grid; place-items:center`——更简洁；或 `place-content:center`（整体居中）
- **绝对定位**：子 `position:absolute; top:50%; left:50%; transform:translate(-50%,-50%)`——不依赖子元素尺寸；新版可用 `inset:0; margin:auto`（需子元素有宽高）
- **单方向**：水平 `margin: 0 auto`（定宽块级）；垂直行内文本用 line-height 等于容器高；表格单元格 vertical-align:middle
- **文本类**：flex + text-align center，或 line-height 处理单行文字

**加分点**：能说 transform 方案的注意点（会建立新的包含块，影响 fixed 子元素定位）、以及老项目兼容 IE 时 margin:auto + 定宽的取舍。"""),
'frontend-045': ('CSS 变量', """**一句话**：CSS 自定义属性（--name）是真实的运行时变量——级联继承、可被 JS 动态修改，与 Sass/Less 的编译期文本替换有本质区别。

- **语法**：`--primary: #409eff` 声明，`color: var(--primary, fallback)` 使用；支持 fallback 值
- **运行时能力**：JS 用 `el.style.setProperty('--primary', ...)` 实时改——主题切换（暗色模式）、组件皮肤、动态配色都靠它；预处理器变量做不到（编译后即固定值）
- **级联与继承**：变量遵循 CSS 级联规则，可在 :root 定义全局、组件内覆盖局部；配合 media query 可响应式换值
- **与预处理器共存**：Sass 管编译期（嵌套、mixin、函数），CSS 变量管运行时——两者搭配而非替代
- **注意**：变量不能用于媒体查询条件本身（@media (min-width: var(--x)) 无效），值类型松散易出静默错误

**加分点**：能给出暗色主题的完整实现（html[data-theme=dark] 覆盖变量 + transition 平滑过渡），或提到 @property 注册变量类型实现颜色动画，是现代 CSS 的加分细节。"""),
'frontend-046': ('CSS 动画', """**一句话**：transition 做两状态间的平滑过渡（hover、显隐切换），animation 用 @keyframes 做多帧、可循环、可自动播放的复杂动画；性能上优先只用 transform 和 opacity。

- **transition**：transition: property duration timing-function delay；需要状态变化触发（如 :hover 或 JS 改 class）；无法中途暂停/循环
- **animation**：@keyframes 定义多帧，animation-name/duration/iteration-count/direction/play-state 控制；可自动播放、无限循环、暂停（animation-play-state）
- **性能分层**：只动 transform/opacity 走合成器（GPU，不触发重排重绘）；动 width/top/margin 每帧重排；动 color 每帧重绘——过渡期需要 JS 帧驱动的用 rAF
- **细节**：transition 只能在两个状态间插值，display:none ↔ block 无法过渡（改用 opacity + visibility 或 @starting-style）；复杂时序编排现代可用 Web Animations API

**加分点**：能解释为什么 transform 不触发重排（元素提升为合成层，动画在合成器线程跑，主线程卡顿也不掉帧），并知道 will-change 的正确用法（只加给真正需要预提升的元素）。"""),
'frontend-047': ('路由懒加载', """**一句话**：路由懒加载用动态 import 把每个页面拆成独立 chunk，进入对应路由时才下载执行——首屏只包含框架 + 首页代码，直接改善首屏时间。

- **动机**：所有页面打一个 bundle，用户为没访问的后台页、设置页付出全部下载/解析成本；路由是天然的切分边界
- **实现**：React：`React.lazy(() => import('./Page'))` + `<Suspense>`；Vue Router：`component: () => import('./Page.vue')`；打包器自动按动态 import 边界拆 chunk
- **优化配合**：webpackPrefetch/vite 预加载提示在空闲时预取下个可能访问的页面；Loading/Skeleton 组件承接加载态；公共依赖 splitChunks 提取避免重复下载
- **注意**：拆太碎导致网络瀑布（页面 A 里 import 页面 B 的依赖）；第三方大库（echarts、编辑器）优先做成动态 import 的重模块

**加分点**：能给出量化意识（首屏 JS 从 800KB 降到 200KB 之类的分析路径）与 waterfall 问题的权衡——体现真实调优经验而非背概念。"""),
'frontend-048': ('浏览器storage 与 cookie 安全', """**一句话**：登录凭据放 HttpOnly + Secure + SameSite 的 cookie 更安全——JS 读不到（XSS 拿不走），请求自动携带且可被服务端校验；localStorage 会被 XSS 脚本整锅端走。

- **localStorage 的问题**：任何 XSS 漏洞（第三方脚本、依赖投毒）都能 document.localStorage 读走长期 token，且无过期机制、无服务端可控性
- **HttpOnly cookie 的优势**：JS 无法读取（防 XSS 窃取）；Secure 仅 HTTPS 传输；SameSite=Lax/Strict 缓解 CSRF；服务端可主动失效（改 session/cookie 值）
- **代价**：CSRF 风险需配套 token 或 SameSite；跨域场景要处理 CORS 凭据（Allow-Origin 具体化 + Allow-Credentials）；无法手动控制携带逻辑
- **折中方案**：双 token（refresh token 放 HttpOnly cookie，access token 短期内存持有）兼顾安全与无状态 API

**加分点**：能讲 XSS + localStorage 组合的真实案例（注入一个脚本把 token 发到攻击者服务器）说明纵深防御思想，并知道 BFF 架构下 token 天然不落前端是更优解。"""),
'frontend-049': ('requestAnimationFrame', """**一句话**：rAF 在浏览器下次重绘前回调，与屏幕刷新率天然同步，页面不可见时自动暂停——setInterval 则按固定时间硬跑，容易丢帧且后台照常耗电。

- **同步性**：rAF 每帧（60fps ≈ 16.7ms）触发一次，回调在样式计算/绘制前执行，动画状态与实际渲染帧一致，不抖动不跳帧
- **setInterval 的问题**：间隔与刷新率不同步导致丢帧；后台标签页被节流（Chrome 降到 1 次/秒甚至更少）回来时积压一堆回调；CPU 空转
- **典型用途**：JS 驱动的动画、滚动跟随、进度条、canvas 逐帧渲染、测量并修改布局的批量处理
- **配套 API**：cancelAnimationFrame 取消；帧内避免长时间计算（超过 16ms 就掉帧）；纯 CSS 可实现的动画优先 CSS

**加分点**：能说出 rAF 回调时机在渲染管线的具体位置（样式计算之前），并知道浏览器高刷屏（120Hz）下 rAF 自动适配——对渲染管线有真实理解。"""),
'frontend-050': ('错误监控', """**一句话**：全局捕获（window.onerror/error 事件 + unhandledrejection）兜底运行时异常，局部 try/catch 与 Promise.catch 处理已知风险，资源错误单独监听捕获，统一走接口上报。

- **全局同步错误**：window.addEventListener('error') 捕获 JS 运行时错误；window.onerror 回调拿错误信息/文件/行号；资源加载失败（img/script）也走 error 事件但需捕获阶段监听
- **Promise 错误**：unhandledrejection 捕获未处理的 rejection；async 错误若被吞会静默——这是线上事故高发区
- **上报要点**：错误堆栈（source map 还原压缩代码行号）、用户环境（UA/版本/页面路由）、聚合去重（按 message+stack 指纹）、采样控制量、发送用 Image beacon 或 fetch keepalive（页面卸载也能送达）
- **局部捕获**：try/catch 包已知风险调用；React 用 ErrorBoundary 兜组件渲染错误；框架的 onErrorCaptured/errorHandler 做分层

**加分点**：能提到跨域脚本报 Script error 的解决（CORS + crossorigin 属性拿完整堆栈）、source map 的安全管理（不上传生产、符号化服务端完成）——有真实监控平台经验。"""),
'frontend-051': ('可访问性', """**一句话**：a11y 的核心是「语义化 + 键盘可用 + 感知无障碍」：语义标签、alt/label、焦点管理、对比度、ARIA 补充——让屏幕阅读器和键盘用户都能用。

- **语义化**：header/nav/main/button 而非 div+click；button 自带键盘激活与角色，div 要手动补齐所有行为
- **文本替代**：img 必须有 alt（装饰图 alt=\"\"）；表单控件用 label 关联（for/id）；图标按钮给 aria-label
- **键盘可用**：所有交互元素可 Tab 到达、焦点顺序合理、焦点样式可见（不要 :focus { outline: none } 裸删）、弹窗要焦点陷阱（Tab 循环在弹窗内）
- **视觉**：文字对比度 ≥ 4.5:1（WCAG AA）；不用颜色作为唯一信息载体；响应 prefers-reduced-motion 尊重减少动效偏好
- **ARIA 原则**：第一原则是「能用原生就用原生」；ARIA 用于补足（role、aria-expanded、aria-live 播报动态变化）

**加分点**：能演示一个真实修复（把 div 改 button 后键盘用户从「完全无法提交」变正常），或说出 aria-live 让屏幕阅读器播报 toast 消息——有落地经验而非概念背诵。"""),
'frontend-052': ('模块化演进', """**一句话**：前端模块化从全局变量 → IIFE 命名空间 → AMD/CMD 规范 → CommonJS → ES Module 一路演进，本质都在解决「作用域污染与依赖管理」。

- **原始时代**：全局变量互相覆盖 → IIFE + 命名空间隔离（$.fn 时代）→ 依赖靠 script 标签手工排序
- **AMD/CMD**：RequireJS（AMD，异步定义、提前执行）与 SeaJS（CMD，就近依赖、懒执行）解决浏览器异步加载与依赖声明；现在已淘汰
- **CommonJS**：Node 的方案——同步 require、module.exports、运行时确定依赖；浏览器不友好（同步阻塞），催生了打包工具
- **ES Module**：语言级标准——静态结构支持 Tree-shaking 与编译期分析，浏览器原生支持 import，Node 也已支持
- **工程化**：Webpack/Rollup/Vite 把各种模块规范统一编译打包，开发者面向 ESM 写源码

**加分点**：能说清 CJS 与 ESM 的互操作问题（Node 里 import CJS 的 default 导出、动态 require 被 ESM 禁止），以及为什么 Tree-shaking 只属于 ESM——这是演进到今天的「为什么」。"""),
'frontend-053': ('水合', """**一句话**：Hydration 是 SSR 输出静态 HTML 后，客户端 JS 「接管」已有 DOM、挂载事件与状态的过程；hydration mismatch 就是服务端与客户端渲染结果不一致导致的接管失败。

- **为什么要水合**：SSR 的 HTML 只有视觉没有交互；客户端重新渲染整棵树再替换代价高，水合让框架复用已有 DOM、只补事件监听与状态
- **mismatch 成因**：服务端与客户端环境差异——Date.now/随机数、localStorage 读取、浏览器专有 API、时区/语言差异、嵌套结构错误（如 <p> 里套 <div> 被浏览器自动纠正 DOM）
- **解决思路**：动态内容延后到 useEffect / 客户端挂载后再渲染；用时间戳改服务端注入；统一随机种子；避免依赖浏览器 API 的初始渲染
- **代价与演进**：整页水合导致 JS 量大、不可交互时间长（TTI 慢）；React 18 的选择性水合（流式 SSR 按需水合）、Astro 的 islands 架构（只水合交互岛）是演进方向

**加分点**：能说清「水合白屏后可交互时间」是 SSR 的隐性成本，并对比 islands/选择性水合如何缓解——说明理解 SSR 的完整生命周期而非只会配框架。"""),
'frontend-054': ('viewport', """**一句话**：移动端默认布局视口 980px 会把桌面页整页缩进小屏，meta viewport 设 width=device-width 让布局视口等于设备宽度；适配方案主流是 rem 与 vw。

- **meta viewport**：`width=device-width, initial-scale=1.0`；不写的话 iPhone 用 980px 布局再缩小，文字按钮小到没法点；user-scalable=no 禁缩放对无障碍不友好
- **rem 方案**：根字号随屏宽动态设置（JS 或 CSS clamp），元素用 rem 定位——历史主流（淘宝 flexible）；配合 PostCSS px2rem 转换
- **vw/vh 方案**：1vw = 视口宽 1%，直接随屏宽线性缩放，无需 JS——现代主流；用 PostCSS px-to-vw 自动换算设计稿
- **其他手段**：媒体查询断点适配、safe-area-inset 处理刘海屏/底部安全区、1px 边框问题（transform scale 或 devicePixelRatio 方案）
- **响应式 vs 自适应**：弹性布局（flex/grid + 相对单位）优先，媒体查询只处理布局重构

**加分点**：能说清布局视口/视觉视口/理想视口三个概念，以及 dpr 与 1px 问题的成因——移动端适配是否做过真实项目的分水岭。"""),
'frontend-055': ('状态管理', """**一句话**：组件内状态用 useState/ref，出现 prop drilling 或多组件共享全局数据（用户、主题、购物车）时才引状态库；Redux 是「单一不可变 store + 纯函数 reducer」的可预测派，MobX/Zustand 走响应式/轻量派。

- **引入时机**：跨组件共享、需要持久化/调试时间旅行、服务端状态复杂时才引入——过早引入把局部状态全局化，反而增加复杂度
- **Redux**：单一 store、dispatch action、纯函数 reducer、不可变更新；强项是可预测、DevTools 时间旅行、中间件生态；样板代码多（RTK 已大幅简化）
- **MobX**：响应式（可变数据 + 自动追踪依赖），更少模板代码；心智是「观察者」而非「事件流」
- **轻量派**：Zustand（极简 hook 式）、Jotai（原子化）、Valtio（代理可变）；现代趋势是更少抽象
- **服务端状态**：TanStack Query/SWR 专管「请求缓存、重验证、竞态」——与客户端状态分治，这常被面试官追问

**加分点**：能区分「客户端状态 vs 服务端状态」（后者本质是缓存，TanStack Query 用 staleTime/gcTime 管理），并给出按复杂度分层的选型建议——现代化认知的体现。"""),
'frontend-056': ('点击劫持', """**一句话**：点击劫持用透明 iframe 把你的页面叠在攻击页上，诱导用户在不知情时点击（点赞、转账）；防御核心是禁止被第三方页面嵌入——X-Frame-Options 或 CSP frame-ancestors。

- **攻击原理**：攻击页 `<iframe src="你的页面" style="opacity:0">` 罩在诱导按钮上方，用户点的看似「领奖」实为「确认转账」；还能配合拖拽完成拖放劫持
- **防御①（响应头）**：`X-Frame-Options: DENY`（禁止一切嵌入）/ SAMEORIGIN（仅同源可嵌入）；老标准但兼容好
- **防御②（CSP）**：`Content-Security-Policy: frame-ancestors 'none' / 'self' / 白名单域名`——现代标准、粒度更细，同时生效时 X-Frame-Options 被忽略
- **防御③（JS 兜底）**：`if (top !== self) top.location = self.location`（framebusting）——可被 sandbox 拦截，只能作为补充
- **同源场景**：自身产品嵌自己页面（如工单系统）用 SAMEORIGIN 或白名单

**加分点**：能指出 frame-ancestors 是 CSP 指令而非 X-Frame-Options 的别名（支持的值语法不同），并说出「三层防御：CSP 为主 + JS 兜底 + 敏感操作二次确认」的纵深思路。"""),
'frontend-057': ('DOM 操作优化', """**一句话**：DOM 操作贵在每次变更可能触发重排重绘；优化核心是「批量读写分离、减少布局抖动、必要时脱离文档流」。

- **批量插入**：documentFragment 攒一堆节点一次性 appendChild，或用 innerHTML/模板一次替换——避免 N 次逐个插入
- **读写分离**：把所有读布局（offsetWidth、getBoundingClientRect）集中在一起，再集中写——交替读写会强制浏览器反复同步布局（layout thrashing 布局抖动）
- **脱离文档流**：大改动前 display:none 或克隆节点，改完再放回，把 N 次重排压成 2 次
- **避免逐帧改布局**：动画只用 transform/opacity（合成器处理）；列表用虚拟滚动只渲染可视区
- **现代框架视角**：React/Vue 的 VDOM Diff 本身就是批量 DOM 更新的方案；手动优化主要用于极限场景

**加分点**：能演示布局抖动的检测方法（Performance 面板的紫色 Layout 块连续出现 / FastDOM 库强制读写排队），说明不是背清单而是会用工具定位。"""),
'frontend-058': ('浏览器的进程与线程模型', """**一句话**：现代浏览器多进程架构（浏览器主进程、渲染进程、GPU、网络、插件进程）隔离稳定性与安全——一个标签页崩溃不拖垮整个浏览器；渲染进程内部再分工线程。

- **多进程动机**：稳定性（崩溃隔离）、安全（渲染进程沙箱，解析恶意网页也无法越权）、性能（并行）
- **进程构成**：Browser 主进程（UI、书签、调度）、Renderer 渲染进程（每标签页，站点隔离下同站共享）、GPU 进程（合成）、Network 进程、Plugin 进程
- **渲染进程内线程**：主线程（JS 执行 + HTML 解析 + 样式布局——都在这，所以长任务卡页面）、合成线程、栅格化线程、多个 Worker 线程（独立运行不阻塞主线程，通过 postMessage 通信）
- **站点隔离**：Chrome 每个跨站 iframe 单独进程，缓解 Spectre 类侧信道攻击
- **实践关联**：Web Worker 把重计算移出主线程；compositor-only 动画不占主线程；理解这个模型才能解释「JS 卡了为什么动画还在跑」

**加分点**：能顺着这个模型解释「requestAnimationFrame 与合成线程的关系」或「为什么 CSS transform 动画在主线程卡顿时仍流畅」，把知识串成因果链。"""),
'frontend-059': ('前端单元测试与 E2E', """**一句话**：测试金字塔——底层单元测试占大头（函数、hooks、组件渲染），中层集成测试验证交互组合，顶层 E2E 少量覆盖关键路径；工具链 Jest/Vitest + Testing Library + Playwright/Cypress。

- **单元测试**：Jest/Vitest 测纯函数、工具、hooks；React Testing Library 测组件（理念：像用户一样测行为，不测实现细节）；Vue 用 @vue/test-utils
- **集成测试**：多个组件协作、路由跳转、store 联动；性价比最高的一层，CLT（Component + Integration）趋势是把金字塔压成「集成为主」的奖杯型
- **E2E**：Playwright（多浏览器、自动等待、速度快，现主流）或 Cypress（开发者体验好）；只覆盖核心链路（登录、下单、支付），因为慢且脆
- **金字塔原则**：越往下越多——快、稳、便宜；越往上越少——慢、脆、贵；再配上类型检查（TS）作为第一道防线
- **工程化**：覆盖率门槛（但不追 100%）、CI 中并行跑、快照测试用于 UI 回归

**加分点**：能说出 Testing Library 的核心哲学「测用户可见行为而非内部实现」（getByRole 而非测试 state），以及为什么 flaky 测试比没测试更糟——有真实工程判断力。"""),
}
