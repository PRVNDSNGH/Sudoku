package com.sudoku.game.game

import java.util.Random
import kotlin.random.asKotlinRandom

/** The modes with their own board or rules, and the levels each one offers. They need no unlocking. */
val VARIANTS: Map<GameMode, List<Difficulty>> = mapOf(
    GameMode.MINI_4 to listOf(Difficulty.BEGINNER),
    GameMode.MINI_6 to listOf(Difficulty.EASY, Difficulty.MEDIUM),
    GameMode.DIAGONAL to listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD),
    GameMode.KILLER to listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD),
)

/** The rules a mode plays by: a variant's own, otherwise the ordinary ones. */
val GameMode.board: GameMode get() = if (this in VARIANTS) this else GameMode.CLASSIC

/**
 * The puzzle for a [seed]. The same seed gives the same puzzle on every device, which is what makes
 * a shared code work. A change to any generator needs a new [ShareCode.VERSION].
 */
fun seededPuzzle(kind: GameMode, difficulty: Difficulty, seed: Long): Puzzle {
    val random = Random(seed)
    return if (kind in VARIANTS) VariantGenerator.generate(kind, difficulty, random)
    else SudokuGenerator.generate(difficulty, random.asKotlinRandom())
}

/** Makes Mini, Diagonal and Killer puzzles. Every one can be solved without guessing, so it has one solution. */
object VariantGenerator {

    fun generate(kind: GameMode, difficulty: Difficulty, random: Random): Puzzle {
        val plain = Layout.of(kind)
        val solution = IntArray(plain.cellCount)
        check(fill(plain, solution, random))
        val layout = if (kind == GameMode.KILLER) Layout.of(kind, cages(solution, random)) else plain
        val level = if (difficulty >= Difficulty.HARD) LogicalSolver.PAIRS else LogicalSolver.SINGLES
        return Puzzle(dig(layout, solution, clues(kind, difficulty), level, random), solution, layout)
    }

    /** How many numbers to leave on the board, if the solver can do with that few. */
    private fun clues(kind: GameMode, difficulty: Difficulty) = when (kind) {
        GameMode.MINI_4 -> 5
        GameMode.MINI_6 -> if (difficulty == Difficulty.EASY) 16 else 10
        GameMode.DIAGONAL -> when (difficulty) {
            Difficulty.EASY -> 36
            Difficulty.MEDIUM -> 28
            else -> 22
        }
        else -> when (difficulty) {
            Difficulty.EASY -> 27
            Difficulty.MEDIUM -> 14
            else -> 0
        }
    }

    /** Fills the board at random, always taking the cell with the fewest options next. */
    private fun fill(layout: Layout, grid: IntArray, random: Random): Boolean {
        val open = grid.indices.filter { grid[it] == 0 }
        if (open.isEmpty()) return true
        val options = open.associateWith { layout.candidates(grid, it) }
        val fewest = options.values.minOf { Integer.bitCount(it) }
        if (fewest == 0) return false
        val cell = open.filter { Integer.bitCount(options.getValue(it)) == fewest }.let { it[random.nextInt(it.size)] }
        for (n in layout.numbers.toMutableList().apply { shuffle(random) }) {
            if (options.getValue(cell) and (1 shl n) == 0) continue
            grid[cell] = n
            if (fill(layout, grid, random)) return true
        }
        grid[cell] = 0
        return false
    }

    /** Splits the board into cages of 2 to 5 connected cells with different numbers. A cell that fits nowhere stays alone. */
    private fun cages(solution: IntArray, random: Random): List<Cage> {
        val owner = arrayOfNulls<MutableList<Int>>(81)
        fun neighbours(i: Int) = listOfNotNull((i - 9).takeIf { i >= 9 }, (i + 9).takeIf { i < 72 }, (i - 1).takeIf { i % 9 > 0 }, (i + 1).takeIf { i % 9 < 8 })
        fun fits(i: Int, cage: List<Int>) = cage.none { solution[it] == solution[i] }
        val cages = ArrayList<MutableList<Int>>()
        for (start in (0 until 81).toMutableList().apply { shuffle(random) }) {
            if (owner[start] != null) continue
            val cage = mutableListOf(start)
            owner[start] = cage
            val target = 2 + random.nextInt(3)
            while (cage.size < target) {
                val next = cage.flatMap(::neighbours).distinct().filter { owner[it] == null && fits(it, cage) }
                if (next.isEmpty()) break
                val i = next[random.nextInt(next.size)]
                cage += i
                owner[i] = cage
            }
            if (cage.size == 1) {
                val host = neighbours(start).mapNotNull { owner[it] }.filter { it.size < 5 && fits(start, it) }.minByOrNull { it.size }
                if (host != null) {
                    host += start
                    owner[start] = host
                    continue
                }
            }
            cages += cage
        }
        return cages.map { c -> Cage(c.sorted(), c.sumOf { solution[it] }) }.sortedBy { it.cells.first() }
    }

    /** Empties cells one at a time, keeping each change only if the puzzle can still be solved. */
    private fun dig(layout: Layout, solution: IntArray, target: Int, level: Int, random: Random): IntArray {
        val solver = LogicalSolver(layout)
        val puzzle = solution.copyOf()
        var left = puzzle.size
        for (i in puzzle.indices.toMutableList().apply { shuffle(random) }) {
            if (left <= target) break
            puzzle[i] = 0
            if (solver.isImmediate(puzzle, i, solution[i], level) || solver.grade(puzzle, level) != null) left-- else puzzle[i] = solution[i]
        }
        return puzzle
    }
}
