package com.shiguang.study.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase

/**
 * Reads and writes the study data. [save] persists only what changed since the last
 * read or write, so editing one question never rewrites the images of the others.
 */
class StudyRepository(context: Context) {

    private val helper = StudyDb(context.applicationContext)
    private var snapshot: StudyState? = null

    fun load(): StudyState {
        val db = helper.readableDatabase
        val state = StudyState(
            questions = readQuestions(db, trashed = false),
            trash = readQuestions(db, trashed = true),
            logs = readLogs(db),
            rewards = readRewards(db),
            redemptions = readRedemptions(db),
            prefs = readPrefs(db) ?: StudyState().prefs,
            timer = readTimer(db),
            aiSets = readAiSets(db),
            aiConfig = readAiConfig(db),
        )
        snapshot = state
        return state
    }

    /** False until the first write, so demo questions are only seeded on a fresh install. */
    fun initialized(): Boolean = readPrefs(helper.readableDatabase) != null

    fun save(state: StudyState) {
        val old = snapshot ?: load()
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            syncQuestions(db, old, state)
            syncLogs(db, old, state)
            syncRewards(db, old, state)
            syncRedemptions(db, old, state)
            if (old.prefs != state.prefs) writePrefs(db, state.prefs)
            if (old.timer != state.timer) writeTimer(db, state.timer)
            if (old.aiConfig != state.aiConfig) writeAiConfig(db, state.aiConfig)
            syncAiSets(db, old, state)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        snapshot = state
    }

    /** Replaces every record except the encrypted API keys, which a backup never carries. */
    fun replaceAll(state: StudyState) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            listOf(
                "ai_set_questions", "ai_sets", "questions", "logs",
                "rewards", "redemptions", "prefs", "timers", "ai_config",
            ).forEach { db.execSQL("DELETE FROM $it") }
            state.questions.forEachIndexed { i, q -> writeQuestion(db, q, false, i) }
            state.trash.forEachIndexed { i, q -> writeQuestion(db, q, true, i) }
            state.logs.forEachIndexed { i, log -> writeLog(db, log, i) }
            state.rewards.forEachIndexed { i, reward -> writeReward(db, reward, i) }
            state.redemptions.forEachIndexed { i, redemption -> writeRedemption(db, redemption, i) }
            writePrefs(db, state.prefs)
            writeTimer(db, state.timer)
            writeAiConfig(db, state.aiConfig)
            state.aiSets.forEachIndexed { i, set -> writeAiSet(db, set, i) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        snapshot = state
    }

    fun aiKey(provider: String): String? = helper.readableDatabase        .rawQuery("SELECT ciphertext FROM ai_keys WHERE provider = ?", arrayOf(provider))
        .use { if (it.moveToFirst()) it.getString(0) else null }

    fun saveAiKey(provider: String, ciphertext: String) {
        val values = ContentValues().apply {
            put("provider", provider)
            put("ciphertext", ciphertext)
            put("updated", Dates.today())
        }
        helper.writableDatabase.insertWithOnConflict("ai_keys", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteAiKey(provider: String) {
        helper.writableDatabase.delete("ai_keys", "provider = ?", arrayOf(provider))
    }

    private fun syncQuestions(db: SQLiteDatabase, old: StudyState, new: StudyState) {
        val before = HashMap<String, Triple<Question, Boolean, Int>>()
        old.questions.forEachIndexed { i, q -> before[q.id] = Triple(q, false, i) }
        old.trash.forEachIndexed { i, q -> before[q.id] = Triple(q, true, i) }

        val after = LinkedHashMap<String, Triple<Question, Boolean, Int>>()
        new.questions.forEachIndexed { i, q -> after[q.id] = Triple(q, false, i) }
        new.trash.forEachIndexed { i, q -> after[q.id] = Triple(q, true, i) }

        for ((id, entry) in after) {
            if (before[id] != entry) writeQuestion(db, entry.first, entry.second, entry.third)
        }
        for (id in before.keys - after.keys) db.delete("questions", "id = ?", arrayOf(id))
    }

    private fun syncLogs(db: SQLiteDatabase, old: StudyState, new: StudyState) {
        val known = old.logs.map { it.id }.toHashSet()
        new.logs.forEachIndexed { i, log ->
            if (known.add(log.id)) writeLog(db, log, i)
        }
    }

    private fun syncRewards(db: SQLiteDatabase, old: StudyState, new: StudyState) {
        val before = old.rewards.mapIndexed { i, r -> r.id to (r to i) }.toMap()
        val after = new.rewards.mapIndexed { i, r -> r.id to (r to i) }.toMap()
        for ((id, entry) in after) {
            if (before[id] != entry) writeReward(db, entry.first, entry.second)
        }
        for (id in before.keys - after.keys) db.delete("rewards", "id = ?", arrayOf(id))
    }

    private fun syncRedemptions(db: SQLiteDatabase, old: StudyState, new: StudyState) {
        val known = old.redemptions.map { it.id }.toHashSet()
        new.redemptions.forEachIndexed { i, redemption ->
            if (known.add(redemption.id)) writeRedemption(db, redemption, i)
        }
    }

    private fun syncAiSets(db: SQLiteDatabase, old: StudyState, new: StudyState) {
        val before = old.aiSets.mapIndexed { i, set -> set.id to (set to i) }.toMap()
        val after = new.aiSets.mapIndexed { i, set -> set.id to (set to i) }.toMap()
        for ((id, entry) in after) {
            if (before[id] != entry) {
                db.delete("ai_sets", "id = ?", arrayOf(id))
                writeAiSet(db, entry.first, entry.second)
            }
        }
        for (id in before.keys - after.keys) db.delete("ai_sets", "id = ?", arrayOf(id))
    }

    private fun readQuestions(db: SQLiteDatabase, trashed: Boolean): List<Question> =
        db.rawQuery(
            "SELECT id, subject, title, answer, reason, tag, cause, difficulty, image, favorite, stage, due, created, demo " +
                "FROM questions WHERE trashed = ? ORDER BY ord",
            arrayOf(if (trashed) "1" else "0"),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Question(
                            id = cursor.getString(0),
                            subject = cursor.getString(1),
                            title = cursor.getString(2),
                            answer = cursor.getString(3),
                            reason = cursor.getString(4),
                            tag = cursor.getString(5),
                            cause = cursor.getString(6),
                            difficulty = cursor.getString(7),
                            image = cursor.getString(8),
                            favorite = cursor.getInt(9) != 0,
                            stage = cursor.getInt(10),
                            due = cursor.getString(11),
                            created = cursor.getString(12),
                            demo = cursor.getInt(13) != 0,
                        )
                    )
                }
            }
        }

    private fun readLogs(db: SQLiteDatabase): List<LogEntry> =
        db.rawQuery(
            "SELECT id, date, at, type, label, points, qid, grade, minutes FROM logs ORDER BY ord",
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        LogEntry(
                            id = cursor.getString(0),
                            date = cursor.getString(1),
                            at = cursor.getString(2),
                            type = cursor.getString(3),
                            label = cursor.getString(4),
                            points = cursor.getDouble(5),
                            qid = if (cursor.isNull(6)) null else cursor.getString(6),
                            grade = if (cursor.isNull(7)) null else cursor.getString(7),
                            minutes = if (cursor.isNull(8)) null else cursor.getDouble(8),
                        )
                    )
                }
            }
        }

    private fun readRewards(db: SQLiteDatabase): List<Reward> =
        db.rawQuery("SELECT id, name, cost FROM rewards ORDER BY ord", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(Reward(cursor.getString(0), cursor.getString(1), cursor.getInt(2)))
            }
        }

    private fun readRedemptions(db: SQLiteDatabase): List<Redemption> =
        db.rawQuery("SELECT id, name, cost, date FROM redemptions ORDER BY ord", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(Redemption(cursor.getString(0), cursor.getString(1), cursor.getDouble(2), cursor.getString(3)))
                }
            }
        }

    private fun readPrefs(db: SQLiteDatabase): Prefs? =
        db.rawQuery("SELECT name, goal, minutes, theme FROM prefs WHERE id = 1", null).use { cursor ->
            if (cursor.moveToFirst()) {
                Prefs(cursor.getString(0), cursor.getInt(1), cursor.getInt(2), cursor.getString(3))
            } else {
                null
            }
        }

    private fun readTimer(db: SQLiteDatabase): TimerState? =
        db.rawQuery("""SELECT running, remaining, duration, "end" FROM timers WHERE id = 1""", null).use { cursor ->
            if (cursor.moveToFirst()) {
                TimerState(
                    running = cursor.getInt(0) != 0,
                    remaining = cursor.getDouble(1),
                    duration = cursor.getDouble(2),
                    end = if (cursor.isNull(3)) null else cursor.getDouble(3),
                )
            } else {
                null
            }
        }

    private fun readAiConfig(db: SQLiteDatabase): AiConfig? =
        db.rawQuery(
            "SELECT provider, base, vision, text, deepseek_base, deepseek_vision, deepseek_text FROM ai_config WHERE id = 1",
            null,
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                AiConfig(
                    provider = cursor.getString(0),
                    base = cursor.getString(1),
                    vision = cursor.getString(2),
                    text = cursor.getString(3),
                    deepseekBase = cursor.getString(4),
                    deepseekVision = cursor.getString(5),
                    deepseekText = cursor.getString(6),
                )
            } else {
                null
            }
        }

    private fun readAiSets(db: SQLiteDatabase): List<AiSet> {
        val variants = HashMap<String, MutableList<AiVariant>>()
        db.rawQuery(
            "SELECT id, set_id, title, answer, explanation, knowledge, note, revealed, grade " +
                "FROM ai_set_questions ORDER BY ord",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                variants.getOrPut(cursor.getString(1)) { mutableListOf() }.add(
                    AiVariant(
                        id = cursor.getString(0),
                        title = cursor.getString(2),
                        answer = cursor.getString(3),
                        explanation = cursor.getString(4),
                        knowledge = cursor.getString(5),
                        note = cursor.getString(6),
                        revealed = cursor.getInt(7) != 0,
                        grade = cursor.getString(8),
                    )
                )
            }
        }
        return db.rawQuery(
            "SELECT id, ai_reviewed, source_id, source_title, subject, created FROM ai_sets ORDER BY ord",
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    add(
                        AiSet(
                            id = id,
                            aiReviewed = cursor.getInt(1) != 0,
                            sourceId = cursor.getString(2),
                            sourceTitle = cursor.getString(3),
                            subject = cursor.getString(4),
                            created = cursor.getString(5),
                            questions = variants[id] ?: emptyList(),
                        )
                    )
                }
            }
        }
    }

    private fun writeQuestion(db: SQLiteDatabase, q: Question, trashed: Boolean, ord: Int) {
        val values = ContentValues().apply {
            put("id", q.id)
            put("ord", ord)
            put("trashed", if (trashed) 1 else 0)
            put("subject", q.subject)
            put("title", q.title)
            put("answer", q.answer)
            put("reason", q.reason)
            put("tag", q.tag)
            put("cause", q.cause)
            put("difficulty", q.difficulty)
            put("image", q.image)
            put("favorite", if (q.favorite) 1 else 0)
            put("stage", q.stage)
            put("due", q.due)
            put("created", q.created)
            put("demo", if (q.demo) 1 else 0)
        }
        db.insertWithOnConflict("questions", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun writeLog(db: SQLiteDatabase, log: LogEntry, ord: Int) {
        val values = ContentValues().apply {
            put("id", log.id)
            put("ord", ord)
            put("date", log.date)
            put("at", log.at)
            put("type", log.type)
            put("label", log.label)
            put("points", log.points)
            putTextOrNull("qid", log.qid)
            putTextOrNull("grade", log.grade)
            if (log.minutes == null) putNull("minutes") else put("minutes", log.minutes)
        }
        db.insertOrThrow("logs", null, values)
    }

    private fun writeReward(db: SQLiteDatabase, reward: Reward, ord: Int) {
        val values = ContentValues().apply {
            put("id", reward.id)
            put("ord", ord)
            put("name", reward.name)
            put("cost", reward.cost)
        }
        db.insertWithOnConflict("rewards", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun writeRedemption(db: SQLiteDatabase, redemption: Redemption, ord: Int) {
        val values = ContentValues().apply {
            put("id", redemption.id)
            put("ord", ord)
            put("name", redemption.name)
            put("cost", redemption.cost)
            put("date", redemption.date)
        }
        db.insertOrThrow("redemptions", null, values)
    }

    private fun writePrefs(db: SQLiteDatabase, prefs: Prefs) {
        val values = ContentValues().apply {
            put("id", 1)
            put("name", prefs.name)
            put("goal", prefs.goal)
            put("minutes", prefs.minutes)
            put("theme", prefs.theme)
        }
        db.insertWithOnConflict("prefs", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun writeTimer(db: SQLiteDatabase, timer: TimerState?) {
        if (timer == null) {
            db.execSQL("DELETE FROM timers")
            return
        }
        val values = ContentValues().apply {
            put("id", 1)
            put("running", if (timer.running) 1 else 0)
            put("remaining", timer.remaining)
            put("duration", timer.duration)
            if (timer.end == null) putNull("end") else put("end", timer.end)
        }
        db.insertWithOnConflict("timers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun writeAiConfig(db: SQLiteDatabase, config: AiConfig?) {
        if (config == null) {
            db.execSQL("DELETE FROM ai_config")
            return
        }
        val values = ContentValues().apply {
            put("id", 1)
            put("provider", config.provider)
            put("base", config.base)
            put("vision", config.vision)
            put("text", config.text)
            put("deepseek_base", config.deepseekBase)
            put("deepseek_vision", config.deepseekVision)
            put("deepseek_text", config.deepseekText)
        }
        db.insertWithOnConflict("ai_config", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun writeAiSet(db: SQLiteDatabase, set: AiSet, ord: Int) {
        val values = ContentValues().apply {
            put("id", set.id)
            put("ord", ord)
            put("source_id", set.sourceId)
            put("source_title", set.sourceTitle)
            put("subject", set.subject)
            put("created", set.created)
            put("ai_reviewed", if (set.aiReviewed) 1 else 0)
        }
        db.insertOrThrow("ai_sets", null, values)
        set.questions.forEachIndexed { i, variant ->
            val item = ContentValues().apply {
                put("id", variant.id)
                put("set_id", set.id)
                put("ord", i)
                put("title", variant.title)
                put("answer", variant.answer)
                put("explanation", variant.explanation)
                put("knowledge", variant.knowledge)
                put("note", variant.note)
                put("revealed", if (variant.revealed) 1 else 0)
                put("grade", variant.grade)
            }
            db.insertOrThrow("ai_set_questions", null, item)
        }
    }

    private fun ContentValues.putTextOrNull(key: String, value: String?) {
        if (value == null) putNull(key) else put(key, value)
    }
}
