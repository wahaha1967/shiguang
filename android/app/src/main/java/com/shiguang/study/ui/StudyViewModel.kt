package com.shiguang.study.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shiguang.study.data.Backup
import com.shiguang.study.data.CsvExport
import com.shiguang.study.data.Dates
import com.shiguang.study.data.AiConfig
import com.shiguang.study.data.AiSet
import com.shiguang.study.data.AiVariant
import com.shiguang.study.data.LogEntry
import com.shiguang.study.data.Question
import com.shiguang.study.data.Redemption
import com.shiguang.study.data.Reward
import com.shiguang.study.data.Rules
import com.shiguang.study.data.Seed
import com.shiguang.study.data.StudyRepository
import com.shiguang.study.data.StudyState
import com.shiguang.study.data.TimerState
import com.shiguang.study.ai.AiException
import com.shiguang.study.ai.AiService
import com.shiguang.study.ai.AiSettings
import com.shiguang.study.ai.AiTarget
import com.shiguang.study.ai.LlmClient
import com.shiguang.study.ai.OcrDraft
import com.shiguang.study.util.KeyVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class Notice(val text: String, val error: Boolean = false)

/** A review or practice run: the queued question ids and how far the user has got. */
data class Session(
    val type: String,
    val ids: List<String>,
    val index: Int = 0,
    val revealed: Boolean = false,
    val results: List<String> = emptyList(),
)

class StudyViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = StudyRepository(app)
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val vault = KeyVault()
    private val ai = AiService()

    private val _state = MutableStateFlow(StudyState())
    val state: StateFlow<StudyState> = _state.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** Masked previews per provider; empty when no key is stored. */
    private val _aiKeys = MutableStateFlow<Map<String, String>>(emptyMap())
    val aiKeys: StateFlow<Map<String, String>> = _aiKeys.asStateFlow()

    private val _notices = MutableSharedFlow<Notice>(extraBufferCapacity = 8)
    val notices: SharedFlow<Notice> = _notices.asSharedFlow()

    private val _review = MutableStateFlow<Session?>(null)
    val review: StateFlow<Session?> = _review.asStateFlow()

    private val _practice = MutableStateFlow<Session?>(null)
    val practice: StateFlow<Session?> = _practice.asStateFlow()

    init {
        viewModelScope.launch(io) {
            val firstLaunch = !repository.initialized()
            val loaded = if (firstLaunch) Seed.state() else repository.load()
            if (firstLaunch) repository.save(loaded)
            _state.value = loaded
            refreshAiKeys()
            _ready.value = true
        }
    }

    fun session(type: String): StateFlow<Session?> = if (type == "review") _review else _practice

    /** The single write entry: validate, then persist and publish. */
    fun commit(change: (StudyState) -> StudyState): Boolean {
        val previous = _state.value
        val next = try {
            change(previous)
        } catch (e: IllegalArgumentException) {
            say(e.message ?: "操作未完成。", error = true)
            return false
        }
        try {
            Backup.validate(next)
        } catch (e: IllegalArgumentException) {
            say(e.message ?: "未能保存。", error = true)
            return false
        }
        _state.value = next
        viewModelScope.launch(io) {
            try {
                repository.save(next)
            } catch (e: Exception) {
                _state.value = previous
                say("未能保存：${e.message}", error = true)
            }
        }
        return true
    }

    fun say(text: String, error: Boolean = false) {
        _notices.tryEmit(Notice(text, error))
    }

    fun saveQuestion(
        id: String?,
        subject: String,
        title: String,
        answer: String,
        reason: String,
        tag: String,
        cause: String,
        difficulty: String,
        image: String,
        favorite: Boolean,
        due: String,
    ): Boolean {
        if (title.isBlank()) return reject("请填写题目内容。")
        if (answer.isBlank()) return reject("请填写参考答案。")
        if (!Dates.valid(due)) return reject("复习日期格式不正确。")

        val ok = commit { st ->
            if (id != null) {
                val old = st.questions.find { it.id == id } ?: throw IllegalArgumentException("题目不存在。")
                val updated = old.copy(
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
                st.copy(questions = st.questions.map { if (it.id == id) updated else it })
            } else {
                val question = Question(
                    id = Dates.newId(),
                    subject = subject,
                    title = title,
                    answer = answer,
                    reason = reason,
                    tag = tag,
                    cause = cause,
                    difficulty = difficulty,
                    image = image,
                    favorite = favorite,
                    stage = 0,
                    due = due,
                    created = Dates.today(),
                    demo = false,
                )
                st.copy(
                    questions = listOf(question) + st.questions,
                    logs = st.logs + newLog("add", "$subject · 记录新错题", Rules.ADD_POINTS, question.id),
                )
            }
        }
        if (ok) say(if (id != null) "修改已保存。" else "已记录错题，成长值 +3。")
        return ok
    }

    fun toggleFavorite(id: String) {
        commit { st -> st.copy(questions = st.questions.map { if (it.id == id) it.copy(favorite = !it.favorite) else it }) }
    }

    fun trash(id: String) {
        val question = _state.value.questions.find { it.id == id } ?: return
        if (commit { st -> st.copy(questions = st.questions - question, trash = st.trash + question) }) {
            say("已移入回收站。")
        }
    }

    fun restore(id: String) {
        val question = _state.value.trash.find { it.id == id } ?: return
        if (commit { st -> st.copy(questions = listOf(question) + st.questions, trash = st.trash - question) }) {
            say("错题已恢复。")
        }
    }

    fun clearTrash() {
        if (commit { st -> st.copy(trash = emptyList()) }) say("回收站已清空。")
    }

    fun clearDemo() {
        val count = _state.value.questions.count { it.demo }
        if (count == 0) {
            say("当前没有示例题目。")
            return
        }
        if (commit { st -> st.copy(questions = st.questions.filterNot { it.demo }) }) {
            _review.value = null
            _practice.value = null
            say("示例题目已清除。")
        }
    }

    /** Matches the desktop reset: AI settings and practice sets survive, everything else goes back to defaults. */
    fun clearAll() {
        val ok = commit { st -> Seed.fresh().copy(aiSets = st.aiSets, aiConfig = st.aiConfig) }
        if (ok) {
            _review.value = null
            _practice.value = null
            say("全部数据已清空，可以从第一道题重新开始。")
        }
    }

    fun startReview(): Boolean {
        val ids = Rules.dueQuestions(_state.value).map { it.id }
        if (ids.isEmpty()) return reject("今天没有需要复习的题目。")
        _review.value = Session("review", ids)
        return true
    }

    fun startOne(id: String): Boolean {
        if (_state.value.questions.none { it.id == id }) return reject("暂时没有符合条件的错题。")
        _review.value = Session("review", listOf(id))
        return true
    }

    fun startPractice(subject: String, count: Int): Boolean {
        if (count !in 1..50) return reject("抽取题量需在 1–50 之间。")
        val pool = _state.value.questions.filter { subject.isEmpty() || it.subject == subject }
        if (pool.isEmpty()) return reject("没有符合条件的题目。")
        _practice.value = Session("practice", pool.shuffled().take(count).map { it.id })
        return true
    }

    fun reveal(type: String) {
        val flow = sessionFlow(type)
        flow.value = flow.value?.copy(revealed = true)
    }

    fun endSession(type: String) {
        sessionFlow(type).value = null
    }

    fun grade(type: String, grade: String) {
        val flow = sessionFlow(type)
        val current = flow.value ?: return
        if (!current.revealed || grade !in Rules.GRADES) return
        val question = _state.value.questions.find { it.id == current.ids[current.index] } ?: return
        val today = Dates.today()
        val first = Rules.firstReviewToday(_state.value, question.id, today)
        val graded = Rules.applyGrade(question, grade, today)
        val label = "${question.subject} · ${question.tag.ifEmpty { question.title.take(18) }}"
        val ok = commit { st ->
            st.copy(
                questions = st.questions.map { if (it.id == question.id) graded else it },
                logs = st.logs + newLog(type, label, if (first) Rules.REVIEW_POINTS else 0.0, question.id, grade),
            )
        }
        if (!ok) return
        flow.value = current.copy(index = current.index + 1, revealed = false, results = current.results + grade)
        say(if (first) "已记录，成长值 +5" else "已更新复习计划，本题今天已获得积分")
    }

    fun startFocus(minutes: Int): Boolean {
        if (minutes !in 1..120) return reject("请输入 1–120 的整数分钟。")
        val end = System.currentTimeMillis() + minutes * 60000L
        return commit { st ->
            st.copy(
                prefs = st.prefs.copy(minutes = minutes),
                timer = TimerState(
                    running = true,
                    remaining = minutes * 60.0,
                    duration = minutes * 60.0,
                    end = end.toDouble(),
                ),
            )
        }
    }

    fun toggleFocus() {
        val timer = _state.value.timer ?: return
        val now = System.currentTimeMillis()
        if (timer.running) {
            val left = Rules.remainingSeconds(timer, now)
            commit { st -> st.copy(timer = st.timer?.copy(running = false, remaining = left, end = null)) }
        } else {
            commit { st ->
                val resumed = st.timer ?: throw IllegalArgumentException("本轮专注已结束。")
                st.copy(timer = resumed.copy(running = true, end = (now + (resumed.remaining * 1000).toLong()).toDouble()))
            }
        }
    }

    /** Called from the focus ticker; records the session once the wall clock runs out. */
    fun completeFocusIfDue() {
        val timer = _state.value.timer ?: return
        if (!timer.running || Rules.remainingSeconds(timer) > 0) return
        val minutes = (timer.duration / 60).roundToInt()
        val points = Rules.focusPoints(minutes)
        val ok = commit { st ->
            st.copy(
                logs = st.logs + newLog("focus", "完成 $minutes 分钟专注", points.toDouble(), minutes = minutes.toDouble()),
                timer = null,
            )
        }
        if (ok) say("专注完成！已记录 $minutes 分钟，成长值 +$points。")
    }

    fun cancelFocus() {
        if (commit { st -> st.copy(timer = null) }) say("本轮专注已结束，可以重新开始。")
    }

    fun redeem(rewardId: String): Boolean {
        val reward = _state.value.rewards.find { it.id == rewardId } ?: return false
        if (Rules.points(_state.value) < reward.cost) return reject("当前积分不足。")
        return commit { st ->
            st.copy(redemptions = st.redemptions + Redemption(Dates.newId(), reward.name, reward.cost.toDouble(), Dates.today()))
        }
    }

    fun addReward(name: String, cost: Int): Boolean {
        if (name.isBlank()) return reject("请填写奖励名称。")
        if (cost !in 1..10000) return reject("奖励所需积分需在 1–10000 之间。")
        return commit { st -> st.copy(rewards = st.rewards + Reward(Dates.newId(), name, cost)) }
    }

    fun deleteReward(id: String) {
        commit { st -> st.copy(rewards = st.rewards.filterNot { it.id == id }) }
    }

    fun updatePrefs(name: String, goal: Int, minutes: Int, theme: String): Boolean {
        if (name.isBlank() || name.length > 20) return reject("昵称需在 20 个字符以内。")
        if (goal !in 1..100) return reject("每日目标需在 1–100 之间。")
        if (minutes !in 1..120) return reject("专注时长需在 1–120 分钟之间。")
        if (theme != "light" && theme != "night") return reject("主题设置无效。")
        return commit { st -> st.copy(prefs = st.prefs.copy(name = name, goal = goal, minutes = minutes, theme = theme)) }
    }

    fun exportBackup(): String = Backup.encode(_state.value)

    fun exportCsv(): String = CsvExport.build(_state.value)

    fun previewBackup(text: String): StudyState? = try {
        Backup.decode(text)
    } catch (e: IllegalArgumentException) {
        say("未导入：${e.message}", error = true)
        null
    }

    fun importBackup(restored: StudyState) {
        val current = _state.value
        val paused = restored.timer?.takeIf { it.running }?.let { timer ->
            val left = Rules.remainingSeconds(timer, System.currentTimeMillis()).coerceIn(0.0, timer.duration)
            timer.copy(running = false, remaining = left, end = null)
        } ?: restored.timer
        val next = restored.copy(timer = paused, aiConfig = restored.aiConfig ?: current.aiConfig)
        viewModelScope.launch(io) {
            try {
                repository.replaceAll(next)
                _state.value = next
                _review.value = null
                _practice.value = null
                say("备份已恢复，正在运行的计时已暂停。")
            } catch (e: Exception) {
                say("恢复失败，当前数据未改变：${e.message}", error = true)
            }
        }
    }

    fun aiConfig(): AiConfig =
        runCatching { _state.value.aiConfig?.let(AiSettings::validate) }.getOrNull() ?: AiSettings.DEFAULTS

    fun saveAiConfig(config: AiConfig): Boolean = try {
        commit { it.copy(aiConfig = AiSettings.validate(config)) }
    } catch (e: AiException) {
        say(e.message ?: "设置无效。", error = true)
        false
    }

    /** A key equal to the stored preview means the field was not edited. */
    suspend fun storeAiKey(provider: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty() || trimmed == _aiKeys.value[provider]) return false
        if (trimmed.length > 500 || trimmed.contains('\n') || trimmed.contains('\r')) {
            say("服务商密钥无效，请重新保存 API Key。", error = true)
            return false
        }
        return try {
            withContext(io) { repository.saveAiKey(provider, vault.encrypt(trimmed)) }
            refreshAiKeys()
            true
        } catch (e: Exception) {
            say("未能保存密钥：${e.message}", error = true)
            false
        }
    }

    suspend fun removeAiKey(provider: String): Boolean = try {
        withContext(io) { repository.deleteAiKey(provider) }
        refreshAiKeys()
        true
    } catch (e: Exception) {
        say("未能清除密钥：${e.message}", error = true)
        false
    }

    suspend fun recognize(imageDataUrl: String, subject: String, solve: Boolean): List<OcrDraft> =
        ai.recognize(aiTarget(), imageDataUrl, subject, solve)

    suspend fun generateVariants(sourceId: String, level: String, onReview: () -> Unit = {}): AiSet? {
        val source = _state.value.questions.find { it.id == sourceId } ?: throw AiException("请选择一道错题。")
        val set = ai.generateVariants(aiTarget(), source, level, onReview)
        val ok = commit { st ->
            val sets = st.aiSets + set
            st.copy(aiSets = if (sets.size > Rules.MAX_AI_SETS) sets.takeLast(Rules.MAX_AI_SETS) else sets)
        }
        return if (ok) set else null
    }

    suspend fun testConnection(): String = ai.testConnection(aiTarget())

    fun updateVariant(setId: String, step: Int, change: (AiVariant) -> AiVariant): Boolean =
        commit { st ->
            st.copy(
                aiSets = st.aiSets.map { set ->
                    if (set.id != setId) set
                    else set.copy(questions = set.questions.mapIndexed { i, v -> if (i == step) change(v) else v })
                },
            )
        }

    fun gradeVariant(setId: String, step: Int, grade: String): Boolean {
        val set = _state.value.aiSets.find { it.id == setId } ?: return false
        val variant = set.questions.getOrNull(step) ?: return false
        if (!variant.revealed || variant.grade.isNotEmpty() || grade !in Rules.GRADES) return false
        val ok = commit { st ->
            st.copy(
                aiSets = st.aiSets.map { s ->
                    if (s.id != setId) s
                    else s.copy(questions = s.questions.mapIndexed { i, v -> if (i == step) v.copy(grade = grade) else v })
                },
                logs = st.logs + newLog("practice", "${set.subject} · 举一反三", 0.0, variant.id, grade),
            )
        }
        if (ok) say("已记录自评。")
        return ok
    }

    /** Adds already validated questions at the top of the bank and logs the points. */
    fun addQuestions(records: List<Question>, label: String): Boolean = commit { st ->
        st.copy(
            questions = records + st.questions,
            logs = st.logs + records.map { newLog("add", "${it.subject} · $label", Rules.ADD_POINTS, it.id) },
        )
    }

    private suspend fun aiTarget(): AiTarget {
        val config = aiConfig()
        val key = withContext(io) {
            repository.aiKey(config.provider)?.let { runCatching { vault.decrypt(it) }.getOrNull() }
        }.orEmpty()
        return AiTarget.of(config, key)
    }

    private suspend fun refreshAiKeys() = withContext(io) {
        _aiKeys.value = listOf(LlmClient.PROVIDER_QWEN, LlmClient.PROVIDER_DEEPSEEK).associateWith { provider ->
            repository.aiKey(provider)
                ?.let { runCatching { vault.decrypt(it) }.getOrNull() }
                ?.takeIf { it.isNotBlank() }
                ?.let(AiSettings::preview)
                .orEmpty()
        }
    }

    private fun sessionFlow(type: String): MutableStateFlow<Session?> = if (type == "review") _review else _practice
    private fun reject(message: String): Boolean {
        say(message, error = true)
        return false
    }

    private fun newLog(
        type: String,
        label: String,
        points: Double = 0.0,
        qid: String? = null,
        grade: String? = null,
        minutes: Double? = null,
    ) = LogEntry(Dates.newId(), Dates.today(), Dates.nowIso(), type, label, points, qid, grade, minutes)
}
