package com.sudoku.game.game

/** Solving techniques, easiest first. The order decides which one a hint shows. */
enum class Technique(val label: String, val summary: String) {
    LAST_CELL("Last free cell", "When a row, column or box has one empty cell, the missing number goes there."),
    HIDDEN_SINGLE("Hidden single", "Look for a number that fits in only one cell of a row, column or box, even if that cell seems to allow others."),
    NAKED_SINGLE("Naked single", "Look for a cell where every number but one is already in its row, column or box."),
    CAGE("Cage sums", "The numbers in a cage add up to its total without repeating. That rules out numbers that are too big or too small."),
    LOCKED("Locked candidates", "When a number in a box can only sit on one line, it cannot be anywhere else on that line. It works the other way round too."),
    NAKED_PAIR("Naked pair", "Two cells of a unit that share the same two candidates use up both numbers, so no other cell there can have them."),
    HIDDEN_PAIR("Hidden pair", "Two numbers that fit in only two cells of a unit fill those cells, so every other candidate there can go."),
    NAKED_TRIPLE("Naked triple", "Three cells of a unit that share only three candidates use up all three numbers."),
    HIDDEN_TRIPLE("Hidden triple", "Three numbers that fit in only three cells of a unit fill those cells."),
    X_WING("X-Wing", "When a number has only two places in each of two rows, and they line up in the same two columns, it can go from the rest of those columns. The same works with rows and columns swapped."),
    XY_WING("XY-Wing", "A cell with two candidates sees two others that each share one of them. Whichever number it takes, one of the others must be their common number."),
    NAKED_QUAD("Naked quad", "Four cells of a unit that share only four candidates use up all four numbers."),
    XYZ_WING("XYZ-Wing", "Like an XY-Wing, but the middle cell also holds the common number, so only cells that see all three lose it."),
    SWORDFISH("Swordfish", "An X-Wing with three rows and three columns: a number has two or three places in each of three rows, all in the same three columns, so it can go from the rest of those columns. The same works with rows and columns swapped."),
    COLOURING("Simple colouring", "Follow a number through units where it has just two places. The cells alternate between true and false, which rules out others."),
}

/**
 * One explained deduction. It either places a digit ([place]) or removes candidates ([removals]).
 * [evidence] holds the cells that prove it.
 */
data class Step(
    val technique: Technique,
    val text: String,
    val evidence: List<Int>,
    val place: Pair<Int, Int>? = null,
    val removals: List<Pair<Int, Int>> = emptyList(),
) {
    /** Every (cell, digit) this step settles. */
    val answers: List<Pair<Int, Int>> get() = listOfNotNull(place) + removals
}

/** Finds deductions on a board of [values], where [cand] holds the possible digits (bits 1..9) of empty cells. */
class StepFinder(private val layout: Layout, private val values: IntArray, private val cand: IntArray) {

    private val houses = layout.houses
    private val board = 0 until layout.cellCount

    fun next(): Step? = Technique.entries.firstNotNullOfOrNull { all(it).firstOrNull() }

    fun all(t: Technique): Sequence<Step> = when (t) {
        Technique.LAST_CELL -> lastCells()
        Technique.HIDDEN_SINGLE -> hiddenSingles()
        Technique.NAKED_SINGLE -> nakedSingles()
        Technique.CAGE -> cageSums()
        Technique.LOCKED -> locked()
        Technique.NAKED_PAIR -> naked(t, 2)
        Technique.HIDDEN_PAIR -> hidden(t, 2)
        Technique.NAKED_TRIPLE -> naked(t, 3)
        Technique.HIDDEN_TRIPLE -> hidden(t, 3)
        Technique.NAKED_QUAD -> naked(t, 4)
        Technique.X_WING -> fish(t, 2)
        Technique.SWORDFISH -> fish(t, 3)
        Technique.XY_WING -> wings(t, 2)
        Technique.XYZ_WING -> wings(t, 3)
        Technique.COLOURING -> colouring()
    }

    private fun has(i: Int, d: Int) = cand[i] and (1 shl d) != 0
    private fun digits(mask: Int) = layout.numbers.filter { mask and (1 shl it) != 0 }
    private fun List<Int>.words() = if (size == 1) "${first()}" else dropLast(1).joinToString(", ") + " and " + last()
    private fun removals(cells: Iterable<Int>, mask: Int) = cells.flatMap { i -> digits(cand[i] and mask).map { i to it } }

    private fun lastCells() = sequence {
        for (h in houses) {
            val i = h.cells.singleOrNull { values[it] == 0 } ?: continue
            val d = digits(cand[i]).singleOrNull() ?: continue
            yield(Step(Technique.LAST_CELL, "Only one cell in ${h.name} is empty. ${h.name.replaceFirstChar { it.uppercase() }} already has ${digits(h.cells.filter { it != i }.fold(0) { m, c -> m or (1 shl values[c]) }).words()}, so $d is the number missing.", h.cells.filter { it != i }, i to d))
        }
    }

    private fun hiddenSingles() = sequence {
        for (h in houses) for (d in layout.numbers) {
            val i = h.cells.singleOrNull { has(it, d) } ?: continue
            // The placed digits that keep d out of the other empty cells.
            val blockers = h.cells.filter { it != i && values[it] == 0 }
                .mapNotNull { cell -> board.firstOrNull { values[it] == d && layout.isPeer(it, cell) } }.distinct()
            yield(Step(Technique.HIDDEN_SINGLE, "In ${h.name}, $d has to go somewhere. Every other empty cell there already sees a $d in its row, column or box (highlighted), so $d can only go in ${layout.cellName(i)}.", blockers, i to d))
        }
    }

    /** Which numbers each row, column or box of cell [i] already holds, and so why only [d] is left. */
    private fun nakedWhy(i: Int, d: Int): String {
        val parts = houses.filter { i in it.cells }.mapNotNull { h ->
            val seen = digits(h.cells.filter { it != i }.fold(0) { m, c -> if (values[c] != 0) m or (1 shl values[c]) else m })
            if (seen.isEmpty()) null else "${h.name} has ${seen.words()}"
        }
        return "${layout.cellName(i).replaceFirstChar { it.uppercase() }} sees: ${parts.joinToString("; ")}. Every number except $d is ruled out, so $d goes here."
    }

    private fun nakedSingles() = sequence {
        for (i in board) {
            val d = digits(cand[i]).singleOrNull() ?: continue
            val seen = board.filter { it != i && values[it] != 0 && layout.isPeer(i, it) }.distinctBy { values[it] }
            yield(Step(Technique.NAKED_SINGLE, nakedWhy(i, d), seen, i to d))
        }
    }

    private fun cageSums() = sequence {
        for (g in layout.sumGroups) {
            val options = layout.sumOptions(g, values, cand)
            val gone = g.cells.withIndex().flatMap { (k, i) -> digits(cand[i] and options[k].inv()).map { i to it } }
            if (gone.isEmpty()) continue
            val placed = g.cells.sumOf { values[it] }
            val open = g.cells.count { values[it] == 0 }
            val start = when {
                g.house != null -> "The numbers in ${g.house.name} add up to ${layout.numbers.sum()}, and its complete cages leave ${g.sum} for the marked cells."
                placed > 0 -> "This cage adds up to ${g.sum}, so ${g.sum - placed} is left."
                else -> "This cage adds up to ${g.sum}."
            }
            val rest = if (open == 1) "That leaves one number for the empty cell." else "Some numbers cannot be part of that total, so they can be removed."
            yield(Step(Technique.CAGE, "$start $rest", g.cells.toList(), removals = gone))
        }
    }

    private fun locked() = sequence {
        for (box in layout.boxes) for (line in layout.lines) for (d in layout.numbers) {
            val inBox = box.cells.filter { has(it, d) }
            val inLine = line.cells.filter { has(it, d) }
            if (inBox.size < 2 || inLine.size < 2) continue
            val (from, to, keep, all) = when {
                inBox.all { it in line.cells } -> listOf(box, line, inBox, inLine)
                inLine.all { it in box.cells } -> listOf(line, box, inLine, inBox)
                else -> continue
            }
            @Suppress("UNCHECKED_CAST") val evidence = keep as List<Int>
            @Suppress("UNCHECKED_CAST") val gone = removals((all as List<Int>) - evidence.toSet(), 1 shl d)
            if (gone.isEmpty()) continue
            val (a, b) = (from as House).name to (to as House).name
            yield(Step(Technique.LOCKED, "In $a, $d can only go in cells that are also in $b. So $d can be removed from the rest of $b.", evidence, removals = gone))
        }
    }

    private fun naked(t: Technique, k: Int) = sequence {
        for (h in houses) for (group in h.cells.filter { cand[it] != 0 && Integer.bitCount(cand[it]) <= k }.choose(k)) {
            val union = group.fold(0) { m, i -> m or cand[i] }
            if (Integer.bitCount(union) != k) continue
            val gone = removals(h.cells.filter { it !in group }, union)
            if (gone.isEmpty()) continue
            val d = digits(union).words()
            yield(Step(t, "In ${h.name}, the ${NUMBER[k]} marked cells can only hold $d. So those numbers can be removed from the other cells there.", group, removals = gone))
        }
    }

    private fun hidden(t: Technique, k: Int) = sequence {
        for (h in houses) for (group in layout.numbers.filter { d -> h.cells.any { has(it, d) } }.choose(k)) {
            val cells = h.cells.filter { i -> group.any { has(i, it) } }
            if (cells.size != k) continue
            val gone = removals(cells, group.fold(layout.allNumbers) { m, d -> m and (1 shl d).inv() })
            if (gone.isEmpty()) continue
            yield(Step(t, "In ${h.name}, ${group.words()} fit only in the ${NUMBER[k]} marked cells. So every other candidate can be removed from them.", cells, removals = gone))
        }
    }

    private fun fish(t: Technique, k: Int) = sequence {
        val rows = layout.rows
        val cols = layout.cols
        for ((base, cover, names) in listOf(Triple(rows, cols, "rows" to "columns"), Triple(cols, rows, "columns" to "rows"))) for (d in layout.numbers) {
            val lines = base.indices.filter { l -> base[l].cells.count { has(it, d) } in 2..k }
            for (group in lines.choose(k)) {
                val evidence = group.flatMap { l -> base[l].cells.filter { has(it, d) } }
                val across = cover.indices.filter { c -> cover[c].cells.any { it in evidence } }
                if (across.size != k) continue
                val gone = removals(across.flatMap { cover[it].cells.toList() }.filter { it !in evidence }, 1 shl d)
                if (gone.isEmpty()) continue
                val (a, b) = group.map { it + 1 }.words() to across.map { it + 1 }.words()
                yield(Step(t, "In ${names.first} $a, $d can only go in ${names.second} $b. So $d can be removed from the rest of those ${names.second}.", evidence, removals = gone))
            }
        }
    }

    private fun wings(t: Technique, size: Int) = sequence {
        for (pivot in board) {
            if (Integer.bitCount(cand[pivot]) != size) continue
            val pincers = board.filter { it != pivot && layout.isPeer(it, pivot) && Integer.bitCount(cand[it]) == 2 }
            for ((a, b) in pincers.choose(2)) {
                val z = cand[a] and cand[b]
                if (Integer.bitCount(z) != 1) continue
                val all = cand[a] or cand[b]
                if (cand[pivot] != (if (size == 2) all and z.inv() else all)) continue
                val targets = board.filter {
                    it != a && it != b && it != pivot && layout.isPeer(it, a) && layout.isPeer(it, b) && (size == 2 || layout.isPeer(it, pivot))
                }
                val gone = removals(targets, z)
                if (gone.isEmpty()) continue
                val d = digits(z).single()
                yield(
                    Step(
                        t, "Whichever number goes in ${layout.cellName(pivot)}, $d must be in one of the marked cells. " +
                            "So $d can be removed from cells that see ${if (size == 2) "both ends" else "all three"}.",
                        listOf(pivot, a, b), removals = gone,
                    ),
                )
            }
        }
    }

    private fun colouring() = sequence {
        for (d in layout.numbers) {
            val links = HashMap<Int, MutableSet<Int>>()
            for (h in houses) {
                val spots = h.cells.filter { has(it, d) }
                if (spots.size != 2) continue
                links.getOrPut(spots[0]) { linkedSetOf() } += spots[1]
                links.getOrPut(spots[1]) { linkedSetOf() } += spots[0]
            }
            val seen = HashSet<Int>()
            for (start in links.keys.sorted()) {
                if (!seen.add(start)) continue
                val colours = listOf(mutableListOf(start), mutableListOf())
                val queue = ArrayDeque(listOf(start to 0))
                while (queue.isNotEmpty()) {
                    val (cell, colour) = queue.removeFirst()
                    for (n in links.getValue(cell)) if (seen.add(n)) {
                        colours[1 - colour] += n
                        queue.addLast(n to 1 - colour)
                    }
                }
                val chain = colours[0] + colours[1]
                val clash = colours.firstOrNull { g -> g.choose(2).any { (a, b) -> layout.isPeer(a, b) } }
                if (clash != null) {
                    yield(
                        Step(
                            Technique.COLOURING, "The marked cells form a chain for $d that alternates between true and false. " +
                                "Two cells on the same side see each other, so that whole side is false.",
                            chain, removals = clash.map { it to d },
                        ),
                    )
                    continue
                }
                val gone = board.filter { i -> has(i, d) && i !in chain && colours.all { g -> g.any { layout.isPeer(i, it) } } }.map { it to d }
                if (gone.isNotEmpty()) {
                    yield(
                        Step(
                            Technique.COLOURING, "The marked cells form a chain for $d that alternates between true and false. " +
                                "A cell that sees both sides cannot be $d.",
                            chain, removals = gone,
                        ),
                    )
                }
            }
        }
    }

    companion object {
        private val NUMBER = listOf("", "one", "two", "three", "four")
    }
}

/** Every way to pick [k] items, in order. */
private fun <T> List<T>.choose(k: Int): Sequence<List<T>> = sequence {
    if (k == 0) { yield(emptyList()); return@sequence }
    for (i in 0..size - k) for (rest in subList(i + 1, size).choose(k - 1)) yield(listOf(this@choose[i]) + rest)
}

/** What a hint tells the player: a [step], a wrong entry to fix, or just the answer when no technique is enough. */
data class Hint(val title: String, val text: String, val evidence: List<Int>, val step: Step?, val wrong: Int = -1)

/**
 * Finds the next deduction for the player's own board. Notes the player already ruled out are
 * trusted as long as they still allow the right answer. [selected] is only used as a last resort.
 */
fun findHint(layout: Layout, cells: List<Cell>, solution: List<Int>, selected: Int): Hint? {
    val wrong = cells.indices.firstOrNull { cells[it].value != 0 && cells[it].value != solution[it] }
    if (wrong != null) {
        return Hint("Check this number", "The ${cells[wrong].value} in ${layout.cellName(wrong)} is not right. Clear it before you go on.", emptyList(), null, wrong)
    }
    val empty = cells.indices.filter { cells[it].value == 0 }
    if (empty.isEmpty()) return null
    val values = IntArray(cells.size) { cells[it].value }
    val cand = layout.openCandidates(values)
    if (empty.all { cells[it].allows(solution[it]) }) for (i in empty) cand[i] = cand[i] and cells[i].notes
    val step = StepFinder(layout, values, cand).next()
    if (step != null) return Hint(step.technique.label, step.text, step.evidence, step)
    val i = if (selected in empty) selected else empty.first()
    return Hint(
        "Answer", "No single technique solves this position, so here is the answer for ${layout.cellName(i)}: ${solution[i]}. This is the one number that completes the puzzle's only valid solution, even though no simple rule shows it.", emptyList(),
        Step(Technique.NAKED_SINGLE, "", emptyList(), i to solution[i]),
    )
}

/** True when this cell's notes include [number]. */
fun Cell.allows(number: Int) = notes and (1 shl number) != 0

/** The board after following [step]. Eliminations need complete notes, so missing or misleading ones are filled in first. */
fun applyStep(layout: Layout, cells: List<Cell>, solution: List<Int>, step: Step): List<Cell> {
    val out = cells.toMutableList()
    step.place?.let { (i, n) ->
        out[i] = Cell(value = n, given = true)
        return out
    }
    val values = IntArray(cells.size) { cells[it].value }
    for (i in cells.indices) if (values[i] == 0 && !cells[i].allows(solution[i])) out[i] = Cell(notes = layout.candidates(values, i))
    for ((i, n) in step.removals) out[i] = out[i].copy(notes = out[i].notes and (1 shl n).inv())
    return out
}
