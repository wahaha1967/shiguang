package com.shiguang.study.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID

object Dates {

    private val ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun today(): String = LocalDate.now().toString()

    fun month(date: String): YearMonth = YearMonth.from(LocalDate.parse(date))

    fun addDays(date: String, days: Int): String =
        LocalDate.parse(date).plusDays(days.toLong()).toString()

    fun valid(date: String): Boolean =
        ISO_DATE.matches(date) && runCatching { LocalDate.parse(date).toString() == date }.getOrDefault(false)

    fun pretty(date: String): String = date.substring(5).replace('-', '月') + "日"

    fun nowIso(): String = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()

    fun newId(): String = UUID.randomUUID().toString()
}
