package com.shiguang.study.data

import kotlinx.serialization.Serializable

@Serializable
data class Question(
    val id: String,
    val subject: String,
    val title: String,
    val answer: String,
    val reason: String,
    val tag: String,
    val cause: String,
    val difficulty: String,
    val image: String,
    val favorite: Boolean,
    val stage: Int,
    val due: String,
    val created: String,
    val demo: Boolean,
)

@Serializable
data class LogEntry(
    val id: String,
    val date: String,
    val at: String,
    val type: String,
    val label: String,
    val points: Double,
    val qid: String? = null,
    val grade: String? = null,
    val minutes: Double? = null,
)

@Serializable
data class Reward(
    val id: String,
    val name: String,
    val cost: Int,
)

@Serializable
data class Redemption(
    val id: String,
    val name: String,
    val cost: Double,
    val date: String,
)

@Serializable
data class Prefs(
    val name: String,
    val goal: Int,
    val minutes: Int,
    val theme: String,
)

@Serializable
data class TimerState(
    val running: Boolean,
    val remaining: Double,
    val duration: Double,
    val end: Double? = null,
)

@Serializable
data class AiVariant(
    val id: String,
    val title: String,
    val answer: String,
    val explanation: String,
    val knowledge: String,
    val note: String = "",
    val revealed: Boolean = false,
    val grade: String = "",
)

@Serializable
data class AiSet(
    val id: String,
    val aiReviewed: Boolean,
    val sourceId: String,
    val sourceTitle: String,
    val subject: String,
    val created: String,
    val questions: List<AiVariant> = emptyList(),
)

@Serializable
data class AiConfig(
    val provider: String = "qwen",
    val base: String = "",
    val vision: String = "",
    val text: String = "",
    val deepseekBase: String = "",
    val deepseekVision: String = "",
    val deepseekText: String = "",
)

/** Mirrors the desktop backup document so exports can be restored on either side. */
@Serializable
data class StudyState(
    val schema: Int = 1,
    val questions: List<Question> = emptyList(),
    val trash: List<Question> = emptyList(),
    val logs: List<LogEntry> = emptyList(),
    val rewards: List<Reward> = emptyList(),
    val redemptions: List<Redemption> = emptyList(),
    val prefs: Prefs = Prefs("同学", 5, 25, "light"),
    val timer: TimerState? = null,
    val aiSets: List<AiSet> = emptyList(),
    val aiConfig: AiConfig? = null,
    val createdAt: String? = null,
)
