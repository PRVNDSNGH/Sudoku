package com.sudoku.game

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.HistoryDb
import com.sudoku.game.game.JOURNEY_STAGES
import com.sudoku.game.game.Period
import com.sudoku.game.game.Reminder
import com.sudoku.game.game.SurvivalRun
import com.sudoku.game.game.activity
import com.sudoku.game.game.journeyDifficulty
import com.sudoku.game.game.journeyPuzzle
import com.sudoku.game.game.monthlyTrend
import com.sudoku.game.game.nextReminder
import com.sudoku.game.game.recommendedDifficulty
import com.sudoku.game.game.reminderText
import com.sudoku.game.game.survivalDifficulty
import com.sudoku.game.game.weekStart
import com.sudoku.game.game.weeklyTrend
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModesTest {

    @Test
    fun survivalGivesALifeBackEveryThirdRound() {
        assertEquals(SurvivalRun(2, 2, 3), SurvivalRun(1).next(2, 3))
        assertEquals(SurvivalRun(4, 2, 0), SurvivalRun(3).next(1, 0))
        assertEquals("never above the maximum", 3, SurvivalRun(6).next(3, 1).lives)
        val levels = (1..20).map { survivalDifficulty(it) }
        assertEquals(levels.sorted(), levels)
        assertEquals(Difficulty.EXTREME, levels.last())
    }

    @Test
    fun journeyGetsHarderAndStaysFixed() {
        val levels = (1..JOURNEY_STAGES).map { journeyDifficulty(it) }
        assertEquals(levels.sorted(), levels)
        assertEquals(Difficulty.entries, levels.distinct())
        assertEquals(journeyPuzzle(7).puzzle.toList(), journeyPuzzle(7).puzzle.toList())
        assertEquals(10, (1..10).map { journeyPuzzle(it).puzzle.toList() }.toSet().size)
    }

    @Test
    fun recommendationFollowsResults() {
        val open = Difficulty.entries.associateWith { 3 }
        val good = game(d = Difficulty.MEDIUM, mistakes = 0, hints = 0)
        val lost = game(d = Difficulty.MEDIUM, won = false, mistakes = 3)
        assertEquals(Difficulty.EASY, recommendedDifficulty(emptyList(), emptyMap()))
        assertEquals(Difficulty.HARD, recommendedDifficulty(listOf(good, good, good), open))
        assertEquals(Difficulty.MEDIUM, recommendedDifficulty(listOf(good, good), open))
        assertEquals(Difficulty.MEDIUM, recommendedDifficulty(listOf(good, good, good.copy(mistakes = 2)), open))
        assertEquals(Difficulty.EASY, recommendedDifficulty(listOf(good, lost, lost), open))
        assertEquals("Hard is locked", Difficulty.MEDIUM, recommendedDifficulty(listOf(good, good, good), mapOf(Difficulty.EASY to 3)))
        assertEquals("only the daily was Hard", Difficulty.EASY, recommendedDifficulty(listOf(game(d = Difficulty.HARD)), emptyMap()))
    }

    @Test
    fun remindersStayQuietWhenNothingIsDue() {
        val daily = game(day = 50, mode = GameMode.DAILY)
        assertNotNull(reminderText(Reminder.DAILY, emptyList(), 50))
        assertNull(reminderText(Reminder.DAILY, listOf(daily), 50))
        assertNull("no streak to lose", reminderText(Reminder.STREAK, emptyList(), 50))
        assertNull("already played", reminderText(Reminder.STREAK, listOf(daily), 50))
        assertNotNull(reminderText(Reminder.STREAK, listOf(daily), 51))
        assertNull("already lost", reminderText(Reminder.STREAK, listOf(daily), 53))
    }

    @Test
    fun nextReminderIsAlwaysAhead() {
        val nine = LocalDateTime.parse("2026-12-31T09:00")
        assertEquals(nine, nextReminder(nine.minusMinutes(1), 540))
        assertEquals(LocalDateTime.parse("2027-01-01T09:00"), nextReminder(nine, 540))
    }

    @Test
    fun trendsMatchTheHistory() {
        val today = LocalDate.parse("2027-01-06").toEpochDay()
        val games = listOf(
            game(day = today, seconds = 100, mistakes = 0), game(day = today, seconds = 300, mistakes = 0),
            game(day = today - 7, won = false), game(day = today, mode = GameMode.ZEN), game(day = today - 400),
        )
        val weeks = weeklyTrend(games, today)
        assertEquals(8, weeks.size)
        assertEquals(Period(LocalDate.ofEpochDay(weekStart(today)), 2, 200, 100), weeks.last())
        assertEquals(0, weeks[6].won)
        assertNull(weeks[6].averageSeconds)
        assertNull(weeks[0].accuracy)
        val months = monthlyTrend(games, today)
        assertEquals(LocalDate.parse("2026-06-01"), months.first().start)
        assertEquals(2, months.last().won)
        assertEquals("Zen counts as activity", 3, activity(games)[today])
    }

    @Test
    fun historyFromVersion120Opens() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val file = app.getDatabasePath("history.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL(
                "CREATE TABLE completions (id INTEGER PRIMARY KEY AUTOINCREMENT, day INTEGER NOT NULL, mode TEXT NOT NULL, " +
                    "difficulty TEXT NOT NULL, won INTEGER NOT NULL, seconds INTEGER NOT NULL, mistakes INTEGER NOT NULL, " +
                    "hints INTEGER NOT NULL, correct INTEGER NOT NULL, daily_date INTEGER NOT NULL)",
            )
            it.execSQL("INSERT INTO completions VALUES (1, 100, 'CLASSIC', 'MEDIUM', 1, 900, 1, 1, 40, -1)")
            it.version = 1
        }
        HistoryDb(app).use { db ->
            val old = db.all().single()
            assertEquals(16, old.uid.length)
            assertEquals(game().copy(id = 1, uid = old.uid, at = 100 * 86_400_000L + 1), old)
            assertEquals(emptySet<Long>(), db.logged())
        }
    }
}
