# 主题：架构细节（导航绑定、依赖方向的理由）

> `../MEMORY.md` 的「架构铁律」是规则；本文件是机制层面的展开。改导航 / 加模块时读这份。

## 一、类型安全导航的绑定机制

`composable<T>` 是 reified 的，拿 `T::class` 后调
`serializer().generateHashCode()` 作为 **destination id** ——
这个 hash 由 **serialName + 各属性名** 决定。

关键点：**注册端与 `navigate` 端各自独立算出同一个值**，两边不共享常量，
所以只要类名 / 属性名稳定，绑定就成立。

route 字符串的生成规则：
- 无默认值参数 → 拼成路径段 `/{name}`；
- 有默认值 / 集合类型 → 走查询串 `?name={name}`。

**因此：改类名或属性名 ⇒ id 变 ⇒ 已保存的导航状态（进程重建后的返回栈恢复）失效。**

## 二、为什么依赖链是单向的

`core:common` → `core:model` → `core:domain` → `core:data` → `core:ui` →
`feature:{questions,chat}` → `shared`(壳) → `androidApp`/`desktopApp`/`iosApp`

- **所有第三方实现集中在 `core:data`**（Room、Koin、sherpa、MediaPipe、llama.cpp…），
  feature 层只认 `core:domain` 的接口 ⇒ **换框架只动 `core:data` 的 impl + DataModule**。
- feature **禁依赖 `core:data`**：一旦破了这条，换实现就要改 UI 层。
- 导航下沉的理由：`@Serializable` 路由与 `NavGraphBuilder.xxxGraph()` 都在各 feature 自己的
  `ui/navigation/` 里；壳只调 `questionGraph(nav, onChangeLanguage)` / `chatGraph(chatVm)`，
  且只认三个 Tab 根路由名来决定选中态 ⇒ **壳不需要知道 feature 内部的任何路由**。
- navigation-compose 与 kotlinx-serialization 插件由 **feature 的约定插件**注入。
  注意 `core:model` 的序列化是 `implementation`，**不传递**，别的模块要用得自己声明。

## 三、「工厂单例 / 产品 per-page」

以 TTS 为例：Koin 里 `single<TtsEngineFactory>` 单例的是**工厂**，不是引擎。
- 产品（`OfflineTts` 等）每次 `create()` 新建，由调用方负责释放（VM 的 `onCleared`）——
  因为产品持有数百 MB native 内存，且 native 资源**谁创建谁释放**最安全。
- 工厂自带 `isSupported` **纯查询**：UI 想判断「这台机器支不支持」就直接问工厂，
  **不要 `create()` 一个出来探测**（那会凭空造出一个没人释放的引擎）。
