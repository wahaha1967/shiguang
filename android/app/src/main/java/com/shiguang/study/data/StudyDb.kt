package com.shiguang.study.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Single-user variant of the desktop schema: same tables and columns minus `owner_id`. */
class StudyDb(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        SCHEMA.forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private companion object {
        const val NAME = "shiguang.db"
        const val VERSION = 1

        val SCHEMA = listOf(
            """CREATE TABLE IF NOT EXISTS questions (
                id VARCHAR(100) NOT NULL,
                ord INTEGER NOT NULL,
                trashed BOOLEAN NOT NULL,
                subject TEXT NOT NULL,
                title TEXT NOT NULL,
                answer TEXT NOT NULL,
                reason TEXT NOT NULL,
                tag TEXT NOT NULL,
                cause TEXT NOT NULL,
                difficulty TEXT NOT NULL,
                image TEXT NOT NULL,
                favorite BOOLEAN NOT NULL,
                stage INTEGER NOT NULL,
                due VARCHAR(10) NOT NULL,
                created VARCHAR(10) NOT NULL,
                demo BOOLEAN NOT NULL,
                PRIMARY KEY (id)
            )""",
            "CREATE INDEX IF NOT EXISTS ix_questions_trashed ON questions (trashed)",
            """CREATE TABLE IF NOT EXISTS logs (
                id VARCHAR(100) NOT NULL,
                ord INTEGER NOT NULL,
                date VARCHAR(10) NOT NULL,
                at VARCHAR(40) NOT NULL,
                type VARCHAR(20) NOT NULL,
                label TEXT NOT NULL,
                points REAL NOT NULL,
                qid VARCHAR(100),
                grade VARCHAR(20),
                minutes REAL,
                PRIMARY KEY (id)
            )""",
            "CREATE INDEX IF NOT EXISTS ix_logs_date ON logs (date)",
            """CREATE TABLE IF NOT EXISTS rewards (
                id VARCHAR(100) NOT NULL,
                ord INTEGER NOT NULL,
                name TEXT NOT NULL,
                cost INTEGER NOT NULL,
                PRIMARY KEY (id)
            )""",
            """CREATE TABLE IF NOT EXISTS redemptions (
                id VARCHAR(100) NOT NULL,
                ord INTEGER NOT NULL,
                name TEXT NOT NULL,
                cost REAL NOT NULL,
                date VARCHAR(10) NOT NULL,
                PRIMARY KEY (id)
            )""",
            """CREATE TABLE IF NOT EXISTS prefs (
                id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
                name TEXT NOT NULL,
                goal INTEGER NOT NULL,
                minutes INTEGER NOT NULL,
                theme VARCHAR(20) NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS timers (
                id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
                running BOOLEAN NOT NULL,
                remaining REAL NOT NULL,
                duration REAL NOT NULL,
                "end" REAL
            )""",
            """CREATE TABLE IF NOT EXISTS ai_config (
                id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
                provider VARCHAR(20) NOT NULL,
                base TEXT NOT NULL,
                vision VARCHAR(120) NOT NULL,
                text VARCHAR(120) NOT NULL,
                deepseek_base TEXT NOT NULL,
                deepseek_vision VARCHAR(120) NOT NULL,
                deepseek_text VARCHAR(120) NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS ai_keys (
                provider VARCHAR(20) NOT NULL,
                ciphertext TEXT NOT NULL,
                updated VARCHAR(20) NOT NULL,
                PRIMARY KEY (provider)
            )""",
            """CREATE TABLE IF NOT EXISTS ai_sets (
                id VARCHAR(100) NOT NULL,
                ord INTEGER NOT NULL,
                source_id VARCHAR(100) NOT NULL,
                source_title TEXT NOT NULL,
                subject TEXT NOT NULL,
                created VARCHAR(10) NOT NULL,
                ai_reviewed BOOLEAN NOT NULL,
                PRIMARY KEY (id)
            )""",
            """CREATE TABLE IF NOT EXISTS ai_set_questions (
                id VARCHAR(100) NOT NULL,
                set_id VARCHAR(100) NOT NULL,
                ord INTEGER NOT NULL,
                title TEXT NOT NULL,
                answer TEXT NOT NULL,
                explanation TEXT NOT NULL,
                knowledge TEXT NOT NULL,
                note TEXT NOT NULL,
                revealed BOOLEAN NOT NULL,
                grade VARCHAR(20) NOT NULL,
                PRIMARY KEY (id),
                FOREIGN KEY(set_id) REFERENCES ai_sets (id) ON DELETE CASCADE
            )""",
            "CREATE INDEX IF NOT EXISTS ix_ai_set_questions_set_id ON ai_set_questions (set_id)",
        )
    }
}
