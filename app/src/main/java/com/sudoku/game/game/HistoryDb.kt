package com.sudoku.game.game

import java.util.UUID
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Every finished game, oldest first. Streaks, the calendar and statistics are worked out from it. */
class HistoryDb(context: Context) : SQLiteOpenHelper(context, "history.db", null, 3) {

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
        addDetails(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) addStage(db)
        if (oldVersion < 3) addDetails(db)
    }

    private fun addStage(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE completions ADD COLUMN stage INTEGER NOT NULL DEFAULT 0")
    }

    /** The puzzle's origin, an id that is unique across devices, and the move log (see [GameLog]). */
    private fun addDetails(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE completions ADD COLUMN kind TEXT")
        db.execSQL("ALTER TABLE completions ADD COLUMN seed INTEGER NOT NULL DEFAULT $NO_SEED")
        db.execSQL("ALTER TABLE completions ADD COLUMN uid TEXT")
        db.execSQL("ALTER TABLE completions ADD COLUMN log TEXT")
        db.execSQL("ALTER TABLE completions ADD COLUMN at INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE completions SET uid = lower(hex(randomblob(8))), at = day * 86400000 + id")
        db.execSQL("CREATE UNIQUE INDEX completions_uid ON completions(uid)")
    }

    /** Saves [c] and returns it with its row id. */
    fun add(c: Completion, log: GameLog? = null): Completion {
        val uid = c.uid.ifEmpty { UUID.randomUUID().toString().replace("-", "").take(16) }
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
            put("kind", c.kind.name)
            put("seed", c.seed)
            put("uid", uid)
            put("at", c.at)
            put("log", log?.encode())
        }
        return c.copy(uid = uid, id = writableDatabase.insertOrThrow("completions", null, row))
    }

    fun all(): List<Completion> = readableDatabase.rawQuery(
        "SELECT day, mode, difficulty, won, seconds, mistakes, hints, correct, daily_date, stage, id, kind, seed, uid, at FROM completions ORDER BY at, uid",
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
                        kind = q.getString(11)?.let(GameMode::valueOf) ?: GameMode.valueOf(q.getString(1)).board,
                        seed = q.getLong(12),
                        uid = q.getString(13),
                        at = q.getLong(14),
                    ),
                )
            }
        }
    }

    /** Adds the games in [history] that this device does not have yet. */
    fun addMissing(history: List<Completion>) {
        val known = all().mapTo(HashSet()) { it.uid }
        val db = writableDatabase
        db.beginTransaction()
        try {
            history.filter { it.uid !in known }.forEach { add(it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Null for games from before moves were recorded, or from another device. */
    fun log(id: Long): GameLog? = readableDatabase.rawQuery("SELECT log FROM completions WHERE id = ?", arrayOf("$id")).use { q ->
        if (q.moveToFirst() && !q.isNull(0)) runCatching { GameLog.decode(q.getString(0)) }.getOrNull() else null
    }

    /** Ids of the games [log] can return. */
    fun logged(): Set<Long> = readableDatabase.rawQuery("SELECT id FROM completions WHERE log IS NOT NULL", null).use { q ->
        buildSet { while (q.moveToNext()) add(q.getLong(0)) }
    }
}
