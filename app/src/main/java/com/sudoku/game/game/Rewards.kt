package com.sudoku.game.game

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.util.Random

/*
 * Every reward is worked out from the list of finished games, never added to a stored balance.
 * The same history always gives the same XP, coins and badges, so nothing can be granted twice.
 * Only spending (bought themes) is stored. Zen games earn nothing.
 */

// ---- XP, levels and ranks ----

val Difficulty.baseXp: Int
    get() = when (this) {
        Difficulty.BEGINNER -> 25
        Difficulty.EASY -> 50
        Difficulty.MEDIUM -> 100
        Difficulty.HARD -> 200
        Difficulty.EXPERT -> 350
        Difficulty.EXTREME -> 500
    }

val Difficulty.baseCoins: Int
    get() = when (this) {
        Difficulty.BEGINNER -> 5
        Difficulty.EASY -> 10
        Difficulty.MEDIUM -> 15
        Difficulty.HARD -> 25
        Difficulty.EXPERT -> 40
        Difficulty.EXTREME -> 60
    }

const val NO_MISTAKES_BONUS = 50
const val NO_HINTS_BONUS = 25
const val DAILY_BONUS = 100
const val DAILY_COINS = 20

private val Completion.counts get() = won && mode != GameMode.ZEN

/** Mini boards take a minute or two, so they earn less than a full board of the same level. */
private fun Completion.scaled(base: Int) = when (kind) {
    GameMode.MINI_4 -> base / 5
    GameMode.MINI_6 -> base / 2
    else -> base
}

/**
 * The games that count for rewards. Winning the same shared puzzle again earns nothing, whether it
 * came from a code or was the player's own. A challenge or stage won on two devices counts once.
 */
fun rewarded(history: List<Completion>): List<Completion> {
    val seen = HashSet<Any>()
    return history.filter {
        when {
            !it.won -> true
            it.mode == GameMode.DAILY || it.mode == GameMode.JOURNEY -> seen.add(Triple(it.mode, it.dailyDate, it.stage))
            it.seed == NO_SEED -> true
            else -> seen.add(Triple(it.kind, it.difficulty, it.seed)) || it.mode != GameMode.CHALLENGE
        }
    }
}

/** XP for one game: the difficulty's base plus percentage bonuses, which add up. */
fun xpFor(c: Completion): Int {
    if (!c.counts) return 0
    val percent = 100 +
        (if (c.mistakes == 0) NO_MISTAKES_BONUS else 0) +
        (if (c.hints == 0) NO_HINTS_BONUS else 0) +
        (if (c.mode == GameMode.DAILY) DAILY_BONUS else 0)
    return (c.scaled(c.difficulty.baseXp) * percent + 50) / 100
}

fun coinsFor(c: Completion): Int =
    if (!c.counts) 0 else c.scaled(c.difficulty.baseCoins) + if (c.mode == GameMode.DAILY) DAILY_COINS else 0

/** Total XP needed to reach [level]. Each level needs 100 XP more than the one before. */
fun xpForLevel(level: Int): Int = 50 * level * (level - 1)

fun levelFor(xp: Int): Int {
    var level = 1
    while (xpForLevel(level + 1) <= xp) level++
    return level
}

enum class Rank(val label: String, val level: Int) {
    BEGINNER("Beginner", 1),
    NOVICE("Novice", 5),
    SKILLED("Skilled", 10),
    EXPERT("Expert", 20),
    MASTER("Master", 30),
    GRANDMASTER("Grandmaster", 40),
    LEGEND("Legend", 50),
}

fun rankFor(level: Int): Rank = Rank.entries.last { level >= it.level }

// ---- Missions ----

private val Completion.flawless get() = counts && mistakes == 0

/** An objective over the games of one day or one week. */
enum class Mission(val label: String, val target: Int, val progress: (List<Completion>) -> Int) {
    DAILY_DONE("Complete the daily challenge", 1, { g -> g.count { it.counts && it.mode == GameMode.DAILY } }),
    WIN_TWO("Finish 2 puzzles", 2, { g -> g.count { it.counts } }),
    WIN_THREE("Finish 3 puzzles", 3, { g -> g.count { it.counts } }),
    NO_MISTAKES("Finish a puzzle without mistakes", 1, { g -> g.count { it.flawless } }),
    NO_HINTS("Finish a puzzle without hints", 1, { g -> g.count { it.counts && it.hints == 0 } }),
    QUICK("Finish a puzzle in under 10 minutes", 1, { g -> g.count { it.counts && it.seconds < 600 } }),

    WEEK_TEN("Finish 10 puzzles", 10, { g -> g.count { it.counts } }),
    WEEK_DAILIES("Complete 5 daily challenges", 5, { g -> g.count { it.counts && it.mode == GameMode.DAILY } }),
    WEEK_FLAWLESS("Finish 5 puzzles without mistakes", 5, { g -> g.count { it.flawless } }),
    WEEK_NO_HINTS("Finish 6 puzzles without hints", 6, { g -> g.count { it.counts && it.hints == 0 } }),
}

data class MissionProgress(val mission: Mission, val done: Int) {
    val complete get() = done >= mission.target
}

const val DAILY_MISSION_XP = 30
const val DAILY_MISSION_COINS = 10
const val WEEKLY_MISSION_XP = 200
const val WEEKLY_MISSION_COINS = 60

private val DAILY_POOL = Mission.entries.filter { it < Mission.WEEK_TEN }
private val WEEKLY_POOL = Mission.entries.filter { it >= Mission.WEEK_TEN }

/** Three missions for a date. Only one of the two "finish n puzzles" missions can appear. */
fun dailyMissions(day: Long): List<Mission> {
    val pool = DAILY_POOL.toMutableList()
    val random = Random(day * 104_729)
    pool.remove(if (random.nextBoolean()) Mission.WIN_TWO else Mission.WIN_THREE)
    pool.shuffle(random)
    return pool.take(3).sorted()
}

/** Monday of the week that contains [day]. */
fun weekStart(day: Long): Long =
    LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()

/** Two missions for the week that contains [day]. */
fun weeklyMissions(day: Long): List<Mission> {
    val pool = WEEKLY_POOL.toMutableList()
    pool.shuffle(Random(weekStart(day) * 15_485_863))
    return pool.take(2).sorted()
}

fun dailyMissionProgress(history: List<Completion>, day: Long): List<MissionProgress> {
    val games = history.filter { it.day == day }
    return dailyMissions(day).map { MissionProgress(it, it.progress(games).coerceAtMost(it.target)) }
}

fun weeklyMissionProgress(history: List<Completion>, day: Long): List<MissionProgress> {
    val start = weekStart(day)
    val games = history.filter { it.day in start..start + 6 }
    return weeklyMissions(day).map { MissionProgress(it, it.progress(games).coerceAtMost(it.target)) }
}

// ---- Trophies and badges ----

/** Months in which every daily challenge was completed. */
fun monthlyTrophies(history: List<Completion>): List<YearMonth> =
    completedDailies(history)
        .groupingBy { YearMonth.from(LocalDate.ofEpochDay(it)) }.eachCount()
        .filter { (month, count) -> count == month.lengthOfMonth() }
        .keys.sorted()

/** What a badge needs to know. */
class BadgeFacts(history: List<Completion>, stats: Stats) {
    val games = history.filter { it.mode != GameMode.ZEN }
    val won = maxOf(stats.won, games.count { it.won })
    val flawless = maxOf(stats.flawless, games.count { it.flawless })
    val dayStreak = dayStreak(history, Long.MAX_VALUE).best
    val monthlyTrophies = monthlyTrophies(history).size
    val perfectRun = run {
        var run = 0
        games.maxOfOrNull { run = if (it.flawless) run + 1 else 0; run } ?: 0
    }
}

enum class Badge(val label: String, val description: String, val target: Int, val progress: (BadgeFacts) -> Int) {
    FIRST_WIN("First Steps", "Finish your first puzzle", 1, { it.won }),
    ON_FIRE("On Fire", "Reach a 7-day streak", 7, { it.dayStreak }),
    SHARPSHOOTER("Sharpshooter", "Win 10 games in a row without mistakes", 10, { it.perfectRun }),
    SPEED_DEMON("Speed Demon", "Finish a full-size Medium puzzle in under 3 minutes", 1, { f ->
        f.games.count { it.won && it.difficulty == Difficulty.MEDIUM && it.kind != GameMode.MINI_6 && it.seconds < 180 }
    }),
    PERFECTIONIST("Perfectionist", "Finish 50 puzzles without mistakes", 50, { it.flawless }),
    MONTHLY_CHAMPION("Monthly Champion", "Complete every daily challenge in a month", 1, { it.monthlyTrophies }),
    GENIUS("Genius", "Finish an Extreme puzzle without hints", 1, { f ->
        f.games.count { it.won && it.difficulty == Difficulty.EXTREME && it.hints == 0 }
    }),
    GRANDMASTER("Grandmaster", "Finish 1,000 puzzles", 1000, { it.won }),
    UNSTOPPABLE("Unstoppable", "Reach a 365-day streak", 365, { it.dayStreak }),
}

// ---- Themes ----

/** Saved data uses the names, so never rename an entry. */
enum class Palette(val label: String, val cost: Int) {
    CLASSIC("Classic", 0),
    AMOLED("AMOLED", 0),
    PAPER("Paper", 0),
    OCEAN("Ocean", 150),
    FOREST("Forest", 150),
    SUNSET("Sunset", 300),
    ROSE("Rose", 300),
}

// ---- Everything together ----

data class Progression(
    val xp: Int = 0,
    val coinsEarned: Int = 0,
    val badges: Set<Badge> = emptySet(),
    val trophies: List<YearMonth> = emptyList(),
) {
    val level get() = levelFor(xp)
    val rank get() = rankFor(level)
}

/**
 * [wins] holds every classic win, including those from before games were recorded one by one.
 * Those older wins earn their base XP.
 */
fun progression(allGames: List<Completion>, stats: Stats, wins: Map<Difficulty, Int>): Progression {
    val history = rewarded(allGames)
    var xp = history.sumOf(::xpFor)
    var coins = history.sumOf(::coinsFor)
    for (d in Difficulty.entries) {
        val recorded = history.count { it.won && it.mode == GameMode.CLASSIC && it.difficulty == d }
        xp += ((wins[d] ?: 0) - recorded).coerceAtLeast(0) * d.baseXp
    }
    for ((day, games) in history.groupBy { it.day }) {
        val done = dailyMissions(day).count { it.progress(games) >= it.target }
        xp += done * DAILY_MISSION_XP
        coins += done * DAILY_MISSION_COINS
    }
    for ((week, games) in history.groupBy { weekStart(it.day) }) {
        val done = weeklyMissions(week).count { it.progress(games) >= it.target }
        xp += done * WEEKLY_MISSION_XP
        coins += done * WEEKLY_MISSION_COINS
    }
    val facts = BadgeFacts(history, stats)
    return Progression(xp, coins, Badge.entries.filterTo(HashSet()) { it.progress(facts) >= it.target }, monthlyTrophies(history))
}
