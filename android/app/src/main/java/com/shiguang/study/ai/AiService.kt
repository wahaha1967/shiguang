package com.shiguang.study.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Base64
import com.shiguang.study.data.AiConfig
import com.shiguang.study.data.AiSet
import com.shiguang.study.data.AiVariant
import com.shiguang.study.data.Dates
import com.shiguang.study.data.Question
import com.shiguang.study.data.Rules
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream

/** Resolved provider settings; the plaintext key only ever lives here, in memory. */
class AiTarget(
    val provider: String,
    val base: String,
    val visionModel: String,
    val textModel: String,
    apiKey: String,
) {
    internal val key: String = apiKey

    val displayName: String
        get() = if (provider == LlmClient.PROVIDER_DEEPSEEK) "DeepSeek" else "通义千问"

    fun requireKey() {
        if (key.isBlank()) throw AiException("请先展开 AI 连接设置，保存 $displayName 的 API Key。")
    }

    override fun toString(): String =
        "AiTarget(provider=$provider, base=$base, vision=$visionModel, text=$textModel, key=[密钥已隐藏])"

    companion object {
        fun of(config: AiConfig, apiKey: String): AiTarget = when (config.provider) {
            LlmClient.PROVIDER_QWEN -> AiTarget(
                LlmClient.PROVIDER_QWEN, config.base, config.vision, config.text, apiKey,
            )
            LlmClient.PROVIDER_DEEPSEEK -> AiTarget(
                LlmClient.PROVIDER_DEEPSEEK,
                config.deepseekBase,
                config.deepseekVision,
                config.deepseekText,
                apiKey,
            )
            else -> throw AiException("请选择千问或 DeepSeek。")
        }
    }
}

/** One recognised question; it stays a draft until the user checks and saves it. */
data class OcrDraft(
    val id: String,
    val subject: String,
    val title: String,
    val answer: String,
    val tag: String,
    val answerSource: String,
    val warning: String,
)

/**
 * The three AI jobs. Every result is validated before it is returned, so a rejected
 * answer never reaches the database.
 */
class AiService(private val client: LlmClient = LlmClient()) {

    /** One image per call, exactly like the desktop loop over the pending assets. */
    suspend fun recognize(
        target: AiTarget,
        imageDataUrl: String,
        subject: String,
        solve: Boolean,
    ): List<OcrDraft> {
        target.requireKey()
        val instruction = Prompts.ocr(
            subjectText = subject.ifBlank { Prompts.DEFAULT_SUBJECT },
            solveText = if (solve) Prompts.SOLVE_ON else Prompts.SOLVE_OFF,
        )
        val raw = client.chat(
            target.base,
            target.visionModel,
            target.key,
            listOf(LlmClient.visionMessage(instruction, imageDataUrl)),
        )
        val drafts = ocrDrafts(raw, subject)
        if (drafts.isEmpty()) throw AiException("这张素材未识别到完整题目，请检查清晰度或裁剪后再试。")
        return drafts
    }

    /** Generation and the independent review stay two separate calls; neither may be merged. */
    suspend fun generateVariants(
        target: AiTarget,
        source: Question,
        level: String,
        onReview: () -> Unit = {},
    ): AiSet {
        target.requireKey()
        val generateText = Prompts.generate(level, Prompts.sourceForGenerate(source))
        val withImage = source.image.isNotBlank()
        val generateMessage = if (withImage) {
            LlmClient.visionMessage(generateText, source.image)
        } else {
            LlmClient.textMessage(generateText)
        }
        val raw = client.chat(
            target.base,
            if (withImage) target.visionModel else target.textModel,
            target.key,
            listOf(generateMessage),
        )
        val draft = variants(raw, source)

        onReview()
        val reviewPrompt = Prompts.review(level, Prompts.sourceForReview(source), Prompts.draftForReview(draft))
        val checked = client.chat(
            target.base,
            target.textModel,
            target.key,
            listOf(LlmClient.textMessage(reviewPrompt)),
        )
        val checkedObject = checked as? JsonObject
        if (checkedObject?.get("verified")?.booleanOrNull() != true) {
            throw AiException(
                "本组题目未通过 AI 校核，尚未保存。" +
                    text(checkedObject?.get("message"), MAX_REVIEW_MESSAGE),
            )
        }

        return AiSet(
            id = Dates.newId(),
            aiReviewed = true,
            sourceId = source.id,
            sourceTitle = source.title,
            subject = source.subject,
            created = Dates.today(),
            questions = variants(checked, source),
        )
    }

    suspend fun testConnection(target: AiTarget): String {
        target.requireKey()
        val textCheck = client.chat(
            target.base,
            target.textModel,
            target.key,
            listOf(LlmClient.textMessage(Prompts.testText())),
        )
        if ((textCheck as? JsonObject)?.get("ok")?.booleanOrNull() != true) {
            throw AiException("文本模型返回格式不符合预期，请检查模型设置。")
        }

        val visionCheck = client.chat(
            target.base,
            target.visionModel,
            target.key,
            listOf(LlmClient.visionMessage(Prompts.testVision(), testImageDataUrl())),
        )
        val visionObject = visionCheck as? JsonObject
        val answer = (visionObject?.get("answer") as? JsonPrimitive)?.content?.trim()
        if (visionObject?.get("ok")?.booleanOrNull() != true || answer != "5") {
            throw AiException("视觉模型连通，但未能正确读取测试图片，请检查所选模型。")
        }
        return "${target.displayName}：文本模型与视觉模型均已连通。"
    }

    private fun ocrDrafts(raw: JsonElement, subject: String): List<OcrDraft> {
        val questions = (raw as? JsonObject)?.get("questions") as? JsonArray
        if (questions == null || questions.size > MAX_OCR_QUESTIONS) {
            throw AiException("识别结果结构异常（每张最多 12 题），请裁剪后再试。")
        }
        val fallbackSubject = subject.ifBlank { "数学" }
        return questions.map { element ->
            val question = element as? JsonObject ?: throw AiException("识别结果包含空题目，请重试。")
            val rawTitle = question["title"].stringOrNull().orEmpty()
            val rawAnswer = question["answer"].stringOrNull().orEmpty()
            val title = text(question["title"])
            if (title.isEmpty()) throw AiException("识别结果包含空题目，请重试。")
            if (rawTitle.length > MAX_TEXT || rawAnswer.length > MAX_TEXT) {
                throw AiException("识别内容过长，请把本页题目裁剪为更小的区域后重试。")
            }
            OcrDraft(
                id = Dates.newId(),
                subject = question["subject"].stringOrNull()
                    ?.takeIf { Rules.SUBJECTS.contains(it) } ?: fallbackSubject,
                title = title,
                answer = text(question["answer"]),
                tag = text(question["knowledge"], MAX_TAG),
                answerSource = if (question["answer_source"].stringOrNull() == "original") {
                    "original"
                } else {
                    "inferred"
                },
                warning = text(question["warning"], MAX_WARNING),
            )
        }
    }

    private fun variants(raw: JsonElement, source: Question): List<AiVariant> {
        val questions = (raw as? JsonObject)?.get("questions") as? JsonArray
        if (questions == null || questions.size != VARIANT_COUNT) {
            throw AiException("AI 没有返回完整的三道题，请重试。")
        }
        val seen = hashSetOf(norm(source.title))
        return questions.map { element ->
            val question = element as? JsonObject ?: throw AiException("生成题缺少题目、答案或解析，请重试。")
            val rawTitle = question["title"].stringOrNull().orEmpty()
            val rawAnswer = question["answer"].stringOrNull().orEmpty()
            val rawExplanation = question["explanation"].stringOrNull().orEmpty()
            if (text(question["title"]).isEmpty() || text(question["answer"]).isEmpty() ||
                text(question["explanation"]).isEmpty()
            ) {
                throw AiException("生成题缺少题目、答案或解析，请重试。")
            }
            if (rawTitle.length > MAX_TEXT || rawAnswer.length > MAX_ANSWER ||
                rawExplanation.length > MAX_ANSWER
            ) {
                throw AiException("生成题或解析过长，请重新生成更精炼的内容。")
            }
            val title = text(question["title"])
            if (!seen.add(norm(title))) throw AiException("生成题与原题或其他生成题重复，请重新生成。")
            AiVariant(
                id = Dates.newId(),
                title = title,
                answer = text(question["answer"], MAX_ANSWER),
                explanation = text(question["explanation"], MAX_ANSWER),
                knowledge = knowledge(question["knowledge"], source),
            )
        }
    }

    private fun knowledge(element: JsonElement?, source: Question): String {
        val raw = element.stringOrNull().orEmpty()
        val chosen = when {
            raw.isNotEmpty() -> raw
            source.tag.isNotEmpty() -> source.tag
            else -> source.subject
        }
        return chosen.trim().take(MAX_KNOWLEDGE)
    }

    private fun text(element: JsonElement?, limit: Int = MAX_TEXT): String =
        element.stringOrNull()?.trim()?.take(limit).orEmpty()

    private fun norm(value: String): String = value.replace(WHITESPACE, "").lowercase()

    /** Same 200x60 "2 + 3 = ?" canvas the desktop test draws, so both sides probe the same thing. */
    private fun testImageDataUrl(): String {
        val bitmap = Bitmap.createBitmap(200, 60, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 24f
        }
        canvas.drawText("2 + 3 = ?", 15f, 40f, paint)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private companion object {
        const val MAX_OCR_QUESTIONS = 12
        const val VARIANT_COUNT = 3
        const val MAX_TEXT = 10000
        const val MAX_ANSWER = 4500
        const val MAX_TAG = 80
        const val MAX_WARNING = 500
        const val MAX_KNOWLEDGE = 200
        const val MAX_REVIEW_MESSAGE = 200
        val WHITESPACE = Regex("\\s+")
    }
}

private fun JsonElement?.booleanOrNull(): Boolean? =
    (this as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()
