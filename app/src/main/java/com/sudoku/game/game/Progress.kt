package com.sudoku.game.game

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Random
import kotlin.random.asKotlinRandom

/** One finished game. [day] and [dailyDate] are local dates as epoch days. */
data class Completion(
    val day: Long,
    val mode: GameMode,
    val difficulty: Difficulty,
    val won: Boolean,
    val seconds: Long,
    val mistakes: Int,
    val hints: Int,
    /** Cells the player filled in correctly without a hint. */
    val correct: Int,
    /** The challenge this game was for, or [NO_DATE] outside [GameMode.DAILY]. */
    val dailyDate: Long = NO_DATE,
    /** Journey stage or Survival round, otherwise 0. */
    val stage: Int = 0,
    /** The puzzle's rules and seed, so that playing the same shared puzzle again can be recognised. */
    val kind: GameMode = mode.board,
    val seed: Long = NO_SEED,
    /** When it ended, in milliseconds. Orders games from different devices. */
    val at: Long = 0,
    /** The same on every device this game is synced to. */
    val uid: String = "",
    /** Row in [HistoryDb], or 0 before it is saved. */
    val id: Long = 0,
)

const val NO_DATE = -1L

// ---- Daily challenge ----

/** Difficulty of the challenge on [epochDay]. It builds up through the week. */
fun dailyDifficulty(epochDay: Long): Difficulty = when (LocalDate.ofEpochDay(epochDay).dayOfWeek!!) {
    DayOfWeek.MONDAY -> Difficulty.EASY
    DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY -> Difficulty.MEDIUM
    DayOfWeek.THURSDAY, DayOfWeek.SATURDAY -> Difficulty.HARD
    DayOfWeek.SUNDAY -> Difficulty.EXPERT
}

/** The same date gives the same puzzle on every device. java.util.Random's sequence is fixed by its spec. */
fun dailyPuzzle(epochDay: Long): Puzzle =
    SudokuGenerator.generate(dailyDifficulty(epochDay), Random(epochDay * 7919).asKotlinRandom())

fun completedDailies(history: List<Completion>): Set<Long> =
    history.filter { it.mode == GameMode.DAILY && it.won }.mapTo(HashSet()) { it.dailyDate }

enum class DailyStatus { COMPLETED, MISSED, TODAY, UPCOMING, BEFORE_START }

/** [since] is the first day the app offered challenges, so earlier days are not shown as missed. */
fun dailyStatus(date: Long, today: Long, since: Long, completed: Set<Long>): DailyStatus = when {
    date in completed -> DailyStatus.COMPLETED
    date == today -> DailyStatus.TODAY
    date > today -> DailyStatus.UPCOMING
    date < since -> DailyStatus.BEFORE_START
    else -> DailyStatus.MISSED
}

// ---- Day streak ----

/** Days that count towards the streak: any day with at least one finished puzzle, in any mode. */
fun streakDays(history: List<Completion>): Set<Long> = history.filter { it.won }.mapTo(HashSet()) { it.day }

const val DAYS_PER_FREEZE = 7
const val MAX_FREEZES = 2

/** [freezes] is how many missed days the player can still afford. */
data class DayStreak(val current: Int, val best: Int, val freezes: Int)

/**
 * Walks through the days up to [today]. Every [DAYS_PER_FREEZE] days of a streak earn a freeze, and a
 * missed day uses one up instead of ending the streak. Today is not missed until it is over.
 */
fun dayStreak(history: List<Completion>, today: Long): DayStreak {
    var run = 0
    var best = 0
    var freezes = 0
    var previous = NO_DATE
    fun miss(days: Long) {
        if (run == 0 || days <= 0) return
        if (days <= freezes) freezes -= days.toInt() else { run = 0; freezes = 0 }
    }
    for (day in streakDays(history).filter { it <= today }.sorted()) {
        if (previous != NO_DATE) miss(day - previous - 1)
        run++
        best = maxOf(best, run)
        if (run % DAYS_PER_FREEZE == 0) freezes = minOf(MAX_FREEZES, freezes + 1)
        previous = day
    }
    if (previous != NO_DATE && today != Long.MAX_VALUE) miss(today - previous - 1)
    return DayStreak(run, best, freezes)
}

// ---- Statistics ----

/** Share of the player's entries that were right, in percent, or null when nothing is recorded yet. */
fun accuracy(history: List<Completion>): Int? {
    val games = history.filter { it.mode != GameMode.ZEN }
    val correct = games.sumOf { it.correct }
    val total = correct + games.sumOf { it.mistakes }
    return if (total == 0) null else correct * 100 / total
}
