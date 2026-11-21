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
- **端侧推理安卓端已迁 LiteRT-LM**（2026-11-11 完成）：原 `mediapipe = "0.10.35"`
  （`LlmInference` / `LlmInferenceSession` 类级 `@Deprecated`、`javap -v` 确认无 `since`/`forRemoval`、
  解包 aar 后 `llminference` 包内无替代类）替换为 `litertlm = "0.18.0"`
  （`com.google.ai.edge.litertlm:litertlm-android`，声明在 `core/data` 的 `androidMain`，jvm/iOS 不受影响）。
  为什么当初「不能升 1.x」：MediaPipe 1.0 release notes 写 "Remove iOS and Android LLM Inference Engine"，
  且 0.10.35 包内无替代类 ⇒ 只能换库，不能升版本。
  **关键事实**：LiteRT-LM 读的是 **`.litertlm`**（不是 MediaPipe 的 `.task`），所以默认模型文件、下载源、
  加载 API 全变了；`OnDeviceEngine.android.kt` 已用 `Engine`/`Conversation`/`SamplerConfig` 重写，
  引擎长驻+每轮新会话的结构、Mutex 串行、generating/unloadRequested 延迟释放、cancel 中断都保留。
  后端默认 **CPU**（`Backend.CPU()`，避免 GPU 所需的 manifest `<uses-native-library>` + ABI 检查）。
  **已完成**：`libs.versions.toml` 换成 litertlm、`build.gradle.kts` androidMain 换依赖、
  `OnDeviceEngine.android.kt` 重写、`./gw :androidApp:assembleDebug :desktopApp:compileKotlin` **BUILD SUCCESSFUL**
  （用真实 litertlm 0.18.0 aar 抓 API 签名，已修正 `SamplerConfig` 参数：`topK:Int, topP:Double, temperature:Double, seed:Int`）。
  **必须真机核对（此环境无法验证）**：① `.litertlm` 下载 URL/文件名（HF litert-community/Qwen2.5-0.5B-Instruct，国内可能不通需改 ModelScope 镜像）；② 是否对 prompt 重复套 ChatML 模板；③ cancel 中断是否真生效；④ CPU 速度是否可接受（GPU 提速需补 manifest）。iOS 端侧仍是 `NotImplementedError` 占位，未动。

## AGP 与 Gradle 的最小版本绑定（2026-11-17 实证，别再被 IDE 卡住）

**AGP 里写死了一个最低 Gradle 版本**，位置 `com.android.build.gradle.internal.plugins.VersionCheckPlugin`
的 `GRADLE_MIN_VERSION` 常量。用 `javap -c` 的 `<clinit>` 里 `GradleVersion.version("x.y.z")` 就能读到：

| AGP | `GRADLE_MIN_VERSION` |
|---|---|
| 9.2.0 | **9.4.1**（正好等于项目原 wrapper，所以当时能跑） |
| 9.5.1 | **9.6.0** |

⇒ **升 AGP 9.5.1 必须同时把 wrapper 升到 9.6.0**，否则配置阶段直接抛
`Minimum supported Gradle version is 9.6.0. Current version is 9.4.1.`。
IDE 的 AGP Upgrade Assistant 卡住，多半就卡在这一步的**分发包下载**上：
`services.gradle.org` 会 307 → `github.com/gradle/gradle-distributions/releases` → `release-assets.githubusercontent.com`，
实测只有 **237 KB/s**，而 `gradle-9.6.0-bin.zip` 是 **140,681,093 字节**（134 MB）。

### 解法：把分发包预置进 wrapper 缓存（不依赖 IDE、不改镜像）

```bash
# 1) 算 hash（= md5(distributionUrl) 的 BigInteger(1,md5).toString(36)）
python3 -c "import hashlib;d=hashlib.md5(b'https://services.gradle.org/distributions/gradle-9.6.0-bin.zip').digest();n=int.from_bytes(d,'big');s='';a='0123456789abcdefghijklmnopqrstuvwxyz'
while n: n,r=divmod(n,36); s=a[r]+s
print(s)"
# 自校验：9.4.1 算出来应是 arn2x92ynaizyzdaamcbpbhtj（已与现目录核对一致）

# 2) 镜像下载 + 解压 + 打 .ok 标记
D=~/.gradle/wrapper/dists/gradle-9.6.0-bin/<hash>
curl -L https://mirrors.cloud.tencent.com/gradle/gradle-9.6.0-bin.zip -o $D/gradle-9.6.0-bin.zip
# 腾讯镜像实测 25.8 MB/s，5 秒下完（GitHub 那路 237 KB/s 要 10 分钟且会断）
cd $D && unzip -q gradle-9.6.0-bin.zip && touch gradle-9.6.0-bin.zip.ok

# 3) 改 wrapper properties 指到 9.6.0，distributionUrl 保持官方地址（本地已有缓存，不会联网）
./gw --version   # 应秒回 Gradle 9.6.0
```

**关键**：`gradle-9.6.0-bin.zip.ok` 这个空文件是 Gradle 判断「已装好」的依据，
不建它则即使 zip 和目录都在，wrapper 仍会重新下载。
`distributionUrl` 不用改成镜像——改了会让团队/CI 依赖第三方站点，预置缓存更干净。

### 升级顺序（必须分两步验证，否则出错分不清是谁）

1. 先只升 wrapper（AGP 不动）→ `./gw :androidApp:assembleDebug :desktopApp:compileKotlin`
   ⇒ 验证 Gradle 大版本不破坏 AGP 9.2.0 的配置阶段
2. 再改 `agp = "9.5.1"` → `--rerun-tasks` 全量重编 ⇒ 本次实测 **1m58s 通过，零告警**，
   `:shared:compileKotlinIosSimulatorArm64` 13s 通过
3. IDE 侧收尾：不要再用 Upgrade Assistant，直接 `File → Sync Project with Gradle Files`
   （它看到 wrapper 属性和缓存都已就位，不会再卡下载）

> AGP 的 jar 本身很快：`dl.google.com` 直连 **12 MB 秒下**。所以「AGP 下载慢」基本不成立，
> 慢的永远是 Gradle 分发包那一条 GitHub 链路。
