package com.sudoku.game

import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.Layout
import com.sudoku.game.game.LogicalSolver
import com.sudoku.game.game.SudokuGenerator
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorTest {

    @Test
    fun everyTierIsUniqueAndNeedsItsOwnTechniques() {
        for (d in Difficulty.entries) repeat(15) { seed ->
            val p = SudokuGenerator.generate(d, Random(seed))
            for (i in 0 until 81) {
                assertTrue(p.puzzle[i] == 0 || p.puzzle[i] == p.solution[i])
                for (j in 0 until i) if (Layout.STANDARD.isPeer(i, j)) assertTrue(p.solution[i] != p.solution[j])
            }
            assertEquals("$d $seed", 1, SudokuGenerator.countSolutions(p.puzzle.copyOf(), 2))
            assertEquals("$d $seed", d.level, LogicalSolver.STANDARD.grade(p.puzzle))
            if (d.level > 1) assertNull(LogicalSolver.STANDARD.grade(p.puzzle, d.level - 1))
        }
    }

    @Test
    fun sameSeedGivesSamePuzzle() {
        for (d in Difficulty.entries) {
            assertArrayEquals(SudokuGenerator.generate(d, Random(5)).puzzle, SudokuGenerator.generate(d, Random(5)).puzzle)
        }
    }

    @Test
    fun gradeRejectsAPuzzleWithSeveralSolutions() {
        assertNull(LogicalSolver.STANDARD.grade(IntArray(81)))
    }
}
