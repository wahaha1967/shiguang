package com.shiguang.study.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiguang.study.ai.AiSettings
import com.shiguang.study.ai.LlmClient
import com.shiguang.study.data.AiConfig
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StudyViewModel
import kotlinx.coroutines.launch

private const val QWEN_KEY_URL = "https://help.aliyun.com/zh/model-studio/get-api-key"
private const val DEEPSEEK_KEY_URL = "https://platform.deepseek.com/api_keys"

@Composable
fun AiSettingsScreen(viewModel: StudyViewModel, onBack: () -> Unit) {
    val keys by viewModel.aiKeys.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember { viewModel.aiConfig() }

    var provider by remember { mutableStateOf(initial.provider) }
    var base by remember { mutableStateOf(initial.base) }
    var vision by remember { mutableStateOf(initial.vision) }
    var text by remember { mutableStateOf(initial.text) }
    var deepseekBase by remember { mutableStateOf(initial.deepseekBase) }
    var deepseekVision by remember { mutableStateOf(initial.deepseekVision) }
    var deepseekText by remember { mutableStateOf(initial.deepseekText) }
    var qwenKey by remember(keys["qwen"]) { mutableStateOf(keys["qwen"].orEmpty()) }
    var deepseekKey by remember(keys["deepseek"]) { mutableStateOf(keys["deepseek"].orEmpty()) }
    var status by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val qwen = provider == LlmClient.PROVIDER_QWEN
    val providerName = AiSettings.providerName(provider)

    fun draft(): AiConfig = AiConfig(
        provider = provider,
        base = base.trim(),
        vision = vision.trim(),
        text = text.trim(),
        deepseekBase = deepseekBase.trim(),
        deepseekVision = deepseekVision.trim(),
        deepseekText = deepseekText.trim(),
    )

    fun storeKeys(onDone: (Int) -> Unit) {
        scope.launch {
            var stored = 0
            if (viewModel.storeAiKey(LlmClient.PROVIDER_QWEN, qwenKey)) stored++
            if (viewModel.storeAiKey(LlmClient.PROVIDER_DEEPSEEK, deepseekKey)) stored++
            onDone(stored)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("AI 连接设置 · $providerName", "照片 / PDF 识别、出题和答案校核均使用所选服务商。更改后请保存设置。")

        SectionCard("AI 服务商") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = qwen,
                    onClick = { provider = LlmClient.PROVIDER_QWEN },
                    label = { Text("通义千问 Qwen（默认）") },
                )
                FilterChip(
                    selected = !qwen,
                    onClick = { provider = LlmClient.PROVIDER_DEEPSEEK },
                    label = { Text("DeepSeek") },
                )
            }
            Text(
                text = "当前服务商：$providerName · 识别、出题与校核都走这个服务商",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(if (qwen) "百炼（千问）" else "DeepSeek") {
            if (qwen) {
                OutlinedTextField(
                    value = base,
                    onValueChange = { base = it },
                    label = { Text("百炼接口基础地址（与 API Key 所在地域一致）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { base = AiSettings.DEFAULTS.base }) { Text("北京公共域名") }
                    TextButton(onClick = { base = AiSettings.QWEN_INTL_BASE }) { Text("新加坡公共域名") }
                }
                Text(
                    text = "也可粘贴控制台提供的业务空间专属基础地址。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = vision,
                    onValueChange = { vision = it },
                    label = { Text("照片 / PDF 视觉识别模型") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("举一反三文本模型") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                KeyField(
                    label = "千问 API Key（加密保存在本机）",
                    value = qwenKey,
                    onValueChange = { qwenKey = it },
                    hasKey = !keys["qwen"].isNullOrEmpty(),
                    placeholder = "在这里填写百炼 API Key",
                    hint = if (!keys["qwen"].isNullOrEmpty()) {
                        "已加密保存在本机；重新填写即可覆盖，可点「清除当前服务商密钥」删除。"
                    } else {
                        "保存后由系统密钥库加密写入数据库；应用不留明文，学习备份也不含密钥。"
                    },
                    linkLabel = "获取千问 API Key",
                    url = QWEN_KEY_URL,
                    onOpenLink = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) },
                )
            } else {
                OutlinedTextField(
                    value = deepseekBase,
                    onValueChange = { deepseekBase = it },
                    label = { Text("DeepSeek 接口基础地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "官方地址：https://api.deepseek.com（也支持 /v1）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = deepseekVision,
                    onValueChange = { deepseekVision = it },
                    label = { Text("照片 / PDF 视觉识别模型") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "默认 deepseek-flash，需支持图片输入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = deepseekText,
                    onValueChange = { deepseekText = it },
                    label = { Text("举一反三文本模型") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                KeyField(
                    label = "DeepSeek API Key（加密保存在本机）",
                    value = deepseekKey,
                    onValueChange = { deepseekKey = it },
                    hasKey = !keys["deepseek"].isNullOrEmpty(),
                    placeholder = "在这里填写 DeepSeek API Key",
                    hint = if (!keys["deepseek"].isNullOrEmpty()) {
                        "已加密保存在本机；重新填写即可覆盖，可点「清除当前服务商密钥」删除。"
                    } else {
                        "与千问密钥各自独立保存，切换服务商不会混用。"
                    },
                    linkLabel = "获取 DeepSeek API Key",
                    url = DEEPSEEK_KEY_URL,
                    onOpenLink = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (viewModel.saveAiConfig(draft())) {
                            storeKeys { stored ->
                                status = if (stored > 0) "设置已保存；API Key 已加密保存在本机。" else "设置已保存。"
                                statusError = false
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) { Text("保存设置") }
                OutlinedButton(
                    onClick = {
                        if (!viewModel.saveAiConfig(draft())) return@OutlinedButton
                        busy = true
                        status = "正在测试文本和视觉模型…"
                        statusError = false
                        scope.launch {
                            viewModel.storeAiKey(LlmClient.PROVIDER_QWEN, qwenKey)
                            viewModel.storeAiKey(LlmClient.PROVIDER_DEEPSEEK, deepseekKey)
                            val result = runCatching { viewModel.testConnection() }
                            busy = false
                            result
                                .onSuccess {
                                    status = it
                                    viewModel.say("$providerName 两个模型连接测试通过。")
                                }
                                .onFailure {
                                    status = it.message ?: "连接测试失败。"
                                    statusError = true
                                    viewModel.say(status, true)
                                }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) { Text("测试连接") }
            }
            TextButton(
                onClick = {
                    scope.launch {
                        if (viewModel.removeAiKey(provider)) {
                            status = "已清除 $providerName 的密钥。"
                            statusError = false
                        }
                    }
                },
                enabled = !busy,
            ) { Text("清除当前服务商密钥") }

            if (status.isNotEmpty()) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (statusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }

        Text(
            text = "AI 功能会把所选题目、图片或 PDF 页面发送到你选择的服务商，可能产生 API 费用。" +
                "普通整理和复习继续离线使用。API Key 由系统密钥库加密后存入数据库，应用不保存明文，学习备份也不含密钥。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }
}

@Composable
private fun KeyField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hasKey: Boolean,
    placeholder: String,
    hint: String,
    linkLabel: String,
    url: String,
    onOpenLink: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(if (hasKey) "重新填写即可覆盖" else placeholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick = { onOpenLink(url) }) { Text(linkLabel) }
}
