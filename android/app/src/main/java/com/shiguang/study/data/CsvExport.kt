package com.shiguang.study.data

/** CSV export of the question bank; images only travel in the JSON backup. */
object CsvExport {

    private val HEADER = listOf(
        "学科", "题目", "参考答案", "错因说明", "知识点", "错因分类", "难度", "掌握状态", "复习日期", "收录日期", "收藏",
    )

    fun fileName(today: String = Dates.today()): String = "拾光错题-$today.csv"

    fun build(state: StudyState): String {
        val rows = listOf(HEADER) + state.questions.map { q ->
            listOf(
                q.subject,
                q.title,
                q.answer,
                q.reason,
                q.tag,
                q.cause,
                q.difficulty,
                if (Rules.mastered(q)) "已掌握" else "巩固中",
                q.due,
                q.created,
                if (q.favorite) "是" else "否",
            )
        }
        return "\uFEFF" + rows.joinToString("\r\n") { row -> row.joinToString(",", transform = ::cell) }
    }

    private fun cell(value: String): String {
        val risky = value.trimStart().firstOrNull()?.let { it == '=' || it == '+' || it == '-' || it == '@' } == true
        val safe = if (risky) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
