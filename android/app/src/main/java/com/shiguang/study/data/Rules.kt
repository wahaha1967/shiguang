package com.shiguang.study.data

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Review scheduling, points and statistics. Values mirror the desktop rules exactly. */
object Rules {

    val SUBJECTS = listOf("语文", "数学", "英语", "物理", "化学", "生物", "历史", "地理", "道法")
    val CAUSES = listOf("概念不清", "审题疏漏", "计算失误", "方法不熟", "记忆遗漏", "其他")
    val DIFFICULTIES = listOf("基础", "进阶", "挑战")
    val GRADES = listOf("again", "hard", "good")
    val LOG_TYPES = listOf("add", "review", "practice", "focus")

    private val INTERVALS = intArrayOf(1, 3, 7, 14, 30)

    const val ADD_POINTS = 3.0
    const val REVIEW_POINTS = 5.0
    const val FOCUS_POINT_CAP = 30
    const val MAX_AI_SETS = 30

    fun mastered(question: Question): Boolean = question.stage >= 3

    fun dueQuestions(state: StudyState, today: String = Dates.today()): List<Question> =
        state.questions.filter { it.due <= today }.sortedBy { it.due }

    fun growth(state: StudyState): Double = state.logs.sumOf { it.points }

    fun points(state: StudyState): Double = growth(state) - state.redemptions.sumOf { it.cost }

    fun firstReviewToday(state: StudyState, qid: String, today: String = Dates.today()): Boolean =
        state.logs.none { (it.type == "review" || it.type == "practice") && it.qid == qid && it.date == today }

    fun reviewedCount(state: StudyState, date: String = Dates.today()): Int =
        state.logs.filter { it.date == date && (it.type == "review" || it.type == "practice") }
            .mapNotNull { it.qid }
            .distinct()
            .size

    fun totalReviews(state: StudyState): Int =
        state.logs.count { it.type == "review" || it.type == "practice" }

    fun nextStage(grade: String, stage: Int): Int = if (grade == "good") min(stage + 1, 5) else 0

    fun interval(grade: String, stage: Int): Int = when (grade) {
        "again" -> 1
        "hard" -> 2
        else -> INTERVALS[nextStage(grade, stage) - 1]
    }

    /** Days shown on the grading button before the answer is revealed. */
    fun previewInterval(stage: Int): Int = INTERVALS[min(stage, 4)]

    fun applyGrade(question: Question, grade: String, today: String = Dates.today()): Question =
        question.copy(
            stage = nextStage(grade, question.stage),
            due = Dates.addDays(today, interval(grade, question.stage)),
        )

    fun rate(state: StudyState): Int =
        if (state.questions.isEmpty()) 0
        else (state.questions.count { mastered(it) } * 100.0 / state.questions.size).roundToInt()

    fun streak(state: StudyState, today: String = Dates.today()): Int {
        val days = state.logs.map { it.date }.toHashSet()
        var cursor = LocalDate.parse(today)
        if (!days.contains(cursor.toString())) cursor = cursor.minusDays(1)
        var count = 0
        while (days.contains(cursor.toString())) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    fun goalProgress(state: StudyState, today: String = Dates.today()): Int =
        min(100, (reviewedCount(state, today) * 100.0 / state.prefs.goal).roundToInt())

    fun todayFocusMinutes(state: StudyState, today: String = Dates.today()): Double =
        state.logs.filter { it.date == today && it.type == "focus" }.sumOf { it.minutes ?: 0.0 }

    fun focusPoints(minutes: Int): Int = min(minutes, FOCUS_POINT_CAP)

    /** Seconds left on the focus timer, measured against the wall clock while it runs. */
    fun remainingSeconds(timer: TimerState, nowMillis: Long = System.currentTimeMillis()): Double =
        if (timer.running && timer.end != null) {
            max(0.0, ceil((timer.end - nowMillis) / 1000.0))
        } else {
            timer.remaining
        }

    fun petLevel(growth: Double): Int = floor(growth / 50).toInt() + 1

    fun petTitle(level: Int): String = when {
        level < 3 -> "萌芽伙伴"
        level < 6 -> "探索伙伴"
        else -> "博学伙伴"
    }

    fun subjectProgress(state: StudyState): List<Triple<String, Int, Int>> =
        SUBJECTS.map { subject ->
            val all = state.questions.filter { it.subject == subject }
            Triple(subject, all.count { mastered(it) }, all.size)
        }

    fun unmasteredCauses(state: StudyState): List<Pair<String, Int>> =
        state.questions.filter { !mastered(it) }
            .groupingBy { it.cause.ifEmpty { "其他" } }
            .eachCount()
            .toList()
            .sortedByDescending { it.second }

    fun recentDays(state: StudyState, today: String = Dates.today(), days: Int = 7): List<Pair<String, Int>> =
        (days - 1 downTo 0).map { offset ->
            val date = Dates.addDays(today, -offset)
            date to state.logs.count {
                it.date == date && (it.type == "review" || it.type == "practice")
            }
        }
}
