package com.sudoku.game

import com.sudoku.game.ui.loadExercises
import com.sudoku.game.ui.LESSONS
import com.sudoku.game.game.SudokuGenerator
import com.sudoku.game.game.Rival
import com.sudoku.game.game.ShareCode
import com.sudoku.game.game.VARIANTS
import com.sudoku.game.game.applyStep
import com.sudoku.game.game.findHint
import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.GameStatus
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.Layout
import com.sudoku.game.game.LogicalSolver
import com.sudoku.game.game.Palette
import com.sudoku.game.game.completedDailies
import com.sudoku.game.game.SurvivalRun
import com.sudoku.game.game.bestSurvivalRound
import com.sudoku.game.game.journeyCleared
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class GameViewModelTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private var today = 30_000L
    private val vm = newApp()
    private val s: GameUiState get() = vm.state.value

    /** A new view model reads everything back from storage, like a restarted app. */
    private fun newApp() = GameViewModel(app).also { it.clock = { today }; it.refreshToday() }

    private fun GameViewModel.awaitGame() {
        val end = System.currentTimeMillis() + 20_000
        while (state.value.loading && System.currentTimeMillis() < end) {
            Thread.sleep(5)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertFalse(state.value.loading)
    }

    private fun play(mode: GameMode, d: Difficulty = Difficulty.EASY) {
        vm.newGame(mode, d)
        vm.awaitGame()
    }

    private fun daily() {
        vm.playDaily()
        vm.awaitGame()
    }

    private fun blanks() = s.cells.indices.filter { s.cells[it].value != s.solution[it] }
    private fun enter(i: Int, n: Int) { vm.select(i); vm.input(n) }
    private fun right(i: Int) = enter(i, s.solution[i])
    private fun wrong(i: Int) = enter(i, s.solution[i] % 9 + 1)
    private fun solve() = blanks().forEach(::right)
    private fun seconds(n: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(n))

    @Test
    fun undoAndRedoHaveNoLimitAndSurviveRestart() {
        play(GameMode.CLASSIC)
        val start = s.cells
        val cell = blanks().first()
        vm.select(cell)
        vm.toggleNotes()
        repeat(251) { vm.input(it % 9 + 1) }
        vm.toggleNotes()
        right(cell)
        val end = s.cells
        repeat(100) { vm.undo() }
        val middle = s.cells

        val again = newApp()
        again.continueGame(GameMode.CLASSIC)
        assertEquals(middle, again.state.value.cells)
        repeat(100) { again.redo() }
        assertEquals(end, again.state.value.cells)
        assertFalse(again.state.value.canRedo)
        repeat(252) { again.undo() }
        assertEquals(start, again.state.value.cells)
        assertFalse(again.state.value.canUndo)
    }

    @Test
    fun aNewMoveClearsRedo() {
        play(GameMode.CLASSIC)
        val (a, b) = blanks()
        right(a)
        vm.undo()
        assertTrue(s.canRedo)
        right(b)
        assertFalse(s.canRedo)
    }

    @Test
    fun automaticNotesMatchTheRulesAndUndoInOneStep() {
        play(GameMode.CLASSIC)
        val before = s.cells
        vm.autoNotes()
        val values = IntArray(81) { s.cells[it].value }
        for (i in blanks()) {
            assertEquals(LogicalSolver.STANDARD.candidates(values, i), s.cells[i].notes)
            assertTrue(s.cells[i].notes and (1 shl s.solution[i]) != 0)
        }
        vm.undo()
        assertEquals(before, s.cells)
    }

    @Test
    fun restartKeepsTheWholeSession() {
        play(GameMode.CLASSIC)
        wrong(blanks().first())
        vm.hint()
        vm.applyHint()
        vm.autoNotes()
        vm.toggleNotes()
        seconds(5)
        vm.onAppBackground()
        val saved = s

        val again = newApp()
        assertEquals(Difficulty.EASY, again.state.value.saves[GameMode.CLASSIC]?.difficulty)
        again.continueGame(GameMode.CLASSIC)
        val r = again.state.value
        assertEquals(saved.cells, r.cells)
        assertEquals(5L, r.elapsed)
        assertEquals(saved.selected, r.selected)
        assertEquals(listOf(1, 2, true), listOf(r.mistakes, r.hintsLeft, r.notesMode))
        assertEquals(saved.settings, r.settings)
    }

    @Test
    fun aGameSavedByVersion110StillOpens() {
        val solution = "534678912672195348198342567859761423426853791713924856961537284287419635345286179"
        val values = "0" + solution.drop(1)
        app.getSharedPreferences("sudoku", Context.MODE_PRIVATE).edit()
            .putBoolean("has_game", true).putString("difficulty", "EXPERT")
            .putString("values", values).putString("givens", values.map { if (it == '0') '0' else '1' }.joinToString(""))
            .putString("notes", List(81) { 0 }.joinToString(",")).putString("solution", solution)
            .putInt("mistakes", 2).putInt("hints", 1).putLong("elapsed", 90)
            .remove("baselines").putInt("wins_EASY", 3).putInt("st_won", 7).putLong("best_EASY", 200)
            .commit()
        val old = newApp()
        assertEquals(7, old.state.value.stats.won)
        old.continueGame(GameMode.CLASSIC)
        assertEquals(Difficulty.EXPERT, old.state.value.difficulty)
        old.select(0)
        old.input(5)
        assertEquals(GameStatus.WON, old.state.value.status)
        assertEquals(8, old.state.value.stats.won)
        assertEquals(200L, old.state.value.bestTimes[Difficulty.EASY])
        assertEquals(90L, old.state.value.bestTimes[Difficulty.EXPERT])
    }

    @Test
    fun zenHasNoTimerNoLimitAndNoRecords() {
        play(GameMode.ZEN)
        val cell = blanks().first()
        repeat(5) { wrong(cell); vm.erase() }
        seconds(10)
        assertEquals(GameStatus.PLAYING, s.status)
        assertEquals(0L, s.elapsed)
        solve()
        assertEquals(GameStatus.WON, s.status)
        assertEquals(0, s.stats.won)
        assertTrue(s.bestTimes.isEmpty())
        assertEquals(0, s.wins[Difficulty.EASY])
        assertEquals("a Zen puzzle still counts as a day played", 1, s.dayStreak.current)
    }

    @Test
    fun eachModeKeepsItsOwnGame() {
        play(GameMode.CLASSIC)
        right(blanks().first())
        val classic = s.cells
        vm.backToMenu()
        daily()
        vm.backToMenu()
        play(GameMode.ZEN)
        vm.backToMenu()
        assertEquals(setOf(GameMode.CLASSIC, GameMode.DAILY, GameMode.ZEN), s.saves.keys)
        vm.continueGame(GameMode.CLASSIC)
        assertEquals(classic, s.cells)
    }

    @Test
    fun dailyIsTheSameAllDayAndCompletesOnce() {
        daily()
        val puzzle = s.cells
        repeat(3) { wrong(blanks().first()); vm.erase() }
        assertEquals(GameStatus.LOST, s.status)
        vm.playAgain()
        vm.awaitGame()
        assertEquals(puzzle, s.cells)
        solve()
        assertEquals(setOf(today), completedDailies(s.history))
        assertEquals(listOf(1, 1), listOf(s.stats.won, s.stats.lost))
        vm.finishDaily()
        assertTrue(s.showCalendar)
        daily()
        assertFalse("already completed", s.inGame)

        assertEquals(setOf(today), completedDailies(newApp().state.value.history))
        today++
        daily()
        assertTrue(s.inGame)
        assertTrue(puzzle != s.cells)
    }

    @Test
    fun yesterdaysUnfinishedDailyIsReplaced() {
        daily()
        vm.backToMenu()
        today++
        daily()
        assertEquals(today, s.dailyDate)
    }

    @Test
    fun completionRecordsWhatHappened() {
        play(GameMode.CLASSIC)
        val empty = blanks().size
        vm.hint()
        vm.applyHint()
        wrong(blanks().first())
        seconds(3)
        solve()
        val c = s.history.single()
        assertEquals(listOf(1, 1, empty - 1), listOf(c.mistakes, c.hints, c.correct))
        assertEquals(3L, c.seconds)
        assertTrue(s.newRecord)
        assertNull("finished games are not resumable", s.saves[GameMode.CLASSIC])
        assertEquals(s.history, newApp().state.value.history)
    }

    @Test
    fun threeWinsUnlockTheNextLevel() {
        repeat(3) {
            assertNull(s.justUnlocked)
            play(GameMode.CLASSIC)
            solve()
        }
        assertEquals(Difficulty.MEDIUM, s.justUnlocked)
        vm.newGame(GameMode.CLASSIC, Difficulty.HARD)
        assertFalse("still locked", s.loading)
    }

    @Test
    fun leavingWhileLoadingStaysOnTheMenu() {
        val queued = java.util.ArrayDeque<Runnable>()
        vm.generationDispatcher = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
                queued.addLast(block)
            }
        }
        vm.newGame(GameMode.CLASSIC, Difficulty.EASY)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(s.loading)
        assertFalse(queued.isEmpty())
        vm.backToMenu()
        while (queued.isNotEmpty()) queued.removeFirst().run()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(s.inGame || s.loading)
        assertTrue(s.saves.isEmpty())
    }

    @Test
    fun aWinPaysOnceAndSurvivesRestart() {
        play(GameMode.CLASSIC)
        solve()
        val earned = s.progression
        assertTrue(s.reward!!.xp >= 88)
        assertEquals(earned.xp, s.reward!!.xp)
        assertEquals("first win badge", 1, s.reward!!.badges.size)
        assertEquals(earned, newApp().state.value.progression)
        vm.backToMenu()
        assertEquals(earned, s.progression)
    }

    @Test
    fun aRecordNeedsAnEarlierTimeToBeat() {
        play(GameMode.CLASSIC)
        seconds(20)
        solve()
        assertTrue(s.newRecord)
        assertEquals(0L, s.recordGain)
        play(GameMode.CLASSIC)
        seconds(5)
        solve()
        assertEquals(15L, s.recordGain)
        play(GameMode.CLASSIC)
        seconds(9)
        solve()
        assertFalse(s.newRecord)
        assertEquals(0L, s.recordGain)
    }

    @Test
    fun themesAreBoughtOnceWithCoins() {
        vm.choosePalette(Palette.OCEAN)
        assertEquals("too expensive", Palette.CLASSIC, s.settings.palette)
        vm.choosePalette(Palette.PAPER)
        assertEquals("free", Palette.PAPER, s.settings.palette)
        while (s.coins < Palette.OCEAN.cost) {
            play(GameMode.CLASSIC, Difficulty.EASY)
            solve()
        }
        val before = s.coins
        vm.choosePalette(Palette.OCEAN)
        vm.choosePalette(Palette.CLASSIC)
        vm.choosePalette(Palette.OCEAN)
        assertEquals(before - Palette.OCEAN.cost, s.coins)
        val again = newApp().state.value
        assertEquals(s.coins, again.coins)
        assertEquals(Palette.OCEAN, again.settings.palette)
    }

    @Test
    fun timeAttackEndsWhenTheClockDoes() {
        play(GameMode.TIME_ATTACK, Difficulty.BEGINNER)
        seconds(299)
        assertEquals(1L, s.timeLeft)
        assertEquals(GameStatus.PLAYING, s.status)
        seconds(5)
        assertEquals(GameStatus.LOST, s.status)
        assertEquals(300L, s.history.single().seconds)
        assertTrue(newApp().state.value.saves.isEmpty())
        play(GameMode.TIME_ATTACK, Difficulty.BEGINNER)
        solve()
        assertEquals(GameStatus.WON, s.status)
        assertTrue("classic records are separate", s.bestTimes.isEmpty())
    }

    @Test
    fun survivalCarriesLivesAndHintsAcrossRoundsAndRestarts() {
        vm.playSurvival()
        vm.awaitGame()
        wrong(blanks().first())
        vm.hint()
        vm.applyHint()
        solve()
        assertEquals(GameStatus.WON, s.status)
        val again = newApp()
        assertEquals(SurvivalRun(2, 2, 2), again.state.value.survivalRun)

        vm.playAgain()
        vm.awaitGame()
        assertEquals(listOf(2, 2, 2), listOf(s.stage, s.lives, s.hintsLeft))
        wrong(blanks().first())
        vm.backToMenu()
        vm.playSurvival()
        assertEquals(1, s.lives)
        wrong(blanks().last())
        assertEquals(GameStatus.LOST, s.status)
        assertEquals(1, bestSurvivalRound(s.history))
        assertEquals("hints of round 2 only", 0, s.history.last().hints)
        vm.playAgain()
        vm.awaitGame()
        assertEquals(listOf(1, 3, 3), listOf(s.stage, s.lives, s.hintsLeft))
    }

    @Test
    fun journeyMovesOnOnlyAfterAWin() {
        vm.playJourney()
        vm.awaitGame()
        val first = s.cells
        repeat(3) { wrong(blanks().first()); vm.erase() }
        assertEquals(GameStatus.LOST, s.status)
        vm.playAgain()
        vm.awaitGame()
        assertEquals(1, s.stage)
        assertEquals(first, s.cells)
        solve()
        vm.playAgain()
        vm.awaitGame()
        assertEquals(2, s.stage)
        assertEquals(1, journeyCleared(newApp().state.value.history))
    }

    @Test
    fun hintExplainsFirstAndIsPaidForOnce() {
        play(GameMode.CLASSIC)
        val before = s.cells
        vm.hint()
        val hint = s.hint!!
        assertEquals(before, s.cells)
        assertTrue(hint.text.isNotEmpty())
        vm.closeHint()
        vm.hint()
        assertEquals("the same hint again is free", 2, s.hintsLeft)
        vm.applyHint()
        assertNull(s.hint)
        val (cell, number) = hint.step!!.place!!
        assertEquals(listOf(number, s.solution[cell]), listOf(s.cells[cell].value, number))
        wrong(blanks().first())
        vm.hint()
        assertEquals(blanks().first(), s.hint!!.wrong)
        vm.applyHint()
        assertEquals(0, s.cells[blanks().first()].value)
    }

    @Test
    fun hintsAloneSolveAHardVariant() {
        vm.playVariant(GameMode.DIAGONAL, Difficulty.HARD)
        vm.awaitGame()
        val p = s
        var cells = s.cells
        var steps = 0
        while (cells.any { it.value == 0 }) {
            val hint = findHint(p.layout, cells, p.solution, -1)!!
            assertTrue(hint.title, hint.title != "Answer")
            val after = applyStep(p.layout, cells, p.solution, hint.step!!)
            assertTrue("a hint always changes the board", after != cells)
            cells = after
            assertTrue(++steps < 400)
        }
        assertEquals(p.solution, cells.map { it.value })
    }

    @Test
    fun variantsSaveRestoreAndFinish() {
        for ((kind, levels) in VARIANTS) {
            vm.playVariant(kind, levels.first())
            vm.awaitGame()
            right(blanks().first())
            val saved = s
            val again = newApp()
            again.continueGame(kind)
            assertEquals(saved.cells, again.state.value.cells)
            assertEquals(saved.layout.cages, again.state.value.layout.cages)
            assertEquals(saved.seed, again.state.value.seed)
            solve()
            assertEquals(GameStatus.WON, s.status)
            assertEquals("variants do not unlock levels", emptyMap<Difficulty, Long>(), s.bestTimes)
            vm.backToMenu()
        }
        assertEquals(VARIANTS.keys.toList(), newApp().state.value.history.map { it.kind })
    }

    @Test
    fun aFinishedGameCanBeReplayedAndItsMistakesExplained() {
        play(GameMode.CLASSIC)
        val start = s.cells
        val cell = blanks().first()
        wrong(cell)
        vm.undo()
        vm.redo()
        vm.onAppBackground()
        vm.resume()
        vm.backToMenu()
        vm.continueGame(GameMode.CLASSIC)
        solve()
        val end = s.cells
        val again = newApp()
        again.openReview(again.reviewable().single())
        val review = again.state.value.review!!
        assertEquals(start, review.log.boards.first())
        assertEquals(end, review.log.boards.last())
        val note = review.mistakes.single()
        assertEquals(listOf(1, cell, s.solution[cell]), listOf(note.move, note.cell, note.right))
        assertTrue(note.text, note.clash || note.technique != null)
    }

    @Test
    fun aSharedPuzzleIsTheSameAndPaysOnce() {
        play(GameMode.CLASSIC, Difficulty.BEGINNER)
        val puzzle = s.cells
        val code = ShareCode(s.kind, s.difficulty, s.seed, Rival(true, 90, 0, 0))
        solve()
        val xp = s.progression.xp
        vm.playShared(ShareCode.find(code.encode())!!)
        vm.awaitGame()
        assertEquals(puzzle, s.cells)
        assertEquals(90L, s.rival?.seconds)
        vm.backToMenu()
        vm.continueGame(GameMode.CHALLENGE)
        assertEquals(90L, s.rival?.seconds)
        solve()
        assertEquals(GameStatus.WON, s.status)
        assertEquals("the player's own puzzle earns nothing the second time", xp, s.progression.xp)
        vm.playAgain()
        vm.awaitGame()
        assertEquals(puzzle, s.cells)
    }

    @Test
    fun everyLessonHasAnExampleAndPractice() {
        val lessons = loadExercises(app.resources.openRawResource(R.raw.lessons).bufferedReader().readText())
        assertEquals(LESSONS, lessons.keys.toList())
        for ((technique, exercises) in lessons) {
            assertTrue("$technique", exercises.size >= 3)
            for (e in exercises) {
                val solution = IntArray(81) { e.cells[it].value }
                assertEquals("$technique", 1, SudokuGenerator.countSolutions(solution.copyOf(), 2))
                assertTrue("$technique", e.steps.isNotEmpty())
            }
        }
        vm.openLesson(LESSONS.first())
        vm.lessonDone(LESSONS.first())
        assertEquals(setOf(LESSONS.first()), newApp().state.value.lessonsDone)
    }
}
