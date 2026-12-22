package com.sudoku.game

import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.LogicalSolver
import com.sudoku.game.game.Rival
import com.sudoku.game.game.ShareCode
import com.sudoku.game.game.StepFinder
import com.sudoku.game.game.VARIANTS
import com.sudoku.game.game.seededPuzzle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VariantsTest {

    @Test
    fun everyVariantFollowsItsRulesAndHasOneSolution() {
        for ((kind, levels) in VARIANTS) for (d in levels) repeat(6) { seed ->
            val name = "$kind $d $seed"
            val p = seededPuzzle(kind, d, seed.toLong())
            val l = p.layout
            for (h in l.houses) assertEquals(name, l.numbers.toSet(), h.cells.map { p.solution[it] }.toSet())
            // Solving by deduction alone proves that there is only one solution.
            assertNotNull(name, LogicalSolver(l).grade(p.puzzle))
            assertTrue(name, p.puzzle.count { it == 0 } > l.cellCount / 3)
            if (kind == GameMode.KILLER) {
                assertEquals(name, (0 until 81).toList(), l.cages.flatMap { it.cells }.sorted())
                for (c in l.cages) {
                    assertEquals(name, c.sum, c.cells.sumOf { p.solution[it] })
                    assertEquals(name, c.cells.size, c.cells.map { p.solution[it] }.toSet().size)
                }
            }
        }
    }

    @Test
    fun hintsWorkOnVariants() {
        for ((kind, levels) in VARIANTS) repeat(4) { seed ->
            val p = seededPuzzle(kind, levels.last(), 100L + seed)
            val values = p.puzzle.copyOf()
            val cand = p.layout.openCandidates(values)
            while (values.any { it == 0 }) {
                val step = StepFinder(p.layout, values, cand).next()
                assertNotNull("$kind $seed is stuck", step)
                step!!.removals.forEach { (i, n) ->
                    assertTrue("$kind $seed ${step.text}", p.solution[i] != n)
                    cand[i] = cand[i] and (1 shl n).inv()
                }
                step.place?.let { (i, n) ->
                    assertEquals("$kind $seed ${step.text}", p.solution[i], n)
                    values[i] = n
                    val open = p.layout.openCandidates(values)
                    for (j in cand.indices) cand[j] = cand[j] and open[j]
                }
            }
        }
    }

    @Test
    fun sharedCodesSurviveBeingTypedAndPasted() {
        val code = ShareCode(GameMode.KILLER, Difficulty.HARD, 4_000_000_123, Rival(true, 754, 2, 1))
        val text = code.encode()
        assertEquals(17, text.length)
        assertEquals(code, ShareCode.find("I solved this in 12:34, beat me!\n${text.lowercase()} :)"))
        assertEquals(code, ShareCode.find(text.replace("-", "")))
        for (i in text.indices) if (text[i] != '-') {
            val typo = if (text[i] == '7') '8' else '7'
            assertNull(ShareCode.find(text.replaceRange(i, i + 1, "$typo")))
        }
        val slow = ShareCode(GameMode.CLASSIC, Difficulty.EXTREME, 0, Rival(false, 999_999, 40, 3))
        assertEquals(Rival(false, 131_071, 15, 3), ShareCode.find(slow.encode())!!.result)
    }

    /** Codes already sent must keep opening the same puzzles. If this fails, raise [ShareCode.VERSION]. */
    @Test
    fun seededPuzzlesNeverChange() {
        for ((kind, d) in listOf(GameMode.CLASSIC to Difficulty.HARD, GameMode.MINI_6 to Difficulty.EASY, GameMode.DIAGONAL to Difficulty.HARD, GameMode.KILLER to Difficulty.HARD)) {
            val p = seededPuzzle(kind, d, 7)
            assertEquals("$kind", PINNED[kind], (p.puzzle.toList() + p.solution.toList() + p.layout.cages.map { it.hashCode() }).hashCode())
        }
    }

    private companion object {
        val PINNED = mapOf(GameMode.CLASSIC to 124368826, GameMode.MINI_6 to 1272953195, GameMode.DIAGONAL to 1264675205, GameMode.KILLER to -501450758)
    }
}
