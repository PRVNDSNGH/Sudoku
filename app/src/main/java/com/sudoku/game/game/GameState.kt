package com.sudoku.game.game

const val MAX_MISTAKES = 3
const val MAX_HINTS = 3

/** One board cell. [notes] is a bitmask: bit n set means pencil mark n. */
data class Cell(
    val value: Int = 0,
    val given: Boolean = false,
    val notes: Int = 0,
)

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
)
