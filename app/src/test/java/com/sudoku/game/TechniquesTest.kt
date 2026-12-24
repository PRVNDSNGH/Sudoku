package com.sudoku.game

import com.sudoku.game.game.Layout
import com.sudoku.game.game.Cell
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.StepFinder
import com.sudoku.game.game.SudokuGenerator
import com.sudoku.game.game.Technique
import com.sudoku.game.game.findHint
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechniquesTest {

    /** Follows hints from start to finish. Every step must agree with the real solution. */
    @Test
    fun explainedStepsSolveEveryTierWithoutAWrongDeduction() {
        val used = HashSet<Technique>()
        for (d in Difficulty.entries) repeat(25) { seed ->
            val p = SudokuGenerator.generate(d, Random(9000 + seed))
            val values = p.puzzle.copyOf()
            val cand = Layout.STANDARD.openCandidates(values)
            while (values.any { it == 0 }) {
                val step = StepFinder(Layout.STANDARD, values, cand).next()
                assertNotNull("$d $seed is stuck", step)
                used += step!!.technique
                assertTrue(step.answers.isNotEmpty())
                step.removals.forEach { (i, n) ->
                    assertTrue("$d $seed ${step.text}", p.solution[i] != n)
                    assertTrue(cand[i] and (1 shl n) != 0)
                    cand[i] = cand[i] and (1 shl n).inv()
                }
                step.place?.let { (i, n) ->
                    assertEquals("$d $seed ${step.text}", p.solution[i], n)
                    values[i] = n
                    cand[i] = 0
                    val open = Layout.STANDARD.openCandidates(values)
                    for (j in 0 until 81) cand[j] = cand[j] and open[j]
                }
            }
        }
        println("techniques seen: $used")
        assertTrue(used.size >= 12)
    }

    @Test
    fun placingHintsSayWhyTheNumberFits() {
        val p = SudokuGenerator.generate(Difficulty.EASY, Random(3))
        val cells = p.puzzle.map { Cell(it, it != 0) }
        val hint = findHint(Layout.STANDARD, cells, p.solution.toList(), -1)!!
        val place = hint.step!!.place!!
        assertEquals(p.solution[place.first], place.second)
        assertTrue(hint.text, hint.text.contains("already") || hint.text.contains("sees"))
    }

    @Test
    fun aWrongNumberComesFirst() {
        val p = SudokuGenerator.generate(Difficulty.EASY, Random(1))
        val cells = p.puzzle.map { Cell(it, it != 0) }.toMutableList()
        val i = cells.indexOfFirst { it.value == 0 }
        cells[i] = Cell(p.solution[i] % 9 + 1)
        assertEquals(i, findHint(Layout.STANDARD, cells, p.solution.toList(), -1)!!.wrong)
    }

    @Test
    fun badNotesDoNotMisleadTheHint() {
        val p = SudokuGenerator.generate(Difficulty.HARD, Random(2))
        val cells = p.puzzle.mapIndexed { i, v -> Cell(v, v != 0, if (v == 0) 1 shl (p.solution[i] % 9 + 1) else 0) }
        findHint(Layout.STANDARD, cells, p.solution.toList(), -1)!!.step!!.let { s ->
            s.place?.let { (i, n) -> assertEquals(p.solution[i], n) }
            s.removals.forEach { (i, n) -> assertTrue(p.solution[i] != n) }
        }
    }
}
