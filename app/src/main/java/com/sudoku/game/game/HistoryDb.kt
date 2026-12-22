package com.sudoku.game.game

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Every finished game, oldest first. Streaks, the calendar and statistics are worked out from it. */
class HistoryDb(context: Context) : SQLiteOpenHelper(context, "history.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE completions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day INTEGER NOT NULL,
                mode TEXT NOT NULL,
                difficulty TEXT NOT NULL,
                won INTEGER NOT NULL,
                seconds INTEGER NOT NULL,
                mistakes INTEGER NOT NULL,
                hints INTEGER NOT NULL,
                correct INTEGER NOT NULL,
                daily_date INTEGER NOT NULL
            )""",
        )
        addStage(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) addStage(db)
    }

    private fun addStage(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE completions ADD COLUMN stage INTEGER NOT NULL DEFAULT 0")
    }

    /** Saves [c] and returns it with its row id. */
    fun add(c: Completion): Completion {
        val row = ContentValues().apply {
            put("day", c.day)
            put("mode", c.mode.name)
            put("difficulty", c.difficulty.name)
            put("won", if (c.won) 1 else 0)
            put("seconds", c.seconds)
            put("mistakes", c.mistakes)
            put("hints", c.hints)
            put("correct", c.correct)
            put("daily_date", c.dailyDate)
            put("stage", c.stage)
        }
        return c.copy(id = writableDatabase.insertOrThrow("completions", null, row))
    }

    fun all(): List<Completion> = readableDatabase.rawQuery(
        "SELECT day, mode, difficulty, won, seconds, mistakes, hints, correct, daily_date, stage, id FROM completions ORDER BY id",
        null,
    ).use { q ->
        buildList {
            while (q.moveToNext()) {
                add(
                    Completion(
                        day = q.getLong(0),
                        mode = GameMode.valueOf(q.getString(1)),
                        difficulty = Difficulty.valueOf(q.getString(2)),
                        won = q.getInt(3) == 1,
                        seconds = q.getLong(4),
                        mistakes = q.getInt(5),
                        hints = q.getInt(6),
                        correct = q.getInt(7),
                        dailyDate = q.getLong(8),
                        stage = q.getInt(9),
                        id = q.getLong(10),
                    ),
                )
            }
        }
    }
}
