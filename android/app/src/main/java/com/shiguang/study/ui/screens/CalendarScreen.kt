package com.shiguang.study.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Dates
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.QuestionSummary
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StudyViewModel
import java.time.LocalDate
import java.time.YearMonth

private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@Composable
fun CalendarScreen(viewModel: StudyViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val today = Dates.today()
    var month by remember { mutableStateOf(YearMonth.parse(today)) }
    var selected by remember { mutableStateOf(today) }

    val planned = remember(state) { state.questions.groupingBy { it.due }.eachCount() }
    val studied = remember(state) {
        state.logs
            .filter { it.type == "review" || it.type == "practice" }
            .groupBy { it.date }
            .mapValues { (_, logs) -> logs.mapNotNull { it.qid }.distinct().size }
    }

    val firstOfMonth = month.atDay(1)
    val leading = firstOfMonth.dayOfWeek.value - 1
    val cells = List(42) { firstOfMonth.minusDays(leading.toLong()).plusDays(it.toLong()) }
    val dayQuestions = state.questions.filter { it.due == selected }
    val dayLogs = state.logs.filter { it.date == selected }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("复习日历", "把每一次回顾，放在看得见的日子里。")

        SectionCard("${month.year} 年 ${month.monthValue} 月") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "上个月")
                }
                TextButton(onClick = {
                    month = YearMonth.parse(today)
                    selected = today
                }) { Text("今天") }
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "下个月")
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                WEEKDAYS.forEach { name ->
                    Text(
                        text = name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        val key = date.toString()
                        DayCell(
                            date = date,
                            inMonth = date.month == month.month,
                            isToday = key == today,
                            isSelected = key == selected,
                            plannedCount = planned[key] ?: 0,
                            studiedCount = studied[key] ?: 0,
                            modifier = Modifier.weight(1f),
                            onClick = { selected = key },
                        )
                    }
                }
            }

            Text(
                text = "橙色为当前安排的复习，绿色为已完成记录。逾期任务集中在「今日复习」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(Dates.pretty(selected)) {
            Text("计划 ${dayQuestions.size} 道", style = MaterialTheme.typography.labelLarge)
            if (dayQuestions.isEmpty()) {
                Text("这一天还没有复习计划。", style = MaterialTheme.typography.bodyMedium)
            } else {
                dayQuestions.forEach { question -> QuestionSummary(question) }
            }
        }

        SectionCard("当天学习记录") {
            if (dayLogs.isEmpty()) {
                Text("这一天还没有学习记录。", style = MaterialTheme.typography.bodyMedium)
            } else {
                dayLogs.forEach { log ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(log.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("+${log.points.toInt()}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    plannedCount: Int,
    studiedCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .heightIn(min = 58.dp)
            .padding(2.dp)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                RoundedCornerShape(8.dp),
            )
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                isToday -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
        if (plannedCount > 0) {
            Text(
                text = "$plannedCount 道计划",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (studiedCount > 0) {
            Text(
                text = "已学 $studiedCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
