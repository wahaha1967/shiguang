@file:OptIn(ExperimentalSerializationApi::class)

package com.shiguang.study.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/** Encodes and validates the backup document shared with the desktop app. */
object Backup {

    private val ID = Regex("^[A-Za-z0-9_-]{1,100}$")
    private val IMAGE = Regex("^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$")

    private val compact = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val pretty = Json(compact) { prettyPrint = true }

    fun encode(state: StudyState): String = pretty.encodeToString(StudyState.serializer(), state)

    fun fileName(today: String = Dates.today()): String = "拾光自习室-完整备份-$today.json"

    fun decode(text: String): StudyState {
        val state = try {
            compact.decodeFromString(StudyState.serializer(), text)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("不是拾光自习室的有效备份（版本 1）", e)
        }
        validate(state)
        return state
    }

    fun validate(state: StudyState) {
        if (state.schema != 1) throw IllegalArgumentException("不是拾光自习室的有效备份（版本 1）")

        val questionIds = HashSet<String>()
        for (q in state.questions + state.trash) {
            val usable = ID.matches(q.id) && questionIds.add(q.id) &&
                Rules.SUBJECTS.contains(q.subject) && q.title.isNotBlank() && q.answer.isNotBlank() &&
                Dates.valid(q.due) && Dates.valid(q.created) && q.stage in 0..5
            if (!usable) throw IllegalArgumentException("备份中的题目数据不完整或存在重复编号")
            val textOk = q.title.length <= 10000 && q.answer.length <= 10000 &&
                q.image.length <= 2200000 && (q.image.isEmpty() || IMAGE.matches(q.image))
            if (!textOk) throw IllegalArgumentException("题目文字或图片格式不符合要求")
            if (q.reason.length > 10000 || q.tag.length > 10000 || q.cause.length > 10000 || q.difficulty.length > 10000) {
                throw IllegalArgumentException("题目字段格式有误")
            }
        }
        if (state.questions.size + state.trash.size > 3000 || state.logs.size > 50000) {
            throw IllegalArgumentException("备份数据量过大")
        }

        val logIds = HashSet<String>()
        for (log in state.logs) {
            val usable = ID.matches(log.id) && logIds.add(log.id) && Dates.valid(log.date) &&
                Rules.LOG_TYPES.contains(log.type) && log.points >= 0 && log.points <= 30 &&
                (log.minutes ?: 0.0) >= 0
            if (!usable) throw IllegalArgumentException("学习记录格式有误")
            if ((log.type == "review" || log.type == "practice") && !Rules.GRADES.contains(log.grade)) {
                throw IllegalArgumentException("复习记录格式有误")
            }
        }

        val rewardIds = HashSet<String>()
        for (reward in state.rewards) {
            val usable = ID.matches(reward.id) && rewardIds.add(reward.id) &&
                reward.name.isNotBlank() && reward.cost in 1..10000
            if (!usable) throw IllegalArgumentException("奖励数据有误")
        }

        val redemptionIds = HashSet<String>()
        for (redemption in state.redemptions) {
            val usable = ID.matches(redemption.id) && redemptionIds.add(redemption.id) &&
                Dates.valid(redemption.date) && redemption.cost >= 1
            if (!usable) throw IllegalArgumentException("兑换记录有误")
        }

        val prefs = state.prefs
        val prefsOk = prefs.name.isNotBlank() && prefs.name.length <= 20 && prefs.goal in 1..100 &&
            prefs.minutes in 1..120 && (prefs.theme == "light" || prefs.theme == "night")
        if (!prefsOk) throw IllegalArgumentException("偏好设置不符合要求")

        val timer = state.timer
        if (timer != null) {
            val timerOk = timer.remaining >= 0 && timer.duration in 60.0..7200.0 &&
                timer.remaining <= timer.duration && (!timer.running || timer.end != null)
            if (!timerOk) throw IllegalArgumentException("计时数据有误")
        }

        val setIds = HashSet<String>()
        val variantIds = HashSet<String>()
        for (set in state.aiSets) {
            if (!ID.matches(set.id) || !setIds.add(set.id) || set.questions.size != 3) {
                throw IllegalArgumentException("举一反三数据有误")
            }
            for (variant in set.questions) {
                val usable = ID.matches(variant.id) && variantIds.add(variant.id) &&
                    variant.knowledge.length <= 200 && variant.note.length <= 5000
                if (!usable) throw IllegalArgumentException("举一反三数据有误")
            }
        }

        val config = state.aiConfig
        if (config != null && config.provider != "qwen" && config.provider != "deepseek") {
            throw IllegalArgumentException("AI 设置数据有误")
        }
    }
}
