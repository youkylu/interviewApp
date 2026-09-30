# 主题：构建、iOS、依赖版本（细节层）

> `../MEMORY.md` 只留铁律与指针；本文件是执行细节与证据。改动构建/依赖时读这份。

## Gradle / 环境

- **必须用项目根 `gw` 脚本**：它置空四个 `-Dhttp(s).proxyHost=Port`（覆盖
  `~/.gradle/gradle.properties` 里失效的代理端口 12334）。用户**不想改那个全局文件**，
  所以别建议「把 gradle.properties 改对」。
- `JAVA_HOME` = `/Applications/Android Studio.app/Contents/jbr/Contents/Home`
  （JDK 21；该 JDK **无 jpackage**，桌面打包要用别的方式）。
- **不要跑 `./gradlew build`**：会连带触发 iOS 原生编译。日常验证用
  `./gw :androidApp:assembleDebug :desktopApp:compileKotlin`；涉 commonMain 改动再按目标补
  `:core:ui:compileKotlinIosSimulatorArm64` / `:feature:chat:compileKotlinIosSimulatorArm64` 等。
- **Android 变体任务名不是 `compileDebugKotlinAndroid`**：写错会得到 `BUILD FAILED in 1s`
  （任务不存在），别误判成代码错。
- KSP 必须匹配 Kotlin：2.4.x → KSP `2.3.11`。
- **KMP 源集用 `files()` 引 jar 在 Android Studio 索引里不可靠** → 改用仓库内 Maven
  `core/data/libs-repo/`（jar + pom 一起放），并在 settings 的 `dependencyResolutionManagement`
  里加 `maven { url = uri(file("core/data/libs-repo")) }`。
  注意版本目录的 `PREFER_SETTINGS` 必须在 **settings** 里声明。
  `.gitignore` 里已有 `*.jar` 规则，**要按路径加白名单**否则库文件提交不上去。

## iOS 构建

前置：`export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer`
（机器上 `xcode-select` 仍指向 CommandLineTools，**没动全局**，所以这条 export 不能省）。

```
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator \
  -configuration Debug -destination 'generic/platform=iOS Simulator' \
  ARCHS=arm64 ONLY_ACTIVE_ARCH=YES build
```

- **必须显式 `ARCHS=arm64`**：工程只声明了 `iosSimulatorArm64`（没有 iosX64），
  而 generic destination 默认会带上 x86_64 ⇒ 报 `Unknown iOS simulator arch`。
- **xcodebuild 必须沙箱豁免**（它要写 `~/Library/Developer/Xcode/DerivedData`）；
  **后台跑必然失败，只能前台**。
- Gradle 侧想分步验证：`:shared:compileKotlinIosSimulatorArm64`、
  `:shared:linkDebugFrameworkIosSimulatorArm64`。
- Xcode 工程结构：Run Script phase（`cd "$SRCROOT/.."` + **显式 export JAVA_HOME**，
  因为 Xcode 的 PATH 里没有 java）调用 `./gw :shared:embedAndSignAppleFrameworkForXcode`；
  必须 `ENABLE_USER_SCRIPT_SANDBOXING = NO`；Swift 源文件在 `iosApp/iosApp/`。
- **手写 pbxproj 时，project 与 target 必须挂两个不同的 `XCConfigurationList`**：
  指错会让 `SWIFT_VERSION` / `INFOPLIST_FILE` 全部静默失效。

### Kotlin/Native 两个必知

1. `Dispatchers.IO` **是 JVM-only**（Native 上为 internal，commonMain 引用即编译失败）
   → 统一走 `platformIoDispatcher`（expect/actual，iOS 侧退化为 `Default`）。
2. ObjC **category** 方法（如 `NSLocale.preferredLanguages`）生成为**包级扩展**，
   必须 `import platform.Foundation.preferredLanguages` —— 与「挂在 companion 上的普通类属性」
   （如 `standardUserDefaults`）写法不同。用 `klib dump-metadata` 排查符号归属。

## 依赖版本细节（CMP 1.12.0 / 端侧推理）

- `compose.material3` 钉 **`1.12.0-alpha03`**：1.12.0 线没有 stable，Maven 上最高 stable 只有 1.9.0。
  不引 material-icons-extended（最高 1.7.3）⇒ 图标全部自绘在 `AppIcons.kt`。
- **CMP 没有 BOM**：JetBrains 不发布 compose-bom（实测 404）。1.12.0 废弃 `compose.*` 访问器后，
  版本对齐靠「toml 里 `composePlugin` 一个 version ref 喂 5 个构件」＝人工 BOM。
  material3 alpha03 依赖 1.12.0-beta01，Gradle 取高升到 1.12.0 stable，兼容。
- **`kotlin { android { androidResources.enable = true } }` 必配** ——
  CMP-9547：AGP 9 下 composeResources 不会被拷进 Android assets，运行期抛 `MissingResourceException`。
- `packageOfResClass` 只填**包名**；读 composeResources 的模块要额外加
  `compose.runtime` + `compose.components.resources`。
- 桌面纯 JVM 模块源码放 `src/main/kotlin`；Kotlin 用 `JVM_21`。
  expect class 用 actual typealias 指向抽象类时，**expect/actual 两边都必须写 `abstract class`**。
- **material3 1.12 的 TopAppBar 配色只剩一个工厂**：`TopAppBarColors` 由 5 字段扩到 6
  （+`subtitleContentColor`），`topAppBarColors` / `centerAlignedTopAppBarColors` /
  `mediumTopAppBarColors` / `largeTopAppBarColors` 四合一为
  **`TopAppBarDefaults.topAppBarColors(...)`**（后三个标 `@Deprecated(WARNING)`）。
  `CenterAlignedTopAppBar` 的 `colors` 默认值本就是它；它另有个 `@Deprecated(HIDDEN)` 旧重载，
  源码可见的是带 `contentPadding` 的那个。
  **等价性论证**：新函数走 `copy(a..e, subtitleContentColor)`，而 `copy` 内每个字段是
  `takeOrElse { this.xxx }` ⇒ 默认的 `Color.Unspecified` 意为「**沿用源值**」，不是变透明。
  完整记录见 `docs/弃用API清理-2026-09-29.md`。
- **⚠️ `mediapipe = "0.10.35"` 这个 pin 不能升到 1.x**：`LlmInference` / `LlmInferenceSession`
  是**类级** `@Deprecated`（`javap -v` 确认没有 `since` / `forRemoval`），且解包 aar 后
  `llminference` 包里**没有任何替代类** ⇒ 那 8 条告警不是改名能消的。
  LLM Inference API 已进入 **maintenance-only**，官方要求迁到 **LiteRT-LM**，
  v1.0.0 release notes 里写着 "Remove iOS and Android LLM Inference Engine"。
  迁移是**独立任务**，走 `ChatViewModel` 的 `ON_DEVICE` 关键路径，必须真机验证 ——
  不要夹带在任何一次告警清理里做。
