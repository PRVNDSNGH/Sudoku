package com.sudoku.game

import com.sudoku.game.game.Cell
import com.sudoku.game.game.DailyStatus
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.Move
import com.sudoku.game.game.bestDayStreak
import com.sudoku.game.game.currentDayStreak
import com.sudoku.game.game.dailyDifficulty
import com.sudoku.game.game.dailyPuzzle
import com.sudoku.game.game.dailyStatus
import com.sudoku.game.game.isUnlocked
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    private fun day(text: String) = LocalDate.parse(text).toEpochDay()

    @Test
    fun streakCountsBackFromTodayOrYesterday() {
        val days = setOf(10L, 11L, 12L)
        assertEquals(3, currentDayStreak(days, 12))
        assertEquals("today is not over yet", 3, currentDayStreak(days, 13))
        assertEquals(0, currentDayStreak(days, 14))
        assertEquals(0, currentDayStreak(emptySet(), 14))
    }

    @Test
    fun streakCrossesLeapDayAndNewYear() {
        val leap = setOf(day("2028-02-28"), day("2028-02-29"), day("2028-03-01"))
        assertEquals(3, currentDayStreak(leap, day("2028-03-01")))
        assertEquals(2, currentDayStreak(setOf(day("2026-12-31"), day("2027-01-01")), day("2027-01-01")))
    }

    @Test
    fun bestStreakIsTheLongestRun() {
        assertEquals(0, bestDayStreak(emptySet()))
        assertEquals(3, bestDayStreak(setOf(1L, 2L, 5L, 6L, 7L, 9L)))
    }

    @Test
    fun calendarStates() {
        val done = setOf(100L)
        assertEquals(DailyStatus.COMPLETED, dailyStatus(100, 105, 99, done))
        assertEquals(DailyStatus.MISSED, dailyStatus(101, 105, 99, done))
        assertEquals(DailyStatus.TODAY, dailyStatus(105, 105, 99, done))
        assertEquals(DailyStatus.UPCOMING, dailyStatus(106, 105, 99, done))
        assertEquals(DailyStatus.BEFORE_START, dailyStatus(98, 105, 99, done))
    }

    @Test
    fun dailyPuzzlesDifferByDate() {
        val week = (0L..6L).map { dailyPuzzle(day("2026-12-21") + it).puzzle.joinToString("") }
        assertEquals(7, week.toSet().size)
    }

    /** If this fails, the generator changed and players would see a new puzzle in the middle of a day. */
    @Test
    fun dailyPuzzleIsPinned() {
        val date = day("2026-12-22")
        assertEquals(Difficulty.MEDIUM, dailyDifficulty(date))
        assertEquals("806000040035060010790000563008050090300100658600780000000300005003040006180005000", dailyPuzzle(date).puzzle.joinToString(""))
    }

    @Test
    fun existingPlayersKeepTheirUnlocks() {
        assertTrue(isUnlocked(Difficulty.BEGINNER, emptyMap()))
        assertTrue(isUnlocked(Difficulty.EASY, emptyMap()))
        assertFalse(isUnlocked(Difficulty.MEDIUM, mapOf(Difficulty.EASY to 2)))
        assertTrue(isUnlocked(Difficulty.MEDIUM, mapOf(Difficulty.EASY to 3)))
        assertFalse(isUnlocked(Difficulty.EXTREME, mapOf(Difficulty.EXPERT to 2)))
    }

    @Test
    fun movesSurviveEncoding() {
        val before = List(81) { Cell(value = it % 10, given = it % 2 == 0, notes = 0) }
        val after = before.mapIndexed { i, c -> if (i % 7 == 0) Cell(notes = 0x3FE) else c }
        val move = Move.decode(Move.encode(listOf(Move.between(before, after)))).single()
        assertEquals(after, move.redo(before))
        assertEquals(before, move.undo(after))
        assertTrue(Move.decode("").isEmpty())
    }
}
