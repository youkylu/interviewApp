# 项目长期记忆：interview（面试题 App）

## 项目定位
Compose Multiplatform 四端面试题 App（Windows / macOS / Android / iOS）。
分类（前端/Android/iOS/鸿蒙）→ 分页+搜索列表 → 详情查看/编辑/保存 → 新增/删除，Room KMP 本地存储。

**当前进度：工程代码已落地并通过 Android + 桌面 JVM 编译验证**（assembleDebug 产出 17MB APK；桌面 Main.kt 已正确编译）。iOS 仅 Xcode 脚手架，未编译。仍不要跑 `./gradlew build`。**

## 已定型的技术选型（勿再反复讨论）
- 数据库 **Room KMP 3.0.2（包名 `androidx.room3`）**。2026-09-02 从 2.8.4 迁移上来，纯机械替换（import 前缀 + 版本 + KSP 处理器 + Gradle 插件），四端编译已验证通过。Room 3.0 是 KMP 优先大重写（协程优先/去 SupportSQLite/新增 JS·WasmJS）；2.8.4 同样能跨四端，迁移主要是面向生态未来。不用 SQLDelight。
- 模块结构 **shared + androidApp + desktopApp + iosApp**（用户明确要求 Android 独立成模块，便于单独调试；不要退回单模块 composeApp）
- 分页用 SQL `LIMIT/OFFSET` + `COUNT(*)`；搜索用 `LIKE`，**不做 FTS**
- 题库种子放 `composeResources/files/seed_questions.json`，首启动导入（不硬编码进 Kotlin，避免 64KB 方法体上限）
- 导航用 CMP 版 navigation-compose + `@Serializable` 类型安全路由；状态用 ViewModel + StateFlow；DI 手写，不引 Koin
- 内置题可改可删，配「恢复内置题库」

## 本机构建约定（重要）
- **必须用项目根的 `gw` 脚本构建**。它把四个代理属性置空（`-Dhttp.proxyHost= -Dhttp.proxyPort= -Dhttps.proxyHost= -Dhttps.proxyPort=`），
  用来覆盖 `~/.gradle/gradle.properties` 里钉死的**失效代理端口 12334**（该文件优先级高于项目级，写 systemProp 无效，只有命令行 `-D` 能覆盖）。
  置空后本机走**直连互联网**（curl 已验证可达 Maven Central / Google Maven）。**用户不希望改动这个全局文件。**
- `JAVA_HOME` 用 `/Applications/Android Studio.app/Contents/jbr/Contents/Home`（JDK 21）。该 JBR **无 jpackage**。
- **不要执行 `./gradlew build`**：会触发 iOS 原生编译，本机无 Xcode 必然失败。
  验证只用 `:androidApp:assembleDebug` 与 `:desktopApp:compileKotlin`。
- 原生安装包限制：macOS 的 dmg 受 jpackage 缺失所限；Windows 的 exe/msi 只能在 Windows 上打。

## CMP 1.12.0 版本坑（复用）
- `compose.material3` 无 stable，版本目录单独钉 `1.12.0-alpha03`，其余 compose 库保持 `1.12.0`。
- `material-icons-extended` 在 `org.jetbrains.compose.material` 组最高仅 `1.7.3`，与 compose 1.12 不匹配 → 不引图标库，UI 用文字按钮。
- `androidx.activity:activity-compose` 无 `1.13.0`，可用 `1.10.1`（Google Maven 有 1.9.3~1.12.1）。
- Compose Resources 生成的 `Res` 包名是 `interviewapp.shared.generated.resources.Res`（非 `org.jetbrains.compose.resources.Res`）；`Res.readBytes("files/x.json")` 为公开挂起函数，无需 experimental opt-in。
- 纯 Kotlin-JVM 桌面模块源码放 `src/main/kotlin`（不是 KMP 的 `src/jvmMain/kotlin`），否则 `compileKotlin` 显示 NO-SOURCE。
- 桌面 `compileJava`(21) 与 `compileKotlin`(17) JVM target 不一致会报错 → Kotlin 设 `JVM_21`。
- KSP 须匹配 Kotlin：Kotlin 2.4.x → KSP `2.3.11`（已验证与 Room 3.0.2 兼容）。
- **【必配，删了就崩】`kotlin { android { androidResources.enable = true } }`**（2026-09-03 修崩溃时加）。
  原因：JetBrains 已知缺陷 **CMP-9547** —— AGP 9 的 `com.android.kotlin.multiplatform.library` 下，
  composeResources 不会自动拷进 Android assets（CopyResourcesToAndroidAssetsTask 缺 outputDirectory），
  运行期必抛 `MissingResourceException`，APK 里 `assets/` 整个为空。
  **任何放 composeResources 的文件（种子 JSON / 图片 / 字符串）都依赖这一行**。
- Room 3.0 的 Gradle 插件 id 是 `androidx.room3`（不是 `androidx.room`），其扩展块是 `room3 { schemaDirectory(...) }`（不是 `room { }`）；`@Database` 里 `exportSchema=false` 可免去提交 schema JSON。Room 3.0 仍要求 `@ConstructedBy`+`RoomDatabaseConstructor`、`setDriver(BundledSQLiteDriver())`、`expect/actual getDatabaseBuilder`，与 2.x 写法一致。

## 用户协作偏好
- 决策类问题倾向直接选推荐项，但会对结构性设计提出质疑并要求改（如否决单模块方案）——设计时应主动解释「为什么这么分」。
- 不喜欢在验证阶段被弹窗/占屏打扰（明确选了「不跑桌面窗口、不启模拟器」）。
