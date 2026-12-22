@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sudoku.game.ui

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import com.sudoku.game.game.timeLimit
import com.sudoku.game.game.recommendedDifficulty
import com.sudoku.game.game.journeyCleared
import com.sudoku.game.game.bestSurvivalRound
import com.sudoku.game.game.SURVIVAL_LIVES
import com.sudoku.game.game.PICKED_MODES
import com.sudoku.game.game.JOURNEY_STAGES
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sudoku.game.game.Cell
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.GameStatus
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.Haptic
import com.sudoku.game.game.MAX_MISTAKES
import com.sudoku.game.game.Reward
import com.sudoku.game.game.WINS_TO_UNLOCK
import com.sudoku.game.game.completedDailies
import com.sudoku.game.game.dailyDifficulty
import com.sudoku.game.game.dailyMissionProgress
import com.sudoku.game.game.isUnlocked
import com.sudoku.game.game.isPeer
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun SudokuApp(vm: GameViewModel) {
    val state by vm.state.collectAsState()
    BackHandler(enabled = state.inGame) { vm.backToMenu() }
    BackHandler(enabled = state.showJourney && !state.inGame) { vm.closeJourney() }
    BackHandler(enabled = state.showRewards && !state.inGame) { vm.closeRewards() }
    BackHandler(enabled = state.showCalendar && !state.inGame) { vm.closeCalendar() }
    BackHandler(enabled = state.showStats) { vm.closeStats() }
    BackHandler(enabled = state.showSettings) { vm.closeSettings() }

    val view = LocalView.current
    LaunchedEffect(vm, view) { vm.haptics.collect { view.play(it) } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.showSettings -> SettingsScreen(state, vm)
                state.showStats -> StatsScreen(state, vm)
                state.inGame -> GameScreen(state, vm)
                state.showCalendar -> CalendarScreen(state, vm)
                state.showJourney -> JourneyScreen(state, vm)
                state.showRewards -> RewardsScreen(state, vm)
                else -> MenuScreen(state, vm)
            }
        }
    }
}

/** Uses the system's touch feedback, which needs no permission and follows the phone's own setting. */
private fun View.play(kind: Haptic) {
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    performHapticFeedback(
        when (kind) {
            Haptic.TAP -> HapticFeedbackConstants.KEYBOARD_TAP
            Haptic.ERROR -> if (modern) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            Haptic.WIN -> if (modern) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        },
    )
}

// ---------------------------------------------------------------- Menu

@Composable
private fun MenuScreen(state: GameUiState, vm: GameViewModel) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.background)),
        ),
    ) {
        MenuContent(state, vm, Modifier.align(Alignment.TopCenter).padding(top = 56.dp))
        Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            IconButton(onClick = vm::openCalendar) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = "Challenge calendar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = vm::openStats) {
                Icon(Icons.Filled.BarChart, contentDescription = "Statistics", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = vm::openSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MenuContent(state: GameUiState, vm: GameViewModel, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    var mode by rememberSaveable { mutableStateOf(GameMode.CLASSIC) }
    var replacing by rememberSaveable { mutableStateOf<Difficulty?>(null) }
    Column(
        modifier.widthIn(max = 480.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Sudoku",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.ExtraBold,
            color = colors.primary,
        )
        Text(
            "Clear the board, unlock the next level",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        LevelCard(state, vm)
        Spacer(Modifier.height(12.dp))
        DailyCard(state, vm)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val cleared = remember(state.history) { journeyCleared(state.history) }
            ModeCard(Icons.Filled.Map, "Journey", "Stage ${minOf(cleared + 1, JOURNEY_STAGES)} of $JOURNEY_STAGES", Modifier.weight(1f), vm::openJourney)
            val round = state.saves[GameMode.SURVIVAL]?.stage ?: state.survivalRun?.round
            val best = remember(state.history) { bestSurvivalRound(state.history) }
            ModeCard(
                Icons.Filled.Favorite, "Survival",
                when {
                    round != null -> "Continue round $round"
                    best > 0 -> "Best: round $best"
                    else -> "$SURVIVAL_LIVES lives, endless puzzles"
                },
                Modifier.weight(1f), vm::playSurvival,
            )
        }
        Spacer(Modifier.height(12.dp))

        for (m in PICKED_MODES) {
            val save = state.saves[m] ?: continue
            Button(
                onClick = { vm.continueGame(m) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Continue  ·  ${save.difficulty.label}  ·  " + when (m) {
                        GameMode.ZEN -> "Zen"
                        GameMode.TIME_ATTACK -> "${formatTime(save.difficulty.timeLimit - save.elapsed)} left"
                        else -> formatTime(save.elapsed)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(8.dp))

        Text(
            "NEW GAME",
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
            modifier = Modifier.align(Alignment.Start).padding(start = 4.dp, bottom = 8.dp),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            PICKED_MODES.forEachIndexed { i, m ->
                SegmentedButton(selected = mode == m, onClick = { mode = m }, shape = SegmentedButtonDefaults.itemShape(i, PICKED_MODES.size), icon = {}) {
                    Text(m.label, maxLines = 1)
                }
            }
        }
        val about = when (mode) {
            GameMode.ZEN -> "No timer and no mistake limit. Zen games do not count towards unlocks or records."
            GameMode.TIME_ATTACK -> "Finish before the clock runs out: 5 minutes for Beginner, up to 40 for Extreme."
            else -> null
        }
        if (about != null) {
            Text(
                about,
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(12.dp))
        val recommended = remember(state.history, state.wins) { recommendedDifficulty(state.history, state.wins) }
        Difficulty.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { d -> DifficultyCard(d, state, d == recommended, Modifier.weight(1f)) { if (mode in state.saves) replacing = d else vm.newGame(mode, d) } }
            }
            Spacer(Modifier.height(12.dp))
        }

        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { runCatching { uriHandler.openUri("https://prvndsngh.github.io/Sudoku/privacy.html") } }) {
            Text("Privacy policy", style = MaterialTheme.typography.labelMedium)
        }
    }

    replacing?.let { d ->
        AlertDialog(
            onDismissRequest = { replacing = null },
            title = { Text("Start a new game?") },
            text = { Text("Your unfinished ${state.saves[mode]?.difficulty?.label.orEmpty()} game will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    replacing = null
                    vm.newGame(mode, d)
                }) { Text("New game") }
            },
            dismissButton = { TextButton(onClick = { replacing = null }) { Text("Cancel") } },
        )
    }
}

/** Opens the rewards screen, with a summary of level, coins and missions. */
@Composable
private fun LevelCard(state: GameUiState, vm: GameViewModel) {
    val missions = remember(state.history, state.today) { dailyMissionProgress(state.history, state.today) }
    Card(
        onClick = vm::openRewards,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Gold, modifier = Modifier.size(24.dp))
                Text(
                    state.progression.rank.label, Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                )
                CoinCount(state.coins)
            }
            Spacer(Modifier.height(8.dp))
            LevelBar(state)
            Text(
                "Missions today: ${missions.count { it.complete }} of ${missions.size}",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val GameMode.label
    get() = when (this) {
        GameMode.CLASSIC -> "Classic"
        GameMode.DAILY -> "Daily"
        GameMode.ZEN -> "Zen"
        GameMode.TIME_ATTACK -> "Timed"
        GameMode.SURVIVAL -> "Survival"
        GameMode.JOURNEY -> "Journey"
    }

@Composable
private fun ModeCard(icon: ImageVector, title: String, detail: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = colors.primary)
            Text(title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun DailyCard(state: GameUiState, vm: GameViewModel) {
    val colors = MaterialTheme.colorScheme
    val done = remember(state.history, state.today) { state.today in completedDailies(state.history) }
    val streak = state.dayStreak.current
    val started = state.saves[GameMode.DAILY]?.dailyDate == state.today
    Card(
        onClick = if (done) vm::openCalendar else vm::playDaily,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (done) Icons.Filled.CheckCircle else Icons.Filled.CalendarMonth,
                contentDescription = null,
                tint = if (done) difficultyColor(1) else colors.primary,
                modifier = Modifier.size(36.dp),
            )
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Daily challenge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    shortDate(state.today) + "  ·  " + when {
                        done -> "Completed"
                        started -> "Continue"
                        else -> dailyDifficulty(state.today).label
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                tint = if (streak > 0) Color(0xFFFB8C00) else colors.outlineVariant,
                modifier = Modifier.size(22.dp),
            )
            Text(dayCount(streak), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

private fun shortDate(epochDay: Long, pattern: String = "d MMMM"): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern(pattern))

@Composable
private fun DifficultyCard(d: Difficulty, state: GameUiState, recommended: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val unlocked = isUnlocked(d, state.wins)
    val accent = difficultyColor(d.ordinal)
    val prev = Difficulty.entries.getOrNull(d.ordinal - 1)
    val prevWins = prev?.let { (state.wins[it] ?: 0).coerceAtMost(WINS_TO_UNLOCK) } ?: 0

    Card(
        onClick = onClick,
        enabled = unlocked,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = colors.surface,
            disabledContainerColor = colors.surface.copy(alpha = 0.55f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (unlocked) 4.dp else 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().height(116.dp).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Little difficulty meter: one bar per level, filled up to this one.
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    for (i in 0 until Difficulty.entries.size) {
                        Box(
                            Modifier.width(6.dp).height((8 + i * 5).dp).clip(RoundedCornerShape(2.dp))
                                .background(if (i <= d.ordinal && unlocked) accent else colors.outlineVariant),
                        )
                    }
                }
                if (recommended) {
                    Text("For you", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.primary)
                }
                if (!unlocked) {
                    Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                d.label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (unlocked) colors.onSurface else colors.onSurfaceVariant,
            )
            if (unlocked) {
                val w = state.wins[d] ?: 0
                val best = state.bestTimes[d]?.let { "  ·  ${formatTime(it)}" }.orEmpty()
                Text(
                    (if (w == 1) "1 win" else "$w wins") + best,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                Text(
                    "Win $WINS_TO_UNLOCK ${prev?.label}  ($prevWins/$WINS_TO_UNLOCK)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { prevWins / WINS_TO_UNLOCK.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    color = difficultyColor(d.ordinal - 1),
                    trackColor = colors.outlineVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Game

@Composable
private fun GameScreen(state: GameUiState, vm: GameViewModel) {
    Column(
        Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopBar(state, vm)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            SudokuBoard(state, onSelect = vm::select)
            if (state.paused) PausedOverlay(onResume = vm::resume)
        }
        Spacer(Modifier.height(20.dp))
        ActionRow(state, vm)
        Spacer(Modifier.height(16.dp))
        NumberPad(state, onNumber = vm::input)
    }

    when (state.status) {
        GameStatus.WON -> WinOverlay(state, vm)
        GameStatus.LOST -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Game over") },
            text = {
                Text(
                    when {
                        state.timeLeft == 0L -> "The time ran out."
                        state.mode == GameMode.SURVIVAL -> "You ran out of lives in round ${state.stage}. Your best is round ${bestSurvivalRound(state.history)}."
                        else -> "You made $MAX_MISTAKES mistakes."
                    },
                )
            },
            confirmButton = { TextButton(onClick = { vm.playAgain() }) { 
                Text(
                    when (state.mode) {
                        GameMode.DAILY, GameMode.JOURNEY -> "Try again"
                        GameMode.SURVIVAL -> "New run"
                        else -> "New game"
                    },
                )
             } },
            dismissButton = { TextButton(onClick = vm::backToMenu) { Text("Menu") } },
        )
        GameStatus.PLAYING -> Unit
    }
}

@Composable
private fun TopBar(state: GameUiState, vm: GameViewModel) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = vm::backToMenu) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Menu")
        }
        Stat(
            when (state.mode) {
                GameMode.CLASSIC -> "Difficulty"
                GameMode.DAILY -> shortDate(state.dailyDate, "d MMM")
                GameMode.JOURNEY -> "Stage ${state.stage}"
                GameMode.SURVIVAL -> "Round ${state.stage}"
                else -> state.mode.label
            },
            state.difficulty.label, Modifier.weight(1.2f), difficultyColor(state.difficulty.ordinal),
        )
        if (state.mode != GameMode.ZEN) {
            if (state.mode == GameMode.SURVIVAL) {
                Stat("Lives", "${state.lives}", Modifier.weight(1f), if (state.lives == 1) colors.error else colors.onSurface)
            } else {
                Stat(
                    "Mistakes",
                    if (state.mistakesLimited) "${state.mistakes}/$MAX_MISTAKES" else "${state.mistakes}",
                    Modifier.weight(1f),
                    if (state.mistakes > 0) colors.error else colors.onSurface,
                )
            }
            val left = state.timeLeft
            if (left != null) {
                Stat("Time left", formatTime(left), Modifier.weight(1f), if (left < 60) colors.error else colors.onSurface)
            } else if (state.settings.showTimer) Stat("Time", formatTime(state.elapsed), Modifier.weight(1f), colors.onSurface)
        }
        IconButton(
            onClick = { if (state.paused) vm.resume() else vm.pause() },
            modifier = Modifier.clip(CircleShape).background(colors.surfaceVariant),
        ) {
            Icon(
                if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = if (state.paused) "Resume" else "Pause",
            )
        }
        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, valueColor: Color) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

// ---------------------------------------------------------------- Board

@Composable
private fun SudokuBoard(state: GameUiState, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val thick = colors.onSurface
    val thin = colors.outlineVariant
    val selectedValue = if (state.selected >= 0) state.cells[state.selected].value else 0

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(colors.surface)
            .border(2.dp, thick)
            .drawWithContent {
                drawContent()
                val step = size.width / 9f
                for (i in 1..8) {
                    val isBox = i % 3 == 0
                    val color = if (isBox) thick else thin
                    val width = if (isBox) 2.dp.toPx() else 1.dp.toPx()
                    val p = i * step
                    drawLine(color, Offset(p, 0f), Offset(p, size.height), width)
                    drawLine(color, Offset(0f, p), Offset(size.width, p), width)
                }
            },
    ) {
        val cellSize = maxWidth / 9
        val density = LocalDensity.current
        val valueSize = with(density) { (cellSize * 0.58f).toSp() }
        val noteSize = with(density) { (cellSize * 0.24f).toSp() }

        Column(Modifier.fillMaxSize()) {
            for (r in 0 until 9) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (c in 0 until 9) {
                        val i = r * 9 + c
                        CellView(
                            cell = state.cells[i],
                            index = i,
                            state = state,
                            selectedValue = selectedValue,
                            valueSize = valueSize,
                            noteSize = noteSize,
                            onClick = { onSelect(i) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CellView(
    cell: Cell,
    index: Int,
    state: GameUiState,
    selectedValue: Int,
    valueSize: TextUnit,
    noteSize: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val sel = state.selected
    val st = state.settings
    val wrong = st.showWrong && cell.value != 0 && !cell.given && cell.value != state.solution[index]

    val background = when {
        index == sel -> colors.primary.copy(alpha = 0.40f)
        wrong -> colors.error.copy(alpha = 0.14f)
        st.highlightSame && selectedValue != 0 && cell.value == selectedValue -> colors.primary.copy(alpha = 0.24f)
        st.highlightPeers && sel >= 0 && isPeer(sel, index) -> colors.primary.copy(alpha = 0.10f)
        else -> Color.Transparent
    }

    Box(modifier.background(background).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (cell.value != 0) {
            Text(
                cell.value.toString(),
                fontSize = valueSize,
                lineHeight = valueSize,
                fontWeight = if (cell.given) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    cell.given -> colors.onSurface
                    wrong -> colors.error
                    else -> colors.primary
                },
            )
        } else if (cell.notes != 0) {
            NotesGrid(cell.notes, noteSize, selectedValue)
        }
    }
}

@Composable
private fun NotesGrid(notes: Int, size: TextUnit, highlight: Int) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(1.dp)) {
        for (r in 0..2) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0..2) {
                    val n = r * 3 + c + 1
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if ((notes and (1 shl n)) != 0) {
                            Text(
                                n.toString(),
                                fontSize = size,
                                lineHeight = size,
                                color = if (n == highlight) colors.primary else colors.onSurfaceVariant,
                                fontWeight = if (n == highlight) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PausedOverlay(onResume: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(colors.surfaceVariant).clickable(onClick = onResume),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(64.dp), tint = colors.primary)
            Text("Paused — tap to resume", style = MaterialTheme.typography.titleMedium)
        }
    }
}

// ---------------------------------------------------------------- Controls

@Composable
private fun ActionRow(state: GameUiState, vm: GameViewModel) {
    Row(Modifier.fillMaxWidth()) {
        ActionButton(Icons.AutoMirrored.Filled.Undo, "Undo", onClick = vm::undo, enabled = state.canUndo)
        ActionButton(Icons.AutoMirrored.Filled.Redo, "Redo", onClick = vm::redo, enabled = state.canRedo)
        ActionButton(Icons.Filled.Clear, "Erase", onClick = vm::erase)
        ActionButton(
            Icons.Filled.Edit, "Notes", onClick = vm::toggleNotes,
            active = state.notesMode, badge = if (state.notesMode) "ON" else "OFF",
        )
        ActionButton(Icons.Filled.AutoFixHigh, "Auto", onClick = vm::autoNotes)
        ActionButton(
            Icons.Filled.Lightbulb, "Hint", onClick = vm::hint,
            enabled = state.hintsLeft > 0, badge = state.hintsLeft.toString(),
        )
    }
}

@Composable
private fun RowScope.ActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    badge: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        active -> colors.primary
        else -> colors.onSurfaceVariant
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        BadgedBox(badge = { if (badge != null) Badge { Text(badge) } }) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun NumberPad(state: GameUiState, onNumber: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val placed = IntArray(10)
    state.cells.forEachIndexed { i, c ->
        if (c.value != 0 && c.value == state.solution[i]) placed[c.value]++
    }

    Row(Modifier.fillMaxWidth()) {
        for (n in 1..9) {
            val left = 9 - placed[n]
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(0.8f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = left > 0) { onNumber(n) },
                contentAlignment = Alignment.Center,
            ) {
                if (left > 0) {
                    Text(
                        n.toString(),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Light,
                        color = if (state.notesMode) colors.onSurfaceVariant else colors.primary,
                    )
                }
            }
        }
    }
}

internal fun formatTime(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

@Composable
private fun WinOverlay(state: GameUiState, vm: GameViewModel) {
    val best = state.bestTimes[state.difficulty]
    val streak = state.dayStreak.current
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF3F51B5), Color(0xFF1A237E))))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        // A beaten record gets a bigger celebration than an ordinary win.
        val beaten = state.recordGain > 0
        Confetti(count = if (beaten) 130 else 60)
        Column(Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (beaten) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(72.dp))
            }
            Text(
                when {
                    beaten -> "New Record!"
                    state.mode == GameMode.DAILY -> "Challenge Completed!"
                    state.mode == GameMode.JOURNEY -> "Stage ${state.stage} Cleared!"
                    state.mode == GameMode.SURVIVAL -> "Round ${state.stage} Cleared!"
                    else -> "Level Completed!"
                },
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${state.difficulty.label}  ·  " + if (state.mode == GameMode.ZEN) "Zen" else formatTime(state.elapsed),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            if (state.newRecord) {
                Text(if (beaten) "${formatTime(state.recordGain)} faster than before" else "First best time!", style = MaterialTheme.typography.titleMedium, color = Color(0xFFFFC107), fontWeight = FontWeight.Bold)
            } else if (best != null && state.mode == GameMode.CLASSIC) {
                Text("Best ${formatTime(best)}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f))
            }
            state.justUnlocked?.let {
                Spacer(Modifier.height(16.dp))
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.18f)),
                ) {
                    Text(
                        "${it.label} unlocked!",
                        Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            state.reward?.takeIf { it.xp > 0 }?.let { RewardSummary(it) }
            if (state.mode == GameMode.SURVIVAL) {
                val lives = state.survivalRun?.lives ?: 0
                Text(
                    (if (lives == 1) "1 life left" else "$lives lives left") + if (lives > state.lives) ", 1 earned back" else "",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = Color.White,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Day streak $streak  ·  ${state.stats.won} games won",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = { if (state.mode == GameMode.DAILY) vm.finishDaily() else vm.playAgain() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF3F51B5)),
            ) {
                Text(
                    when (state.mode) {
                        GameMode.DAILY -> "See calendar"
                        GameMode.SURVIVAL -> "Next round"
                        GameMode.JOURNEY -> if (state.stage < JOURNEY_STAGES) "Next stage" else "Finish"
                        else -> "New Game"
                    },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                )
            }
            TextButton(onClick = vm::backToMenu) { Text("Menu", color = Color.White) }
        }
    }
}

@Composable
private fun RewardSummary(reward: Reward) {
    val gold = Color(0xFFFFC107)
    Spacer(Modifier.height(16.dp))
    Text(
        "+${reward.xp} XP  ·  +${reward.coins} coins",
        style = MaterialTheme.typography.titleLarge, color = gold, fontWeight = FontWeight.Bold,
    )
    val news = listOfNotNull(
        reward.levelUp?.let { "You reached level $it" },
        reward.rankUp?.let { "New rank: ${it.label}" },
        "Monthly trophy won".takeIf { reward.monthlyTrophy },
    ) + reward.badges.map { "Badge earned: ${it.label}" }
    news.forEach {
        Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center)
    }
}
