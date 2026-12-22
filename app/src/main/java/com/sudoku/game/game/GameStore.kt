package com.sudoku.game.game

import org.json.JSONObject
import java.util.UUID
import android.content.Context

/** A saved game with its undo and redo steps. */
class SavedGame(val state: GameUiState, val undo: List<Move>, val redo: List<Move>, val log: List<GameLog.Entry>)

/** Saves the unfinished game of each mode, best times, totals and settings. */
class GameStore(context: Context) {
    private val prefs = context.getSharedPreferences("sudoku", Context.MODE_PRIVATE)

    /** Classic uses the keys from before modes existed, so older saved games still load. */
    private fun slot(mode: GameMode) = if (mode == GameMode.CLASSIC) "" else "${mode.name.lowercase()}_"

    fun save(s: GameUiState, undo: List<Move>, redo: List<Move>, log: List<GameLog.Entry>) {
        val k = slot(s.mode)
        prefs.edit()
            .putBoolean(k + KEY_HAS_GAME, true)
            .putString(k + KEY_DIFFICULTY, s.difficulty.name)
            .putString(k + KEY_VALUES, s.cells.joinToString("") { it.value.toString() })
            .putString(k + KEY_GIVENS, s.cells.joinToString("") { if (it.given) "1" else "0" })
            .putString(k + KEY_NOTES, s.cells.joinToString(",") { it.notes.toString() })
            .putString(k + KEY_SOLUTION, s.solution.joinToString(""))
            .putInt(k + KEY_MISTAKES, s.mistakes)
            .putInt(k + KEY_HINTS, s.hintsLeft)
            .putInt(k + KEY_HINTS_START, s.hintsAtStart)
            .putInt(k + KEY_STAGE, s.stage)
            .putInt(k + KEY_LIVES, s.lives)
            .putLong(k + KEY_ELAPSED, s.elapsed)
            .putInt(k + KEY_SELECTED, s.selected)
            .putBoolean(k + KEY_NOTES_MODE, s.notesMode)
            .putLong(k + KEY_DAILY_DATE, s.dailyDate)
            .putString(k + KEY_UNDO, Move.encode(undo))
            .putString(k + KEY_REDO, Move.encode(redo))
            .putString(k + KEY_LOG, GameLog.encodeEntries(log))
            .putString(k + KEY_KIND, s.kind.name)
            .putString(k + KEY_CAGES, Layout.encodeCages(s.layout.cages))
            .putLong(k + KEY_SEED, s.seed)
            .putString(k + KEY_RIVAL, s.rival?.let { "${it.won},${it.seconds},${it.mistakes},${it.hints}" })
            .apply()
    }

    fun load(mode: GameMode): SavedGame? = runCatching {
        val k = slot(mode)
        if (!prefs.getBoolean(k + KEY_HAS_GAME, false)) return null
        val values = prefs.getString(k + KEY_VALUES, null)!!
        val givens = prefs.getString(k + KEY_GIVENS, null)!!
        val notes = prefs.getString(k + KEY_NOTES, null)!!.split(",").map { it.toInt() }
        val solution = prefs.getString(k + KEY_SOLUTION, null)!!
        val kind = prefs.getString(k + KEY_KIND, null)?.let(GameMode::valueOf) ?: mode.board
        val layout = Layout.of(kind, Layout.decodeCages(prefs.getString(k + KEY_CAGES, "")!!))
        val size = layout.cellCount
        require(values.length == size && givens.length == size && notes.size == size && solution.length == size)
        val cells = List(size) { Cell(values[it].digitToInt(), givens[it] == '1', notes[it]) }
        // Games saved before version 1.3 have no log. Theirs starts with everything entered so far as one move.
        val log = prefs.getString(k + KEY_LOG, null)?.let(GameLog::decodeEntries)
            ?: listOf(GameLog.Entry(0, Move.between(cells.map { if (it.given) it else Cell() }, cells), true)).filter { cells.any { c -> !c.given && c != Cell() } }
        val undo = Move.decode(prefs.getString(k + KEY_UNDO, "")!!)
        val redo = Move.decode(prefs.getString(k + KEY_REDO, "")!!)
        SavedGame(
            GameUiState(
                mode = mode,
                dailyDate = prefs.getLong(k + KEY_DAILY_DATE, NO_DATE),
                difficulty = Difficulty.valueOf(prefs.getString(k + KEY_DIFFICULTY, null)!!),
                kind = kind,
                layout = layout,
                seed = prefs.getLong(k + KEY_SEED, NO_SEED),
                rival = prefs.getString(k + KEY_RIVAL, null)?.split(",")?.let { (won, seconds, mistakes, hints) ->
                    Rival(won.toBoolean(), seconds.toLong(), mistakes.toInt(), hints.toInt())
                },
                cells = cells,
                solution = solution.map { it.digitToInt() },
                selected = prefs.getInt(k + KEY_SELECTED, -1),
                notesMode = prefs.getBoolean(k + KEY_NOTES_MODE, false),
                mistakes = prefs.getInt(k + KEY_MISTAKES, 0),
                hintsLeft = prefs.getInt(k + KEY_HINTS, MAX_HINTS),
                hintsAtStart = prefs.getInt(k + KEY_HINTS_START, MAX_HINTS),
                stage = prefs.getInt(k + KEY_STAGE, 0),
                lives = prefs.getInt(k + KEY_LIVES, SURVIVAL_LIVES),
                elapsed = prefs.getLong(k + KEY_ELAPSED, 0),
                canUndo = undo.isNotEmpty(),
                canRedo = redo.isNotEmpty(),
            ),
            undo,
            redo,
            log,
        )
    }.getOrNull()

    fun saves(): Map<GameMode, SaveInfo> = GameMode.entries.mapNotNull { mode ->
        load(mode)?.state?.let { mode to SaveInfo(it.difficulty, it.elapsed, it.dailyDate, it.stage, it.kind) }
    }.toMap()

    fun clear(mode: GameMode) {
        prefs.edit().putBoolean(slot(mode) + KEY_HAS_GAME, false).apply()
    }

    fun survivalRun(): SurvivalRun? {
        val round = prefs.getInt("run_round", 0)
        return if (round == 0) null else SurvivalRun(round, prefs.getInt("run_lives", 1), prefs.getInt("run_hints", 0))
    }

    fun setSurvivalRun(run: SurvivalRun?) {
        prefs.edit().putInt("run_round", run?.round ?: 0).putInt("run_lives", run?.lives ?: 0).putInt("run_hints", run?.hints ?: 0).apply()
    }

    /** First day this version ran. Challenges before it do not count as missed. */
    fun dailySince(today: Long): Long {
        val saved = prefs.getLong("daily_since", NO_DATE)
        if (saved != NO_DATE) return saved
        prefs.edit().putLong("daily_since", today).apply()
        return today
    }

    /**
     * Totals from before games were recorded, by device. The first call works them out from the
     * running totals that versions up to 1.2 stored.
     */
    fun baselines(history: List<Completion>): Map<String, Baseline> {
        prefs.getString("baselines", null)?.let { return CloudState.decodeBaselines(JSONObject(it)) }
        val old = baselineFrom(
            Stats(
                won = prefs.getInt("st_won", 0),
                lost = prefs.getInt("st_lost", 0),
                flawless = prefs.getInt("st_flawless", 0),
                totalSeconds = prefs.getLong("st_seconds", 0),
                streak = prefs.getInt("st_streak", 0),
                bestStreak = prefs.getInt("st_best_streak", 0),
            ),
            Difficulty.entries.associateWith { prefs.getInt("wins_${it.name}", 0) },
            Difficulty.entries.filter { prefs.contains("best_${it.name}") }.associateWith { prefs.getLong("best_${it.name}", 0) },
            history,
        )
        val all = if (old == Baseline()) emptyMap() else mapOf(UUID.randomUUID().toString() to old)
        setBaselines(all)
        return all
    }

    fun setBaselines(all: Map<String, Baseline>) {
        prefs.edit().putString("baselines", CloudState.encodeBaselines(all).toString()).apply()
    }

    fun setDailySince(day: Long) {
        prefs.edit().putLong("daily_since", day).apply()
    }

    /** When the synced settings were last changed by the player. */
    var settingsAt: Long
        get() = prefs.getLong("set_at", 0)
        set(value) = prefs.edit().putLong("set_at", value).apply()

    fun ownedPalettes(): Set<Palette> {
        val names = prefs.getStringSet("owned_palettes", emptySet())!!
        return Palette.entries.filterTo(HashSet()) { it.name in names }
    }

    fun setOwnedPalettes(owned: Set<Palette>) {
        prefs.edit().putStringSet("owned_palettes", owned.mapTo(HashSet()) { it.name }).apply()
    }

    fun lessonsDone(): Set<Technique> {
        val names = prefs.getStringSet("lessons_done", emptySet())!!
        return Technique.entries.filterTo(HashSet()) { it.name in names }
    }

    fun setLessonsDone(done: Set<Technique>) {
        prefs.edit().putStringSet("lessons_done", done.mapTo(HashSet()) { it.name }).apply()
    }

    fun settings(): Settings {
        val d = Settings()
        return Settings(
            themeMode = runCatching { ThemeMode.valueOf(prefs.getString("set_theme", null)!!) }.getOrDefault(d.themeMode),
            palette = runCatching { Palette.valueOf(prefs.getString("set_palette", null)!!) }.getOrDefault(d.palette),
            sound = prefs.getBoolean("set_sound", d.sound),
            dailyReminder = prefs.getBoolean("set_daily_reminder", d.dailyReminder),
            streakReminder = prefs.getBoolean("set_streak_reminder", d.streakReminder),
            dailyReminderAt = prefs.getInt("set_daily_at", d.dailyReminderAt),
            streakReminderAt = prefs.getInt("set_streak_at", d.streakReminderAt),
            haptics = prefs.getBoolean("set_haptics", d.haptics),
            showTimer = prefs.getBoolean("set_timer", d.showTimer),
            mistakeLimit = prefs.getBoolean("set_limit", d.mistakeLimit),
            showWrong = prefs.getBoolean("set_wrong", d.showWrong),
            highlightPeers = prefs.getBoolean("set_peers", d.highlightPeers),
            highlightSame = prefs.getBoolean("set_same", d.highlightSame),
            autoRemoveNotes = prefs.getBoolean("set_autonotes", d.autoRemoveNotes),
            playGames = prefs.getBoolean("set_play_games", d.playGames),
        )
    }

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putString("set_theme", s.themeMode.name)
            .putString("set_palette", s.palette.name)
            .putBoolean("set_sound", s.sound)
            .putBoolean("set_daily_reminder", s.dailyReminder)
            .putBoolean("set_streak_reminder", s.streakReminder)
            .putInt("set_daily_at", s.dailyReminderAt)
            .putInt("set_streak_at", s.streakReminderAt)
            .putBoolean("set_haptics", s.haptics)
            .putBoolean("set_timer", s.showTimer)
            .putBoolean("set_limit", s.mistakeLimit)
            .putBoolean("set_wrong", s.showWrong)
            .putBoolean("set_peers", s.highlightPeers)
            .putBoolean("set_same", s.highlightSame)
            .putBoolean("set_autonotes", s.autoRemoveNotes)
            .putBoolean("set_play_games", s.playGames)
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
        const val KEY_HINTS_START = "hints_start"
        const val KEY_STAGE = "stage"
        const val KEY_LIVES = "lives"
        const val KEY_SELECTED = "selected"
        const val KEY_NOTES_MODE = "notes_mode"
        const val KEY_DAILY_DATE = "date"
        const val KEY_UNDO = "undo"
        const val KEY_REDO = "redo"
        const val KEY_LOG = "log"
        const val KEY_KIND = "kind"
        const val KEY_CAGES = "cages"
        const val KEY_SEED = "seed"
        const val KEY_RIVAL = "rival"
    }
}
