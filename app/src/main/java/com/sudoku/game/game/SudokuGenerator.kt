package com.sudoku.game.game

import kotlin.random.Random

enum class Difficulty(val label: String, val clues: Int) {
    EASY("Easy", 40),
    MEDIUM("Medium", 32),
    HARD("Hard", 27),
    EXPERT("Expert", 23),
}

class Puzzle(val puzzle: IntArray, val solution: IntArray)

/** Returns true when cells a and b share a row, column or 3x3 box. */
fun isPeer(a: Int, b: Int): Boolean {
    val ra = a / 9
    val ca = a % 9
    val rb = b / 9
    val cb = b % 9
    return ra == rb || ca == cb || (ra / 3 == rb / 3 && ca / 3 == cb / 3)
}

object SudokuGenerator {

    /**
     * Builds a random full grid, then removes cells one at a time, keeping a removal
     * only if the puzzle still has exactly one solution.
     */
    fun generate(difficulty: Difficulty, random: Random = Random.Default): Puzzle {
        val solution = IntArray(81)
        fillGrid(solution, random)
        val puzzle = solution.copyOf()
        var clues = 81
        for (idx in (0 until 81).shuffled(random)) {
            if (clues <= difficulty.clues) break
            val backup = puzzle[idx]
            puzzle[idx] = 0
            if (countSolutions(puzzle.copyOf(), 2) == 1) clues-- else puzzle[idx] = backup
        }
        return Puzzle(puzzle, solution)
    }

    private fun fillGrid(grid: IntArray, random: Random): Boolean {
        val idx = grid.indexOfFirst { it == 0 }
        if (idx == -1) return true
        for (n in (1..9).shuffled(random)) {
            if (candidates(grid, idx) and (1 shl n) != 0) {
                grid[idx] = n
                if (fillGrid(grid, random)) return true
                grid[idx] = 0
            }
        }
        return false
    }

    /** Counts solutions, stopping once [limit] is reached. Mutates then restores [grid]. */
    fun countSolutions(grid: IntArray, limit: Int): Int {
        var bestIdx = -1
        var bestMask = 0
        var bestCount = 10
        for (i in 0 until 81) {
            if (grid[i] != 0) continue
            val mask = candidates(grid, i)
            val count = Integer.bitCount(mask)
            if (count == 0) return 0
            if (count < bestCount) {
                bestCount = count
                bestIdx = i
                bestMask = mask
                if (count == 1) break
            }
        }
        if (bestIdx == -1) return 1

        var total = 0
        var mask = bestMask
        while (mask != 0) {
            val bit = Integer.lowestOneBit(mask)
            mask = mask xor bit
            grid[bestIdx] = Integer.numberOfTrailingZeros(bit)
            total += countSolutions(grid, limit - total)
            if (total >= limit) break
        }
        grid[bestIdx] = 0
        return total
    }

    /** Bitmask of digits (bits 1..9) that can legally go in [idx]. */
    private fun candidates(grid: IntArray, idx: Int): Int {
        val r = idx / 9
        val c = idx % 9
        var used = 0
        for (i in 0 until 9) {
            used = used or (1 shl grid[r * 9 + i]) or (1 shl grid[i * 9 + c])
        }
        val br = r / 3 * 3
        val bc = c / 3 * 3
        for (dr in 0..2) for (dc in 0..2) {
            used = used or (1 shl grid[(br + dr) * 9 + bc + dc])
        }
        return 0x3FE and used.inv()
    }
}
