package com.sudoku.game.game

import kotlin.random.Random
import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Modes where the player picks the difficulty. */
val PICKED_MODES = listOf(GameMode.CLASSIC, GameMode.TIME_ATTACK, GameMode.ZEN)

/** Vibration the screen should play. */
enum class Haptic { TAP, ERROR, WIN }

class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val store = GameStore(app)
    private val db = HistoryDb(app)

    /** Today's local date. The day changes at the device's midnight. Replaced in tests. */
    internal var clock: () -> Long = { LocalDate.now().toEpochDay() }

    private var baselines = store.baselines(db.all())

    private val _state = MutableStateFlow(
        GameUiState(
            settings = store.settings(), history = db.all(), saves = store.saves(), today = clock(), dailySince = store.dailySince(clock()),
            ownedPalettes = store.ownedPalettes(), survivalRun = store.survivalRun(), lessonsDone = store.lessonsDone(),
        ).withProgress(),
    )

    /** Works out totals, rewards and streaks again after the history changed. */
    private fun GameUiState.withProgress(): GameUiState {
        val t = Totals(history, baselines.values)
        return copy(
            stats = t.stats, wins = t.wins, bestTimes = t.bestTimes,
            progression = progression(history, t.stats, t.wins), dayStreak = dayStreak(history, today),
        )
    }

    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<Move>()
    private val redoStack = ArrayDeque<Move>()
    private val log = ArrayList<GameLog.Entry>()
    internal var generationDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default
    private var generating: Job? = null

    init {
        // Game clock: ticks only while a game is on screen, unpaused and unfinished.
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                refreshToday()
                val s = _state.value
                if (s.inGame && !s.paused && !s.loading && s.status == GameStatus.PLAYING && s.mode != GameMode.ZEN) {
                    _state.update { it.copy(elapsed = it.elapsed + 1) }
                    if (_state.value.timeLeft == 0L) {
                        _state.update { it.copy(status = GameStatus.LOST, canUndo = false, canRedo = false) }
                        beep(ToneGenerator.TONE_PROP_NACK, 300)
                        vibrate(Haptic.ERROR)
                        finish()
                    }
                }
            }
        }
    }

    // ---- Navigation ----

    fun newGame(mode: GameMode, difficulty: Difficulty) {
        if (mode !in PICKED_MODES || !isUnlocked(difficulty, _state.value.wins)) return
        startSeeded(mode, difficulty)
    }

    /** Starts a Mini, Diagonal or Killer puzzle. */
    fun playVariant(kind: GameMode, difficulty: Difficulty) {
        if (difficulty in VARIANTS[kind].orEmpty()) startSeeded(kind, difficulty)
    }

    /** Plays the puzzle in a shared [code]. */
    fun playShared(code: ShareCode) = start(GameMode.CHALLENGE, code.difficulty, seed = code.seed, kind = code.kind, rival = code.result) {
        seededPuzzle(code.kind, code.difficulty, code.seed)
    }

    private fun startSeeded(mode: GameMode, difficulty: Difficulty, stage: Int = 0, run: SurvivalRun = SurvivalRun()) {
        val seed = Random.nextLong(ShareCode.SEEDS)
        start(mode, difficulty, stage = stage, run = run, seed = seed) { seededPuzzle(mode, difficulty, seed) }
    }

    /** Resumes today's challenge, or starts it. Does nothing once it has been completed. */
    fun playDaily() {
        refreshToday()
        val s = _state.value
        val today = s.today
        if (today in completedDailies(s.history)) return
        if (s.saves[GameMode.DAILY]?.dailyDate == today) {
            continueGame(GameMode.DAILY)
        } else {
            start(GameMode.DAILY, dailyDifficulty(today), today) { dailyPuzzle(today) }
        }
    }

    /** A new game like the one on screen. A lost challenge starts over with the same puzzle. */
    fun playAgain() {
        val s = _state.value
        when (s.mode) {
            GameMode.DAILY -> start(GameMode.DAILY, s.difficulty, s.dailyDate) { dailyPuzzle(s.dailyDate) }
            GameMode.SURVIVAL -> playSurvival()
            GameMode.JOURNEY -> playJourney()
            GameMode.CHALLENGE -> s.rival?.let { playShared(ShareCode(s.kind, s.difficulty, s.seed, it)) }
            in VARIANTS -> playVariant(s.mode, s.difficulty)
            else -> newGame(s.mode, s.difficulty)
        }
    }

    /** Resumes the Survival run, or starts a new one. */
    fun playSurvival() {
        val s = _state.value
        if (GameMode.SURVIVAL in s.saves) return continueGame(GameMode.SURVIVAL)
        val run = s.survivalRun ?: SurvivalRun()
        startSeeded(GameMode.SURVIVAL, survivalDifficulty(run.round), stage = run.round, run = run)
    }

    /** Resumes or starts the first Journey stage that is not cleared yet. */
    fun playJourney() {
        val s = _state.value
        val stage = journeyCleared(s.history) + 1
        if (stage > JOURNEY_STAGES) return backToMenu()
        if (s.saves[GameMode.JOURNEY]?.stage == stage) return continueGame(GameMode.JOURNEY)
        start(GameMode.JOURNEY, journeyDifficulty(stage), stage = stage) { journeyPuzzle(stage) }
    }

    fun openJourney() = _state.update { it.copy(showJourney = true) }
    fun closeJourney() = _state.update { it.copy(showJourney = false) }

    fun openVariants() = _state.update { it.copy(showVariants = true) }
    fun closeVariants() = _state.update { it.copy(showVariants = false) }

    fun openAcademy() = _state.update { it.copy(showAcademy = true) }
    fun openLesson(t: Technique) = _state.update { it.blank().copy(showAcademy = true, lesson = t) }

    /** Goes from a lesson to the list of lessons, and from there to the menu. */
    fun closeAcademy() = _state.update { it.copy(showAcademy = it.lesson != null, lesson = null) }

    fun lessonDone(t: Technique) {
        val done = _state.value.lessonsDone + t
        store.setLessonsDone(done)
        _state.update { it.copy(lessonsDone = done) }
    }

    /** Finished games that can be reviewed, newest first. */
    fun reviewable(): List<Completion> {
        val logged = db.logged()
        return _state.value.history.filter { it.id in logged }.asReversed()
    }

    fun openReview(game: Completion) {
        val saved = db.log(game.id) ?: return
        _state.update { it.copy(review = Review(game, saved)) }
    }

    fun closeReview() = _state.update { it.copy(review = null) }

    /** Leaves a completed challenge for the calendar. */
    fun finishDaily() {
        backToMenu()
        openCalendar()
    }

    private fun start(
        mode: GameMode,
        difficulty: Difficulty,
        date: Long = NO_DATE,
        stage: Int = 0,
        run: SurvivalRun = SurvivalRun(),
        seed: Long = NO_SEED,
        kind: GameMode = mode.board,
        rival: Rival? = null,
        generate: () -> Puzzle,
    ) {
        if (_state.value.loading) return
        _state.update { it.blank().copy(inGame = true, loading = true) }
        generating = viewModelScope.launch {
            val p = withContext(generationDispatcher) { generate() }
            undoStack.clear()
            redoStack.clear()
            log.clear()
            _state.update {
                it.blank().copy(
                    inGame = true,
                    paused = it.paused, // the app may have gone to the background meanwhile
                    mode = mode,
                    dailyDate = date,
                    stage = stage,
                    lives = run.lives,
                    hintsLeft = run.hints,
                    hintsAtStart = run.hints,
                    difficulty = difficulty,
                    kind = kind,
                    layout = p.layout,
                    seed = seed,
                    rival = rival,
                    cells = p.puzzle.map { v -> Cell(value = v, given = v != 0) },
                    solution = p.solution.toList(),
                )
            }
            persist()
        }
    }

    fun continueGame(mode: GameMode) {
        val saved = store.load(mode) ?: return
        undoStack.clear()
        undoStack.addAll(saved.undo)
        redoStack.clear()
        redoStack.addAll(saved.redo)
        log.clear()
        log.addAll(saved.log)
        val g = saved.state
        _state.update {
            it.blank().copy(
                inGame = true, mode = g.mode, dailyDate = g.dailyDate, difficulty = g.difficulty,
                cells = g.cells, solution = g.solution, selected = g.selected, notesMode = g.notesMode,
                mistakes = g.mistakes, hintsLeft = g.hintsLeft, hintsAtStart = g.hintsAtStart, stage = g.stage, lives = g.lives, elapsed = g.elapsed,
                canUndo = g.canUndo, canRedo = g.canRedo, kind = g.kind, layout = g.layout, seed = g.seed, rival = g.rival,
            )
        }
    }

    fun backToMenu() {
        generating?.cancel()
        persist()
        _state.update { it.blank().copy(saves = store.saves()) }
    }

    /** Saves the game on screen, if there is an unfinished one. */
    private fun persist() {
        val s = _state.value
        if (s.inGame && !s.loading && s.status == GameStatus.PLAYING) store.save(s, undoStack, redoStack, log)
    }

    fun refreshToday() {
        val today = clock()
        if (today != _state.value.today) _state.update { it.copy(today = today, dayStreak = dayStreak(it.history, today)) }
    }

    fun openCalendar() = _state.update { it.copy(showCalendar = true) }
    fun closeCalendar() = _state.update { it.copy(showCalendar = false) }

    fun openStats() = _state.update { it.copy(showStats = true) }
    fun closeStats() = _state.update { it.copy(showStats = false) }

    fun openSettings() = _state.update { it.copy(showSettings = true) }
    fun closeSettings() = _state.update { it.copy(showSettings = false) }

    fun updateSettings(change: (Settings) -> Settings) {
        val old = _state.value.settings
        val updated = change(old)
        // Only a change to a setting that is synced makes this device's settings the newest.
        if (updated.keepingLocal(old) != old) store.settingsAt = System.currentTimeMillis()
        store.saveSettings(updated)
        _state.update { it.copy(settings = updated) }
        Reminders.schedule(getApplication(), updated)
    }

    fun openRewards() = _state.update { it.copy(showRewards = true) }
    fun closeRewards() = _state.update { it.copy(showRewards = false) }

    /** Uses a theme, buying it first when the player can afford it. */
    fun choosePalette(p: Palette) {
        val s = _state.value
        if (!s.owns(p)) {
            if (s.coins < p.cost) return
            val owned = s.ownedPalettes + p
            store.setOwnedPalettes(owned)
            _state.update { it.copy(ownedPalettes = owned) }
        }
        updateSettings { it.copy(palette = p) }
    }

    // ---- Google Play Games ----

    fun syncStatus(status: SyncStatus) = _state.update { it.copy(sync = status) }

    /** Everything on this device that is synced. */
    fun cloudState(): CloudState {
        val s = _state.value
        val settings = s.settings.keepingLocal(Settings())
        // Settings from before changes were timed still beat the defaults of a new device.
        val changedAt = if (store.settingsAt == 0L && settings != Settings()) 1 else store.settingsAt
        return CloudState(s.history.map { it.copy(id = 0) }, baselines, s.ownedPalettes, s.lessonsDone, s.dailySince, settings, changedAt)
    }

    /** Adds what [saved] has and this device does not. Returns the combined state, which the cloud should hold too. */
    fun mergeCloud(saved: CloudState): CloudState {
        val local = cloudState()
        val merged = saved.merge(local)
        if (merged == local) return merged
        db.addMissing(merged.history)
        store.setBaselines(merged.baselines)
        store.setOwnedPalettes(merged.palettes)
        store.setLessonsDone(merged.lessons)
        store.setDailySince(merged.dailySince)
        store.settingsAt = merged.settingsAt
        val settings = merged.settings.keepingLocal(_state.value.settings)
        store.saveSettings(settings)
        baselines = merged.baselines
        _state.update {
            it.copy(
                history = db.all(), ownedPalettes = merged.palettes, lessonsDone = merged.lessons,
                dailySince = merged.dailySince, settings = settings,
            ).withProgress()
        }
        return merged
    }

    // ---- Sound and vibration ----

    private val _haptics = MutableSharedFlow<Haptic>(extraBufferCapacity = 4)
    val haptics: SharedFlow<Haptic> = _haptics.asSharedFlow()

    private fun vibrate(kind: Haptic) {
        if (_state.value.settings.haptics) _haptics.tryEmit(kind)
    }

    private var tone: ToneGenerator? = null

    private fun beep(kind: Int, ms: Int) {
        if (!_state.value.settings.sound) return
        runCatching {
            val t = tone ?: ToneGenerator(AudioManager.STREAM_MUSIC, 60).also { tone = it }
            t.startTone(kind, ms)
        }
    }

    override fun onCleared() {
        tone?.release()
        tone = null
        db.close()
    }

    fun pause() = _state.update { it.copy(paused = true) }
    fun resume() = _state.update { it.copy(paused = false) }

    fun onAppBackground() {
        val s = _state.value
        if (s.inGame && s.status == GameStatus.PLAYING) _state.update { it.copy(paused = true) }
        persist()
    }

    // ---- Play ----

    private val playable: Boolean
        get() = _state.value.let { it.inGame && it.status == GameStatus.PLAYING && !it.paused && !it.loading }

    fun select(index: Int) {
        if (playable) _state.update { it.copy(selected = index, hint = null) }
    }

    fun toggleNotes() {
        _state.update { it.copy(notesMode = !it.notesMode) }
        persist()
    }

    fun input(n: Int) {
        val s = _state.value
        val sel = s.selected
        if (!playable || sel < 0 || n > s.layout.size) return
        val cell = s.cells[sel]
        if (cell.given) return

        if (s.notesMode) {
            if (cell.value != 0) return
            val cells = s.cells.toMutableList()
            cells[sel] = cell.copy(notes = cell.notes xor (1 shl n))
            vibrate(Haptic.TAP)
            applyMove(s.cells, cells)
            return
        }

        if (cell.value == n) return
        val cells = s.cells.toMutableList()
        cells[sel] = Cell(value = n)
        var mistakes = s.mistakes
        if (n == s.solution[sel]) {
            if (s.settings.autoRemoveNotes) clearPeerNotes(cells, sel, n)
            beep(ToneGenerator.TONE_PROP_BEEP, 60)
            vibrate(Haptic.TAP)
        } else {
            mistakes++
            beep(ToneGenerator.TONE_PROP_NACK, 150)
            vibrate(Haptic.ERROR)
        }
        record(s.cells, cells)
        commit(cells, mistakes = mistakes, hintsLeft = s.hintsLeft, selected = sel)
    }

    fun erase() {
        val s = _state.value
        val sel = s.selected
        if (!playable || sel < 0) return
        val cell = s.cells[sel]
        if (cell.given || (cell.value == 0 && cell.notes == 0)) return
        val cells = s.cells.toMutableList()
        cells[sel] = Cell()
        applyMove(s.cells, cells)
    }

    /** Fills every empty cell with the digits its row, column and box still allow. */
    fun autoNotes() {
        val s = _state.value
        if (!playable) return
        val values = IntArray(s.cells.size) { s.cells[it].value }
        val cells = s.cells.mapIndexed { i, c ->
            if (c.value == 0) c.copy(notes = s.layout.candidates(values, i)) else c
        }
        if (cells == s.cells) return
        vibrate(Haptic.TAP)
        applyMove(s.cells, cells)
    }

    fun undo() {
        if (!playable) return
        val move = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(move)
        log += GameLog.Entry(_state.value.elapsed, move.reversed(), again = true)
        showBoard(move.undo(_state.value.cells))
    }

    fun redo() {
        if (!playable) return
        val move = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(move)
        log += GameLog.Entry(_state.value.elapsed, move, again = true)
        showBoard(move.redo(_state.value.cells))
    }

    /** The last hint paid for, and the board it was for. Asking again on the same board is free. */
    private var lastHint: Pair<List<Cell>, Hint>? = null

    /** Explains the next step. It uses up a hint, and [applyHint] then carries the step out. */
    fun hint() {
        val s = _state.value
        if (!playable || s.hint != null) return
        val known = lastHint?.takeIf { it.first == s.cells }?.second
        if (known == null && s.hintsLeft <= 0) return
        val hint = known ?: findHint(s.layout, s.cells, s.solution, s.selected) ?: return
        lastHint = s.cells to hint
        _state.update {
            it.copy(
                hint = hint,
                hintsLeft = if (known == null) it.hintsLeft - 1 else it.hintsLeft,
                selected = if (hint.wrong >= 0) hint.wrong else hint.step?.place?.first ?: it.selected,
            )
        }
        persist()
    }

    fun closeHint() = _state.update { it.copy(hint = null) }

    /** Does what the hint on screen explains: fills the cell, removes the notes or clears the wrong number. */
    fun applyHint() {
        val s = _state.value
        val hint = s.hint ?: return
        if (!playable) return
        val step = hint.step
        val cells = if (step == null) {
            s.cells.toMutableList().also { it[hint.wrong] = Cell() }
        } else {
            applyStep(s.layout, s.cells, s.solution, step).toMutableList().also { cells ->
                step.place?.let { (i, n) -> if (s.settings.autoRemoveNotes) clearPeerNotes(cells, i, n) }
            }
        }
        if (step?.place == null) return applyMove(s.cells, cells)
        record(s.cells, cells)
        commit(cells, mistakes = s.mistakes, hintsLeft = s.hintsLeft, selected = step.place.first)
    }

    // ---- Helpers ----

    private fun record(before: List<Cell>, after: List<Cell>) {
        val move = Move.between(before, after)
        undoStack.addLast(move)
        log += GameLog.Entry(_state.value.elapsed, move, again = false)
        redoStack.clear()
    }

    private fun showBoard(cells: List<Cell>) {
        _state.update { it.copy(cells = cells, hint = null, canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
        persist()
    }

    /** For moves that cannot end the game: notes and erasing. */
    private fun applyMove(before: List<Cell>, after: List<Cell>) {
        record(before, after)
        showBoard(after)
    }

    private fun commit(cells: List<Cell>, mistakes: Int, hintsLeft: Int, selected: Int) {
        val s = _state.value
        val lives = s.lives - (mistakes - s.mistakes)
        val solved = cells.indices.all { cells[it].value == s.solution[it] }
        val status = when {
            solved -> GameStatus.WON
            s.mistakesLimited && mistakes >= MAX_MISTAKES -> GameStatus.LOST
            s.mode == GameMode.SURVIVAL && lives <= 0 -> GameStatus.LOST
            else -> GameStatus.PLAYING
        }
        _state.update {
            it.copy(
                cells = cells,
                hint = null,
                mistakes = mistakes,
                lives = lives,
                hintsLeft = hintsLeft,
                selected = selected,
                status = status,
                canUndo = status == GameStatus.PLAYING,
                canRedo = false,
            )
        }
        if (status == GameStatus.PLAYING) persist() else finish()
    }

    /** Records a game that was just won or lost. */
    private fun finish() {
        refreshToday()
        val s = _state.value
        val won = s.status == GameStatus.WON
        val result = Completion(
            day = s.today,
            mode = s.mode,
            difficulty = s.difficulty,
            won = won,
            seconds = s.elapsed,
            mistakes = s.mistakes,
            hints = s.hintsAtStart - s.hintsLeft,
            correct = s.cells.indices.count { !s.cells[it].given && s.cells[it].value == s.solution[it] },
            dailyDate = s.dailyDate,
            stage = s.stage,
            kind = s.kind,
            seed = s.seed,
            at = System.currentTimeMillis(),
        ).let { db.add(it, currentLog(s)) }
        store.clear(s.mode)
        val run = when {
            s.mode != GameMode.SURVIVAL -> s.survivalRun
            won -> SurvivalRun(s.stage).next(s.lives, s.hintsLeft)
            else -> null
        }
        if (s.mode == GameMode.SURVIVAL) store.setSurvivalRun(run)

        if (won) {
            beep(ToneGenerator.TONE_CDMA_CONFIRM, 400)
            vibrate(Haptic.WIN)
        }
        _state.update {
            val after = it.copy(history = it.history + result, saves = it.saves - it.mode, survivalRun = run).withProgress()
            val best = it.bestTimes[it.difficulty]
            val record = won && it.mode == GameMode.CLASSIC && (best == null || it.elapsed < best)
            after.copy(
                newRecord = record,
                recordGain = if (record && best != null) best - it.elapsed else 0,
                justUnlocked = Difficulty.entries.firstOrNull { d -> !isUnlocked(d, it.wins) && isUnlocked(d, after.wins) },
                reward = rewardBetween(it.progression, after.progression),
            )
        }
    }

    /** The puzzle is what was on the board before the first move. */
    private fun currentLog(s: GameUiState): GameLog {
        val start = log.foldRight(s.cells) { e, board -> e.move.undo(board) }
        return GameLog(s.kind, s.layout, start.map { it.value }, s.solution, log.toList())
    }

    private fun rewardBetween(before: Progression, after: Progression) = Reward(
        xp = after.xp - before.xp,
        coins = after.coinsEarned - before.coinsEarned,
        levelUp = after.level.takeIf { it > before.level },
        rankUp = after.rank.takeIf { it > before.rank },
        badges = (after.badges - before.badges).sorted(),
        monthlyTrophy = after.trophies.size > before.trophies.size,
    )

    private fun clearPeerNotes(cells: MutableList<Cell>, index: Int, n: Int) {
        val bit = 1 shl n
        for (j in cells.indices) {
            if (_state.value.layout.isPeer(index, j) && (cells[j].notes and bit) != 0) {
                cells[j] = cells[j].copy(notes = cells[j].notes and bit.inv())
            }
        }
    }
}
