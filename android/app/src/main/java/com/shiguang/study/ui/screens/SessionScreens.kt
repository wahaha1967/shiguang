package com.shiguang.study.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Question
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.DataUrlImage
import com.shiguang.study.ui.EmptyHint
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.QuestionSummary
import com.shiguang.study.ui.Session
import com.shiguang.study.ui.StudyViewModel
import com.shiguang.study.ui.SubjectBadge

@Composable
fun SessionView(
    session: Session,
    question: Question?,
    onReveal: () -> Unit,
    onGrade: (String) -> Unit,
    onFinish: () -> Unit,
) {
    if (question == null) {
        val finished = session.index >= session.ids.size
        EmptyHint(
            title = if (finished) "本轮完成" else "题目不在错题库中",
            text = if (finished) "本轮共完成 ${session.results.size} 道题。" else "这道题已被移出错题库。",
            action = { Button(onClick = onFinish) { Text("返回") } },
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "第 ${session.index + 1} / ${session.ids.size} 题",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SubjectBadge(question.subject)
                    Text(question.tag.ifEmpty { question.subject }, style = MaterialTheme.typography.titleMedium)
                }
                Text(question.title, style = MaterialTheme.typography.bodyLarge)
                if (question.image.isNotEmpty()) DataUrlImage(question.image)
            }
        }

        if (!session.revealed) {
            Button(onClick = onReveal, modifier = Modifier.fillMaxWidth()) {
                Text("我想好了，查看答案")
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("参考答案", style = MaterialTheme.typography.labelLarge)
                    Text(question.answer, style = MaterialTheme.typography.bodyLarge)
                    if (question.reason.isNotEmpty()) {
                        Text("错因说明", style = MaterialTheme.typography.labelLarge)
                        Text(question.reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GradeButton("还不会", "明天再见", MaterialTheme.colorScheme.error, Modifier.weight(1f)) { onGrade("again") }
                GradeButton("有点模糊", "2 天后巩固", MaterialTheme.colorScheme.secondary, Modifier.weight(1f)) { onGrade("hard") }
                GradeButton(
                    "掌握了",
                    "${Rules.previewInterval(question.stage)} 天后复习",
                    MaterialTheme.colorScheme.primary,
                    Modifier.weight(1f),
                ) { onGrade("good") }
            }
        }

        TextButton(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("结束本轮") }
    }
}

@Composable
private fun GradeButton(title: String, hint: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Text(title, color = color, style = MaterialTheme.typography.titleSmall)
            Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ReviewScreen(viewModel: StudyViewModel, onPractice: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val session by viewModel.review.collectAsState()
    val active = session

    if (active != null) {
        SessionView(
            session = active,
            question = state.questions.find { it.id == active.ids.getOrNull(active.index) },
            onReveal = { viewModel.reveal("review") },
            onGrade = { viewModel.grade("review", it) },
            onFinish = { viewModel.endSession("review") },
        )
        return
    }

    val due = Rules.dueQuestions(state)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("今日复习", "到期 ${due.size} 道 · 复习后间隔会逐步拉长")
        if (due.isEmpty()) {
            EmptyHint("今天没有需要复习的题目", "可以先记录新错题，或做一轮随机练习。")
        } else {
            Button(onClick = { viewModel.startReview() }, modifier = Modifier.fillMaxWidth()) {
                Text("开始复习（${due.size} 道）")
            }
            due.take(5).forEach { QuestionSummary(it) }
        }
        OutlinedButton(onClick = onPractice, modifier = Modifier.fillMaxWidth()) { Text("随机练习") }
    }
}

@Composable
fun PracticeScreen(viewModel: StudyViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val session by viewModel.practice.collectAsState()
    val active = session

    if (active != null) {
        SessionView(
            session = active,
            question = state.questions.find { it.id == active.ids.getOrNull(active.index) },
            onReveal = { viewModel.reveal("practice") },
            onGrade = { viewModel.grade("practice", it) },
            onFinish = { viewModel.endSession("practice") },
        )
        return
    }

    var subject by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("5") }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("随机练习", "从错题库随机抽题，不改变复习计划之外的题目")
        Text("学科", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = subject.isEmpty(), onClick = { subject = "" }, label = { Text("全部") })
            Rules.SUBJECTS.forEach { item ->
                FilterChip(selected = subject == item, onClick = { subject = item }, label = { Text(item) })
            }
        }
        OutlinedTextField(
            value = count,
            onValueChange = { count = it.filter(Char::isDigit) },
            label = { Text("抽取题量（1–50）") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { viewModel.startPractice(subject, count.toIntOrNull() ?: 0) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("开始练习") }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }
}
