package com.sudoku.game

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sudoku.game.game.Baseline
import com.sudoku.game.game.CloudState
import com.sudoku.game.game.Completion
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.HistoryDb
import com.sudoku.game.game.NO_DATE
import com.sudoku.game.game.Palette
import com.sudoku.game.game.Settings
import com.sudoku.game.game.Stats
import com.sudoku.game.game.Technique
import com.sudoku.game.game.Totals
import com.sudoku.game.game.baselineFrom
import com.sudoku.game.game.dailyScore
import com.sudoku.game.game.progression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CloudTest {

    private fun game(uid: String, at: Long, mode: GameMode = GameMode.CLASSIC, won: Boolean = true, seconds: Long = 300) =
        Completion(at, mode, Difficulty.EASY, won, seconds, 1, 1, 40, if (mode == GameMode.DAILY) at else NO_DATE, uid = uid, at = at)

    private val phone = CloudState(
        listOf(game("a", 1), game("b", 3)), mapOf("p" to Baseline(Stats(won = 5), mapOf(Difficulty.EASY to 5), mapOf(Difficulty.EASY to 200))),
        setOf(Palette.OCEAN), setOf(Technique.X_WING), 100, Settings(sound = false), 10,
    )
    private val tablet = CloudState(
        listOf(game("a", 1), game("c", 2, won = false)), mapOf("t" to Baseline(Stats(won = 2))), setOf(Palette.ROSE), emptySet(), 90, Settings(haptics = false), 20,
    )

    @Test
    fun mergingGivesTheSameResultInAnyOrderAndOnlyOnce() {
        val merged = phone.merge(tablet)
        assertEquals(merged, tablet.merge(phone))
        assertEquals(merged, merged.merge(phone).merge(tablet))
        assertEquals(listOf("a", "c", "b"), merged.history.map { it.uid })
        assertEquals(setOf(Palette.OCEAN, Palette.ROSE), merged.palettes)
        assertEquals("the newest settings win", Settings(haptics = false), merged.settings)
        val totals = Totals(merged.history, merged.baselines.values)
        assertEquals(listOf(9, 1, 1), listOf(totals.stats.won, totals.stats.lost, totals.stats.streak))
        assertEquals(7, totals.wins[Difficulty.EASY])
        assertEquals(200L, totals.bestTimes[Difficulty.EASY])
    }

    @Test
    fun savedDataReadsBackAndNewerFormatsAreRefused() {
        val merged = phone.merge(tablet)
        assertEquals(merged, CloudState.decode(merged.encode()))
        val newer = java.io.ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write("{\"format\":2}".toByteArray()) } }
        assertThrows(CloudState.TooNew::class.java) { CloudState.decode(newer.toByteArray()) }
    }

    @Test
    fun aChallengeWonOnTwoDevicesPaysOnce() {
        val one = listOf(game("a", 40, GameMode.DAILY))
        val both = one + game("b", 40, GameMode.DAILY).copy(at = 41)
        assertEquals(progression(one, Stats(), emptyMap()), progression(both, Stats(), emptyMap()))
    }

    @Test
    fun olderTotalsKeepTheirValue() {
        val history = listOf(game("a", 1, seconds = 250), game("b", 2))
        val old = Stats(won = 12, lost = 3, flawless = 4, totalSeconds = 9000, streak = 6, bestStreak = 8)
        val wins = mapOf(Difficulty.EASY to 9)
        val best = mapOf(Difficulty.EASY to 180L)
        val totals = Totals(history, listOf(baselineFrom(old, wins, best, history)))
        assertEquals(old, totals.stats)
        assertEquals(9, totals.wins[Difficulty.EASY])
        assertEquals(best, totals.bestTimes)
    }

    @Test
    fun aNewDeviceGetsEverythingAndSendsBackItsOwnGames() {
        val app: Application = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sudoku", Context.MODE_PRIVATE).edit().clear().commit()
        HistoryDb(app).use { it.add(game("local", 7)) }
        val vm = GameViewModel(app)
        vm.updateSettings { it.copy(dailyReminder = true, playGames = true) }
        val cloud = phone.merge(tablet)
        val merged = vm.mergeCloud(cloud)
        assertEquals(listOf("a", "c", "b", "local"), merged.history.map { it.uid })
        assertEquals("nothing left to send", merged, vm.mergeCloud(merged))
        for (s in listOf(vm.state.value, GameViewModel(app).state.value)) {
            assertEquals(4, s.history.size)
            assertEquals(10, s.stats.won)
            assertTrue(s.owns(Palette.ROSE) && Technique.X_WING in s.lessonsDone)
            assertEquals(Settings(haptics = false, dailyReminder = true, playGames = true), s.settings)
        }
    }

    @Test
    fun dailyScoreRewardsSpeedAndCleanPlay() {
        val fast = game("a", 1, GameMode.DAILY, seconds = 100).copy(mistakes = 0, hints = 0)
        assertEquals(500L + 500 * 380 / 480, dailyScore(fast))
        assertTrue(dailyScore(fast) > dailyScore(fast.copy(seconds = 200)))
        assertTrue(dailyScore(fast) > dailyScore(fast.copy(mistakes = 1)))
        assertEquals("slow but finished", 500L, dailyScore(fast.copy(seconds = 5000)))
        assertTrue(dailyScore(fast.copy(seconds = 5000, mistakes = 40)) > 0)
    }
}
