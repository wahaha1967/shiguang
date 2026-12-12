package com.shiguang.study.ui.screens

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StudyViewModel
import kotlinx.coroutines.delay

@Composable
fun FocusScreen(viewModel: StudyViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val timer = state.timer
    var minutes by remember { mutableStateOf(state.prefs.minutes.toString()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmCancel by remember { mutableStateOf(false) }

    LaunchedEffect(timer?.running, timer?.end) {
        while (timer?.running == true) {
            now = System.currentTimeMillis()
            viewModel.completeFocusIfDue()
            delay(1000)
        }
    }

    val totalSeconds = if (timer != null) {
        Rules.remainingSeconds(timer, now)
    } else {
        (minutes.toIntOrNull() ?: state.prefs.minutes) * 60.0
    }
    val whole = totalSeconds.toInt()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("专注时光", "完成一轮专注后按分钟记录成长值，单次最多 30 分")

        SectionCard(if (timer == null) "准备开始" else if (timer.running) "正在专注" else "已暂停") {
            Text(
                text = "%02d:%02d".format(whole / 60, whole % 60),
                style = MaterialTheme.typography.displayMedium,
            )
            if (timer != null) {
                LinearProgressIndicator(
                    progress = { (1 - totalSeconds / timer.duration).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it.filter(Char::isDigit) },
                    label = { Text("专注时长（1–120 分钟）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (timer == null) {
                    Button(
                        onClick = { viewModel.startFocus(minutes.toIntOrNull() ?: 0) },
                        modifier = Modifier.weight(1f),
                    ) { Text("开始专注") }
                } else {
                    Button(onClick = { viewModel.toggleFocus() }, modifier = Modifier.weight(1f)) {
                        Text(if (timer.running) "暂停" else "继续")
                    }
                    OutlinedButton(onClick = { confirmCancel = true }, modifier = Modifier.weight(1f)) {
                        Text("放弃本轮")
                    }
                }
            }
        }

        SectionCard("今日专注") {
            Text("已累计 ${Rules.todayFocusMinutes(state).toInt()} 分钟", style = MaterialTheme.typography.bodyLarge)
        }

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("放弃本轮专注？") },
            text = { Text("本轮还未完成，不会计入专注记录或积分。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.cancelFocus()
                    confirmCancel = false
                }) { Text("放弃") }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("继续专注") } },
        )
    }
}
