package com.sudoku.game.game

/** Cells whose numbers must differ and add up to [sum]. */
data class Cage(val cells: List<Int>, val sum: Int)

/** A row, column, box or diagonal: it holds every number once. */
class House(val name: String, val cells: IntArray)

/** The shape and rules of a board of [size] by [size] cells. Cells are numbered row by row. */
class Layout(
    val size: Int = 9,
    val boxRows: Int = 3,
    val boxCols: Int = 3,
    val diagonal: Boolean = false,
    val cages: List<Cage> = emptyList(),
) {
    val cellCount = size * size
    val numbers = 1..size

    /** Bits 1..[size], one for each number. */
    val allNumbers = ((1 shl size) - 1) shl 1

    fun row(i: Int) = i / size
    fun col(i: Int) = i % size

    /** Boxes are numbered left to right, then down. */
    fun box(i: Int) = row(i) / boxRows * (size / boxCols) + col(i) / boxCols

    val rows = List(size) { r -> House("row ${r + 1}", IntArray(size) { r * size + it }) }
    val cols = List(size) { c -> House("column ${c + 1}", IntArray(size) { it * size + c }) }
    val boxes = List(size) { b -> House(boxName(b), (0 until cellCount).filter { box(it) == b }.toIntArray()) }
    val diagonals = if (!diagonal) emptyList() else listOf(
        House("the diagonal from the top left", IntArray(size) { it * (size + 1) }),
        House("the diagonal from the top right", IntArray(size) { (it + 1) * (size - 1) }),
    )
    val lines = rows + cols + diagonals
    val houses = rows + cols + boxes + diagonals

    private val peerTable = Array(cellCount) { a ->
        BooleanArray(cellCount) { b ->
            a != b && (row(a) == row(b) || col(a) == col(b) || box(a) == box(b) ||
                diagonals.any { a in it.cells && b in it.cells } || cages.any { a in it.cells && b in it.cells })
        }
    }

    /** Every cell that cannot hold the same number as the cell it is listed for. */
    val peers = Array(cellCount) { a -> (0 until cellCount).filter { peerTable[a][it] }.toIntArray() }

    fun isPeer(a: Int, b: Int) = peerTable[a][b]

    /** Row and column as players say them, counted from 1. */
    fun cellName(i: Int) = "row ${row(i) + 1}, column ${col(i) + 1}"

    private fun boxName(b: Int): String {
        val across = size / boxCols
        val down = size / boxRows
        val v = if (down == 3) listOf("top", "middle", "bottom")[b / across] else listOf("top", "bottom")[b / across]
        val h = if (across == 3) listOf("left", "middle", "right")[b % across] else listOf("left", "right")[b % across]
        return if (v == "middle" && h == "middle") "the centre box" else "the $v $h box"
    }

    /** Numbers (as bits) that fit in the empty cell [index] given the [values] on the board. */
    fun candidates(values: IntArray, index: Int): Int {
        var mask = allNumbers
        for (p in peers[index]) mask = mask and (1 shl values[p]).inv()
        return mask
    }

    fun openCandidates(values: IntArray) = IntArray(cellCount) { if (values[it] == 0) candidates(values, it) else 0 }

    // ---- Killer cages ----

    /** What a [sum] is known about: a printed cage ([house] is null), or the cells of a house that its whole cages leave over. */
    class SumGroup(val cells: IntArray, val sum: Int, val house: House?)

    val sumGroups: List<SumGroup> = if (cages.isEmpty()) emptyList() else {
        cages.map { SumGroup(it.cells.toIntArray(), it.sum, null) } + houses.mapNotNull { h ->
            val whole = cages.filter { c -> c.cells.all { it in h.cells } }
            val rest = h.cells.filter { i -> whole.none { i in it.cells } }
            if (rest.size !in 1..4) null
            else SumGroup(rest.toIntArray(), size * (size + 1) / 2 - whole.sumOf { it.sum }, h)
        }
    }

    /** For each cell of [group], the candidates that some way to make its sum can use. */
    fun sumOptions(group: SumGroup, values: IntArray, cand: IntArray): IntArray {
        val open = group.cells.filter { values[it] == 0 }
        val allowed = IntArray(open.size)
        fun walk(k: Int, left: Int, used: Int): Boolean {
            if (k == open.size) return left == 0
            var works = false
            for (n in numbers) {
                if (n > left) break
                val bit = 1 shl n
                if (cand[open[k]] and bit == 0 || used and bit != 0) continue
                if (walk(k + 1, left - n, used or bit)) {
                    allowed[k] = allowed[k] or bit
                    works = true
                }
            }
            return works
        }
        walk(0, group.sum - group.cells.sumOf { values[it] }, group.cells.fold(0) { m, i -> m or (1 shl values[i]) })
        val out = IntArray(group.cells.size)
        group.cells.forEachIndexed { k, i -> out[k] = if (values[i] == 0) allowed[open.indexOf(i)] else 0 }
        return out
    }

    companion object {
        val STANDARD = Layout()
        val MINI_4 = Layout(4, 2, 2)
        val MINI_6 = Layout(6, 2, 3)
        val DIAGONAL = Layout(diagonal = true)

        /** The board that [kind] is played on. Only Killer has [cages]. */
        fun of(kind: GameMode, cages: List<Cage> = emptyList()): Layout = when (kind) {
            GameMode.MINI_4 -> MINI_4
            GameMode.MINI_6 -> MINI_6
            GameMode.DIAGONAL -> DIAGONAL
            GameMode.KILLER -> Layout(cages = cages)
            else -> STANDARD
        }

        fun encodeCages(cages: List<Cage>) = cages.joinToString(";") { "${it.sum}:${it.cells.joinToString(",")}" }

        fun decodeCages(text: String): List<Cage> = if (text.isEmpty()) emptyList() else text.split(";").map { cage ->
            val (sum, cells) = cage.split(":")
            Cage(cells.split(",").map { it.toInt() }, sum.toInt())
        }
    }
}
