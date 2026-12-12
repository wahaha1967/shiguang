package com.shiguang.study.ai

import com.shiguang.study.data.AiConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Defaults, validation and key masking that mirror the desktop AI settings panel. */
object AiSettings {

    val DEFAULTS = AiConfig(
        provider = LlmClient.PROVIDER_QWEN,
        base = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        vision = "qwen3-vl-plus",
        text = "qwen-plus",
        deepseekBase = "https://api.deepseek.com",
        deepseekVision = "deepseek-flash",
        deepseekText = "deepseek-flash",
    )

    const val QWEN_INTL_BASE = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1"

    val LEVELS = listOf("同难度", "循序渐进")

    private val MODEL = Regex("^[\\w.:-]{1,120}$")

    fun providerName(provider: String): String =
        if (provider == LlmClient.PROVIDER_DEEPSEEK) "DeepSeek" else "通义千问"

    fun validate(raw: AiConfig): AiConfig {
        if (raw.provider != LlmClient.PROVIDER_QWEN && raw.provider != LlmClient.PROVIDER_DEEPSEEK) {
            throw AiException("请选择千问或 DeepSeek。")
        }
        if (!listOf(raw.vision, raw.text, raw.deepseekVision, raw.deepseekText).all { MODEL.matches(it) }) {
            throw AiException("请检查模型名称。")
        }
        return raw.copy(
            base = normalize(raw.base, LlmClient.PROVIDER_QWEN),
            deepseekBase = normalize(raw.deepseekBase, LlmClient.PROVIDER_DEEPSEEK),
        )
    }

    private fun normalize(value: String, provider: String): String {
        val url = value.trim().trimEnd('/').toHttpUrlOrNull()
            ?: throw AiException("请填写完整的 HTTPS 接口基础地址。")
        val common = url.scheme == "https" && url.username.isEmpty() && url.password.isEmpty() &&
            url.query == null && url.fragment == null && url.port == 443
        val host = url.host
        val path = url.encodedPath.trimEnd('/')
        val valid = if (provider == LlmClient.PROVIDER_QWEN) {
            (host == "aliyuncs.com" || host.endsWith(".aliyuncs.com")) && path.endsWith("/compatible-mode/v1")
        } else {
            host == "api.deepseek.com" && (path.isEmpty() || path == "/v1")
        }
        if (!common || !valid) {
            throw AiException(
                if (provider == LlmClient.PROVIDER_QWEN) {
                    "请填写百炼官方 HTTPS 基础地址，以 /compatible-mode/v1 结尾。"
                } else {
                    "请填写 DeepSeek 官方基础地址 https://api.deepseek.com 或 https://api.deepseek.com/v1。"
                },
            )
        }
        return url.toString().trimEnd('/')
    }

    /** First and last four characters, or **** when the key is short. */
    fun preview(plain: String): String {
        val runes = plain.trim().toList()
        return if (runes.size <= 12) "****" else "${runes.take(4).joinToString("")}****${runes.takeLast(4).joinToString("")}"
    }
}
