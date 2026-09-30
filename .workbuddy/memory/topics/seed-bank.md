# 主题：种子题库与双语内容（细节层）

> `../MEMORY.md` 只留规则；本文件是答案格式、批量流程与校验方法。改题库内容时读这份。

## 一、答案标准：四段式面试稿（全 6 分类已达标）

1. `**一句话**` —— 一句话结论；
2. 4~5 条 `- **加粗小标题**：说明`；
3. 一个**顶层代码块**（android → `kotlin`、frontend → `javascript`、系统设计 → `text`）；
4. `**加分点**`。

英文版本对应 `**In one sentence**` / `**Bonus points**`。
每题 **800~1200 字**。

**格式硬约束**：
- **禁止用表格** —— `MarkdownText` 是自写 GFM 子集，不支持表格，表格会被逐子节点渲染成一堆散行；
  对比内容改用列表。
- **英文答案必须零 CJK**（EN 文件里出现汉字即回归）。
- 中英不得串味：zh 里不许有 `**In one sentence**`，en 里不许有 `**一句话**`。

## 二、批量流程

用技能 `bilingual-seed-batch`：并行子代理翻译 / 修复 + 中英配对 key + 启动自动同步 + 构建校验。

**改动纪律**：
- 只替换 `summary` / `answer`（`content` 可不动）；
- `key` / 顺序 / `title` / `category` **逐位不变**；
- **改种子 `title` 会重复导入，禁止**（去重键是 `(category, title, lang)`）。

**收尾校验**：`git show HEAD:<seed 文件>` 取出改前的 title 序列，与改后逐位比对。

## 三、种子同步机制（`SeedLoader` / `QuestionRepositoryImpl`）

- 种子放 `core/data/src/commonMain/composeResources/files/seed_<分类>.json`（英文侧 `_en` 后缀），
  **首启动导入**。
- 增量补录按 **(category, title, lang)** 三元组；内容不一致时自动刷新，
  但 `userModified = 1` 的行**跳过**（用户手动改过的不覆盖）。
- **去重键必须带 category**：frontend 与 harmony 都有「Promise 与 async/await」，
  只按 title + lang 建索引会让两条种子命中同一行、每次启动互相覆盖。
- 「恢复内置题库」＝ 先清掉所有内置题，再按最新种子重新导入。

## 四、双语数据库结构

题库双语靠**行级 `lang` 字段 + `pairKey`** 配对（不是一张表两列）。
i18n 文案（UI 字符串）走 `AppStrings` 类型安全对象 + CompositionLocal，与题库双语是两套机制。
