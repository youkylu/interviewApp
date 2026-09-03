# 面试题库 (InterviewApp) — Compose Multiplatform

跨平台面试题 App，覆盖 **Windows / macOS / Android / iOS** 四端。首页选择分类（前端 / Android / iOS / 鸿蒙），
进入分页 + 搜索的题目卡片列表，点卡片看详情（问题内容 + 答案），可编辑保存，列表可新增题目。
数据用 **Room KMP** 本地存储，内置 **245 道真实中文题**。

## 技术栈

| 组件 | 版本 |
| --- | --- |
| Kotlin | 2.4.10 |
| Compose Multiplatform | 1.12.0 |
| Android Gradle Plugin | 9.2.0 |
| Gradle | 9.4.1 |
| Room KMP | 3.0.2（androidx.room3，KMP 优先重写） |
| BundledSQLite | 2.7.0 |
| navigation-compose (CMP) | 2.9.2 |
| lifecycle-viewmodel-compose | 2.11.0 |
| KSP | 2.3.11 (须匹配 Kotlin 2.4.x) |

## 模块结构

```
interview/
├── shared/            # 公共逻辑：data(Entity/DAO/Database/Repository/SeedLoader) + ui(主题/导航/首页/列表/详情) + di(AppContainer)
│   └── src/commonMain/composeResources/files/   # 4 个种子 JSON（frontend/android/ios/harmony）
├── androidApp/        # Android 入口（Application + MainActivity）
├── desktopApp/        # 桌面 JVM 入口（可打包 Windows/macOS/Linux）
└── iosApp/            # Xcode 工程脚手架 + shared 导出的 iOS framework
```

依赖注入为手写 `AppContainer`（不引入 Koin）；状态用跨平台 ViewModel + `StateFlow`；
导航用 navigation-compose + `@Serializable` 类型安全路由。

## 构建与运行

### 前置环境
- JDK 21（推荐 Android Studio 自带 JBR：`/Applications/Android Studio.app/Contents/jbr/Contents/Home`）
- Android SDK，`compileSdk = 37`（需安装 `platforms;android-37.0`）
- **必须用项目根的 `./gw` 脚本构建**：它会用空值覆盖 `~/.gradle/gradle.properties` 里钉死的失效代理端口 12334，
  本机直连互联网即可。请勿改动全局 gradle.properties。

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

### Android
```sh
./gw :androidApp:assembleDebug
# 产物：androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

### 桌面（macOS / Windows / Linux）
```sh
./gw :desktopApp:compileKotlin                 # 仅编译验证
./gw :desktopApp:packageDistributionForCurrentOS   # 打包为当前系统的安装包
# 产物：desktopApp/build/compose/binaries/...
```
> 打包 dmg / exe / msi 依赖 **jpackage**。Android Studio 自带 JBR 不含 jpackage，
> 仅编译可用 JBR；若要出原生安装包，请改用带 jpackage 的 JDK（如 Oracle JDK / Azul Zulu）。

### iOS
- 需 macOS + Xcode（本机未安装，未做编译验证）。
- 先生成 framework：`./gw :shared:compileKotlinIosArm64`（或 SimulatorArm64）。
- 用 Xcode 打开 `iosApp/iosApp.xcodeproj` 运行（deployment target 16.0，bundleId `com.interview.ios`）。

> ⚠️ **不要执行 `./gradlew build`**：会触发 iOS 原生编译，无 Xcode 必然失败。验证只用 `:androidApp:assembleDebug` 与 `:desktopApp:compileKotlin`。

## 内置题库

- 245 道真实中文题：前端 59 / Android 67 / iOS 65 / 鸿蒙 54。
- 种子 JSON 放在 `shared/src/commonMain/composeResources/files/`，首启动通过
  `Res.readBytes("files/<name>.json")` 导入（仅库为空时导入）。
- 所有内置题**可改可删**；首页右上角「恢复题库」可一键重新导入内置题（防误删丢失）。

## 已踩的坑（CMP 1.12.0 专项）

1. **material3 无 stable**：`org.jetbrains.compose.material3:material3` 在 1.12.0 仅发布 `1.12.0-alpha03`，
   已在版本目录中单独钉到该 alpha；其余 compose 库保持 `1.12.0` stable。
2. **内置图标缺失**：`material-icons-extended` 在 CMP 组 `org.jetbrains.compose.material` 最高仅 1.7.3，
   与 compose 1.12.0 不匹配。为保证四端一致构建，UI 未引用图标库，统一改用文字按钮（返回 / 保存 / 编辑 / 删除 / 新增）。
3. **activity-compose 版本**：`androidx.activity:activity-compose:1.13.0` 不存在，实际可用 `1.10.1`。
4. **Res 包名**：Compose Resources 生成的 `Res` 对象包名为 `interviewapp.shared.generated.resources.Res`
   （非 `org.jetbrains.compose.resources.Res`），`readBytes` 为公开挂起函数，无需 experimental opt-in。
5. **桌面源集**：desktopApp 是纯 Kotlin-JVM 模块，源码须放 `src/main/kotlin`（不是 KMP 的 `src/jvmMain/kotlin`）。
6. **JVM target 不一致**：desktopApp 的 `compileJava` 默认 21（JBR），Kotlin 需对齐为 `JVM_21`。

## 当前验证范围

本机已验证：`:shared` 的 Android / JVM 编译、`:androidApp:assembleDebug`（产出 17MB APK）、
`:desktopApp:compileKotlin`。iOS 仅生成 Xcode 脚手架，未编译。
