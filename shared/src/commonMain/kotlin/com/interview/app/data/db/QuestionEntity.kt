package com.interview.app.data.db

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "questions",
    indices = [Index(value = ["category"])],
)
data class QuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 存 Category.id */
    val category: String,
    val title: String,
    val summary: String,
    val content: String,
    val answer: String,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
