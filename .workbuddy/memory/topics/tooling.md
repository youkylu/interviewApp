# 主题：工具链、查 API、技能与市场（细节层）

> `../MEMORY.md` 只留清单；本文件是命令、坑与取证方法。

## 一、查「某个 API 到底存不存在 / 是否实验」的快办法

比跑完整构建快得多：从 Gradle 缓存直接抠构件。

```
# Compose 侧
~/.gradle/caches/modules-2/files-2.1/androidx.compose.<域>/<模块>-android/<版本>/*/*.aar
  → 取内层 classes.jar → javap -classpath <jar> <FQCN>
# 是否 opt-in
javap -v <FQCN> | grep -i Experimental
# Kotlin Multiplatform / 库源码
~/.gradle/caches/modules-2/files-2.1/<group>/<artifact>/<ver>/*/…-sources.jar → 解压看 commonMain/
```

已验证的结论：
- `LineBreak.Heading` / `LineBreak.Paragraph` 存在，且**不是实验 API**；
- `TextStyle.fontFeatureSettings` 是 **`String?` 属性**（**没有** `FontFeatureSettings` 类）；
- `TopAppBarColors` 在 1.12.0-alpha03 里是 `@Immutable` 且有 `equals`。

**查 markdown 库**：`org.jetbrains/markdown-jvm/<ver>/…-sources.jar` 解压看
`commonMain/org/intellij/markdown/…`。
0.7.x 的 `String` 重载与单参构造器都标着作者注释 `// To keep the ABI compatibility.`（纯垫片）。
**两个反直觉点**：
1. 传参要显式声明 `val source: CharSequence = text` —— 重载决议看**静态类型**，
   声明成 `String` 照样绑回弃用重载（`as CharSequence` 会换来 `USELESS_CAST` 告警）；
2. `MarkdownParser(flavour)` 单参写法会选中**弃用**的那个构造器 ——
   Kotlin 重载决议里「需要更少默认参数」的候选更优，单参构造需要 0 个默认值、主构造需要 2 个。
   要具名参数命中主构造。

**扫描全图弃用告警必须加 `--rerun-tasks`**：增量构建下这些 compile task 多为 `UP-TO-DATE`，
告警根本不会重打印，不加重跑就会得出「零告警」的假结论。
```
./gw :androidApp:assembleDebug :desktopApp:compileKotlin :shared:compileKotlinIosSimulatorArm64 \
  --rerun-tasks 2>&1 | grep -E "^w: file:.*(deprecat|Deprecat)"
```
完整方法论已固化成技能 `deprecated-api-cleanup`。

**BSD grep 不支持 `\|` 交替**（静默返回空，白跑一轮）—— 用 `-E` 或多模式。

## 二、本项目自建技能（`~/.workbuddy/skills/`，用户级）

- `compose-recomposition-optimize` — 重组/内存抖动优化流程（先读 compiler reports，再动手）。
- `compose-kmp-leak-audit` — 内存与资源泄漏审计（生命周期持有链模型）。
- `compose-design-system-tokens` — 把硬编码样式收敛成 design tokens。
- `deprecated-api-cleanup` — 弃用 API 清理（全图扫描 → sources 判断是否 ABI 垫片 →
  `javap` 看弃用落点与 `forRemoval` → 查替代类是否在同一构件 → 能等价的改、不能的写成保留项）。
- `bilingual-seed-batch` — 双语种子题库批量翻译/修复流程。

## 三、外部设计类技能（都已装在用户级）

- `ui-ux-design-system` — 定方向：五域检索 + 反模式过滤。
  本品类（开发者工具）的反模式是**「AI 紫粉渐变」**，渐变只走 indigo→violet 冷区。
- `apple-design` — 定动效：WWDC 弹簧参数表 + 动量投射 `project()`（滚动 0.998 / 干脆 0.99）
  + 橡胶边界。
- `zxh-make-interfaces-feel-better` — 定细节：同心圆角、图标光学对齐、边框 vs 阴影分工、
  换行、等宽数字、热区 40/44、按压 0.96。纯 CSS 语境，但每条都能翻成 Compose（映射表见 `compose.md`）。

## 四、技能发现入口与审包

- **内置市场**用 `workbuddy_marketplace_skill`，**只支持单关键词**（多词查询返回 0）。
- SkillHub 的 `lightmake.site` 语义搜索**已失效**（任何查询返回同一批热门技能、score 恒 0.05），
  **别用**。
- **装完必须审包**：
  1. 文件名是否用了 U+2011 非断行连字符（手敲路径必然失败）；
  2. `@references/…` 是否真能解析、参考文件是否有实质内容 ——
     踩过一个包声称的 WWDC 规则文件与评审模板**逐字节相同**，等于空壳。

## 五、工具使用的通用坑（本项目实测）

- **`grep -rn` / `find` 直接扫仓库根会爆**：走进 `build/` 与整个 Gradle 缓存，
  进程被 SIGTERM（exit 137）。用 Grep / Glob 工具 + 限定 `**/src/**/*.kt` 与具体 `path=`。
- **`java` 跑 Kotlin 代码时 `-cp` 不要带 `kotlin-stdlib-…-all.jar`**：
  会 shadow/缺失类 ⇒ `NoClassDefFoundError: kotlin/jvm/internal/Intrinsics`。用普通 jar。
- **xcodebuild 需要沙箱豁免且必须前台**（详见 `build.md`）。
- **临时脚本放 `/tmp`**，用完不必回收；`docs/` 只放报告。
