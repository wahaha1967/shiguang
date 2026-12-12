package com.shiguang.study.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Dates
import com.shiguang.study.data.Question
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.EmptyHint
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.QuestionSummary
import com.shiguang.study.ui.StudyViewModel
import com.shiguang.study.util.PrintUtil

private val STATUS_OPTIONS = listOf("" to "全部状态", "due" to "待复习", "unmastered" to "未掌握", "mastered" to "已掌握")
private val SORT_OPTIONS = listOf("due" to "复习时间", "newest" to "最新收录", "difficulty" to "难度")

@Composable
fun LibraryScreen(
    viewModel: StudyViewModel,
    onEdit: (String) -> Unit,
    onCreate: () -> Unit,
    onCapture: () -> Unit,
    onVariations: (String) -> Unit,
    onOpenTrash: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var subject by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("due") }
    var query by remember { mutableStateOf("") }
    var favoriteOnly by remember { mutableStateOf(false) }
    var pendingTrash by remember { mutableStateOf<Question?>(null) }
    var printing by remember { mutableStateOf(false) }
    var printAnswers by remember { mutableStateOf(true) }

    val today = Dates.today()
    val visible = state.questions.filter { q ->
        val subjectOk = subject.isEmpty() || q.subject == subject
        val statusOk = when (status) {
            "due" -> q.due <= today
            "unmastered" -> !Rules.mastered(q)
            "mastered" -> Rules.mastered(q)
            else -> true
        }
        val favoriteOk = !favoriteOnly || q.favorite
        val queryOk = query.isBlank() ||
            listOf(q.title, q.answer, q.tag, q.reason, q.cause).any { it.contains(query, ignoreCase = true) }
        subjectOk && statusOk && favoriteOk && queryOk
    }.let { list ->
        when (sort) {
            "newest" -> list.sortedByDescending { it.created }
            "difficulty" -> list.sortedBy { Rules.DIFFICULTIES.indexOf(it.difficulty) }
            else -> list.sortedBy { it.due }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item { PageTitle("我的错题库", "共 ${state.questions.size} 道 · 当前筛选 ${visible.size} 道") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onCreate, modifier = Modifier.weight(1f)) { Text("记录错题") }
                OutlinedButton(onClick = onCapture, modifier = Modifier.weight(1f)) { Text("拍照 / PDF 录题") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onOpenTrash, modifier = Modifier.weight(1f)) {
                    Text("回收站（${state.trash.size}）")
                }
                OutlinedButton(
                    onClick = {
                        if (visible.isEmpty()) viewModel.say("没有可打印的题目。", error = true) else printing = true
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("打印") }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索题目、答案、知识点或错因") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = subject.isEmpty(), onClick = { subject = "" }, label = { Text("全部学科") })
                Rules.SUBJECTS.forEach { item ->
                    FilterChip(selected = subject == item, onClick = { subject = item }, label = { Text(item) })
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                STATUS_OPTIONS.forEach { (value, label) ->
                    FilterChip(selected = status == value, onClick = { status = value }, label = { Text(label) })
                }
                FilterChip(selected = favoriteOnly, onClick = { favoriteOnly = !favoriteOnly }, label = { Text("只看收藏") })
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SORT_OPTIONS.forEach { (value, label) ->
                    FilterChip(selected = sort == value, onClick = { sort = value }, label = { Text(label) })
                }
            }
        }

        if (visible.isEmpty()) {
            item { EmptyHint("没有符合条件的题目", "换个筛选条件，或先记录一道错题。") }
        } else {
            items(visible, key = { it.id }) { question ->
                QuestionSummary(
                    question = question,
                    onClick = { onEdit(question.id) },
                    trailing = {
                        Row {
                            IconButton(onClick = { onVariations(question.id) }) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = "举一反三")
                            }
                            IconButton(onClick = { viewModel.toggleFavorite(question.id) }) {
                                Icon(
                                    imageVector = if (question.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = if (question.favorite) "取消收藏" else "收藏",
                                )
                            }
                            IconButton(onClick = { pendingTrash = question }) {
                                Icon(Icons.Filled.Delete, contentDescription = "移入回收站")
                            }
                        }
                    },
                )
            }
        }
    }

    pendingTrash?.let { question ->
        AlertDialog(
            onDismissRequest = { pendingTrash = null },
            title = { Text("把这道题放进回收站？") },
            text = { Text("回收站里的题目不会进入复习计划，可以随时恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.trash(question.id)
                    pendingTrash = null
                }) { Text("移入回收站") }
            },
            dismissButton = { TextButton(onClick = { pendingTrash = null }) { Text("取消") } },
        )
    }

    if (printing) {
        AlertDialog(
            onDismissRequest = { printing = false },
            title = { Text("打印错题") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("将打印当前筛选的 ${visible.size} 道题目。打印窗口中可选择打印机或另存为 PDF。")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = printAnswers, onCheckedChange = { printAnswers = it })
                        Text("同时打印答案和错因")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    printing = false
                    PrintUtil.printHtml(
                        context,
                        "拾光自习室 · 错题整理",
                        PrintUtil.questionsHtml(visible, today, printAnswers),
                    )
                }) { Text("打开打印预览") }
            },
            dismissButton = { TextButton(onClick = { printing = false }) { Text("取消") } },
        )
    }
}

@Composable
fun TrashScreen(viewModel: StudyViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PageTitle("回收站", "共 ${state.trash.size} 道 · 清空后无法恢复")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("返回") }
            Button(
                onClick = { confirmClear = true },
                enabled = state.trash.isNotEmpty(),
                modifier = Modifier.weight(1f),
            ) { Text("清空回收站") }
        }

        if (state.trash.isEmpty()) {
            EmptyHint("回收站是空的", "从错题库移除的题目会先放在这里。")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.trash, key = { it.id }) { question ->
                    QuestionSummary(
                        question = question,
                        trailing = {
                            IconButton(onClick = { viewModel.restore(question.id) }) {
                                Icon(Icons.Filled.Restore, contentDescription = "恢复")
                            }
                        },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空回收站？") },
            text = { Text("回收站里的 ${state.trash.size} 道题目将被永久删除。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearTrash()
                    confirmClear = false
                }) { Text("永久删除") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
}
