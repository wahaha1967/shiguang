package com.shiguang.study.ai

import com.shiguang.study.data.AiConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class AiSettingsTest {

    private fun reject(config: AiConfig) {
        try {
            AiSettings.validate(config)
            fail("应当拒绝：$config")
        } catch (expected: AiException) {
            assertEquals(true, expected.message?.isNotEmpty())
        }
    }

    @Test
    fun `defaults are accepted unchanged`() {
        val validated = AiSettings.validate(AiSettings.DEFAULTS)
        assertEquals(AiSettings.DEFAULTS, validated)
    }

    @Test
    fun `official endpoints are accepted`() {
        val qwen = AiSettings.DEFAULTS.copy(base = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1/")
        assertEquals("https://dashscope-intl.aliyuncs.com/compatible-mode/v1", AiSettings.validate(qwen).base)

        val space = AiSettings.DEFAULTS.copy(base = "https://my-space.modelscope.aliyuncs.com/compatible-mode/v1")
        assertEquals(space.base, AiSettings.validate(space).base)

        val deepseekV1 = AiSettings.DEFAULTS.copy(deepseekBase = "https://api.deepseek.com/v1")
        assertEquals("https://api.deepseek.com/v1", AiSettings.validate(deepseekV1).deepseekBase)
    }

    @Test
    fun `anything outside the allowlist is rejected`() {
        reject(AiSettings.DEFAULTS.copy(base = "http://dashscope.aliyuncs.com/compatible-mode/v1"))
        reject(AiSettings.DEFAULTS.copy(base = "https://dashscope.aliyuncs.com/v1"))
        reject(AiSettings.DEFAULTS.copy(base = "https://evil.example.com/compatible-mode/v1"))
        reject(AiSettings.DEFAULTS.copy(base = "https://user:pass@dashscope.aliyuncs.com/compatible-mode/v1"))
        reject(AiSettings.DEFAULTS.copy(base = "https://dashscope.aliyuncs.com/compatible-mode/v1?x=1"))
        reject(AiSettings.DEFAULTS.copy(base = "https://dashscope.aliyuncs.com:8443/compatible-mode/v1"))
        reject(AiSettings.DEFAULTS.copy(base = "dashscope.aliyuncs.com/compatible-mode/v1"))
        reject(AiSettings.DEFAULTS.copy(deepseekBase = "https://api.deepseek.com/v2"))
        reject(AiSettings.DEFAULTS.copy(deepseekBase = "https://deepseek.example.com"))
        reject(AiSettings.DEFAULTS.copy(provider = "openai"))
    }

    @Test
    fun `model names are checked`() {
        reject(AiSettings.DEFAULTS.copy(vision = ""))
        reject(AiSettings.DEFAULTS.copy(text = "qwen plus"))
        reject(AiSettings.DEFAULTS.copy(deepseekText = "model/../etc"))
    }

    @Test
    fun `provider names and key previews`() {
        assertEquals("通义千问", AiSettings.providerName(LlmClient.PROVIDER_QWEN))
        assertEquals("DeepSeek", AiSettings.providerName(LlmClient.PROVIDER_DEEPSEEK))
        assertEquals("****", AiSettings.preview("sk-short"))
        assertEquals("sk-S****6789", AiSettings.preview("sk-SECRET-KEY-6789"))
    }
}
