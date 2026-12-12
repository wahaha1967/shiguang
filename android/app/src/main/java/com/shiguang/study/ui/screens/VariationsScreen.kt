package com.shiguang.study.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiguang.study.ai.AiSettings
import com.shiguang.study.data.AiSet
import com.shiguang.study.data.AiVariant
import com.shiguang.study.data.Dates
import com.shiguang.study.data.Question
import com.shiguang.study.ui.DataUrlImage
import com.shiguang.study.ui.EmptyHint
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.QuestionSummary
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StudyViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_NOTE = 5000

private fun norm(value: String): String = value.replace(Regex("\\s+"), "").lowercase()

@Composable
fun VariationsScreen(
    viewModel: StudyViewModel,
    sourceId: String?,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()

    var source by remember { mutableStateOf(sourceId.orEmpty()) }
    var level by remember { mutableStateOf(AiSettings.LEVELS.first()) }
    var setId by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var task by remember { mutableStateOf<Job?>(null) }
    var picker by remember { mutableStateOf(false) }

    val currentSet = state.aiSets.find { it.id == setId }
    val variant = currentSet?.questions?.getOrNull(step)
    var note by remember(setId, step, variant?.id) { mutableStateOf(variant?.note.orEmpty()) }

    fun flushNote() {
        if (setId.isEmpty() || variant == null || note == variant.note) return
        viewModel.updateVariant(setId, step) { it.copy(note = note.take(MAX_NOTE)) }
    }

    LaunchedEffect(note, setId, step) {
        val stored = state.aiSets.find { it.id == setId }?.questions?.getOrNull(step)?.note.orEmpty()
        if (note == stored) return@LaunchedEffect
        delay(350)
        if (!viewModel.updateVariant(setId, step) { it.copy(note = note.take(MAX_NOTE)) }) {
            viewModel.say("作答未能保存，请先复制你的解答。", error = true)
        }
    }

    fun generate() {
        val chosen = source
        if (chosen.isEmpty() || busy) return
        busy = true
        job = "正在围绕原题生成三道练习"
        error = ""
        task = scope.launch {
            try {
                val created = viewModel.generateVariants(chosen, level) {
                    job = "正在独立校核题干、答案与解析"
                }
                if (created != null) {
                    setId = created.id
                    step = 0
                    viewModel.say("三道练习已生成并保存，先试着独立解答。")
                }
            } catch (e: CancellationException) {
                error = "已停止等待。已发出的请求仍可能产生 API 费用。"
                throw e
            } catch (e: Exception) {
                error = e.message ?: "生成失败。"
            } finally {
                busy = false
                job = ""
            }
        }
    }

    fun saveVariant() {
        val set = currentSet ?: return
        val item = variant ?: return
        if (state.questions.any { it.id == item.id }) return
        if (state.questions.any { norm(it.title) == norm(item.title) }) {
            viewModel.say("题库已存在相同题目。", error = true)
            return
        }
        val today = Dates.today()
        val record = Question(
            id = item.id,
            subject = set.subject,
            title = item.title,
            answer = item.answer + "\n\n" + item.explanation,
            reason = "",
            tag = item.knowledge.take(80),
            cause = "其他",
            difficulty = "进阶",
            image = "",
            favorite = false,
            stage = 0,
            due = today,
            created = today,
            demo = false,
        )
        if (viewModel.addQuestions(listOf(record), "收录 AI 变式题")) {
            viewModel.say("已收进错题库，之后可按复习计划继续巩固。")
        }
    }

    val sourceQuestion = state.questions.find { it.id == source }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("举一反三", "抓住同一个知识点，换三道题，再练一次。")
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("AI 设置") }

        SectionCard("从一道错题出发") {
            Text("同一考点 · 三道变式", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { picker = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("选择原题")
            }
            if (sourceQuestion == null) {
                Text(
                    text = "也可以在错题库点题目右侧的「举一反三」，直接带入原题。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(sourceQuestion.title, style = MaterialTheme.typography.bodyLarge)
                if (sourceQuestion.image.isNotEmpty()) DataUrlImage(sourceQuestion.image)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sourceQuestion.subject, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = sourceQuestion.tag.ifEmpty { "由 AI 判断知识点" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text("三道题的难度", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = level == AiSettings.LEVELS[0],
                    onClick = { level = AiSettings.LEVELS[0] },
                    label = { Text("与原题同难度") },
                )
                FilterChip(
                    selected = level == AiSettings.LEVELS[1],
                    onClick = { level = AiSettings.LEVELS[1] },
                    label = { Text("由易到难，循序渐进") },
                )
            }

            Button(
                onClick = ::generate,
                enabled = sourceQuestion != null && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "正在生成…" else "AI 出三道相似题") }
            if (busy) {
                TextButton(onClick = { task?.cancel() }, modifier = Modifier.fillMaxWidth()) { Text("取消本次任务") }
                Text(job, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (error.isNotEmpty()) {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Text(
                text = "每组会调用生成和校核两次 API。先独立作答，再查看参考答案和解析。AI 内容需核对，练习采用自评，不自动判分。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard("继续上次的练习") {
            Text("最近 30 组", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.aiSets.isEmpty()) {
                Text("生成后会自动保存练习组与作答，下次打开可继续。", style = MaterialTheme.typography.bodyMedium)
            } else {
                state.aiSets.reversed().forEach { set ->
                    OutlinedButton(
                        onClick = {
                            flushNote()
                            setId = set.id
                            step = 0
                            source = set.sourceId
                            error = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${set.subject} · ${set.sourceTitle.take(65)}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${set.created} · 已自评 ${set.questions.count { it.grade.isNotEmpty() }} / 3",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (currentSet != null && variant != null) {
            SetCard(
                set = currentSet,
                variant = variant,
                step = step,
                note = note,
                saved = state.questions.any { it.id == variant.id || norm(it.title) == norm(variant.title) },
                onNote = { note = it.take(MAX_NOTE) },
                onStep = { index ->
                    flushNote()
                    step = index
                },
                onReveal = {
                    flushNote()
                    viewModel.updateVariant(setId, step) { it.copy(revealed = true) }
                },
                onGrade = { grade -> viewModel.gradeVariant(setId, step, grade) },
                onSave = ::saveVariant,
            )
        } else {
            EmptyHint("换道题，也能举一反三", "选择一道题，AI 会围绕同一个知识点生成三道不同的题目，配好答案和解析。")
        }

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }

    if (picker) {
        SourcePicker(
            questions = state.questions,
            onPick = { id ->
                source = id
                setId = ""
                step = 0
                picker = false
            },
            onDismiss = { picker = false },
        )
    }
}

@Composable
private fun SetCard(
    set: AiSet,
    variant: AiVariant,
    step: Int,
    note: String,
    saved: Boolean,
    onNote: (String) -> Unit,
    onStep: (Int) -> Unit,
    onReveal: () -> Unit,
    onGrade: (String) -> Unit,
    onSave: () -> Unit,
) {
    SectionCard("练习 · ${set.subject}") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            set.questions.forEachIndexed { index, item ->
                FilterChip(
                    selected = index == step,
                    onClick = { onStep(index) },
                    label = { Text("第 ${index + 1} 题${if (item.grade.isNotEmpty()) " ✓" else ""}") },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Text(
            text = "已自评 ${set.questions.count { it.grade.isNotEmpty() }} / 3",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(variant.knowledge, style = MaterialTheme.typography.labelMedium)
            Text(
                text = if (set.aiReviewed) "已完成 AI 校核" else "AI 变式题",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Text(variant.title, style = MaterialTheme.typography.bodyLarge)

        OutlinedTextField(
            value = note,
            onValueChange = onNote,
            label = { Text("我的解答 / 思路（自动保存到本地）") },
            placeholder = { Text("先写出自己的解法，再看答案。") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )

        if (variant.revealed) {
            Text("参考答案", style = MaterialTheme.typography.labelLarge)
            Text(variant.answer, style = MaterialTheme.typography.bodyLarge)
            Text("解题过程 · 原题知识点如何迁移", style = MaterialTheme.typography.labelLarge)
            Text(variant.explanation, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "请对照参考解答自评，系统不会自动判断你的答案。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("again" to "还不会", "hard" to "有点模糊", "good" to "掌握了").forEach { (grade, label) ->
                    OutlinedButton(
                        onClick = { onGrade(grade) },
                        enabled = variant.grade.isEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (variant.grade == grade) "本题已记录" else "如实判断",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        } else {
            Button(onClick = onReveal, modifier = Modifier.fillMaxWidth()) { Text("我想好了，查看答案") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onSave, enabled = !saved, modifier = Modifier.weight(1f)) {
                Text(if (saved) "已收进错题库" else "这题值得再练，收进错题库")
            }
            if (step < 2) {
                TextButton(onClick = { onStep(step + 1) }) { Text("下一题 →") }
            }
        }
        Text(
            text = "原题：${set.sourceTitle.take(120)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SourcePicker(questions: List<Question>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val visible = questions.filter { item ->
        query.isBlank() || listOf(item.title, item.tag, item.subject).any { it.contains(query, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择原题") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("搜索题目、知识点或学科") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (visible.isEmpty()) {
                    Text("没有符合条件的题目。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visible, key = { it.id }) { question ->
                            QuestionSummary(question, onClick = { onPick(question.id) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
