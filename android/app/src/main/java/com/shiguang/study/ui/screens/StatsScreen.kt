package com.shiguang.study.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StatTile
import com.shiguang.study.ui.StudyViewModel
import com.shiguang.study.ui.SubjectBadge

@Composable
fun StatsScreen(viewModel: StudyViewModel) {
    val state by viewModel.state.collectAsState()
    val masteredCount = state.questions.count { Rules.mastered(it) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("学习统计", "累计复习 ${Rules.totalReviews(state)} 次")

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile("错题总数", "${state.questions.size}", "道", Modifier.weight(1f))
            StatTile("已掌握", "$masteredCount", "掌握率 ${Rules.rate(state)}%", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile("可用积分", "${Rules.points(state).toInt()}", "成长值 ${Rules.growth(state).toInt()}", Modifier.weight(1f))
            StatTile("连续学习", "${Rules.streak(state)}", "天", Modifier.weight(1f))
        }

        SectionCard("近 7 天复习量") {
            val days = Rules.recentDays(state)
            val peak = days.maxOf { it.second }.coerceAtLeast(1)
            Row(
                modifier = Modifier.fillMaxWidth().height(140.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                days.forEach { (date, count) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("$count", style = MaterialTheme.typography.labelSmall)
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(if (count == 0) 2.dp else (count * 96 / peak).dp)
                                .background(
                                    if (count == 0) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(4.dp),
                                )
                        )
                        Text(date.substring(8), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        SectionCard("各科学习进度") {
            Rules.subjectProgress(state).forEach { (subject, mastered, total) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SubjectBadge(subject, 28.dp)
                    Text(subject, modifier = Modifier.width(40.dp), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { if (total == 0) 0f else mastered.toFloat() / total },
                        modifier = Modifier.weight(1f),
                    )
                    Text("$mastered / $total", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        SectionCard("未掌握原因") {
            val causes = Rules.unmasteredCauses(state)
            if (causes.isEmpty()) {
                Text("没有未掌握的题目。", style = MaterialTheme.typography.bodyMedium)
            } else {
                causes.forEach { (cause, count) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(cause, style = MaterialTheme.typography.bodyMedium)
                        Text("$count 道", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        SectionCard("最近记录") {
            val logs = state.logs.takeLast(80).reversed().take(20)
            if (logs.isEmpty()) {
                Text("还没有学习记录。", style = MaterialTheme.typography.bodyMedium)
            } else {
                logs.forEach { log ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = log.date + when {
                                    log.type == "focus" -> " · ${log.minutes?.toInt() ?: 0} 分钟"
                                    log.grade != null -> " · ${gradeName(log.grade)}"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("+${log.points.toInt()}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

internal fun gradeName(grade: String): String = when (grade) {
    "again" -> "还不会"
    "hard" -> "有点模糊"
    else -> "掌握了"
}
