package com.interview.app.data

import com.interview.app.core.common.koinGet
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.interview.app.data.generated.Res
import org.jetbrains.compose.resources.MissingResourceException

/**
 * 内置题库。JSON 放在 core/data/src/commonMain/composeResources/files/，由各端统一读取。
 *
 * 中英文各一份：seed_xxx.json 是中文，seed_xxx_en.json 是英文版。
 * 两个文件**同分类内按数组下标一一配对**（zh[i] 与 en[i] 是同一道题），
 * 导入时写入 pairKey = "分类-下标"，详情页据此做中英对照切换。
 *
 * 为什么用 JSON 资源而不是硬编码进 Kotlin：
 * 几百道题直接写进 .kt 会触发 Kotlin 64KB 方法体上限，且不利于维护。
 */
private const val LANG_ZH = "zh"
private const val LANG_EN = "en"

private val SEED_BASES = listOf(
    "seed_frontend",
    "seed_android",
    "seed_ios",
    "seed_harmony",
    "seed_git",
    "seed_system_design",
)

/** (文件名, 语言) */
private val SEED_FILES: List<Pair<String, String>> =
    SEED_BASES.flatMap { base ->
        listOf("$base.json" to LANG_ZH, "${base}_en.json" to LANG_EN)
    }

@Serializable
private data class SeedQuestion(
    val category: String,
    val title: String,
    val summary: String,
    val content: String,
    val answer: String,
    /** 中英配对键（如 "android-042"），中英文件同 key 即同一道题；老文件缺省时退回数组下标 */
    val key: String = "",
)

/**
 * 启动时的内置题库同步，三条规则：
 * 1. 数据库为空（首次安装）→ 全量导入；
 * 2. 本地没有的题（按 title+lang 判定）→ 增量补录（升级 App 新增题自动到手）；
 * 3. 已有但内容与种子不一致的内置题 → **刷新成最新种子内容**——
 *    但用户手动改过的（userModified=1）一律跳过，保护用户数据。
 *    这样修正题库答案后老用户无需手动「恢复题库」。
 * 另外无论是否改过，pairKey 缺失都会回填（配对关系是元数据，不影响用户内容）。
 */
suspend fun seedIfNeeded() {
    val repo = koinGet<QuestionRepositoryImpl>()
    val seeds = loadAllSeedQuestions()
    if (repo.isEmpty()) {
        repo.insertAll(seeds)
        return
    }
    // 去重键必须带上 category。
    // 不同分类里可能撞出同名题目（库内实例：前端与鸿蒙都有一道「Promise 与 async/await」），
    // 只按 title+lang 建索引时两条种子会命中同一行，于是每次启动同步都拿一个分类的内容
    // 覆盖另一个分类的行——被覆盖的那道题在列表里分类正确、内容却是别人的。
    // 加上分类后各归各位，并且能自愈已被覆盖的历史行。
    val rows = repo.builtInSnapshot().associateBy { Triple(it.category, it.title, it.lang) }
    val missing = mutableListOf<Question>()
    seeds.forEach { seed ->
        val row = rows[Triple(seed.category.id, seed.title, seed.lang)] ?: run {
            missing += seed
            return@forEach
        }
        val contentChanged = row.summary != seed.summary ||
            row.content != seed.content ||
            row.answer != seed.answer
        val keyChanged = row.pairKey != seed.pairKey
        if (!contentChanged && !keyChanged) return@forEach
        if (row.userModified) {
            // 用户改过：只回填配对键，内容保持用户的版本
            repo.backfillPairKey(row.id, seed.pairKey)
        } else {
            // 内容或配对键有变化则整体刷新（DAO 层再兜一道 userModified=0）
            repo.refreshBuiltInContent(
                row.id, seed.title, seed.summary, seed.content, seed.answer, seed.pairKey,
            )
        }
    }
    if (missing.isNotEmpty()) repo.insertAll(missing)
}

suspend fun loadAllSeedQuestions(): List<Question> = loadSeedQuestions()

private suspend fun loadSeedQuestions(): List<Question> = withContext(Dispatchers.Default) {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }
    SEED_FILES.flatMap { (fileName, lang) ->
        readSeedFile(json, fileName).mapIndexed { index, seed ->
            seed.toQuestion(lang, index)
        }
    }
}

/** pairKey 优先用 JSON 里的稳定 key（重排序也不漂移），缺省退回「分类-下标」 */
private fun SeedQuestion.toQuestion(lang: String, index: Int): Question =
    Question(
        category = Category.fromId(category),
        title = title,
        summary = summary,
        content = content,
        answer = answer,
        isBuiltIn = true,
        lang = lang,
        pairKey = key.ifBlank { "$category-$index" },
    )

/**
 * 读取单个种子文件。某一语言的题库尚未提供时（例如英文版还在整理中），
 * 资源文件不存在会抛 MissingResourceException —— 这里视为「暂无该语言题库」直接跳过，
 * 不影响另一种语言的正常使用。
 */
private suspend fun readSeedFile(json: Json, fileName: String): List<SeedQuestion> =
    try {
        val bytes = Res.readBytes("files/$fileName")
        json.decodeFromString<List<SeedQuestion>>(bytes.decodeToString())
    } catch (e: MissingResourceException) {
        emptyList()
    }
