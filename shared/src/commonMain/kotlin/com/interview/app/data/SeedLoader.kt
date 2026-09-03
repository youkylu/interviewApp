package com.interview.app.data

import com.interview.app.di.AppContainer
import com.interview.app.domain.Category
import com.interview.app.domain.Question
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import interviewapp.shared.generated.resources.Res

/**
 * 首启动导入的内置题库。JSON 放在 shared/src/commonMain/composeResources/files/，
 * 由各端统一读取。每个文件是一个题目数组。
 *
 * 为什么用 JSON 资源而不是硬编码进 Kotlin：
 * 200 道题直接写进 .kt 会触发 Kotlin 64KB 方法体上限，且不利于维护。
 */
private val SEED_FILES = listOf(
    "seed_frontend.json",
    "seed_android.json",
    "seed_ios.json",
    "seed_harmony.json",
)

@Serializable
private data class SeedQuestion(
    val category: String,
    val title: String,
    val summary: String,
    val content: String,
    val answer: String,
)

suspend fun seedIfEmpty() {
    val repo = AppContainer.repository()
    if (!repo.isEmpty()) return
    val questions = loadSeedQuestions()
    repo.insertAll(questions)
}

suspend fun loadAllSeedQuestions(): List<Question> = loadSeedQuestions()

private suspend fun loadSeedQuestions(): List<Question> = withContext(Dispatchers.Default) {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }
    SEED_FILES.flatMap { fileName ->
        val bytes = Res.readBytes("files/$fileName")
        json.decodeFromString<List<SeedQuestion>>(bytes.decodeToString())
    }.map { seed ->
        Question(
            category = Category.fromId(seed.category),
            title = seed.title,
            summary = seed.summary,
            content = seed.content,
            answer = seed.answer,
            isBuiltIn = true,
        )
    }
}
