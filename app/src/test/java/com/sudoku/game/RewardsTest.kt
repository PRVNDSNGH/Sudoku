package com.sudoku.game

import com.sudoku.game.game.Badge
import com.sudoku.game.game.Completion
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.NO_DATE
import com.sudoku.game.game.Mission
import com.sudoku.game.game.Rank
import com.sudoku.game.game.Stats
import com.sudoku.game.game.coinsFor
import com.sudoku.game.game.dailyMissions
import com.sudoku.game.game.levelFor
import com.sudoku.game.game.monthlyTrophies
import com.sudoku.game.game.progression
import com.sudoku.game.game.rankFor
import com.sudoku.game.game.weekStart
import com.sudoku.game.game.weeklyMissions
import com.sudoku.game.game.xpFor
import com.sudoku.game.game.xpForLevel
import com.sudoku.game.ui.paletteColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.sudoku.game.game.Palette
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun game(
    day: Long = 100, mode: GameMode = GameMode.CLASSIC, d: Difficulty = Difficulty.MEDIUM, won: Boolean = true,
    seconds: Long = 900, mistakes: Int = 1, hints: Int = 1,
) = Completion(day, mode, d, won, seconds, mistakes, hints, 40, if (mode == GameMode.DAILY) day else NO_DATE)

class RewardsTest {

    @Test
    fun xpFollowsTheBacklogFormula() {
        assertEquals(100, xpFor(game()))
        assertEquals("the backlog's own example", 175, xpFor(game(mistakes = 0, hints = 0)))
        assertEquals(275, xpFor(game(mode = GameMode.DAILY, mistakes = 0, hints = 0)))
        assertEquals(44, xpFor(game(d = Difficulty.BEGINNER, mistakes = 0, hints = 0)))
        assertEquals(0, xpFor(game(won = false)))
        assertEquals(0, xpFor(game(mode = GameMode.ZEN)))
        assertEquals(0, coinsFor(game(mode = GameMode.ZEN)))
    }

    @Test
    fun levelsAndRanksStartAtTheirThresholds() {
        assertEquals(1, levelFor(0))
        assertEquals(1, levelFor(99))
        assertEquals(2, levelFor(100))
        for (n in 1..60) assertEquals(n, levelFor(xpForLevel(n)))
        assertEquals(Rank.BEGINNER, rankFor(4))
        assertEquals(Rank.NOVICE, rankFor(5))
        assertEquals(Rank.LEGEND, rankFor(80))
    }

    @Test
    fun winsFromBeforeHistoryEarnBaseXpOnce() {
        val wins = mapOf(Difficulty.EASY to 5)
        assertEquals(250, progression(emptyList(), Stats(), wins).xp)
        val g = game(d = Difficulty.EASY)
        val alone = progression(listOf(g), Stats(), mapOf(Difficulty.EASY to 1)).xp
        assertEquals("one of the five is in the history", alone + 200, progression(listOf(g), Stats(), wins).xp)
    }

    @Test
    fun missionsAreFixedForTheirPeriod() {
        for (day in 20_000L..20_400L) {
            val daily = dailyMissions(day)
            assertEquals(daily, dailyMissions(day))
            assertEquals(3, daily.toSet().size)
            assertFalse(Mission.WIN_TWO in daily && Mission.WIN_THREE in daily)
            assertEquals(2, weeklyMissions(day).toSet().size)
            assertEquals(weeklyMissions(weekStart(day)), weeklyMissions(day))
        }
        val monday = LocalDate.parse("2026-12-28").toEpochDay()
        assertEquals("a week may span two years", monday, weekStart(LocalDate.parse("2027-01-03").toEpochDay()))
    }

    @Test
    fun monthlyTrophyNeedsEveryDay() {
        val feb = LocalDate.parse("2028-02-01").toEpochDay()
        val all = (0L until 29).map { game(day = feb + it, mode = GameMode.DAILY) }
        assertEquals(listOf(YearMonth.of(2028, 2)), monthlyTrophies(all))
        assertTrue(monthlyTrophies(all.dropLast(1)).isEmpty())
        assertTrue(monthlyTrophies(all.dropLast(1) + all.first()).isEmpty())
    }

    @Test
    fun badges() {
        fun earned(vararg g: Completion) = progression(g.toList(), Stats(), emptyMap()).badges
        assertTrue(earned().isEmpty())
        assertTrue(Badge.SPEED_DEMON in earned(game(seconds = 179)))
        assertFalse(Badge.SPEED_DEMON in earned(game(seconds = 180)))
        assertTrue(Badge.GENIUS in earned(game(d = Difficulty.EXTREME, hints = 0)))
        assertFalse(Badge.GENIUS in earned(game(d = Difficulty.EXTREME)))
        val perfect = Array(10) { game(mistakes = 0) }
        assertTrue(Badge.SHARPSHOOTER in earned(*perfect))
        perfect[4] = game()
        assertFalse(Badge.SHARPSHOOTER in earned(*perfect))
        assertTrue(Badge.ON_FIRE in earned(*Array(7) { game(day = it + 1L) }))
        assertTrue(Badge.GRANDMASTER in progression(emptyList(), Stats(won = 1000), emptyMap()).badges)
    }

    /** WCAG AA: 4.5 for text. Numbers must also stay readable on a selected cell. */
    @Test
    fun everyThemeIsReadable() {
        fun contrast(a: Color, b: Color): Float {
            val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (hi + 0.05f) / (lo + 0.05f)
        }
        for (p in Palette.entries) for (dark in listOf(true, false)) with(paletteColors(p, dark)) {
            val pairs = mapOf(
                "text" to (onSurface to surface), "background" to (onBackground to background),
                "entry" to (primary to surface), "button" to (onPrimary to primary),
                "secondary" to (onSurfaceVariant to surface), "menu" to (onSurfaceVariant to primaryContainer),
                "paused" to (onSurface to surfaceVariant), "segment" to (onSecondaryContainer to secondaryContainer),
            )
            for ((name, c) in pairs) assertTrue("$p dark=$dark $name ${contrast(c.first, c.second)}", contrast(c.first, c.second) >= 4.5f)
            val selected = primary.copy(alpha = 0.40f).compositeOver(surface)
            assertTrue("$p dark=$dark selected ${contrast(onSurface, selected)}", contrast(onSurface, selected) >= 4.5f)
        }
    }
}
