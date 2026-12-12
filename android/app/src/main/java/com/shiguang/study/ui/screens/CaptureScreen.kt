package com.shiguang.study.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiguang.study.ai.ImagePrep
import com.shiguang.study.ai.OcrDraft
import com.shiguang.study.data.Dates
import com.shiguang.study.data.Question
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.DataUrlImage
import com.shiguang.study.ui.EmptyHint
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StudyViewModel
import com.shiguang.study.ui.rememberCameraCapture
import com.shiguang.study.util.PdfUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private data class Asset(
    val id: String,
    val name: String,
    val data: String,
    val status: String = "ready",
    val error: String = "",
    val include: Boolean = true,
    val pdfId: String = "",
    val page: Int = 0,
)

private data class Draft(
    val id: String,
    val assetId: String,
    val sourceName: String,
    val image: String,
    val subject: String,
    val title: String,
    val answer: String,
    val reason: String,
    val tag: String,
    val answerSource: String,
    val warning: String,
    val selected: Boolean,
    val attach: Boolean,
    val savedId: String,
)

private data class PdfDoc(val id: String, val name: String, val file: File, val pages: Int, val range: String)

private val CAMERA_TIME = DateTimeFormatter.ofPattern("HH:mm")

private fun norm(value: String): String = value.replace(Regex("\\s+"), "").lowercase()

private fun displayName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
    } ?: "素材"

@Composable
fun CaptureScreen(viewModel: StudyViewModel, onOpenSettings: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val assets = remember { mutableStateListOf<Asset>() }
    val drafts = remember { mutableStateListOf<Draft>() }
    var pdf by remember { mutableStateOf<PdfDoc?>(null) }
    var subject by remember { mutableStateOf("") }
    var solve by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var pdfBusy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var task by remember { mutableStateOf<Job?>(null) }
    var confirmRetry by remember { mutableStateOf<Asset?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    fun replaceAsset(id: String, change: (Asset) -> Asset) {
        val index = assets.indexOfFirst { it.id == id }
        if (index >= 0) assets[index] = change(assets[index])
    }

    fun replaceDraft(id: String, change: (Draft) -> Draft) {
        val index = drafts.indexOfFirst { it.id == id }
        if (index >= 0) drafts[index] = change(drafts[index])
    }

    fun addDrafts(found: List<OcrDraft>, asset: Asset) {
        val seen = state.questions.map { norm(it.title) }.toMutableSet()
        drafts.forEach { seen.add(norm(it.title)) }
        found.forEach { item ->
            val duplicate = !seen.add(norm(item.title))
            drafts.add(
                Draft(
                    id = item.id,
                    assetId = asset.id,
                    sourceName = asset.name,
                    image = asset.data,
                    subject = item.subject,
                    title = item.title,
                    answer = item.answer,
                    reason = "",
                    tag = item.tag,
                    answerSource = item.answerSource,
                    warning = item.warning,
                    selected = !duplicate,
                    attach = false,
                    savedId = "",
                ),
            )
        }
    }

    fun readFiles(uris: List<Uri>, fromCamera: Boolean = false) {
        if (uris.isEmpty()) return
        scope.launch {
            pdfBusy = true
            error = ""
            try {
                for (uri in uris) {
                    val name = if (fromCamera) {
                        "拍照 ${LocalTime.now().format(CAMERA_TIME)}"
                    } else {
                        displayName(context, uri)
                    }
                    val type = context.contentResolver.getType(uri)
                    if (!fromCamera && (type == "application/pdf" || name.endsWith(".pdf", true))) {
                        val file = withContext(Dispatchers.IO) { ImagePrep.pdfFile(context, uri) }
                        val pages = withContext(Dispatchers.IO) { PdfUtil.pageCount(file) }
                        pdf?.file?.delete()
                        pdf = PdfDoc(Dates.newId(), name, file, pages, "1")
                        message = "PDF 已读取，请选择页码并加载。"
                    } else {
                        ImagePrep.assertRoomForPhoto(assets.size)
                        val data = withContext(Dispatchers.IO) { ImagePrep.photoDataUrl(context, uri) }
                        assets.add(Asset(Dates.newId(), name, data))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "读取文件失败。"
            } finally {
                pdfBusy = false
            }
        }
    }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { readFiles(it) }

    val takePhoto = rememberCameraCapture(
        onResult = { uri ->
            if (uri != null) readFiles(listOf(uri), fromCamera = true)
        },
        onDenied = { error = "需要相机权限才能拍照。" },
    )

    fun loadPages() {
        val doc = pdf ?: return
        val pages = try {
            ImagePrep.parsePages(doc.range, doc.pages)
        } catch (e: Exception) {
            error = e.message ?: "页码格式不正确。"
            return
        }
        val adding = pages.count { page -> assets.none { it.pdfId == doc.id && it.page == page } }
        try {
            ImagePrep.assertRoomForPages(assets.size, adding)
        } catch (e: Exception) {
            error = e.message ?: "本批最多 12 张 / 页，请减少所选页码。"
            return
        }
        scope.launch {
            pdfBusy = true
            error = ""
            try {
                for (page in pages) {
                    if (assets.any { it.pdfId == doc.id && it.page == page }) continue
                    val data = withContext(Dispatchers.IO) { ImagePrep.pageDataUrl(doc.file, page) }
                    assets.add(Asset(Dates.newId(), "${doc.name} · 第 $page 页", data, pdfId = doc.id, page = page))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "页面渲染失败：${e.message}"
            } finally {
                pdfBusy = false
            }
        }
    }

    fun recognize() {
        if (busy) return
        val pending = assets.filter { it.include && it.status != "done" }
        if (pending.isEmpty()) {
            error = "请先选择待识别素材。"
            return
        }
        busy = true
        job = "正在识别"
        error = ""
        message = ""
        task = scope.launch {
            try {
                pending.forEachIndexed { index, asset ->
                    message = "${index + 1} / ${pending.size} · ${asset.name}"
                    try {
                        val found = viewModel.recognize(asset.data, subject, solve)
                        addDrafts(found, asset)
                        replaceAsset(asset.id) { it.copy(status = "done", error = "") }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        replaceAsset(asset.id) { it.copy(status = "error", error = e.message ?: "识别失败。") }
                    }
                }
                message = "识别结束，请校对后保存。"
            } catch (e: CancellationException) {
                error = "已停止等待。已发出的请求仍可能产生 API 费用。"
                throw e
            } catch (e: Exception) {
                error = e.message ?: "识别失败。"
            } finally {
                busy = false
                job = ""
            }
        }
    }

    fun saveDrafts() {
        val selected = drafts.filter { it.selected && it.savedId.isEmpty() }
        if (selected.isEmpty()) {
            error = "请勾选待保存的题目。"
            return
        }
        val seen = state.questions.map { norm(it.title) }.toMutableSet()
        for (draft in selected) {
            if (draft.title.isBlank() || draft.answer.isBlank()) {
                error = "题目和参考答案不能为空，请先补全再保存。"
                return
            }
            if (draft.subject !in Rules.SUBJECTS) {
                error = "请为每道题选择有效学科。"
                return
            }
            if (!seen.add(norm(draft.title))) {
                error = "存在重复题目，请取消勾选或修改重复题目后再保存。"
                return
            }
        }
        val today = Dates.today()
        val records = selected.map { draft ->
            Question(
                id = draft.id,
                subject = draft.subject,
                title = draft.title.trim(),
                answer = draft.answer.trim(),
                reason = draft.reason.trim(),
                tag = draft.tag.trim(),
                cause = "其他",
                difficulty = "基础",
                image = if (draft.attach) draft.image else "",
                favorite = false,
                stage = 0,
                due = today,
                created = today,
                demo = false,
            )
        }
        if (!viewModel.addQuestions(records, "识别录入")) return
        selected.forEach { draft -> replaceDraft(draft.id) { it.copy(savedId = it.id, selected = false) } }
        error = ""
        viewModel.say("已保存 ${records.size} 道错题，可在错题库继续编辑。")
    }

    fun clearBatch() {
        assets.clear()
        drafts.clear()
        pdf?.file?.delete()
        pdf = null
        error = ""
        message = ""
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("拍照录题", "照片、截图、PDF，一页页整理成可以复习的错题。")
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("AI 设置") }

        SectionCard("把纸上的错题，收进自习室") {
            Text("拍一张照片，或选择试卷 PDF。识别后先校对，确认无误再放进错题库。", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = takePhoto,
                    enabled = !busy && !pdfBusy,
                    modifier = Modifier.weight(1f),
                ) { Text("拍照") }
                OutlinedButton(
                    onClick = {
                        pickFiles.launch(arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf"))
                    },
                    enabled = !busy && !pdfBusy,
                    modifier = Modifier.weight(1f),
                ) { Text("上传照片 / PDF") }
            }
            Text(
                text = "照片 JPG / PNG / WebP ≤ 12 MB；PDF ≤ 30 MB；一批最多 12 张 / 页。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            pdf?.let { doc ->
                Text("${doc.name} · 共 ${doc.pages} 页", style = MaterialTheme.typography.bodyLarge)
                OutlinedTextField(
                    value = doc.range,
                    onValueChange = { pdf = doc.copy(range = it) },
                    label = { Text("选择页码（每次最多 8 页，例如 1-3,5）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = ::loadPages,
                    enabled = !busy && !pdfBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("加载所选页面") }
            }

            Text("识别学科", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = subject.isEmpty(), onClick = { subject = "" }, label = { Text("自动判断") })
                Rules.SUBJECTS.forEach { item ->
                    FilterChip(selected = subject == item, onClick = { subject = item }, label = { Text(item) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = solve, onCheckedChange = { solve = it }, enabled = !busy)
                Text("为缺少答案的题生成参考解答", style = MaterialTheme.typography.bodyMedium)
            }

            Text("等待识别的素材 · ${assets.size} / 12", style = MaterialTheme.typography.labelLarge)
            if (assets.isEmpty()) {
                Text("还没有素材，试试拍照或上传。", style = MaterialTheme.typography.bodyMedium)
            } else {
                assets.forEach { asset ->
                    AssetRow(
                        asset = asset,
                        enabled = !busy,
                        onInclude = { checked -> replaceAsset(asset.id) { it.copy(include = checked) } },
                        onRetry = { confirmRetry = asset },
                        onRemove = { assets.removeAll { it.id == asset.id } },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = ::recognize,
                    enabled = !busy && !pdfBusy && assets.any { it.include && it.status != "done" },
                    modifier = Modifier.weight(1f),
                ) { Text("识别所选素材") }
                OutlinedButton(
                    onClick = {
                        if (drafts.any { it.savedId.isEmpty() }) confirmClear = true else clearBatch()
                    },
                    enabled = !busy && !pdfBusy,
                    modifier = Modifier.weight(1f),
                ) { Text("清空本批素材") }
            }
            if (busy) {
                TextButton(onClick = { task?.cancel() }, modifier = Modifier.fillMaxWidth()) { Text("取消本次任务") }
            }
            if (busy || pdfBusy) {
                Text(
                    text = "${job.ifEmpty { "正在读取文件…" }} $message",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (error.isNotEmpty()) {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Text(
                text = "只上传你勾选的素材。未识别的 PDF 原文件不会整份发送；选中页在本地转成图片，再交给视觉模型。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard("识别后，请看一眼这些细节") {
            Text(
                text = "题号、负号、上下标和几何图形容易识别错。可在下方修改题目、答案和学科；" +
                    "AI 补全的解答会单独标记。题目中的原始图示可选择作为附图保存。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        SectionCard("校对后，再收进错题库") {
            Text(
                text = "${drafts.size} 道识别结果 · 已保存 ${drafts.count { it.savedId.isNotEmpty() }} 道",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = "题目和参考答案均需填写。没有答案时可以自己补上，或开启上方“生成参考解答”后重新识别。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = ::saveDrafts,
                enabled = !busy && drafts.any { it.selected && it.savedId.isEmpty() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存勾选题目") }

            if (drafts.isEmpty()) {
                EmptyHint("这里等着你的第一道题", "识别结果会出现在这里，可逐题修改和筛选。")
            } else {
                drafts.forEach { draft ->
                    DraftCard(
                        draft = draft,
                        duplicate = draft.savedId.isEmpty() &&
                            state.questions.any { norm(it.title) == norm(draft.title) },
                        enabled = !busy,
                        onChange = { change -> replaceDraft(draft.id, change) },
                    )
                }
            }
        }

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }

    confirmRetry?.let { asset ->
        AlertDialog(
            onDismissRequest = { confirmRetry = null },
            title = { Text("重新识别这张素材？") },
            text = { Text("这会替换该素材尚未入库的识别草稿；已经保存的错题不会改变。") },
            confirmButton = {
                TextButton(onClick = {
                    drafts.removeAll { it.assetId == asset.id && it.savedId.isEmpty() }
                    replaceAsset(asset.id) { it.copy(status = "ready", error = "") }
                    confirmRetry = null
                }) { Text("重新识别") }
            },
            dismissButton = { TextButton(onClick = { confirmRetry = null }) { Text("取消") } },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空本批素材和识别草稿？") },
            text = { Text("已经入库的题目会保留，尚未入库的校对内容会被清除。") },
            confirmButton = {
                TextButton(onClick = {
                    clearBatch()
                    confirmClear = false
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun AssetRow(
    asset: Asset,
    enabled: Boolean,
    onInclude: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    val statusText = when (asset.status) {
        "done" -> "已识别"
        "error" -> "识别失败"
        else -> "待识别"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(checked = asset.include, onCheckedChange = onInclude, enabled = enabled)
            Column(modifier = Modifier.weight(1f)) {
                Text(asset.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (asset.error.isNotEmpty()) {
                    Text(asset.error, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
            if (asset.status == "done") {
                TextButton(onClick = onRetry, enabled = enabled) { Text("重新识别") }
            }
            TextButton(onClick = onRemove, enabled = enabled) { Text("移除") }
        }
        DataUrlImage(asset.data, modifier = Modifier.height(140.dp))
    }
}

@Composable
private fun DraftCard(
    draft: Draft,
    duplicate: Boolean,
    enabled: Boolean,
    onChange: ((Draft) -> Draft) -> Unit,
) {
    val locked = draft.savedId.isNotEmpty()
    val editable = enabled && !locked
    var subjectMenu by remember { mutableStateOf(false) }
    var showImage by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(
                checked = draft.selected,
                onCheckedChange = { checked -> onChange { it.copy(selected = checked) } },
                enabled = editable,
            )
            Text(draft.sourceName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = when {
                    locked -> "已入库"
                    draft.answerSource == "inferred" -> "AI 补全解答，需核对"
                    else -> "待校对"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            )
        }
        if (draft.warning.isNotEmpty()) {
            Text(draft.warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (duplicate) {
            Text("题库中存在相同题目，可修改后保存，或取消勾选。", style = MaterialTheme.typography.bodySmall)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("所属学科", style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = { subjectMenu = true }, enabled = editable) { Text(draft.subject) }
            DropdownMenu(expanded = subjectMenu, onDismissRequest = { subjectMenu = false }) {
                Rules.SUBJECTS.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item) },
                        onClick = {
                            onChange { it.copy(subject = item) }
                            subjectMenu = false
                        },
                    )
                }
            }
        }
        OutlinedTextField(
            value = draft.tag,
            onValueChange = { value -> onChange { it.copy(tag = value.take(80)) } },
            label = { Text("知识点") },
            singleLine = true,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.title,
            onValueChange = { value -> onChange { it.copy(title = value.take(10000)) } },
            label = { Text("题目 *") },
            minLines = 3,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.answer,
            onValueChange = { value -> onChange { it.copy(answer = value.take(10000)) } },
            label = { Text("参考答案 / 解题过程 *") },
            minLines = 3,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.reason,
            onValueChange = { value -> onChange { it.copy(reason = value.take(1000)) } },
            label = { Text("当时为什么错（自己补充）") },
            singleLine = true,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = draft.attach,
                onCheckedChange = { checked -> onChange { it.copy(attach = checked) } },
                enabled = editable,
            )
            Text("将本页原图作为附图保存（同页多题会分别附图）", style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = { showImage = !showImage }) { Text(if (showImage) "收起原图" else "查看原图") }
        if (showImage) DataUrlImage(draft.image)
    }
}
