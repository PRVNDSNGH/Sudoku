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

/** Days in a row up to today. Today only adds to the streak; it is not broken until the day is over. */
fun currentDayStreak(days: Set<Long>, today: Long): Int {
    var day = if (today in days) today else today - 1
    var count = 0
    while (day in days) {
        count++
        day--
    }
    return count
}

fun bestDayStreak(days: Set<Long>): Int {
    var best = 0
    for (first in days) {
        if (first - 1 in days) continue
        var end = first
        while (end in days) end++
        best = maxOf(best, (end - first).toInt())
    }
    return best
}

// ---- Statistics ----

/** Share of the player's entries that were right, in percent, or null when nothing is recorded yet. */
fun accuracy(history: List<Completion>): Int? {
    val games = history.filter { it.mode != GameMode.ZEN }
    val correct = games.sumOf { it.correct }
    val total = correct + games.sumOf { it.mistakes }
    return if (total == 0) null else correct * 100 / total
}
