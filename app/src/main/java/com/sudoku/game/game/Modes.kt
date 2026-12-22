package com.sudoku.game.game

import java.util.Random
import kotlin.random.asKotlinRandom

// ---- Time Attack ----

/** Seconds allowed in [GameMode.TIME_ATTACK]. */
val Difficulty.timeLimit: Long
    get() = 60L * when (this) {
        Difficulty.BEGINNER -> 5
        Difficulty.EASY -> 8
        Difficulty.MEDIUM -> 12
        Difficulty.HARD -> 20
        Difficulty.EXPERT -> 30
        Difficulty.EXTREME -> 40
    }

// ---- Survival ----

const val SURVIVAL_LIVES = 3

/** Every this many rounds cleared give one life back, up to [SURVIVAL_LIVES]. */
const val ROUNDS_PER_LIFE = 3

/** A run between two rounds: the next [round] and what is left to play it with. */
data class SurvivalRun(val round: Int = 1, val lives: Int = SURVIVAL_LIVES, val hints: Int = MAX_HINTS) {
    /** The run after clearing this round with [livesLeft] and [hintsLeft]. */
    fun next(livesLeft: Int, hintsLeft: Int) = SurvivalRun(
        round + 1,
        (livesLeft + if (round % ROUNDS_PER_LIFE == 0) 1 else 0).coerceAtMost(SURVIVAL_LIVES),
        hintsLeft,
    )
}

fun survivalDifficulty(round: Int): Difficulty = when {
    round <= 2 -> Difficulty.BEGINNER
    round <= 4 -> Difficulty.EASY
    round <= 7 -> Difficulty.MEDIUM
    round <= 10 -> Difficulty.HARD
    round <= 13 -> Difficulty.EXPERT
    else -> Difficulty.EXTREME
}

fun bestSurvivalRound(history: List<Completion>): Int =
    history.filter { it.mode == GameMode.SURVIVAL && it.won }.maxOfOrNull { it.stage } ?: 0

// ---- Journey ----

const val JOURNEY_STAGES = 100

fun journeyDifficulty(stage: Int): Difficulty = when {
    stage <= 10 -> Difficulty.BEGINNER
    stage <= 25 -> Difficulty.EASY
    stage <= 45 -> Difficulty.MEDIUM
    stage <= 65 -> Difficulty.HARD
    stage <= 85 -> Difficulty.EXPERT
    else -> Difficulty.EXTREME
}

/** A stage is the same puzzle for everyone, every time. */
fun journeyPuzzle(stage: Int): Puzzle =
    SudokuGenerator.generate(journeyDifficulty(stage), Random(stage * 611_953L).asKotlinRandom())

/** Stages cleared so far. They are played in order, so this is also the highest one. */
fun journeyCleared(history: List<Completion>): Int =
    history.filter { it.mode == GameMode.JOURNEY && it.won }.maxOfOrNull { it.stage } ?: 0

// ---- Recommendation ----

/**
 * The level to try next, judged by the last few games at the level played most recently.
 * Three comfortable wins in a row move it up; losing two of the last three moves it down.
 */
fun recommendedDifficulty(history: List<Completion>, wins: Map<Difficulty, Int>): Difficulty {
    val games = history.filter { it.mode == GameMode.CLASSIC || it.mode == GameMode.DAILY || it.mode == GameMode.TIME_ATTACK }
    val level = games.lastOrNull()?.difficulty
        ?: return Difficulty.entries.lastOrNull { (wins[it] ?: 0) > 0 } ?: Difficulty.EASY
    val recent = games.filter { it.difficulty == level }.takeLast(3)
    val step = when {
        recent.count { !it.won } >= 2 -> -1
        recent.size == 3 && recent.all { it.won && it.mistakes <= 1 && it.hints <= 1 } -> 1
        else -> 0
    }
    val wanted = Difficulty.entries[(level.ordinal + step).coerceIn(0, Difficulty.entries.lastIndex)]
    return Difficulty.entries.last { it <= wanted && isUnlocked(it, wins) }
}
