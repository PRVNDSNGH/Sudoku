package com.sudoku.game.game

const val MAX_MISTAKES = 3
const val MAX_HINTS = 3

/** Wins needed on a difficulty to unlock the next one. */
const val WINS_TO_UNLOCK = 3

/** Beginner and Easy are always open; every other level needs [WINS_TO_UNLOCK] wins on the previous one. */
fun isUnlocked(d: Difficulty, wins: Map<Difficulty, Int>): Boolean {
    if (d <= Difficulty.EASY) return true
    val prev = Difficulty.entries[d.ordinal - 1]
    return (wins[prev] ?: 0) >= WINS_TO_UNLOCK
}

/** One board cell. [notes] is a bitmask: bit n set means pencil mark n. */
data class Cell(
    val value: Int = 0,
    val given: Boolean = false,
    val notes: Int = 0,
)

/** Each mode keeps its own unfinished game. Saved data uses the names, so never rename an entry. */
enum class GameMode {
    CLASSIC,

    /** One shared puzzle per date. */
    DAILY,

    /** No timer, no mistake limit, and no effect on records, unlocks or win streaks. */
    ZEN,

    /** The puzzle must be finished before [timeLimit] runs out. */
    TIME_ATTACK,

    /** Puzzle after puzzle on one set of lives and hints. */
    SURVIVAL,

    /** Numbered stages that get harder. */
    JOURNEY,

    /** Small boards without a difficulty ladder. */
    MINI_4,
    MINI_6,

    /** Both long diagonals hold every number too. */
    DIAGONAL,

    /** Cages with sums, and few or no numbers to start with. */
    KILLER,

    /** A puzzle from another player's code, played to beat their result. */
    CHALLENGE,
}

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Day"), DARK("Night") }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val palette: Palette = Palette.CLASSIC,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val dailyReminder: Boolean = false,
    val streakReminder: Boolean = false,
    /** Reminder times, in minutes after midnight. */
    val dailyReminderAt: Int = 9 * 60,
    val streakReminderAt: Int = 20 * 60,
    val showTimer: Boolean = true,
    val mistakeLimit: Boolean = true,
    val showWrong: Boolean = true,
    val highlightPeers: Boolean = true,
    val highlightSame: Boolean = true,
    val autoRemoveNotes: Boolean = true,
    /** Whether to sync with Google Play Games. */
    val playGames: Boolean = false,
)

data class Stats(
    val won: Int = 0,
    val lost: Int = 0,
    val flawless: Int = 0,
    val totalSeconds: Long = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
) {
    val averageSeconds: Long get() = if (won == 0) 0 else totalSeconds / won
}

enum class GameStatus { PLAYING, WON, LOST }

const val NO_SEED = -1L

/** Another player's result on the same puzzle. */
data class Rival(val won: Boolean, val seconds: Long, val mistakes: Int, val hints: Int)

/** What the menu shows about an unfinished game. */
data class SaveInfo(val difficulty: Difficulty, val elapsed: Long, val dailyDate: Long, val stage: Int, val kind: GameMode)

/** What the game that just ended earned, for the win screen. */
data class Reward(
    val xp: Int,
    val coins: Int,
    val levelUp: Int?,
    val rankUp: Rank?,
    val badges: List<Badge>,
    val monthlyTrophy: Boolean,
)

data class GameUiState(
    val inGame: Boolean = false,
    val loading: Boolean = false,
    val mode: GameMode = GameMode.CLASSIC,
    val dailyDate: Long = NO_DATE,
    val stage: Int = 0,
    /** Lives left in Survival. */
    val lives: Int = SURVIVAL_LIVES,
    val difficulty: Difficulty = Difficulty.EASY,
    /** Whose rules the board follows. Differs from [mode] only in [GameMode.CHALLENGE]. */
    val kind: GameMode = mode.board,
    val layout: Layout = Layout.STANDARD,
    /** Makes this puzzle again with [seededPuzzle], or [NO_SEED] when it cannot be shared. */
    val seed: Long = NO_SEED,
    /** The result to beat in [GameMode.CHALLENGE]. */
    val rival: Rival? = null,
    val cells: List<Cell> = List(81) { Cell() },
    val solution: List<Int> = List(81) { 0 },
    val selected: Int = -1,
    val notesMode: Boolean = false,
    val mistakes: Int = 0,
    val hintsLeft: Int = MAX_HINTS,
    val hintsAtStart: Int = MAX_HINTS,
    /** The explanation on screen, if any. */
    val hint: Hint? = null,
    val elapsed: Long = 0,
    val paused: Boolean = false,
    val status: GameStatus = GameStatus.PLAYING,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val newRecord: Boolean = false,
    /** Seconds cut from the previous best time, when there was one. */
    val recordGain: Long = 0,
    val reward: Reward? = null,
    val bestTimes: Map<Difficulty, Long> = emptyMap(),
    val wins: Map<Difficulty, Int> = emptyMap(),
    val justUnlocked: Difficulty? = null,
    val settings: Settings = Settings(),
    val showSettings: Boolean = false,
    val showStats: Boolean = false,
    val showCalendar: Boolean = false,
    val showRewards: Boolean = false,
    val showJourney: Boolean = false,
    val showVariants: Boolean = false,
    val showAcademy: Boolean = false,
    val lesson: Technique? = null,
    val lessonsDone: Set<Technique> = emptySet(),
    val sync: SyncStatus = SyncStatus.OFF,
    /** The finished game being reviewed. */
    val review: Review? = null,
    /** The Survival run to carry on with, when it is between two rounds. */
    val survivalRun: SurvivalRun? = null,
    val stats: Stats = Stats(),
    val history: List<Completion> = emptyList(),
    val progression: Progression = Progression(),
    val dayStreak: DayStreak = DayStreak(0, 0, 0),
    val ownedPalettes: Set<Palette> = emptySet(),
    val saves: Map<GameMode, SaveInfo> = emptyMap(),
    val today: Long = 0,
    val dailySince: Long = 0,
) {
    val mistakesLimited: Boolean get() = settings.mistakeLimit && mode != GameMode.ZEN && mode != GameMode.SURVIVAL

    /** Seconds left in Time Attack, or null in modes without a limit. */
    val timeLeft: Long? get() = if (mode == GameMode.TIME_ATTACK) (difficulty.timeLimit - elapsed).coerceAtLeast(0) else null

    /** Coins earned minus the price of every theme bought. Two devices can spend the same coins before they sync, hence the floor. */
    val coins: Int get() = (progression.coinsEarned - ownedPalettes.sumOf { it.cost }).coerceAtLeast(0)

    fun owns(p: Palette) = p.cost == 0 || p in ownedPalettes

    /** A game with this player's progress and settings but nothing on the board. */
    fun blank() = GameUiState(
        bestTimes = bestTimes, wins = wins, settings = settings, stats = stats,
        history = history, progression = progression, dayStreak = dayStreak, ownedPalettes = ownedPalettes, saves = saves,
        survivalRun = survivalRun, today = today, dailySince = dailySince, lessonsDone = lessonsDone, sync = sync,
    )
}
