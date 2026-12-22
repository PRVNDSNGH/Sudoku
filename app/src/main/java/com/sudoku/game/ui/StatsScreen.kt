package com.sudoku.game.ui

import com.sudoku.game.game.VARIANTS
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import com.sudoku.game.game.bestSurvivalRound
import com.sudoku.game.game.journeyCleared
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.Difficulty
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.accuracy
import com.sudoku.game.game.completedDailies

@Composable
fun StatsScreen(state: GameUiState, vm: GameViewModel) {
    val st = state.stats
    val played = st.won + st.lost
    val winRate = if (played == 0) "–" else "${st.won * 100 / played}%"
    val history = state.history
    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeStats) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Statistics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Games played", played.toString())
            StatCard("Games won", st.won.toString())
            StatCard("Games lost", st.lost.toString())
            StatCard("Win rate", winRate)
            StatCard("Accuracy", accuracy(history)?.let { "$it%" } ?: "–")
            StatCard("Hints used", history.sumOf { it.hints }.toString())
            StatCard("Wins with no mistakes", st.flawless.toString())
            StatCard("Average time", if (st.won == 0) "–" else formatTime(st.averageSeconds))
            SectionTitle("PROGRESS")
            ProgressCharts(state)
            ActivityHeatmap(state)
            SectionTitle("STREAKS")
            StatCard("Current day streak", dayCount(state.dayStreak.current))
            StatCard("Best day streak", dayCount(state.dayStreak.best))
            StatCard("Current win streak", st.streak.toString())
            StatCard("Best win streak", st.bestStreak.toString())
            RecentGames(state, vm)
            SectionTitle("BY DIFFICULTY")
            Difficulty.entries.forEach { d ->
                val games = history.filter { it.mode == GameMode.CLASSIC && it.difficulty == d }
                val won = games.filter { it.won }
                val details = listOfNotNull(
                    "${games.size - won.size} lost".takeIf { games.isNotEmpty() },
                    state.bestTimes[d]?.let { "best ${formatTime(it)}" },
                    won.takeIf { it.isNotEmpty() }?.let { w -> "average ${formatTime(w.sumOf { it.seconds } / w.size)}" },
                )
                val wins = state.wins[d] ?: 0
                StatCard(
                    d.label,
                    if (wins == 1) "1 win" else "$wins wins",
                    accent = difficultyColor(d.ordinal),
                    detail = details.joinToString("  ·  "),
                )
            }
            SectionTitle("OTHER MODES")
            StatCard("Daily challenges completed", completedDailies(history).size.toString())
            history.filter { it.mode == GameMode.DAILY && it.won }.groupBy { it.difficulty }.toSortedMap().forEach { (d, games) ->
                StatCard("Best ${d.label} daily", formatTime(games.minOf { it.seconds }), accent = difficultyColor(d.ordinal))
            }
            StatCard("Journey stages cleared", journeyCleared(history).toString())
            StatCard("Best Survival round", bestSurvivalRound(history).toString())
            history.filter { it.mode == GameMode.TIME_ATTACK && it.won }.groupBy { it.difficulty }.toSortedMap().forEach { (d, games) ->
                StatCard("Best ${d.label} timed game", formatTime(games.minOf { it.seconds }), accent = difficultyColor(d.ordinal))
            }
            history.filter { it.mode in VARIANTS && it.won }.groupBy { it.mode }.toSortedMap().forEach { (mode, games) ->
                StatCard(mode.label, if (games.size == 1) "1 win" else "${games.size} wins", detail = "best ${formatTime(games.minOf { it.seconds })}")
            }
            StatCard("Friends' puzzles won", history.count { it.mode == GameMode.CHALLENGE && it.won }.toString())
            StatCard("Zen puzzles finished", history.count { it.mode == GameMode.ZEN }.toString())
            Text(
                "Accuracy, hints, day streaks, losses and averages by difficulty count from version 1.2.",
                Modifier.padding(start = 4.dp, top = 4.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The latest games that can be replayed. */
@Composable
private fun RecentGames(state: GameUiState, vm: GameViewModel) {
    val games = remember(state.history) { vm.reviewable().take(8) }
    if (games.isEmpty()) return
    SectionTitle("REPLAY A RECENT GAME")
    games.forEach { g ->
        StatCard(
            "${g.mode.label}  ·  ${g.difficulty.label}",
            if (g.mode == GameMode.ZEN) "" else formatTime(g.seconds),
            detail = (if (g.won) "Won" else "Lost") + "  ·  " + if (g.mistakes == 1) "1 mistake" else "${g.mistakes} mistakes",
            onClick = { vm.openReview(g) },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color? = null,
    detail: String = "",
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Row((if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = accent ?: colors.onSurface)
                if (detail.isNotEmpty()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
