package com.shiguang.study.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupTest {

    private fun question(
        id: String = "q1",
        subject: String = "数学",
        image: String = "",
        due: String = "2026-12-12",
        stage: Int = 0,
    ) = Question(
        id = id,
        subject = subject,
        title = "解方程",
        answer = "x=3",
        reason = "去括号漏乘",
        tag = "一元一次方程",
        cause = "计算失误",
        difficulty = "基础",
        image = image,
        favorite = false,
        stage = stage,
        due = due,
        created = "2026-12-01",
        demo = false,
    )

    private fun log(type: String = "add", grade: String? = null, qid: String? = null) = LogEntry(
        id = "l1",
        date = "2026-12-12",
        at = "2026-12-12T08:00:00.000Z",
        type = type,
        label = "数学 · 记录新错题",
        points = 3.0,
        qid = qid,
        grade = grade,
    )

    private fun expectReject(message: String, block: () -> Unit) {
        try {
            block()
            fail("应当被拒绝：$message")
        } catch (e: IllegalArgumentException) {
            assertEquals(message, e.message)
        }
    }

    @Test
    fun roundTripKeepsEveryField() {
        val state = StudyState(
            questions = listOf(question(image = "data:image/jpeg;base64,AAAA")),
            trash = listOf(question(id = "q2")),
            logs = listOf(log(type = "review", grade = "good", qid = "q1")),
            rewards = listOf(Reward("reward1", "自由阅读 30 分钟", 30)),
            redemptions = listOf(Redemption("r1", "自由阅读 30 分钟", 30.0, "2026-12-12")),
            prefs = Prefs("小拾", 8, 40, "night"),
            timer = TimerState(running = true, remaining = 900.0, duration = 1500.0, end = 1794000000000.0),
            aiSets = listOf(
                AiSet(
                    id = "set1",
                    aiReviewed = true,
                    sourceId = "q1",
                    sourceTitle = "解方程",
                    subject = "数学",
                    created = "2026-12-12",
                    questions = (1..3).map {
                        AiVariant("v$it", "变式 $it", "答案", "解析", "一元一次方程", note = "笔记", revealed = it == 1, grade = "good")
                    },
                )
            ),
            aiConfig = AiConfig(provider = "deepseek", base = "https://api.deepseek.com", text = "deepseek-flash"),
            createdAt = "2026-12-01T00:00:00.000Z",
        )
        assertEquals(state, Backup.decode(Backup.encode(state)))
    }

    @Test
    fun encodeOmitsAbsentOptionalFields() {
        val text = Backup.encode(StudyState(questions = listOf(question()), logs = listOf(log())))
        assertFalse(text.contains("\"qid\""))
        assertFalse(text.contains("\"grade\""))
        assertFalse(text.contains("\"timer\""))
        assertFalse(text.contains("\"aiConfig\""))
        assertTrue(text.contains("\"reason\""))
        assertTrue(text.contains("\"demo\""))
    }

    @Test
    fun decodeAcceptsDesktopBackup() {
        val text = """
            {
              "schema": 1,
              "questions": [{
                "id": "q1", "subject": "数学", "title": "解方程", "answer": "x=3",
                "reason": "", "tag": "", "cause": "", "difficulty": "基础", "image": "",
                "favorite": false, "stage": 0, "due": "2026-12-12", "created": "2026-12-01", "demo": false
              }],
              "trash": [],
              "logs": [{"id": "l1", "date": "2026-12-12", "at": "2026-12-12T08:00:00.000Z", "type": "add", "label": "数学 · 记录新错题", "points": 3}],
              "rewards": [{"id": "reward1", "name": "自由阅读 30 分钟", "cost": 30}],
              "redemptions": [],
              "prefs": {"name": "同学", "goal": 5, "minutes": 25, "theme": "light"},
              "timer": null,
              "aiSets": [],
              "initialized": true
            }
        """.trimIndent()
        val state = Backup.decode(text)
        assertEquals(1, state.questions.size)
        assertEquals(3.0, state.logs.first().points, 0.0)
        assertNull(state.logs.first().qid)
        assertNull(state.timer)
        assertEquals("同学", state.prefs.name)
    }

    @Test
    fun decodeRejectsFilesThatAreNotBackups() {
        expectReject("不是拾光自习室的有效备份（版本 1）") { Backup.decode("{\"schema\":2}") }
        expectReject("不是拾光自习室的有效备份（版本 1）") { Backup.decode("这不是 JSON") }
    }

    @Test
    fun validateRejectsBrokenQuestions() {
        expectReject("备份中的题目数据不完整或存在重复编号") {
            Backup.validate(StudyState(questions = listOf(question(), question())))
        }
        expectReject("备份中的题目数据不完整或存在重复编号") {
            Backup.validate(StudyState(questions = listOf(question(subject = "音乐"))))
        }
        expectReject("备份中的题目数据不完整或存在重复编号") {
            Backup.validate(StudyState(questions = listOf(question(due = "2026-02-30"))))
        }
        expectReject("备份中的题目数据不完整或存在重复编号") {
            Backup.validate(StudyState(questions = listOf(question(stage = 6))))
        }
        expectReject("题目文字或图片格式不符合要求") {
            Backup.validate(StudyState(questions = listOf(question(image = "https://example.com/a.png"))))
        }
        expectReject("备份数据量过大") {
            Backup.validate(StudyState(questions = (1..3001).map { question(id = "q$it") }))
        }
    }

    @Test
    fun validateRejectsBrokenLogs() {
        expectReject("学习记录格式有误") {
            Backup.validate(StudyState(logs = listOf(log().copy(points = 31.0))))
        }
        expectReject("学习记录格式有误") {
            Backup.validate(StudyState(logs = listOf(log().copy(type = "unknown"))))
        }
        expectReject("复习记录格式有误") {
            Backup.validate(StudyState(logs = listOf(log(type = "review"))))
        }
    }

    @Test
    fun validateRejectsBrokenPrefsAndTimer() {
        expectReject("偏好设置不符合要求") {
            Backup.validate(StudyState(prefs = Prefs("同学", 0, 25, "light")))
        }
        expectReject("偏好设置不符合要求") {
            Backup.validate(StudyState(prefs = Prefs("同学", 5, 25, "sepia")))
        }
        expectReject("计时数据有误") {
            Backup.validate(StudyState(timer = TimerState(running = false, remaining = 10.0, duration = 30.0)))
        }
        expectReject("计时数据有误") {
            Backup.validate(StudyState(timer = TimerState(running = true, remaining = 10.0, duration = 1500.0)))
        }
    }

    @Test
    fun validateRejectsIncompleteAiSets() {
        val set = AiSet(
            id = "set1",
            aiReviewed = true,
            sourceId = "q1",
            sourceTitle = "解方程",
            subject = "数学",
            created = "2026-12-12",
            questions = listOf(AiVariant("v1", "变式", "答案", "解析", "知识点")),
        )
        expectReject("举一反三数据有误") { Backup.validate(StudyState(aiSets = listOf(set))) }
    }

    @Test
    fun seedStateIsValidAndMatchesDesktopLayout() {
        val state = Seed.state("2026-12-12")
        Backup.validate(state)
        assertEquals(18, state.questions.size)
        assertEquals("demo-0", state.questions.first().id)
        assertEquals("语文", state.questions.first().subject)
        assertEquals("概念不清", state.questions.first().cause)
        assertEquals(3, state.questions.first().stage)
        assertEquals("2026-12-16", state.questions.first().due)
        assertEquals("2026-12-04", state.questions.first().created)
        assertEquals(3, state.rewards.size)
        assertEquals(25, state.prefs.minutes)
    }

    @Test
    fun backupFileNameCarriesTheDate() {
        assertEquals("拾光自习室-完整备份-2026-12-12.json", Backup.fileName("2026-12-12"))
    }
}
