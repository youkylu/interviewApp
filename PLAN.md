# 面试题 App（Compose Multiplatform）实施计划

> **状态：待执行**（计划制定于 2026-08-30；尚未写任何工程代码，工作区除本文件外为空）
>
> 恢复执行时，对我说「按 PLAN.md 开始执行」即可。
>
> **搁置提醒**：第 1 节版本矩阵是 2026-08-30 联网核实的结果。若搁置超过一两个月，
> 恢复执行前应先重新核对 Kotlin / CMP / AGP / Room 的最新稳定版，
> 并确认 `~/.gradle/gradle.properties` 里的代理端口是否仍是失效的 12334。

目标：在 `/Users/youky/WorkBuddy/interview/`（当前空目录）从零搭建 CMP 应用，支持 Android / iOS / Windows / macOS。
首页选分类（前端 / Android / iOS / 鸿蒙）→ 分页 + 搜索的卡片列表 → 详情查看/编辑保存 → 可新增、可删除，数据存本地跨平台数据库（Room KMP）。

模块结构确定为 **4 个顶层目录**：`shared`（全部共享代码）+ `androidApp` + `desktopApp`（两个 Gradle 壳模块）+ `iosApp`（Xcode 壳工程）。

---

## 1. 版本矩阵（全部已联网核实存在）

| 组件 | 版本 | 备注 |
|---|---|---|
| Gradle wrapper | **9.4.1** | AGP 9.2 的最低且默认版本；`~/.gradle/wrapper/dists/gradle-9.4.1-bin` **已缓存** |
| Kotlin | **2.4.10** | stable；官方文档中与 CMP 1.12.0 配对 |
| AGP | **9.2.0** | 本地已缓存；支持的最高 API = 37.0；要求 JDK 17+；用于 `androidApp` 与 `shared` 的 android 目标 |
| Compose Multiplatform | **1.12.0** | 与 Kotlin 2.4.10 官方配对 |
| Compose 编译器插件 | `org.jetbrains.kotlin.plugin.compose` **2.4.10** | 必须与 Kotlin 同版本，**每个用到 Compose 的模块都要挂** |
| KSP | `com.google.devtools.ksp` **2.3.10** | 官方与 Kotlin 2.4.10 配对；备选 2.3.11 |
| Room | **2.8.4** | `room-runtime` / `room-compiler` / Gradle 插件 `androidx.room` |
| androidx.sqlite | **2.7.0** | `sqlite-bundled`，各端统一 SQLite 实现 |
| Navigation | `org.jetbrains.androidx.navigation:navigation-compose` **2.9.2** | CMP 版 |
| Lifecycle ViewModel | `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose` **2.11.0** | 失败则退 2.10.0 |
| kotlinx-serialization-json | **1.11.0** | 种子 JSON + 类型安全路由；插件版本 = Kotlin 版本 |
| kotlinx-coroutines | **1.11.0** | 显式声明 |
| compileSdk / targetSdk / minSdk | **37 / 37 / 24** | 需先装 `platforms;android-37.0` |
| JDK | JBR **21**（`/Applications/Android Studio.app/Contents/jbr/Contents/Home`） | 无 `jpackage` → 不做原生安装包 |

---

## 2. 前置动作（必须按序先做）

1. **装 Android 平台 37**（用户已同意）：
   ```
   cd /Users/youky/Library/Android/sdk/cmdline-tools/latest/bin
   ./sdkmanager --proxy=http --proxy_host=127.0.0.1 --proxy_port=51770 "platforms;android-37.0"
   ```
2. **生成 Gradle wrapper**：本机无 `gradle` CLI，但缓存里有完整 9.4.1 发行版，直接用它生成（避免手工造 `gradle-wrapper.jar`）：
   ```
   GB=$(echo /Users/youky/.gradle/wrapper/dists/gradle-9.4.1-bin/*/gradle-9.4.1/bin/gradle)
   cd /Users/youky/WorkBuddy/interview && "$GB" wrapper --gradle-version 9.4.1 --distribution-type bin
   ```
3. **代理**：`~/.gradle/gradle.properties` 钉死了失效的 12334 端口，且 **GRADLE_USER_HOME 的 gradle.properties 优先级高于项目级**，项目内写 `systemProp.*` 无效。唯一可靠办法是命令行 `-D`（优先级最高）。统一走项目根 `gw` 脚本：
   ```sh
   #!/bin/sh
   exec ./gradlew -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=51770 \
                  -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=51770 "$@"
   ```
   > 用户自己在 Android Studio 里构建时仍会踩到那个失效代理，需自行改全局配置（本次不动）。

---

## 3. 工程结构（shared + androidApp + desktopApp + iosApp）

```
/Users/youky/WorkBuddy/interview/
├── settings.gradle.kts     # include(":shared", ":androidApp", ":desktopApp")
├── build.gradle.kts        # 顶层，所有插件 apply false
├── gradle.properties       # jvmargs / android.useAndroidX / kotlin.code.style（不写代理）
├── gradle/libs.versions.toml
├── gradlew / gradlew.bat / gradle/wrapper/
├── local.properties        # sdk.dir=/Users/youky/Library/Android/sdk
├── gw                      # 带代理参数的构建入口（chmod +x）
├── .gitignore
│
├── shared/                        ← 唯一放共享代码的模块：KMP + Compose + Room
│   ├── build.gradle.kts
│   ├── schemas/                   # Room 导出 schema（必填，否则 Room 插件报错）
│   └── src/
│       ├── commonMain/
│       │   ├── composeResources/files/seed_questions.json
│       │   └── kotlin/com/interview/app/
│       │       ├── App.kt                 # 根 @Composable，NavHost + 主题，供三壳调用
│       │       ├── di/AppContainer.kt     # 手写 DI（无 Koin）
│       │       ├── domain/{Category.kt, Question.kt}
│       │       ├── data/db/{QuestionEntity.kt, QuestionDao.kt, AppDatabase.kt, DatabaseBuilder.kt}
│       │       ├── data/seed/SeedLoader.kt
│       │       ├── data/QuestionRepository.kt
│       │       └── ui/{theme,home,list,detail}/…
│       ├── androidMain/kotlin/…/DatabaseBuilder.android.kt
│       ├── jvmMain/kotlin/…/DatabaseBuilder.jvm.kt
│       └── iosMain/kotlin/…/{DatabaseBuilder.ios.kt, MainViewController.kt}
│
├── androidApp/                    ← 纯 Android 壳，可在 Studio 里直接 Run/Debug
│   ├── build.gradle.kts           # com.android.application + compose 编译器插件
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── kotlin/com/interview/android/{MainActivity.kt, InterviewApplication.kt}
│       └── res/{values/themes.xml, mipmap-*/ic_launcher.png, xml/…}
│
├── desktopApp/                    ← 桌面壳（JVM），macOS/Windows 共用
│   ├── build.gradle.kts           # kotlin("jvm") + jetbrains compose + compose 编译器插件
│   └── src/jvmMain/kotlin/com/interview/desktop/main.kt
│
└── iosApp/                        ← Xcode 壳工程（非 Gradle）
    ├── iosApp.xcodeproj/project.pbxproj
    └── iosApp/{iOSApp.swift, ContentView.swift, Info.plist, Assets.xcassets}
```

**为什么 Android 有独立模块而桌面/iOS 也需要壳**：`shared` 只产出中间产物（AAR 逻辑 / framework / klib），三个平台各自还需要一个「入口壳」来完成启动与打包——Android 用 Manifest+Activity，桌面用 `main()`+窗口，iOS 用 Swift+Xcode 签名。

- `androidApp`：`implementation(projects.shared)`，AGP 会自动挑选 `shared` 的 android 目标；`MainActivity.onCreate { setContent { App() } }`
- `desktopApp`：`implementation(compose.desktop.currentOs)` + `implementation(projects.shared)`；`compose.desktop { application { mainClass = "com.interview.desktop.MainKt" } }`
- `iosApp`：`shared` 用 `iosArm64/iosSimulatorArm64` + `binaries.framework { baseName = "ComposeApp"; isStatic = true }`；Xcode 工程通过 `embedAndSignAppleFrameworkForXcode` 拉 framework
- **Compose 编译器插件（2.4.10）必须在 `shared`、`androidApp`、`desktopApp` 三个模块都挂**，只挂一处会报 "composable 调用缺少编译器插件"

`shared` 的 targets：`androidTarget()`、`jvm()`（KSP 配置名 `kspJvm`）、`iosArm64()`、`iosSimulatorArm64()`。

---

## 4. Room KMP 关键配置（最易踩坑处）

- Room 的 KSP 与 Gradle 插件**只配在 `shared`**（`@Database` 类在 commonMain）；`androidApp`/`desktopApp` 不需要 KSP。
- `shared/build.gradle.kts` 应用 `com.google.devtools.ksp` + `androidx.room`；`room { schemaDirectory("$projectDir/schemas") }` **必填**。
- KSP 必须**按 target 分别挂**，`ksp(...)` 只对 Android 生效：
  ```kotlin
  dependencies {
      add("kspAndroid", libs.androidx.room.compiler)
      add("kspJvm", libs.androidx.room.compiler)
      add("kspIosArm64", libs.androidx.room.compiler)
      add("kspIosSimulatorArm64", libs.androidx.room.compiler)
  }
  ```
- `commonMain` 依赖 `room-runtime` + `sqlite-bundled`（不用平台 SQLite，避免各端版本漂移）。
- 数据库类必须写在 commonMain：
  ```kotlin
  @Database(entities = [QuestionEntity::class], version = 1)
  @ConstructedBy(AppDatabaseConstructor::class)
  abstract class AppDatabase : RoomDatabase() { abstract fun questionDao(): QuestionDao }

  @Suppress("KotlinNoActualForExpect")
  expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
      override fun initialize(): AppDatabase
  }
  ```
  `expect object` **不要手写 actual**，由 KSP 生成；漏 `@Suppress` 会编译报错。
- 统一构建入口：`.setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()`。KMP 下**不会**自动给 IO 调度器，漏掉会在主线程查库。
- 各端路径：Android `Room.databaseBuilder(ctx, AppDatabase::class.java, ctx.getDatabasePath("interview.db").absolutePath)`；JVM `Room.databaseBuilder<AppDatabase>(databasePath = "${System.getProperty("user.home")}/.interview/interview.db")`（需先 mkdirs）；iOS `"${NSHomeDirectory()}/interview.db"`。

---

## 5. 数据模型与查询

`QuestionEntity`：`id`(PK autoGenerate)、`category`、`title`、`summary`、`content`、`answer`、`isBuiltIn`、`createdAt`、`updatedAt`；`@Index("category")`。

DAO（分页用 SQL `LIMIT/OFFSET`，全部返回 `Flow`）：
- `pageByCategory(category, keyword, limit, offset)` — `WHERE category = :category AND (:keyword = '' OR title LIKE '%'||:keyword||'%' OR content LIKE '%'||:keyword||'%' OR answer LIKE '%'||:keyword||'%') ORDER BY id LIMIT :limit OFFSET :offset`
- `countByCategory(category, keyword)` — 同 WHERE，`SELECT COUNT(*)`，算总页数
- `observeById(id)` / `insert` / `update` / `deleteById` / `countAll` / `insertAll` / `deleteBuiltIn`

**不做 FTS**：200~1000 行规模下 `LIKE` 完全够用；Room KMP 的 FTS 需额外 content entity 与触发器，还要确认 bundled SQLite 的 FTS 编译开关，不值这个复杂度。

---

## 6. UI 与导航

- 导航：`navigation-compose` 2.9.2，`@Serializable` 类型安全路由（`Home` / `QuestionList(category)` / `QuestionDetail(id)`，新增用 `id = -1L`）。
- 状态：`ListViewModel(category)`、`DetailViewModel(id)`，用 `viewModel {}` 工厂注入 repository；对外暴露 `StateFlow<UiState>`。
- **Home**：2×2 分类卡片网格，每张卡显示分类名 + 题目数（来自 `countByCategory`）。
- **List**：顶部搜索框（**300ms debounce**，输入变化时 **page 重置为 0**）；`LazyColumn` 卡片（标题加粗 + 描述 2 行省略）；底部分页条「上一页 / 第 X / Y 页 / 下一页」，pageSize = 10；右下 FAB 新增。用 `combine(keyword.debounce, page)` + `flatMapLatest` 驱动 DAO Flow。
- **Detail**：查看态展示问题正文 + 答案（可滚动、可选中）；右上「编辑」切换编辑态（标题/描述/问题/答案四个输入框）+ 保存/取消；删除带确认弹窗。新增复用同一屏的 new 模式。
- 主题：Material 3，跟随系统深浅色。

---

## 7. 题库种子数据（200 题）

- 形式：`shared/src/commonMain/composeResources/files/seed_questions.json`，`Res.readBytes("files/seed_questions.json")` + kotlinx-serialization 解析，首启动 `countAll() == 0` 时事务批量插入（`isBuiltIn = 1`）。
  > 选 JSON 而非 Kotlin 源码：200 条硬编码在 `val`/函数里会撞 JVM 方法体 64KB 上限，需拆成一堆小函数，且以后加到 400 题更痛。
- 分类各 ~50 题，真实中文内容，答案 100–300 字：**前端**（JS/CSS/浏览器/框架/工程化/性能）、**Android**（四大组件/Kotlin/协程/Compose/内存与性能/构建）、**iOS**（Swift/内存管理/GCD/UIKit+SwiftUI/启动优化）、**鸿蒙**（ArkTS/ArkUI/Stage 模型/分布式/DevEco）。
- 分 4 批写（每批一个分类），避免单次改动过大。
- 「恢复内置题库」入口：`deleteBuiltIn()` 后重新插入，防误删。

---

## 8. 构建与验证（仅编译 + 打包 APK）

```
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gw projects                          # 先确认四个模块都被识别
./gw :androidApp:assembleDebug         # Android：Room KSP + Compose 编译 + 资源打包 → 可安装 APK
./gw :desktopApp:compileKotlin         # 桌面（Windows/macOS 共享同一份 JVM 代码）
```

- **绝不执行 `./gradlew build`**：会触发 iOS 原生编译/链接，本机无 Xcode 必然失败。iOS 只做代码与工程脚手架。
- `desktopApp` 的任务名可能因 module 名带 `-` 而变体，若不确定先 `./gw :desktopApp:tasks --all | grep -i run` 反查。
- 不做原生安装包：JBR 缺 `jpackage`；Windows 的 `.msi`/`.exe` 只能在 Windows 上打。README 里写清这两点与 Windows 上的打包命令。

---

## 9. 风险与对策（按严重度排序）

| # | 风险 | 对策 |
|---|---|---|
| R1 | 代理不稳 / 首次依赖下载量大（CMP 插件、Kotlin 2.4.10、Room 均未缓存） | 统一走 `gw` 带 `-D` 代理；失败时先跑轻任务定位是网络还是配置，重试而不是改版本 |
| R2 | `compileSdk 37` 与 `platforms;android-37.0` 目录名（含 minor）在 AGP 侧解析异常 | AGP 9.2 官方声明支持到 API 37.0；若报错退 `compileSdk 36` + CMP 1.11.1 |
| R3 | Room KSP 多 target（漏 target、`expect object` 报错、schemaDirectory 未设） | 严格按第 4 节；本机只编译 android + jvm，iOS 的 KSP 配置写全但不执行 |
| R4 | Kotlin 2.4.10 + AGP 9.2.0（内部 KGP 依赖 2.3.10）组合警告 | 新 KGP 配旧 AGP 通常兼容；若报错升 AGP 至 9.3.2（需确认 Gradle 最低版本，可能要下载新 wrapper） |
| R5 | 多模块下 Compose 编译器插件漏挂 / `androidApp` 未解析到 `shared` 的 android 目标 | 三个模块都挂 `org.jetbrains.kotlin.plugin.compose`；`androidApp` 用 `implementation(projects.shared)` 让 AGP 自动选目标 |
| R6 | 手写的 `iosApp/project.pbxproj` 无法本地验证（无 Xcode） | 按官方 KMP 模板结构写，README 注明：若 Xcode 打不开，新建工程后把 Swift 源文件与 framework 链接配置接上 |
| R7 | 桌面 KSP 配置名猜错（`kspJvm` vs `kspDesktop`） | `shared` 用 `jvm()` 而非 `jvm("desktop")`，配置名为 `kspJvm`；若报未知配置，用 `./gw :shared:tasks --all` 反查 |

---

## 10. 执行顺序

1. 装 `platforms;android-37.0`；生成 wrapper；写 `gw`、`local.properties`、`.gitignore`
2. `settings.gradle.kts`（include 三个 Gradle 模块）+ 顶层 `build.gradle.kts` + `gradle/libs.versions.toml` + `gradle.properties`
3. `shared/build.gradle.kts`（targets / 依赖 / KSP 多 target / room 插件 / android 块 / framework 配置）
4. `androidApp/build.gradle.kts` + `desktopApp/build.gradle.kts`
5. **先跑 `./gw projects` 与一次空壳编译验证配置可解析**（尽早暴露 R1/R2/R4/R5）
6. 数据层：Entity → DAO → AppDatabase → 三端 DatabaseBuilder actual → Repository
7. 种子 JSON 分 4 批写入 + `SeedLoader`
8. UI：theme → App/NavHost → Home → List（分页+搜索+FAB）→ Detail（查看/编辑/保存/删除）
9. 三端入口：androidApp 的 MainActivity+Manifest+res、desktopApp 的 main.kt、iosMain 的 MainViewController + `iosApp/`
10. 验证：`:androidApp:assembleDebug`、`:desktopApp:compileKotlin`，修至通过
11. `README.md`（四端如何运行/打包、jpackage 与 Windows 打包说明、代理注意事项）
12. 追加工作记忆到 `.workbuddy/memory/2026-08-30.md`；若流程可复用则用 SkillManage 存为 skill
