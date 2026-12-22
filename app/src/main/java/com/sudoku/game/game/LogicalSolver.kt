package com.sudoku.game.game

/**
 * Solves a board the way a person does, using named techniques and never guessing.
 * The hardest technique a puzzle needs decides its difficulty.
 */
class LogicalSolver(private val layout: Layout) {

    companion object {
        /** Last free cell of a unit, or the only place for a digit in a box. */
        const val BOX_SINGLES = 1

        /** Any naked or hidden single. */
        const val SINGLES = 2

        /** Locked candidates, naked pairs and hidden pairs. */
        const val PAIRS = 3

        /** Naked and hidden triples, naked quads, X-wings and XY-wings. */
        const val TRIPLES = 4

        /** XYZ-wings, swordfish and single-digit colour chains. */
        const val CHAINS = 5

        /** Solver for the ordinary 9x9 board. */
        val STANDARD = LogicalSolver(Layout.STANDARD)
    }

    private val size = layout.size
    private val cellCount = layout.cellCount
    private val all = layout.allNumbers

    private val rows = layout.rows.map { it.cells }
    private val cols = layout.cols.map { it.cells }
    private val boxes = layout.boxes.map { it.cells }
    private val lines = layout.lines.map { it.cells }
    private val units = layout.houses.map { it.cells }

    /** Box, row and column of each cell, in that order. */
    private val unitsOf = List(cellCount) { i -> listOf(boxes[layout.box(i)], rows[layout.row(i)], cols[layout.col(i)]) }

    /** Every box and line that cross, as (cells in both, rest of the box, rest of the line). */
    private val crossings = boxes.flatMap { box ->
        lines.filter { line -> box.any { it in line } }.map { line ->
            Triple(
                box.filter { it in line }.toIntArray(),
                box.filter { it !in line }.toIntArray(),
                line.filter { it !in box }.toIntArray(),
            )
        }
    }
    private val peers = layout.peers

    /** Bitmasks of positions within a unit, grouped by how many positions they hold. */
    private val combos = Array(5) { k -> (0 until (1 shl size)).filter { Integer.bitCount(it) == k }.toIntArray() }

    /**
     * Hardest technique level needed to solve [puzzle], or null when it cannot be solved with
     * techniques up to [maxLevel]. A non-null result also proves that the solution is unique.
     */
    fun grade(puzzle: IntArray, maxLevel: Int = CHAINS): Int? {
        val board = Board(puzzle)
        var hardest = BOX_SINGLES
        while (board.empty > 0) {
            val level = (BOX_SINGLES..maxLevel).firstOrNull { board.step(it) } ?: return null
            if (level > hardest) hardest = level
        }
        return hardest
    }

    /**
     * True when the empty cell [index] can be filled straight away with [digit] by a technique up
     * to [maxLevel]. Emptying such a cell leaves a puzzle exactly as solvable as it was.
     */
    fun isImmediate(values: IntArray, index: Int, digit: Int, maxLevel: Int): Boolean {
        if (maxLevel >= SINGLES && Integer.bitCount(candidates(values, index)) == 1) return true
        val bit = 1 shl digit
        return unitsOf[index].withIndex().any { (kind, unit) ->
            (kind == 0 || maxLevel >= SINGLES) &&
                unit.none { it != index && values[it] == 0 && candidates(values, it) and bit != 0 }
        }
    }

    /** Digits (bits from 1) that fit in the empty cell [index] given the values on the board. */
    fun candidates(values: IntArray, index: Int): Int = layout.candidates(values, index)

    private inner class Board(puzzle: IntArray) {
        val values = puzzle.copyOf()
        val cand = IntArray(cellCount) { if (values[it] == 0) candidates(values, it) else 0 }
        var empty = values.count { it == 0 }

        /** Applies every deduction found by one technique level. False when there was none. */
        fun step(level: Int): Boolean = when (level) {
            BOX_SINGLES -> lastCell() || hiddenSingles(boxes)
            SINGLES -> nakedSingles() || hiddenSingles(lines) || cageSums()
            PAIRS -> lockedCandidates() || nakedSubsets(2) || hiddenSubsets(2)
            TRIPLES -> nakedSubsets(3) || hiddenSubsets(3) || fish(2) || wings(2) || nakedSubsets(4)
            CHAINS -> wings(3) || fish(3) || colouring()
            else -> false
        }

        private fun place(i: Int, digit: Int) {
            values[i] = digit
            cand[i] = 0
            empty--
            for (p in peers[i]) cand[p] = cand[p] and (1 shl digit).inv()
        }

        private fun remove(i: Int, mask: Int): Boolean {
            if (cand[i] and mask == 0) return false
            cand[i] = cand[i] and mask.inv()
            return true
        }

        private fun lastCell(): Boolean {
            for (u in units) {
                val i = u.singleOrNull { values[it] == 0 } ?: continue
                if (Integer.bitCount(cand[i]) != 1) continue
                place(i, Integer.numberOfTrailingZeros(cand[i]))
                return true
            }
            return false
        }

        private fun nakedSingles(): Boolean {
            for (i in 0 until cellCount) if (Integer.bitCount(cand[i]) == 1) {
                place(i, Integer.numberOfTrailingZeros(cand[i]))
                return true
            }
            return false
        }

        private fun hiddenSingles(houses: List<IntArray>): Boolean {
            var found = false
            for (u in houses) for (d in 1..size) {
                val pos = positions(u, d)
                if (Integer.bitCount(pos) == 1) {
                    place(u[Integer.numberOfTrailingZeros(pos)], d)
                    found = true
                }
            }
            return found
        }

        /** Drops candidates that no way to make a cage's sum can use. */
        private fun cageSums(): Boolean {
            var found = false
            for (g in layout.sumGroups) {
                val options = layout.sumOptions(g, values, cand)
                g.cells.forEachIndexed { k, i -> found = remove(i, options[k].inv() and all) || found }
            }
            return found
        }

        /** Positions (as bits) in [unit] where [digit] is still possible. */
        private fun positions(unit: IntArray, digit: Int): Int {
            var mask = 0
            for (k in 0 until size) if (cand[unit[k]] and (1 shl digit) != 0) mask = mask or (1 shl k)
            return mask
        }

        /** When a digit's places in one unit all lie in a second unit, clear it from the rest of the second. */
        private fun lockedCandidates(): Boolean {
            var found = false
            for ((shared, box, line) in crossings) {
                val both = union(shared)
                val onlyLine = both and union(box).inv()
                val onlyBox = both and union(line).inv()
                if (onlyLine != 0) for (i in line) found = remove(i, onlyLine) || found
                if (onlyBox != 0) for (i in box) found = remove(i, onlyBox) || found
            }
            return found
        }

        private fun union(cells: IntArray): Int {
            var mask = 0
            for (i in cells) mask = mask or cand[i]
            return mask
        }

        /** k cells of a unit that share only k digits: no other cell of the unit can hold them. */
        private fun nakedSubsets(k: Int): Boolean {
            var found = false
            for (u in units) for (combo in combos[k]) {
                var union = 0
                var valid = true
                for (p in 0 until size) if (combo and (1 shl p) != 0) {
                    if (cand[u[p]] == 0) { valid = false; break }
                    union = union or cand[u[p]]
                }
                if (!valid || Integer.bitCount(union) != k) continue
                for (p in 0 until size) if (combo and (1 shl p) == 0) found = remove(u[p], union) || found
            }
            return found
        }

        /** k digits that fit in only k cells of a unit: those cells can hold nothing else. */
        private fun hiddenSubsets(k: Int): Boolean {
            var found = false
            val pos = IntArray(size)
            for (u in units) {
                for (d in 1..size) pos[d - 1] = positions(u, d)
                for (combo in combos[k]) {
                    var cells = 0
                    var valid = true
                    for (d in 0 until size) if (combo and (1 shl d) != 0) {
                        if (pos[d] == 0) { valid = false; break }
                        cells = cells or pos[d]
                    }
                    if (!valid || Integer.bitCount(cells) != k) continue
                    val others = all and (combo shl 1).inv()
                    for (p in 0 until size) if (cells and (1 shl p) != 0) found = remove(u[p], others) || found
                    if (found) return true // positions are stale now
                }
            }
            return found
        }

        /** X-wing (k = 2) and swordfish (k = 3), by rows and by columns. */
        private fun fish(k: Int): Boolean {
            var found = false
            for ((base, cover) in listOf(rows to cols, cols to rows)) for (d in 1..size) {
                val pos = IntArray(size) { positions(base[it], d) }
                for (combo in combos[k]) {
                    var union = 0
                    var valid = true
                    for (line in 0 until size) if (combo and (1 shl line) != 0) {
                        if (pos[line] == 0) { valid = false; break }
                        union = union or pos[line]
                    }
                    if (!valid || Integer.bitCount(union) != k) continue
                    for (c in 0 until size) if (union and (1 shl c) != 0) {
                        for (line in 0 until size) if (combo and (1 shl line) == 0) {
                            found = remove(cover[c][line], 1 shl d) || found
                        }
                    }
                }
            }
            return found
        }

        /** XY-wing (size 2) and XYZ-wing (size 3): a pivot and two pincers that all force the same digit z. */
        private fun wings(size: Int): Boolean {
            var found = false
            for (pivot in 0 until cellCount) {
                if (Integer.bitCount(cand[pivot]) != size) continue
                val pincers = peers[pivot].filter { Integer.bitCount(cand[it]) == 2 }
                for (a in pincers) for (b in pincers) {
                    if (b <= a) continue
                    val z = cand[a] and cand[b]
                    if (Integer.bitCount(z) != 1) continue
                    val all = cand[a] or cand[b]
                    val fits = if (size == 2) cand[pivot] == (all and z.inv()) else cand[pivot] == all
                    if (!fits) continue
                    for (i in peers[a]) {
                        if (i == b || i == pivot || !layout.isPeer(i, b)) continue
                        if (size == 3 && !layout.isPeer(i, pivot)) continue
                        found = remove(i, z) || found
                    }
                    if (found) return true // candidates are stale now
                }
            }
            return found
        }

        /**
         * Links cells where a digit has only two places in a unit, then colours each chain in two
         * alternating colours. Exactly one colour of a chain holds the digit.
         */
        private fun colouring(): Boolean {
            for (d in 1..size) {
                val bit = 1 shl d
                val links = Array(cellCount) { mutableListOf<Int>() }
                for (u in units) {
                    val spots = u.filter { cand[it] and bit != 0 }
                    if (spots.size == 2) {
                        links[spots[0]] += spots[1]
                        links[spots[1]] += spots[0]
                    }
                }
                val seen = BooleanArray(cellCount)
                for (start in 0 until cellCount) {
                    if (seen[start] || links[start].isEmpty()) continue
                    val colours = listOf(mutableListOf<Int>(), mutableListOf<Int>())
                    val queue = ArrayDeque(listOf(start to 0))
                    seen[start] = true
                    while (queue.isNotEmpty()) {
                        val (cell, colour) = queue.removeFirst()
                        colours[colour] += cell
                        for (next in links[cell]) if (!seen[next]) {
                            seen[next] = true
                            queue.addLast(next to 1 - colour)
                        }
                    }
                    var found = false
                    // A colour that appears twice in one unit is false everywhere.
                    for (group in colours) if (group.any { a -> group.any { b -> a < b && layout.isPeer(a, b) } }) {
                        for (i in group) found = remove(i, bit) || found
                    }
                    // A cell that sees both colours cannot hold the digit.
                    if (!found) for (i in 0 until cellCount) {
                        if (cand[i] and bit == 0 || i in colours[0] || i in colours[1]) continue
                        if (colours.all { group -> group.any { layout.isPeer(i, it) } }) found = remove(i, bit) || found
                    }
                    if (found) return true // links are stale now
                }
            }
            return false
        }
    }
}
