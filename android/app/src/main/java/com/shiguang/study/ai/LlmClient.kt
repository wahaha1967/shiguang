package com.shiguang.study.ai

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.parseToJsonElement
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Every AI failure the user can see; the message is already Chinese and never carries the key. */
class AiException(message: String) : Exception(message)

/** One chat message; [content] is either a plain string or a text + image_url array. */
class ChatMessage(val role: String, val content: JsonElement)

/**
 * Calls the provider directly. The endpoint allowlist, the redirect ban, the forwarded
 * fields and the key redaction mirror `desktop/internal/llm` and must not be relaxed.
 */
class LlmClient {

    suspend fun chat(base: String, model: String, apiKey: String, messages: List<ChatMessage>): JsonElement {
        val resolved = provider(base)
        requireModel(model)
        val key = requireKey(apiKey)

        val payload = buildJsonObject {
            put("model", model)
            put("messages", buildJsonArray { messages.forEach { add(it.toJson()) } })
            put("response_format", buildJsonObject { put("type", "json_object") })
            put("max_tokens", MAX_TOKENS)
            put("stream", false)
            if (resolved == PROVIDER_DEEPSEEK) {
                put("thinking", buildJsonObject { put("type", "disabled") })
            } else {
                put("enable_thinking", false)
            }
        }

        val body = payload.toString().toByteArray(Charsets.UTF_8)
        if (body.size > MAX_REQUEST_BYTES) throw AiException("上传内容过大，请减少页数或压缩图片。")

        val request = Request.Builder()
            .url(targetUrl(base))
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val (status, bytes) = try {
            execute(request)
        } catch (timeout: SocketTimeoutException) {
            throw AiException(TIMEOUT_MESSAGE)
        } catch (timeout: InterruptedIOException) {
            throw AiException(TIMEOUT_MESSAGE)
        } catch (network: IOException) {
            throw AiException(NETWORK_MESSAGE)
        }

        if (status !in 200..299) throw AiException(errorText(status, upstreamMessage(bytes, key)))
        return contentOf(bytes, key)
    }

    /** Returns "qwen" or "deepseek"; anything outside the official endpoints is rejected. */
    fun provider(base: String): String {
        val trimmed = base.trim()
        if (trimmed.isEmpty()) throw AiException("接口地址不能为空。")
        val url = trimmed.toHttpUrlOrNull()
            ?: throw AiException(HTTPS_ONLY_MESSAGE)
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty() ||
            url.query != null || url.fragment != null || url.port != HTTPS_PORT
        ) {
            throw AiException(HTTPS_ONLY_MESSAGE)
        }
        val host = url.host
        val path = url.encodedPath.trimEnd('/')
        val qwen = (host == QWEN_HOST || host.endsWith(".$QWEN_HOST")) && path.endsWith(QWEN_PATH_SUFFIX)
        val deepseek = host == DEEPSEEK_HOST && (path.isEmpty() || path == DEEPSEEK_PATH)
        return when {
            qwen -> PROVIDER_QWEN
            deepseek -> PROVIDER_DEEPSEEK
            else -> throw AiException("仅接受百炼或 DeepSeek 官方接口基础地址。")
        }
    }

    fun targetUrl(base: String): String = base.trim().trimEnd('/') + "/chat/completions"

    private fun requireModel(model: String) {
        if (!MODEL_REGEX.matches(model)) throw AiException("请检查模型名称。")
    }

    private fun requireKey(apiKey: String): String {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty() || apiKey.length > MAX_KEY_LENGTH ||
            apiKey.contains('\n') || apiKey.contains('\r')
        ) {
            throw AiException("服务商密钥无效，请重新保存 API Key。")
        }
        return trimmed
    }

    private suspend fun execute(request: Request): Pair<Int, ByteArray> =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { opened ->
                            val bytes = readLimited(opened)
                            if (continuation.isActive) continuation.resume(opened.code to bytes)
                        }
                    } catch (failure: Throwable) {
                        if (continuation.isActive) continuation.resumeWithException(failure)
                    }
                }
            })
        }

    private fun readLimited(response: Response): ByteArray {
        val stream = response.body?.byteStream() ?: return ByteArray(0)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_RESPONSE_BYTES) throw AiException("模型响应过大，请减少题量。")
        }
        return out.toByteArray()
    }

    private fun upstreamMessage(bytes: ByteArray, key: String): String {
        val parsed = runCatching { JSON.parseToJsonElement(String(bytes, Charsets.UTF_8)) }
            .getOrNull() as? JsonObject ?: return ""
        val errorMessage = (parsed["error"] as? JsonObject)?.get("message").stringOrNull()
        val raw = errorMessage
            ?: parsed["detail"].stringOrNull()
            ?: parsed["message"].stringOrNull()
            ?: return ""
        return redact(raw, key)
    }

    private fun contentOf(bytes: ByteArray, key: String): JsonElement {
        val data = runCatching { JSON.parseToJsonElement(String(bytes, Charsets.UTF_8)) }.getOrNull()
            as? JsonObject ?: throw AiException("接口返回的不是 JSON，请检查基础地址或服务状态。")

        val errorObject = data["error"] as? JsonObject
        if (errorObject != null) {
            val message = errorObject["message"].stringOrNull().orEmpty().ifEmpty { "模型返回错误" }
            throw AiException(errorText(400, redact(message, key)))
        }

        val choice = (data["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
        if (choice?.get("finish_reason").stringOrNull() == "length") {
            throw AiException("模型返回被截断，请减少本页题量后重试。")
        }

        val content = (choice?.get("message") as? JsonObject)?.get("content").stringOrNull()?.trim()
        if (content.isNullOrEmpty()) throw AiException("模型没有返回可用内容。")

        val stripped = content.replace(FENCE_START, "").replace(FENCE_END, "")
        return runCatching { JSON.parseToJsonElement(stripped) }
            .getOrElse { throw AiException("AI 返回格式异常，尚未保存任何题目，请重试。") }
    }

    private fun errorText(status: Int, message: String): String {
        val hint = when (status) {
            401 -> "API Key 无效，或密钥与接口地域不一致。"
            403 -> "此模型未开通或当前密钥没有权限。"
            404 -> "接口地址或模型名称不存在。"
            429 -> "调用频率或额度受限，请稍后再试。"
            413 -> "上传内容过大，请减少页数或压缩图片。"
            502 -> "上游服务暂时不可用。"
            else -> "服务请求失败（$status）。"
        }
        return if (message.isEmpty()) hint else "$hint ${message.take(250)}"
    }

    private fun redact(text: String, key: String): String =
        if (key.isEmpty()) text else text.replace(key, "[密钥已隐藏]")

    private fun ChatMessage.toJson(): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    companion object {
        const val PROVIDER_QWEN = "qwen"
        const val PROVIDER_DEEPSEEK = "deepseek"

        private const val QWEN_HOST = "aliyuncs.com"
        private const val QWEN_PATH_SUFFIX = "/compatible-mode/v1"
        private const val DEEPSEEK_HOST = "api.deepseek.com"
        private const val DEEPSEEK_PATH = "/v1"
        private const val HTTPS_PORT = 443

        private const val MAX_TOKENS = 8192
        private const val MAX_REQUEST_BYTES = 25 * 1024 * 1024
        private const val MAX_RESPONSE_BYTES = 3 * 1024 * 1024
        private const val MAX_KEY_LENGTH = 500
        private const val TIMEOUT_SECONDS = 100L

        private const val HTTPS_ONLY_MESSAGE = "仅接受服务商官方 HTTPS 接口基础地址。"
        private const val TIMEOUT_MESSAGE = "请求超时，内容已保留，可稍后重试。"
        private const val NETWORK_MESSAGE = "网络请求失败。请检查网络，或确认本地服务正在运行。"

        private val MODEL_REGEX = Regex("^[\\w.:-]{1,120}$")
        private val FENCE_START = Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE)
        private val FENCE_END = Regex("\\s*```$")
        private val JSON = Json
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()

        private val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

        fun textMessage(text: String): ChatMessage = ChatMessage("user", JsonPrimitive(text))

        fun visionMessage(text: String, imageDataUrl: String): ChatMessage =
            ChatMessage(
                role = "user",
                content = buildJsonArray {
                    addJsonObject {
                        put("type", "text")
                        put("text", text)
                    }
                    addJsonObject {
                        put("type", "image_url")
                        put("image_url", buildJsonObject { put("url", imageDataUrl) })
                    }
                },
            )
    }
}

/** A JSON string value, or null when the element is missing or not a string. */
internal fun JsonElement?.stringOrNull(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content
