package com.shiguang.study.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExportTest {

    private fun question(
        title: String = "解方程",
        answer: String = "x=3",
        stage: Int = 0,
        favorite: Boolean = false,
    ) = Question(
        id = "q1",
        subject = "数学",
        title = title,
        answer = answer,
        reason = "去括号漏乘",
        tag = "一元一次方程",
        cause = "计算失误",
        difficulty = "基础",
        image = "",
        favorite = favorite,
        stage = stage,
        due = "2026-12-12",
        created = "2026-12-01",
        demo = false,
    )

    @Test
    fun `header row matches the desktop columns`() {
        val csv = CsvExport.build(StudyState())
        assertTrue(csv.startsWith("\uFEFF"))
        assertEquals(
            "\uFEFF\"学科\",\"题目\",\"参考答案\",\"错因说明\",\"知识点\",\"错因分类\",\"难度\",\"掌握状态\",\"复习日期\",\"收录日期\",\"收藏\"",
            csv,
        )
    }

    @Test
    fun `rows use CRLF and keep every column in order`() {
        val csv = CsvExport.build(StudyState(questions = listOf(question(stage = 3, favorite = true))))
        val lines = csv.removePrefix("\uFEFF").split("\r\n")
        assertEquals(2, lines.size)
        assertEquals(
            "\"数学\",\"解方程\",\"x=3\",\"去括号漏乘\",\"一元一次方程\",\"计算失误\",\"基础\",\"已掌握\",\"2026-12-12\",\"2026-12-01\",\"是\"",
            lines[1],
        )
    }

    @Test
    fun `unmastered questions read as consolidating`() {
        val csv = CsvExport.build(StudyState(questions = listOf(question(stage = 2))))
        assertTrue(csv.contains("\"巩固中\""))
        assertTrue(csv.contains("\"否\""))
    }

    @Test
    fun `quotes and newlines survive round trip`() {
        val csv = CsvExport.build(
            StudyState(questions = listOf(question(title = "他说\"移项\"\n再算", answer = "a,b"))),
        )
        val row = csv.removePrefix("\uFEFF").split("\r\n")[1]
        assertTrue(row.contains("\"他说\"\"移项\"\""))
        assertTrue(row.contains("\"a,b\""))
    }

    @Test
    fun `formula-like cells are neutralised`() {
        val csv = CsvExport.build(
            StudyState(questions = listOf(question(title = "=1+1", answer = "  @SUM(A1)"))),
        )
        val row = csv.removePrefix("\uFEFF").split("\r\n")[1]
        assertTrue(row.contains("\"'=1+1\""))
        assertTrue(row.contains("\"'  @SUM(A1)\""))
    }

    @Test
    fun `file name carries the date`() {
        assertEquals("拾光错题-2026-12-12.csv", CsvExport.fileName("2026-12-12"))
    }
}
