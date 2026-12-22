package com.sudoku.game.game

/** A puzzle and one player's result on it, as a short code that people can send each other. */
data class ShareCode(val kind: GameMode, val difficulty: Difficulty, val seed: Long, val result: Rival) {

    /** Fifteen letters and digits in groups of five. */
    fun encode(): String {
        val fields = listOf(
            VERSION to 3, KINDS.indexOf(kind) to 3, difficulty.ordinal to 3, (seed ushr 16).toInt() to 16, (seed and 0xFFFF).toInt() to 16,
            (if (result.won) 1 else 0) to 1, result.seconds.coerceAtMost(MAX_SECONDS).toInt() to 17,
            result.mistakes.coerceAtMost(15) to 4, result.hints.coerceAtMost(3) to 2,
        )
        val bits = fields.joinToString("") { (value, width) -> value.toString(2).padStart(width, '0') }
        val data = bits.chunked(5).joinToString("") { ALPHABET[it.toInt(2)].toString() }
        return (data + check(data)).chunked(5).joinToString("-")
    }

    companion object {
        const val VERSION = 1

        /** Seeds that fit in a code. */
        const val SEEDS = 1L shl 32
        private const val MAX_SECONDS = (1L shl 17) - 1

        /** No I, L, O or U, which are easy to misread. */
        private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

        /** The order is part of the format, so only add to the end. */
        private val KINDS = listOf(GameMode.CLASSIC, GameMode.MINI_4, GameMode.MINI_6, GameMode.DIAGONAL, GameMode.KILLER)

        /** Catches typing mistakes. */
        private fun check(data: String): String {
            var h = 7
            for (c in data) h = (h * 31 + c.code) and 0xFFFFFF
            return "${ALPHABET[h and 31]}${ALPHABET[h shr 5 and 31]}"
        }

        /** Finds a code anywhere in [text], or returns null. */
        fun find(text: String): ShareCode? =
            Regex("[0-9A-Za-z]{5}[- ]?[0-9A-Za-z]{5}[- ]?[0-9A-Za-z]{5}").findAll(text).firstNotNullOfOrNull { decode(it.value) }

        private fun decode(text: String): ShareCode? {
            val code = text.uppercase().filter { it.isLetterOrDigit() }.replace('O', '0').replace('I', '1').replace('L', '1')
            if (code.any { it !in ALPHABET } || check(code.dropLast(2)) != code.takeLast(2)) return null
            val bits = code.dropLast(2).map { ALPHABET.indexOf(it).toString(2).padStart(5, '0') }.joinToString("")
            var at = 0
            fun take(width: Int) = bits.substring(at, at + width).toLong(2).also { at += width }
            if (take(3) != VERSION.toLong()) return null
            val kind = KINDS.getOrNull(take(3).toInt()) ?: return null
            val difficulty = Difficulty.entries.getOrNull(take(3).toInt()) ?: return null
            if (kind in VARIANTS && difficulty !in VARIANTS.getValue(kind)) return null
            val seed = take(32)
            return ShareCode(kind, difficulty, seed, Rival(take(1) == 1L, take(17), take(4).toInt(), take(2).toInt()))
        }
    }
}
