package com.shiguang.study.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Dates
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.DataUrlImage
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.StudyViewModel
import com.shiguang.study.ui.rememberCameraCapture
import com.shiguang.study.util.ImageUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMAGE_CHARS = 2200000
private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024

@Composable
fun QuestionEditorScreen(
    viewModel: StudyViewModel,
    questionId: String?,
    onReview: () -> Unit,
    onDone: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val existing = state.questions.find { it.id == questionId }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var subject by remember(existing) { mutableStateOf(existing?.subject ?: Rules.SUBJECTS.first()) }
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var answer by remember(existing) { mutableStateOf(existing?.answer ?: "") }
    var reason by remember(existing) { mutableStateOf(existing?.reason ?: "") }
    var tag by remember(existing) { mutableStateOf(existing?.tag ?: "") }
    var cause by remember(existing) { mutableStateOf(existing?.cause ?: Rules.CAUSES.first()) }
    var difficulty by remember(existing) { mutableStateOf(existing?.difficulty ?: Rules.DIFFICULTIES.first()) }
    var due by remember(existing) { mutableStateOf(existing?.due ?: Dates.today()) }
    var favorite by remember(existing) { mutableStateOf(existing?.favorite ?: false) }
    var image by remember(existing) { mutableStateOf(existing?.image ?: "") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun attach(uri: Uri?) {
        if (uri == null) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.Default) { runCatching { prepareImage(context, uri) } }
            busy = false
            result.onSuccess {
                image = it
                error = ""
            }.onFailure { error = it.message ?: "图片处理失败。" }
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { attach(it) }
    val takePhoto = rememberCameraCapture(
        onResult = { attach(it) },
        onDenied = { error = "需要相机权限才能拍照。" },
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle(
            title = if (existing == null) "记录错题" else "编辑错题",
            subtitle = if (existing == null) "记录后成长值 +3，并进入复习计划" else "修改后立即生效",
        )

        Text("学科", style = MaterialTheme.typography.labelLarge)
        ChipRow(options = Rules.SUBJECTS, selected = subject, onSelect = { subject = it })

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("题目") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it },
            label = { Text("参考答案") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("错因说明") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = tag,
            onValueChange = { tag = it },
            label = { Text("知识点") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("错因分类", style = MaterialTheme.typography.labelLarge)
        ChipRow(options = Rules.CAUSES, selected = cause, onSelect = { cause = it })

        Text("难度", style = MaterialTheme.typography.labelLarge)
        ChipRow(options = Rules.DIFFICULTIES, selected = difficulty, onSelect = { difficulty = it })

        OutlinedTextField(
            value = due,
            onValueChange = { due = it },
            label = { Text("复习日期（YYYY-MM-DD）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("今天" to 0, "明天" to 1, "3 天后" to 3, "一周后" to 7).forEach { (label, offset) ->
                FilterChip(
                    selected = due == Dates.addDays(Dates.today(), offset),
                    onClick = { due = Dates.addDays(Dates.today(), offset) },
                    label = { Text(label) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("收藏这道题")
            Switch(checked = favorite, onCheckedChange = { favorite = it })
        }

        Text("题目附图", style = MaterialTheme.typography.labelLarge)
        if (image.isNotEmpty()) DataUrlImage(image)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) { Text("从相册选择") }
            OutlinedButton(onClick = takePhoto, enabled = !busy, modifier = Modifier.weight(1f)) { Text("拍照") }
        }
        if (image.isNotEmpty()) {
            TextButton(onClick = { image = "" }, enabled = !busy) { Text("移除图片") }
        }

        if (error.isNotEmpty()) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        if (existing != null) {
            OutlinedButton(
                onClick = { if (viewModel.startOne(existing.id)) onReview() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("开始复习") }
        }

        Button(
            onClick = {
                val saved = viewModel.saveQuestion(
                    id = questionId,
                    subject = subject,
                    title = title,
                    answer = answer,
                    reason = reason,
                    tag = tag,
                    cause = cause,
                    difficulty = difficulty,
                    image = image,
                    favorite = favorite,
                    due = due,
                )
                if (saved) onDone()
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("保存") }

        TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("取消") }
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(selected = selected == option, onClick = { onSelect(option) }, label = { Text(option) })
        }
    }
}

private fun prepareImage(context: Context, uri: Uri): String {
    val type = context.contentResolver.getType(uri)
    if (type !in listOf("image/png", "image/jpeg", "image/webp") || sizeOf(context, uri) > MAX_IMAGE_BYTES) {
        throw IllegalArgumentException("请选择 8 MB 以内的 JPG、PNG 或 WebP 图片。")
    }
    val bitmap = ImageUtil.decode(context, uri, 1500) ?: throw IllegalArgumentException("无法识别这张图片")
    val dataUrl = ImageUtil.toDataUrl(ImageUtil.toJpeg(ImageUtil.onWhite(bitmap), 78))
    if (dataUrl.length > MAX_IMAGE_CHARS) throw IllegalArgumentException("压缩后图片仍然过大，请裁剪后再试")
    return dataUrl
}

private fun sizeOf(context: Context, uri: Uri): Long =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
    } ?: 0L
