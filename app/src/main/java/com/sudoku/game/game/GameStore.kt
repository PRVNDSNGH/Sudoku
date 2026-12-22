package com.sudoku.game.game

import android.content.Context

/** Saves the game in progress and best times so a game survives closing the app. */
class GameStore(context: Context) {
    private val prefs = context.getSharedPreferences("sudoku", Context.MODE_PRIVATE)

    fun save(s: GameUiState) {
        if (!s.hasGame || s.status != GameStatus.PLAYING) {
            clearGame()
            return
        }
        prefs.edit()
            .putBoolean(KEY_HAS_GAME, true)
            .putString(KEY_DIFFICULTY, s.difficulty.name)
            .putString(KEY_VALUES, s.cells.joinToString("") { it.value.toString() })
            .putString(KEY_GIVENS, s.cells.joinToString("") { if (it.given) "1" else "0" })
            .putString(KEY_NOTES, s.cells.joinToString(",") { it.notes.toString() })
            .putString(KEY_SOLUTION, s.solution.joinToString(""))
            .putInt(KEY_MISTAKES, s.mistakes)
            .putInt(KEY_HINTS, s.hintsLeft)
            .putLong(KEY_ELAPSED, s.elapsed)
            .apply()
    }

    fun load(): GameUiState? = runCatching {
        if (!prefs.getBoolean(KEY_HAS_GAME, false)) return null
        val values = prefs.getString(KEY_VALUES, null)!!
        val givens = prefs.getString(KEY_GIVENS, null)!!
        val notes = prefs.getString(KEY_NOTES, null)!!.split(",").map { it.toInt() }
        val solution = prefs.getString(KEY_SOLUTION, null)!!
        require(values.length == 81 && givens.length == 81 && notes.size == 81 && solution.length == 81)
        GameUiState(
            hasGame = true,
            difficulty = Difficulty.valueOf(prefs.getString(KEY_DIFFICULTY, null)!!),
            cells = List(81) { Cell(values[it].digitToInt(), givens[it] == '1', notes[it]) },
            solution = solution.map { it.digitToInt() },
            mistakes = prefs.getInt(KEY_MISTAKES, 0),
            hintsLeft = prefs.getInt(KEY_HINTS, MAX_HINTS),
            elapsed = prefs.getLong(KEY_ELAPSED, 0),
        )
    }.getOrNull()

    fun clearGame() {
        prefs.edit().putBoolean(KEY_HAS_GAME, false).apply()
    }

    fun bestTimes(): Map<Difficulty, Long> = Difficulty.entries.mapNotNull { d ->
        prefs.getLong("best_${d.name}", -1L).takeIf { it >= 0 }?.let { d to it }
    }.toMap()

    fun setBest(d: Difficulty, seconds: Long) {
        prefs.edit().putLong("best_${d.name}", seconds).apply()
    }

    fun wins(): Map<Difficulty, Int> = Difficulty.entries.associateWith { prefs.getInt("wins_${it.name}", 0) }

    fun setWins(d: Difficulty, count: Int) {
        prefs.edit().putInt("wins_${d.name}", count).apply()
    }

    fun stats() = Stats(
        won = prefs.getInt("st_won", 0),
        lost = prefs.getInt("st_lost", 0),
        flawless = prefs.getInt("st_flawless", 0),
        totalSeconds = prefs.getLong("st_seconds", 0),
        streak = prefs.getInt("st_streak", 0),
        bestStreak = prefs.getInt("st_best_streak", 0),
    )

    fun saveStats(s: Stats) {
        prefs.edit()
            .putInt("st_won", s.won).putInt("st_lost", s.lost).putInt("st_flawless", s.flawless)
            .putLong("st_seconds", s.totalSeconds).putInt("st_streak", s.streak).putInt("st_best_streak", s.bestStreak)
            .apply()
    }

    fun settings(): Settings {
        val d = Settings()
        return Settings(
            themeMode = runCatching { ThemeMode.valueOf(prefs.getString("set_theme", null)!!) }.getOrDefault(d.themeMode),
            sound = prefs.getBoolean("set_sound", d.sound),
            showTimer = prefs.getBoolean("set_timer", d.showTimer),
            mistakeLimit = prefs.getBoolean("set_limit", d.mistakeLimit),
            showWrong = prefs.getBoolean("set_wrong", d.showWrong),
            highlightPeers = prefs.getBoolean("set_peers", d.highlightPeers),
            highlightSame = prefs.getBoolean("set_same", d.highlightSame),
            autoRemoveNotes = prefs.getBoolean("set_autonotes", d.autoRemoveNotes),
        )
    }

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putString("set_theme", s.themeMode.name)
            .putBoolean("set_sound", s.sound)
            .putBoolean("set_timer", s.showTimer)
            .putBoolean("set_limit", s.mistakeLimit)
            .putBoolean("set_wrong", s.showWrong)
            .putBoolean("set_peers", s.highlightPeers)
            .putBoolean("set_same", s.highlightSame)
            .putBoolean("set_autonotes", s.autoRemoveNotes)
            .apply()
    }

    private companion object {
        const val KEY_HAS_GAME = "has_game"
        const val KEY_DIFFICULTY = "difficulty"
        const val KEY_VALUES = "values"
        const val KEY_GIVENS = "givens"
        const val KEY_NOTES = "notes"
        const val KEY_SOLUTION = "solution"
        const val KEY_MISTAKES = "mistakes"
        const val KEY_HINTS = "hints"
        const val KEY_ELAPSED = "elapsed"
    }
}
