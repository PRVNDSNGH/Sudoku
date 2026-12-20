package com.sudoku.game.game

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val store = GameStore(app)
    private val _state = MutableStateFlow(GameUiState(bestTimes = store.bestTimes(), wins = store.wins(), settings = store.settings(), stats = store.stats()))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val history = ArrayDeque<List<Cell>>()

    init {
        store.load()?.let { saved -> _state.value = saved.copy(bestTimes = store.bestTimes(), wins = store.wins(), settings = store.settings(), stats = store.stats()) }

        // Game clock: ticks only while a game is on screen, unpaused and unfinished.
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val s = _state.value
                if (s.inGame && !s.paused && !s.loading && s.status == GameStatus.PLAYING) {
                    _state.update { it.copy(elapsed = it.elapsed + 1) }
                }
            }
        }
    }

    // ---- Navigation ----

    fun newGame(difficulty: Difficulty) {
        if (!isUnlocked(difficulty, _state.value.wins)) return
        _state.update { it.copy(inGame = true, loading = true) }
        viewModelScope.launch {
            val p = withContext(Dispatchers.Default) { SudokuGenerator.generate(difficulty) }
            history.clear()
            _state.value = GameUiState(
                inGame = true,
                hasGame = true,
                difficulty = difficulty,
                cells = p.puzzle.map { Cell(value = it, given = it != 0) },
                solution = p.solution.toList(),
                bestTimes = _state.value.bestTimes,
                wins = _state.value.wins,
                settings = _state.value.settings,
                stats = _state.value.stats,
            )
            store.save(_state.value)
        }
    }

    fun continueGame() {
        _state.update { it.copy(inGame = true, paused = false) }
    }

    fun backToMenu() {
        store.save(_state.value)
        _state.update { it.copy(inGame = false) }
    }

    fun openStats() = _state.update { it.copy(showStats = true) }
    fun closeStats() = _state.update { it.copy(showStats = false) }

    fun openSettings() = _state.update { it.copy(showSettings = true) }
    fun closeSettings() = _state.update { it.copy(showSettings = false) }

    fun updateSettings(change: (Settings) -> Settings) {
        val updated = change(_state.value.settings)
        store.saveSettings(updated)
        _state.update { it.copy(settings = updated) }
    }

    // ---- Sound ----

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
    }

    fun pause() = _state.update { it.copy(paused = true) }
    fun resume() = _state.update { it.copy(paused = false) }

    fun onAppBackground() {
        val s = _state.value
        if (s.inGame && s.status == GameStatus.PLAYING) _state.update { it.copy(paused = true) }
        store.save(_state.value)
    }

    // ---- Play ----

    private val playable: Boolean
        get() = _state.value.let { it.status == GameStatus.PLAYING && !it.paused && !it.loading }

    fun select(index: Int) {
        if (playable) _state.update { it.copy(selected = index) }
    }

    fun toggleNotes() = _state.update { it.copy(notesMode = !it.notesMode) }

    fun input(n: Int) {
        val s = _state.value
        val sel = s.selected
        if (!playable || sel < 0) return
        val cell = s.cells[sel]
        if (cell.given) return

        if (s.notesMode) {
            if (cell.value != 0) return
            val cells = s.cells.toMutableList()
            cells[sel] = cell.copy(notes = cell.notes xor (1 shl n))
            pushHistory(s.cells)
            _state.update { it.copy(cells = cells, canUndo = true) }
            return
        }

        if (cell.value == n) return
        val cells = s.cells.toMutableList()
        cells[sel] = Cell(value = n)
        var mistakes = s.mistakes
        if (n == s.solution[sel]) {
            if (s.settings.autoRemoveNotes) clearPeerNotes(cells, sel, n)
            beep(ToneGenerator.TONE_PROP_BEEP, 60)
        } else {
            mistakes++
            beep(ToneGenerator.TONE_PROP_NACK, 150)
        }
        pushHistory(s.cells)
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
        pushHistory(s.cells)
        _state.update { it.copy(cells = cells, canUndo = true) }
    }

    fun undo() {
        if (!playable) return
        val previous = history.removeLastOrNull() ?: return
        _state.update { it.copy(cells = previous, canUndo = history.isNotEmpty()) }
    }

    fun hint() {
        val s = _state.value
        if (!playable || s.hintsLeft <= 0) return
        val needsFix = { i: Int -> s.cells[i].value != s.solution[i] }
        val target = if (s.selected >= 0 && needsFix(s.selected)) {
            s.selected
        } else {
            (0 until 81).filter(needsFix).randomOrNull() ?: return
        }
        val cells = s.cells.toMutableList()
        cells[target] = Cell(value = s.solution[target], given = true)
        if (s.settings.autoRemoveNotes) clearPeerNotes(cells, target, s.solution[target])
        pushHistory(s.cells)
        commit(cells, mistakes = s.mistakes, hintsLeft = s.hintsLeft - 1, selected = target)
    }

    // ---- Helpers ----

    private fun commit(cells: List<Cell>, mistakes: Int, hintsLeft: Int, selected: Int) {
        val s = _state.value
        val solved = cells.indices.all { cells[it].value == s.solution[it] }
        val status = when {
            solved -> GameStatus.WON
            s.settings.mistakeLimit && mistakes >= MAX_MISTAKES -> GameStatus.LOST
            else -> GameStatus.PLAYING
        }

        var bestTimes = s.bestTimes
        var newRecord = false
        if (status == GameStatus.WON) {
            val prev = bestTimes[s.difficulty]
            if (prev == null || s.elapsed < prev) {
                newRecord = true
                store.setBest(s.difficulty, s.elapsed)
                bestTimes = bestTimes + (s.difficulty to s.elapsed)
            }
        }

        var stats = s.stats
        if (status == GameStatus.WON) {
            val streak = stats.streak + 1
            stats = stats.copy(
                won = stats.won + 1,
                flawless = stats.flawless + if (mistakes == 0) 1 else 0,
                totalSeconds = stats.totalSeconds + s.elapsed,
                streak = streak,
                bestStreak = maxOf(stats.bestStreak, streak),
            )
            store.saveStats(stats)
        } else if (status == GameStatus.LOST) {
            stats = stats.copy(lost = stats.lost + 1, streak = 0)
            store.saveStats(stats)
        }
        var wins = s.wins
        var justUnlocked: Difficulty? = null
        if (status == GameStatus.WON) beep(ToneGenerator.TONE_CDMA_CONFIRM, 400)
        if (status == GameStatus.WON) {
            val before = isNextUnlocked(s.difficulty, wins)
            val count = (wins[s.difficulty] ?: 0) + 1
            store.setWins(s.difficulty, count)
            wins = wins + (s.difficulty to count)
            val next = Difficulty.entries.getOrNull(s.difficulty.ordinal + 1)
            if (next != null && !before && isUnlocked(next, wins)) justUnlocked = next
        }

        _state.update {
            it.copy(
                stats = stats,
                wins = wins,
                justUnlocked = justUnlocked,
                cells = cells,
                mistakes = mistakes,
                hintsLeft = hintsLeft,
                selected = selected,
                status = status,
                canUndo = status == GameStatus.PLAYING && history.isNotEmpty(),
                hasGame = status == GameStatus.PLAYING,
                newRecord = newRecord,
                bestTimes = bestTimes,
            )
        }
        store.save(_state.value)
    }

    private fun isNextUnlocked(d: Difficulty, wins: Map<Difficulty, Int>): Boolean {
        val next = Difficulty.entries.getOrNull(d.ordinal + 1) ?: return true
        return isUnlocked(next, wins)
    }

    private fun clearPeerNotes(cells: MutableList<Cell>, index: Int, n: Int) {
        val bit = 1 shl n
        for (j in cells.indices) {
            if (j != index && isPeer(index, j) && (cells[j].notes and bit) != 0) {
                cells[j] = cells[j].copy(notes = cells[j].notes and bit.inv())
            }
        }
    }

    private fun pushHistory(cells: List<Cell>) {
        history.addLast(cells)
        if (history.size > 200) history.removeFirst()
    }
}
