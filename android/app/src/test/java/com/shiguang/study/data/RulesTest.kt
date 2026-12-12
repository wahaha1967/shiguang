package com.shiguang.study.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {

    private fun question(id: String = "q1", stage: Int = 0, due: String = "2026-12-12") = Question(
        id = id,
        subject = "数学",
        title = "解方程",
        answer = "x=3",
        reason = "",
        tag = "一元一次方程",
        cause = "计算失误",
        difficulty = "基础",
        image = "",
        favorite = false,
        stage = stage,
        due = due,
        created = "2026-12-01",
        demo = false,
    )

    private fun log(
        id: String,
        date: String,
        type: String = "review",
        points: Double = 0.0,
        qid: String? = null,
        grade: String? = null,
        minutes: Double? = null,
    ) = LogEntry(id, date, "$date" + "T08:00:00.000Z", type, "label", points, qid, grade, minutes)

    @Test
    fun goodAdvancesStageAndUsesGrowingInterval() {
        assertEquals(1, Rules.nextStage("good", 0))
        assertEquals(5, Rules.nextStage("good", 5))
        assertEquals(1, Rules.interval("good", 0))
        assertEquals(3, Rules.interval("good", 1))
        assertEquals(7, Rules.interval("good", 2))
        assertEquals(14, Rules.interval("good", 3))
        assertEquals(30, Rules.interval("good", 4))
        assertEquals(30, Rules.interval("good", 5))
    }

    @Test
    fun againAndHardResetStage() {
        assertEquals(0, Rules.nextStage("again", 4))
        assertEquals(1, Rules.interval("again", 4))
        assertEquals(0, Rules.nextStage("hard", 4))
        assertEquals(2, Rules.interval("hard", 4))
    }

    @Test
    fun previewMatchesTheIntervalGoodWillApply() {
        (0..5).forEach { stage ->
            assertEquals(Rules.interval("good", stage), Rules.previewInterval(stage))
        }
    }

    @Test
    fun applyGradeMovesDueDateFromToday() {
        val graded = Rules.applyGrade(question(stage = 2), "good", "2026-12-12")
        assertEquals(3, graded.stage)
        assertEquals("2026-12-19", graded.due)

        val again = Rules.applyGrade(question(stage = 3), "again", "2026-12-12")
        assertEquals(0, again.stage)
        assertEquals("2026-12-13", again.due)
    }

    @Test
    fun pointsSubtractRedemptionsButGrowthNeverDrops() {
        val state = StudyState(
            logs = listOf(log("l1", "2026-12-10", points = 3.0), log("l2", "2026-12-11", points = 5.0)),
            redemptions = listOf(Redemption("r1", "自由阅读 30 分钟", 30.0, "2026-12-11")),
        )
        assertEquals(8.0, Rules.growth(state), 0.0)
        assertEquals(-22.0, Rules.points(state), 0.0)
    }

    @Test
    fun onlyTheFirstReviewOfTheDayEarnsPoints() {
        val state = StudyState(
            logs = listOf(
                log("l1", "2026-12-11", qid = "q1", grade = "good"),
                log("l2", "2026-12-12", type = "add", qid = "q1"),
            )
        )
        assertTrue(Rules.firstReviewToday(state, "q1", "2026-12-12"))
        assertFalse(Rules.firstReviewToday(state, "q1", "2026-12-11"))
        assertTrue(Rules.firstReviewToday(state, "q2", "2026-12-11"))
    }

    @Test
    fun dueQueueKeepsOverdueQuestionsSortedByDate() {
        val state = StudyState(
            questions = listOf(
                question("late", due = "2026-12-20"),
                question("old", due = "2026-12-01"),
                question("today", due = "2026-12-12"),
            )
        )
        assertEquals(listOf("old", "today"), Rules.dueQuestions(state, "2026-12-12").map { it.id })
    }

    @Test
    fun streakStartsTodayOrYesterday() {
        val state = StudyState(
            logs = listOf(
                log("l1", "2026-12-10"),
                log("l2", "2026-12-11"),
                log("l3", "2026-12-12"),
            )
        )
        assertEquals(3, Rules.streak(state, "2026-12-12"))
        assertEquals(3, Rules.streak(state, "2026-12-13"))
        assertEquals(0, Rules.streak(state, "2026-12-15"))
    }

    @Test
    fun rateCountsStageThreeAsMastered() {
        val state = StudyState(questions = listOf(question("a", stage = 3), question("b", stage = 0), question("c", stage = 5)))
        assertEquals(67, Rules.rate(state))
        assertEquals(0, Rules.rate(StudyState()))
    }

    @Test
    fun goalProgressCountsDistinctQuestionsAndCapsAt100() {
        val state = StudyState(
            logs = listOf(
                log("l1", "2026-12-12", qid = "q1", grade = "good"),
                log("l2", "2026-12-12", qid = "q1", grade = "hard"),
                log("l3", "2026-12-12", type = "practice", qid = "q2", grade = "good"),
            )
        )
        assertEquals(2, Rules.reviewedCount(state, "2026-12-12"))
        assertEquals(40, Rules.goalProgress(state, "2026-12-12"))
        assertEquals(100, Rules.goalProgress(state.copy(prefs = state.prefs.copy(goal = 1)), "2026-12-12"))
    }

    @Test
    fun focusPointsAreOnePerMinuteUpToThirty() {
        assertEquals(12, Rules.focusPoints(12))
        assertEquals(30, Rules.focusPoints(45))
    }

    @Test
    fun petGrowsEveryFiftyPoints() {
        assertEquals(1, Rules.petLevel(0.0))
        assertEquals(2, Rules.petLevel(50.0))
        assertEquals(2, Rules.petLevel(99.0))
        assertEquals("萌芽伙伴", Rules.petTitle(2))
        assertEquals("探索伙伴", Rules.petTitle(3))
        assertEquals("博学伙伴", Rules.petTitle(6))
    }

    @Test
    fun todayFocusMinutesSumsOnlyFocusLogs() {
        val state = StudyState(
            logs = listOf(
                log("l1", "2026-12-12", type = "focus", minutes = 25.0),
                log("l2", "2026-12-12", type = "focus", minutes = 15.0),
                log("l3", "2026-12-11", type = "focus", minutes = 40.0),
            )
        )
        assertEquals(40.0, Rules.todayFocusMinutes(state, "2026-12-12"), 0.0)
    }
}
