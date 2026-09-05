package com.interview.app.data

import com.interview.app.data.db.QuestionEntity
import com.interview.app.domain.Category
import com.interview.app.domain.Question

fun QuestionEntity.toDomain(): Question =
    Question(
        id = id,
        category = Category.fromId(category),
        title = title,
        summary = summary,
        content = content,
        answer = answer,
        isBuiltIn = isBuiltIn,
        lang = lang,
        pairKey = pairKey,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

fun Question.toEntity(): QuestionEntity =
    QuestionEntity(
        // id == 0 时交给 SQLite 自增
        id = id,
        category = category.id,
        title = title,
        summary = summary,
        content = content,
        answer = answer,
        isBuiltIn = isBuiltIn,
        lang = lang,
        pairKey = pairKey,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
