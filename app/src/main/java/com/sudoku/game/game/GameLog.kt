package com.sudoku.game.game

/** Everything that happened in one game, so it can be replayed and reviewed. */
class GameLog(val kind: GameMode, val layout: Layout, val puzzle: List<Int>, val solution: List<Int>, val entries: List<Entry>) {

    /** A [move] made [at] seconds. [again] marks undo and redo, which are not new decisions. */
    class Entry(val at: Long, val move: Move, val again: Boolean) {
        fun encode() = "$at${if (again) "r" else "m"}${move.encode()}"

        companion object {
            fun decode(text: String): Entry {
                val mark = text.indexOfFirst { it == 'r' || it == 'm' }
                return Entry(text.substring(0, mark).toLong(), Move.decode(text.substring(mark + 1)).single(), text[mark] == 'r')
            }
        }
    }

    private val start = puzzle.map { Cell(value = it, given = it != 0) }

    /** The board after each move. The first one is the untouched puzzle. */
    val boards: List<List<Cell>> by lazy { entries.runningFold(start) { board, e -> e.move.redo(board) } }

    fun encode() = listOf(
        kind.name, Layout.encodeCages(layout.cages), puzzle.joinToString(""), solution.joinToString(""), encodeEntries(entries),
    ).joinToString("|")

    companion object {
        fun encodeEntries(entries: List<Entry>) = entries.joinToString(";") { it.encode() }

        fun decodeEntries(text: String) = if (text.isEmpty()) emptyList() else text.split(";").map(Entry::decode)

        fun decode(text: String): GameLog {
            val (kind, cages, puzzle, solution, entries) = text.split("|")
            val mode = GameMode.valueOf(kind)
            return GameLog(
                mode, Layout.of(mode, Layout.decodeCages(cages)), puzzle.map { it.digitToInt() }, solution.map { it.digitToInt() }, decodeEntries(entries),
            )
        }
    }
}

/** A finished game with its log. */
class Review(val game: Completion, val log: GameLog) {
    val mistakes: List<MistakeNote> by lazy { analyse(log) }
}

/** One wrong entry: what broke, and the hardest [technique] that was needed to find the right number. */
class MistakeNote(
    /** Index in [GameLog.boards] right after the entry. */
    val move: Int,
    val cell: Int,
    val entered: Int,
    val right: Int,
    /** The number clashed with one that was already on the board. */
    val clash: Boolean,
    val text: String,
    val technique: Technique?,
)

fun analyse(log: GameLog): List<MistakeNote> {
    val layout = log.layout
    return log.entries.flatMapIndexed { k, entry ->
        if (entry.again) return@flatMapIndexed emptyList()
        val before = log.boards[k]
        val after = log.boards[k + 1]
        after.indices.filter { after[it].value != 0 && after[it].value != before[it].value && after[it].value != log.solution[it] }.map { i ->
            val entered = after[i].value
            val clash = before.indices.firstOrNull { layout.isPeer(it, i) && before[it].value == entered }
            // Earlier mistakes would mislead the solver, so it only gets the right numbers.
            val values = IntArray(before.size) { if (it != i && before[it].value == log.solution[it]) before[it].value else 0 }
            val technique = techniqueFor(layout, values, i)
            val name = "${entered} in ${layout.cellName(i)}"
            val text = when {
                clash != null && before[clash].value == log.solution[clash] -> "You put $name, but ${sharedHouse(layout, clash, i)} already had a $entered."
                technique != null && technique <= Technique.NAKED_SINGLE -> "You put $name. ${log.solution[i]} was already the only number that worked there."
                technique != null -> "You put $name. Finding the ${log.solution[i]} took a ${technique.label.lowercase()} step first."
                else -> "You put $name. It was still too early to be sure of this cell."
            }
            MistakeNote(k + 1, i, entered, log.solution[i], clash != null, text, technique)
        }
    }
}

private fun sharedHouse(layout: Layout, a: Int, b: Int) =
    layout.houses.firstOrNull { a in it.cells && b in it.cells }?.name ?: "its cage"

/** The hardest technique on the way to filling [cell], or null when the techniques do not get there. */
private fun techniqueFor(layout: Layout, start: IntArray, cell: Int): Technique? {
    val values = start.copyOf()
    val cand = layout.openCandidates(values)
    var hardest = Technique.LAST_CELL
    while (true) {
        val finder = StepFinder(layout, values, cand)
        val direct = Technique.entries.take(3).firstNotNullOfOrNull { t -> finder.all(t).firstOrNull { it.place?.first == cell } }
        val step = direct ?: finder.next() ?: return null
        hardest = maxOf(hardest, step.technique)
        if (direct != null) return hardest
        for ((i, n) in step.removals) cand[i] = cand[i] and (1 shl n).inv()
        step.place?.let { (i, n) ->
            values[i] = n
            cand[i] = 0
            for (p in layout.peers[i]) cand[p] = cand[p] and (1 shl n).inv()
        }
    }
}

/** The techniques behind most mistakes, most frequent first. Plain oversights are not a technique to learn. */
fun weakTechniques(notes: List<MistakeNote>): List<Technique> =
    notes.filter { !it.clash }.mapNotNull { it.technique }.groupingBy { it }.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<Technique, Int>> { it.value }.thenBy { it.key }).map { it.key }
