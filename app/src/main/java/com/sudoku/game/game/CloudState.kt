package com.sudoku.game.game

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import org.json.JSONArray
import org.json.JSONObject

/** Totals from before games were recorded one by one (versions 1.0 and 1.1). They never change afterwards. */
data class Baseline(
    val stats: Stats = Stats(),
    val wins: Map<Difficulty, Int> = emptyMap(),
    val best: Map<Difficulty, Long> = emptyMap(),
)

/** What the player has achieved, worked out from every finished game plus the [Baseline] of each device. */
class Totals(history: List<Completion>, baselines: Collection<Baseline>) {
    val stats: Stats
    val wins: Map<Difficulty, Int>
    val bestTimes: Map<Difficulty, Long>

    init {
        val games = history.filter { it.mode != GameMode.ZEN }
        val won = games.filter { it.won }
        var streak = baselines.maxOfOrNull { it.stats.streak } ?: 0
        var bestStreak = maxOf(streak, baselines.maxOfOrNull { it.stats.bestStreak } ?: 0)
        for (g in games) {
            streak = if (g.won) streak + 1 else 0
            bestStreak = maxOf(bestStreak, streak)
        }
        stats = Stats(
            won = baselines.sumOf { it.stats.won } + won.size,
            lost = baselines.sumOf { it.stats.lost } + games.size - won.size,
            flawless = baselines.sumOf { it.stats.flawless } + won.count { it.mistakes == 0 },
            totalSeconds = baselines.sumOf { it.stats.totalSeconds } + won.sumOf { it.seconds },
            streak = streak,
            bestStreak = bestStreak,
        )
        // Best times and unlocks belong to classic games only.
        val classic = won.filter { it.mode == GameMode.CLASSIC }.groupBy { it.difficulty }
        wins = Difficulty.entries.associateWith { d -> baselines.sumOf { it.wins[d] ?: 0 } + classic[d].orEmpty().size }
        bestTimes = Difficulty.entries.mapNotNull { d ->
            (baselines.mapNotNull { it.best[d] } + classic[d].orEmpty().map { it.seconds }).minOrNull()?.let { d to it }
        }.toMap()
    }
}

/** Splits off what [history] does not explain from the running totals that older versions kept. */
fun baselineFrom(stats: Stats, wins: Map<Difficulty, Int>, best: Map<Difficulty, Long>, history: List<Completion>): Baseline {
    val known = Totals(history, emptyList())
    fun left(total: Int, recorded: Int) = (total - recorded).coerceAtLeast(0)
    return Baseline(
        Stats(
            won = left(stats.won, known.stats.won),
            lost = left(stats.lost, known.stats.lost),
            flawless = left(stats.flawless, known.stats.flawless),
            totalSeconds = (stats.totalSeconds - known.stats.totalSeconds).coerceAtLeast(0),
            streak = if (known.stats.lost > 0) 0 else left(stats.streak, known.stats.streak),
            bestStreak = stats.bestStreak,
        ),
        Difficulty.entries.associateWith { left(wins[it] ?: 0, known.wins[it] ?: 0) }.filterValues { it > 0 },
        best,
    )
}

/**
 * Everything that is synced between a player's devices. [merge] keeps every game from both sides
 * once, so devices end up the same whatever order they sync in, and no reward is counted twice.
 */
data class CloudState(
    /** Without move logs, which stay on the device. Oldest first. */
    val history: List<Completion> = emptyList(),
    /** One for each device that has older totals. */
    val baselines: Map<String, Baseline> = emptyMap(),
    val palettes: Set<Palette> = emptySet(),
    val lessons: Set<Technique> = emptySet(),
    val dailySince: Long = Long.MAX_VALUE,
    val settings: Settings = Settings(),
    /** When the settings were last changed, in milliseconds. The newest ones win. */
    val settingsAt: Long = 0,
) {
    fun merge(other: CloudState): CloudState {
        // On a tie the choice must not depend on the direction of the merge.
        val newer = maxOf(this, other, compareBy<CloudState> { it.settingsAt }.thenBy { it.settings.toString() })
        return CloudState(
            history = (history + other.history).associateBy { it.uid }.values.sortedWith(compareBy({ it.at }, { it.uid })),
            baselines = (other.baselines + baselines).toSortedMap(),
            palettes = palettes + other.palettes,
            lessons = lessons + other.lessons,
            dailySince = minOf(dailySince, other.dailySince),
            settings = newer.settings,
            settingsAt = newer.settingsAt,
        )
    }

    fun encode(): ByteArray {
        val json = JSONObject()
            .put("format", FORMAT)
            .put("games", JSONArray(history.map { it.toJson() }))
            .put("before", encodeBaselines(baselines))
            .put("palettes", JSONArray(palettes.map { it.name }.sorted()))
            .put("lessons", JSONArray(lessons.map { it.name }.sorted()))
            .put("daily_since", dailySince)
            .put("settings", settings.toJson())
            .put("settings_at", settingsAt)
        return ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(json.toString().toByteArray()) } }.toByteArray()
    }

    /** The saved data was written by a newer version of the app. Reading it here could lose something. */
    class TooNew : Exception()

    companion object {
        /** Raise this whenever an older app could not read everything, such as after adding a game mode. */
        const val FORMAT = 1

        fun decode(bytes: ByteArray): CloudState {
            val json = JSONObject(GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }.decodeToString())
            if (json.getInt("format") > FORMAT) throw TooNew()
            val games = json.getJSONArray("games")
            return CloudState(
                history = List(games.length()) { completion(games.getJSONArray(it)) },
                baselines = decodeBaselines(json.getJSONObject("before")),
                palettes = json.getJSONArray("palettes").strings().mapTo(HashSet()) { Palette.valueOf(it) },
                lessons = json.getJSONArray("lessons").strings().mapTo(HashSet()) { Technique.valueOf(it) },
                dailySince = json.getLong("daily_since"),
                settings = settings(json.getJSONObject("settings")),
                settingsAt = json.getLong("settings_at"),
            )
        }

        private fun JSONArray.strings() = List(length()) { getString(it) }

        private fun Completion.toJson() = JSONArray(
            listOf(uid, at, day, mode.name, difficulty.name, won, seconds, mistakes, hints, correct, dailyDate, stage, kind.name, seed),
        )

        private fun completion(a: JSONArray) = Completion(
            uid = a.getString(0), at = a.getLong(1), day = a.getLong(2), mode = GameMode.valueOf(a.getString(3)),
            difficulty = Difficulty.valueOf(a.getString(4)), won = a.getBoolean(5), seconds = a.getLong(6), mistakes = a.getInt(7),
            hints = a.getInt(8), correct = a.getInt(9), dailyDate = a.getLong(10), stage = a.getInt(11),
            kind = GameMode.valueOf(a.getString(12)), seed = a.getLong(13),
        )

        fun encodeBaselines(all: Map<String, Baseline>): JSONObject = JSONObject().also { json ->
            for ((device, b) in all) {
                val s = b.stats
                json.put(
                    device,
                    JSONObject()
                        .put("stats", JSONArray(listOf(s.won, s.lost, s.flawless, s.totalSeconds, s.streak, s.bestStreak)))
                        .put("wins", JSONObject(b.wins.mapKeys { it.key.name }))
                        .put("best", JSONObject(b.best.mapKeys { it.key.name })),
                )
            }
        }

        fun decodeBaselines(json: JSONObject): Map<String, Baseline> = json.keys().asSequence().associateWith { device ->
            val b = json.getJSONObject(device)
            val s = b.getJSONArray("stats")
            val wins = b.getJSONObject("wins")
            val best = b.getJSONObject("best")
            Baseline(
                Stats(s.getInt(0), s.getInt(1), s.getInt(2), s.getLong(3), s.getInt(4), s.getInt(5)),
                wins.keys().asSequence().associate { Difficulty.valueOf(it) to wins.getInt(it) },
                best.keys().asSequence().associate { Difficulty.valueOf(it) to best.getLong(it) },
            )
        }

        /** Reminders and the sync switch itself belong to one device, so they are left out. */
        private fun Settings.toJson() = JSONObject()
            .put("theme", themeMode.name).put("palette", palette.name).put("sound", sound).put("haptics", haptics)
            .put("timer", showTimer).put("limit", mistakeLimit).put("wrong", showWrong).put("peers", highlightPeers)
            .put("same", highlightSame).put("auto_notes", autoRemoveNotes)

        private fun settings(j: JSONObject) = Settings(
            themeMode = ThemeMode.valueOf(j.getString("theme")), palette = Palette.valueOf(j.getString("palette")),
            sound = j.getBoolean("sound"), haptics = j.getBoolean("haptics"), showTimer = j.getBoolean("timer"),
            mistakeLimit = j.getBoolean("limit"), showWrong = j.getBoolean("wrong"), highlightPeers = j.getBoolean("peers"),
            highlightSame = j.getBoolean("same"), autoRemoveNotes = j.getBoolean("auto_notes"),
        )
    }
}

/** These settings with the ones that are not synced taken from [device]. */
fun Settings.keepingLocal(device: Settings) = copy(
    dailyReminder = device.dailyReminder, streakReminder = device.streakReminder,
    dailyReminderAt = device.dailyReminderAt, streakReminderAt = device.streakReminderAt, playGames = device.playGames,
)

/**
 * Score of a completed daily challenge: 10 points per base XP, up to as many again for speed, then
 * 10% off for each mistake and 15% for each hint. It never drops below a tenth of the full score.
 */
fun dailyScore(c: Completion): Long {
    val base = c.difficulty.baseXp * 10L
    val limit = c.difficulty.timeLimit
    val speed = base * (limit - c.seconds).coerceAtLeast(0) / limit
    val percent = (100 - 10 * c.mistakes - 15 * c.hints).coerceAtLeast(10)
    return (base + speed) * percent / 100
}
