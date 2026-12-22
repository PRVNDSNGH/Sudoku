package com.sudoku.game.game

const val MAX_MISTAKES = 3
const val MAX_HINTS = 3

/** Wins needed on a difficulty to unlock the next one. */
const val WINS_TO_UNLOCK = 3

/** Easy is always open; every other level needs [WINS_TO_UNLOCK] wins on the previous one. */
fun isUnlocked(d: Difficulty, wins: Map<Difficulty, Int>): Boolean {
    val prev = Difficulty.entries.getOrNull(d.ordinal - 1) ?: return true
    return (wins[prev] ?: 0) >= WINS_TO_UNLOCK
}

/** One board cell. [notes] is a bitmask: bit n set means pencil mark n. */
data class Cell(
    val value: Int = 0,
    val given: Boolean = false,
    val notes: Int = 0,
)

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Day"), DARK("Night") }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sound: Boolean = true,
    val showTimer: Boolean = true,
    val mistakeLimit: Boolean = true,
    val showWrong: Boolean = true,
    val highlightPeers: Boolean = true,
    val highlightSame: Boolean = true,
    val autoRemoveNotes: Boolean = true,
)

data class Stats(
    val won: Int = 0,
    val lost: Int = 0,
    val flawless: Int = 0,
    val totalSeconds: Long = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
) {
    val averageSeconds: Long get() = if (won == 0) 0 else totalSeconds / won
}

enum class GameStatus { PLAYING, WON, LOST }

data class GameUiState(
    val inGame: Boolean = false,
    val loading: Boolean = false,
    val hasGame: Boolean = false,
    val difficulty: Difficulty = Difficulty.EASY,
    val cells: List<Cell> = List(81) { Cell() },
    val solution: List<Int> = List(81) { 0 },
    val selected: Int = -1,
    val notesMode: Boolean = false,
    val mistakes: Int = 0,
    val hintsLeft: Int = MAX_HINTS,
    val elapsed: Long = 0,
    val paused: Boolean = false,
    val status: GameStatus = GameStatus.PLAYING,
    val canUndo: Boolean = false,
    val newRecord: Boolean = false,
    val bestTimes: Map<Difficulty, Long> = emptyMap(),
    val wins: Map<Difficulty, Int> = emptyMap(),
    val justUnlocked: Difficulty? = null,
    val settings: Settings = Settings(),
    val showSettings: Boolean = false,
    val showStats: Boolean = false,
    val stats: Stats = Stats(),
)
