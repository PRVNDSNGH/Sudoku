package com.sudoku.game

import com.sudoku.game.game.Cell
import com.sudoku.game.game.DailyStatus
import com.sudoku.game.game.DayStreak
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.Move
import com.sudoku.game.game.dailyDifficulty
import com.sudoku.game.game.dailyPuzzle
import com.sudoku.game.game.dailyStatus
import com.sudoku.game.game.dayStreak
import com.sudoku.game.game.isUnlocked
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    private fun day(text: String) = LocalDate.parse(text).toEpochDay()

    private fun games(vararg days: Long) = days.map { game(day = it) }

    @Test
    fun streakCountsBackFromTodayOrYesterday() {
        val g = games(10, 11, 12)
        assertEquals(3, dayStreak(g, 12).current)
        assertEquals("today is not over yet", 3, dayStreak(g, 13).current)
        assertEquals(0, dayStreak(g, 14).current)
        assertEquals(DayStreak(0, 0, 0), dayStreak(emptyList(), 14))
    }

    @Test
    fun streakCrossesLeapDayAndNewYear() {
        assertEquals(3, dayStreak(games(day("2028-02-28"), day("2028-02-29"), day("2028-03-01")), day("2028-03-01")).current)
        assertEquals(2, dayStreak(games(day("2026-12-31"), day("2027-01-01")), day("2027-01-01")).current)
    }

    @Test
    fun bestStreakIsTheLongestRun() {
        assertEquals(3, dayStreak(games(1, 2, 5, 6, 7, 9), 9).best)
    }

    @Test
    fun aFreezeCoversOneMissedDayOnce() {
        val week = LongArray(7) { it + 1L }
        assertEquals(DayStreak(7, 7, 1), dayStreak(games(*week), 7))
        assertEquals("day 8 missed", DayStreak(7, 7, 0), dayStreak(games(*week), 9))
        assertEquals("day 9 missed too", 0, dayStreak(games(*week), 10).current)
        assertEquals("played on after the freeze", DayStreak(8, 8, 0), dayStreak(games(*week, 9), 9))
        assertEquals("a second gap has no freeze left", 1, dayStreak(games(*week, 9, 11), 11).current)
        assertEquals("never more than two", 2, dayStreak(games(*LongArray(28) { it + 1L }), 28).freezes)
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
