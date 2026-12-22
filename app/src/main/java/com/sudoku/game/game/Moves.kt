package com.sudoku.game.game

/** One step of the game: every cell it changed, so it can be undone, redone and saved compactly. */
class Move(private val changes: List<Change>) {

    class Change(val index: Int, val before: Cell, val after: Cell)

    fun undo(cells: List<Cell>): List<Cell> = cells.toMutableList().also { for (c in changes) it[c.index] = c.before }
    fun redo(cells: List<Cell>): List<Cell> = cells.toMutableList().also { for (c in changes) it[c.index] = c.after }

    fun encode() = changes.joinToString(",") { "${it.index}:${pack(it.before)}:${pack(it.after)}" }

    /** The move that takes this one back. */
    fun reversed() = Move(changes.map { Change(it.index, it.after, it.before) })

    companion object {
        fun between(before: List<Cell>, after: List<Cell>) =
            Move(before.indices.filter { before[it] != after[it] }.map { Change(it, before[it], after[it]) })

        fun encode(moves: List<Move>): String = moves.joinToString(";") { it.encode() }

        fun decode(text: String): List<Move> = if (text.isEmpty()) emptyList() else text.split(";").map { move ->
            Move(
                move.split(",").map { change ->
                    val (index, before, after) = change.split(":").map { it.toInt() }
                    require(index in 0..80)
                    Change(index, unpack(before), unpack(after))
                },
            )
        }

        private fun pack(c: Cell) = c.value or (if (c.given) 16 else 0) or (c.notes shl 5)
        private fun unpack(n: Int) = Cell(value = n and 15, given = n and 16 != 0, notes = n shr 5)
    }
}
