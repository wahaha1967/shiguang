package com.shiguang.study.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Dates
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StatTile
import com.shiguang.study.ui.StudyViewModel

@Composable
fun HomeScreen(viewModel: StudyViewModel, onOpen: (String) -> Unit) {
    val state by viewModel.state.collectAsState()
    val due = Rules.dueQuestions(state)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("慢慢来，${state.prefs.name}。", "${Dates.pretty(Dates.today())} · 按自己的节奏来就好")

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile("待复习", "${due.size}", "道题目到期", Modifier.weight(1f))
            StatTile("可用积分", "${Rules.points(state).toInt()}", "成长值 ${Rules.growth(state).toInt()}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile("掌握率", "${Rules.rate(state)}%", "共 ${state.questions.size} 道", Modifier.weight(1f))
            StatTile("连续学习", "${Rules.streak(state)}", "天", Modifier.weight(1f))
        }

        SectionCard("今日目标") {
            LinearProgressIndicator(
                progress = { Rules.goalProgress(state) / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "已复习 ${Rules.reviewedCount(state)} / ${state.prefs.goal} 道 · 今日专注 ${Rules.todayFocusMinutes(state).toInt()} 分钟",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard("快速开始") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { onOpen("editor") }, modifier = Modifier.weight(1f)) { Text("记录错题") }
                Button(onClick = { onOpen("review") }, modifier = Modifier.weight(1f)) { Text("今日复习") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onOpen("focus") }, modifier = Modifier.weight(1f)) { Text("专注时光") }
                OutlinedButton(onClick = { onOpen("practice") }, modifier = Modifier.weight(1f)) { Text("随机练习") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onOpen("calendar") }, modifier = Modifier.weight(1f)) { Text("复习日历") }
                OutlinedButton(onClick = { onOpen("pet") }, modifier = Modifier.weight(1f)) { Text("成长小伙伴") }
            }
        }

        SectionCard("最近记录") {
            val recent = state.logs.takeLast(5).reversed()
            if (recent.isEmpty()) {
                Text("还没有学习记录。", style = MaterialTheme.typography.bodyMedium)
            } else {
                recent.forEach { log ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(log.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("+${log.points.toInt()}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
