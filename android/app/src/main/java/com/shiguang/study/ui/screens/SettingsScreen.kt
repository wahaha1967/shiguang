package com.shiguang.study.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shiguang.study.ai.AiSettings
import com.shiguang.study.data.Backup
import com.shiguang.study.data.CsvExport
import com.shiguang.study.data.StudyState
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StudyViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_BACKUP_BYTES = 20L * 1024 * 1024

private val THEMES = listOf("light" to "日光 · 米白", "night" to "夜读 · 森绿")

@Composable
fun SettingsScreen(viewModel: StudyViewModel, onOpen: (String) -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(state.prefs.name) { mutableStateOf(state.prefs.name) }
    var goal by remember(state.prefs.goal) { mutableStateOf(state.prefs.goal.toString()) }
    var minutes by remember(state.prefs.minutes) { mutableStateOf(state.prefs.minutes.toString()) }
    var theme by remember(state.prefs.theme) { mutableStateOf(state.prefs.theme) }
    var candidate by remember { mutableStateOf<Pair<String, StudyState>?>(null) }
    var confirmDemo by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "—"
    }
    val demoCount = state.questions.count { it.demo }

    fun write(uri: Uri?, produce: () -> String, done: String) {
        if (uri == null) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("无法写入这个位置。")
                    out.use { it.write(produce().toByteArray(Charsets.UTF_8)) }
                }
            }
            result
                .onSuccess { viewModel.say(done) }
                .onFailure { viewModel.say("导出失败：${it.message}", error = true) }
        }
    }

    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        write(uri, viewModel::exportBackup, "已导出完整备份，请妥善保存。")
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        write(uri, viewModel::exportCsv, "已导出 CSV，图片包含在完整 JSON 备份中。")
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { readBackup(context, uri) } }
            loaded
                .onSuccess { (fileName, text) ->
                    val restored = viewModel.previewBackup(text)
                    if (restored != null) candidate = fileName to restored
                }
                .onFailure { viewModel.say("未导入：${it.message}", error = true) }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("偏好与数据", "照顾好自己的节奏，也照顾好每一份积累。")

        SectionCard("按你的节奏来") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(20) },
                label = { Text("怎么称呼你") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = goal,
                onValueChange = { goal = it.filter(Char::isDigit) },
                label = { Text("每日目标（不同题目数）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = minutes,
                onValueChange = { minutes = it.filter(Char::isDigit) },
                label = { Text("默认专注时长（分钟）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("界面主题", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                THEMES.forEach { (value, label) ->
                    FilterChip(
                        selected = theme == value,
                        onClick = { theme = value },
                        label = { Text(label) },
                    )
                }
            }
            Button(
                onClick = {
                    viewModel.updatePrefs(name, goal.toIntOrNull() ?: 0, minutes.toIntOrNull() ?: 0, theme)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存偏好") }
        }

        SectionCard("数据由你保管") {
            SettingRow(
                title = "导出完整备份",
                hint = "JSON 包含错题、图片、学习记录、奖励、偏好与 AI 连接设置（不含 API Key），可在重装或换机后导入恢复。",
                label = "导出备份",
                onClick = { exportBackup.launch(Backup.fileName()) },
            )
            SettingRow(
                title = "从备份恢复",
                hint = "先校验，再确认覆盖。恢复会替换当前学习数据，已保存的 API Key 不受影响；建议先导出。",
                label = "导入备份",
                onClick = { importBackup.launch(arrayOf("application/json", "text/plain", "*/*")) },
            )
            SettingRow(
                title = "导出错题 CSV",
                hint = "供表格软件查看，包含答案和复习日期；图片请用完整备份保存。",
                label = "导出 CSV",
                onClick = { exportCsv.launch(CsvExport.fileName()) },
            )
            SettingRow(
                title = "清除示例题目",
                hint = "仅移除标记为示例的题目；手动新增和学习记录继续保留。",
                label = "清除示例",
                danger = true,
                onClick = { confirmDemo = true },
            )
            SettingRow(
                title = "清空全部数据",
                hint = "移除全部错题、记录、奖励、偏好与举一反三练习组；AI 连接设置和已保存的密钥会保留。无法通过回收站恢复。",
                label = "清空全部",
                danger = true,
                onClick = { confirmAll = true },
            )
        }

        SectionCard("AI 连接设置 · ${AiSettings.providerName(viewModel.aiConfig().provider)}") {
            SettingRow(
                title = "拍照 / PDF 录题与举一反三",
                hint = "识别、出题和答案校核都走所选服务商，可能产生 API 费用；API Key 加密保存在本机。",
                label = "打开",
                onClick = { onOpen("ai") },
            )
        }

        SectionCard("错题回收站") {
            Text("删除的错题暂存在这里，可以恢复。清空回收站后永久删除。", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { onOpen("trash") }, modifier = Modifier.fillMaxWidth()) {
                Text("打开回收站（${state.trash.size} 道）")
            }
        }

        SectionCard("关于") {
            SettingRow(
                title = "关于拾光自习室",
                hint = "版本信息与数据存放说明。",
                label = "查看",
                onClick = { about = true },
            )
        }
    }

    candidate?.let { (fileName, restored) ->
        AlertDialog(
            onDismissRequest = { candidate = null },
            title = { Text("从这份备份恢复？") },
            text = {
                Text(
                    "文件：$fileName\n包含 ${restored.questions.size} 道错题、${restored.logs.size} 条学习记录。\n" +
                        "确认后将覆盖当前全部数据；建议先导出当前备份。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.importBackup(restored)
                    candidate = null
                }) { Text("确认恢复") }
            },
            dismissButton = { TextButton(onClick = { candidate = null }) { Text("取消") } },
        )
    }

    if (confirmDemo) {
        AlertDialog(
            onDismissRequest = { confirmDemo = false },
            title = { Text("清除示例题目？") },
            text = { Text("将移除 $demoCount 道示例题目。手动新增的题目、回收站与学习记录继续保留。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearDemo()
                    confirmDemo = false
                }) { Text("清除示例") }
            },
            dismissButton = { TextButton(onClick = { confirmDemo = false }) { Text("取消") } },
        )
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("清空全部学习数据？") },
            text = {
                Text("这会删除所有错题、图片、学习记录、奖励、偏好和举一反三练习组。AI 连接设置与已保存的密钥会保留。建议先导出完整备份。")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAll()
                    confirmAll = false
                }) { Text("清空全部") }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("取消") } },
        )
    }

    if (about) {
        AlertDialog(
            onDismissRequest = { about = false },
            title = { Text("关于拾光自习室") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("版本：$versionName")
                    Text("运行模式：本机存储 · 自动保存")
                    Text("学习数据只保存在本机 SQLite 数据库，API 密钥加密存储；换机或重装前请先导出完整备份。")
                }
            },
            confirmButton = { TextButton(onClick = { about = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    hint: String,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (danger) {
            OutlinedButton(
                onClick = onClick,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(label) }
        } else {
            OutlinedButton(onClick = onClick) { Text(label) }
        }
    }
}

private fun readBackup(context: Context, uri: Uri): Pair<String, String> {
    val resolver = context.contentResolver
    var name = "备份.json"
    var size = 0L
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            if (!cursor.isNull(0)) name = cursor.getString(0)
            if (!cursor.isNull(1)) size = cursor.getLong(1)
        }
    }
    if (size > MAX_BACKUP_BYTES) throw IllegalArgumentException("备份超过 20 MB，请检查文件。")
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("无法读取这个文件。")
    if (bytes.size > MAX_BACKUP_BYTES) throw IllegalArgumentException("备份超过 20 MB，请检查文件。")
    return name to String(bytes, Charsets.UTF_8)
}
