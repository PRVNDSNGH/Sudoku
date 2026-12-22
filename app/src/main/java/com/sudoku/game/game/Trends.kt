package com.sudoku.game.game

import java.time.LocalDate

/** Games of one week or month. Zen games are left out, as in the other statistics. */
data class Period(val start: LocalDate, val won: Int, val averageSeconds: Long?, val accuracy: Int?)

private fun period(start: LocalDate, games: List<Completion>): Period {
    val won = games.filter { it.won }
    return Period(start, won.size, if (won.isEmpty()) null else won.sumOf { it.seconds } / won.size, accuracy(games))
}

/** The last [count] weeks, oldest first. The last one contains [today]. */
fun weeklyTrend(history: List<Completion>, today: Long, count: Int = 8): List<Period> {
    val games = history.filter { it.mode != GameMode.ZEN }.groupBy { weekStart(it.day) }
    val last = weekStart(today)
    return (count - 1 downTo 0).map { val start = last - it * 7L; period(LocalDate.ofEpochDay(start), games[start].orEmpty()) }
}

/** The last [count] months, oldest first. */
fun monthlyTrend(history: List<Completion>, today: Long, count: Int = 8): List<Period> {
    val games = history.filter { it.mode != GameMode.ZEN }.groupBy { LocalDate.ofEpochDay(it.day).withDayOfMonth(1) }
    val last = LocalDate.ofEpochDay(today).withDayOfMonth(1)
    return (count - 1 downTo 0).map { val start = last.minusMonths(it.toLong()); period(start, games[start].orEmpty()) }
}

/** Finished puzzles per day, in any mode. */
fun activity(history: List<Completion>): Map<Long, Int> = history.filter { it.won }.groupingBy { it.day }.eachCount()
