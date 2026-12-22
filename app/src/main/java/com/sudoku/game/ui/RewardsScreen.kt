package com.sudoku.game.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.Badge
import com.sudoku.game.game.BadgeFacts
import com.sudoku.game.game.DAILY_MISSION_COINS
import com.sudoku.game.game.DAILY_MISSION_XP
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.MissionProgress
import com.sudoku.game.game.Rank
import com.sudoku.game.game.WEEKLY_MISSION_COINS
import com.sudoku.game.game.WEEKLY_MISSION_XP
import com.sudoku.game.game.dailyMissionProgress
import com.sudoku.game.game.weeklyMissionProgress
import com.sudoku.game.game.xpForLevel
import java.time.format.DateTimeFormatter

internal val Gold = Color(0xFFF9A825)

@Composable
fun RewardsScreen(state: GameUiState, vm: GameViewModel) {
    val colors = MaterialTheme.colorScheme
    val p = state.progression
    val facts = remember(state.history, state.stats) { BadgeFacts(state.history, state.stats) }
    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeRewards) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Rewards", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            CoinCount(state.coins)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel {
                Text(p.rank.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LevelBar(state)
                Rank.entries.getOrNull(p.rank.ordinal + 1)?.let {
                    Text(
                        "Reach level ${it.level} to become ${it.label}",
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            val games = LocalPlayGames.current
            if (games != null && state.settings.playGames) {
                Heading("LEADERBOARDS")
                Panel { LeaderboardButtons(games) }
            }

            Heading("TODAY'S MISSIONS", "$DAILY_MISSION_XP XP and $DAILY_MISSION_COINS coins each")
            Panel { dailyMissionProgress(state.history, state.today).forEach { MissionRow(it) } }
            Heading("THIS WEEK", "$WEEKLY_MISSION_XP XP and $WEEKLY_MISSION_COINS coins each")
            Panel { weeklyMissionProgress(state.history, state.today).forEach { MissionRow(it) } }

            Heading("MONTHLY TROPHIES")
            Panel {
                if (p.trophies.isEmpty()) {
                    Text(
                        "Complete every daily challenge from the first to the last day of a month to win its trophy.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                p.trophies.asReversed().forEach { month ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Gold, modifier = Modifier.size(28.dp))
                        Text(
                            month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                            Modifier.padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            Heading("BADGES", "${p.badges.size} of ${Badge.entries.size}")
            Panel { Badge.entries.forEach { BadgeRow(it, it in p.badges, it.progress(facts)) } }
            Text(
                "Zen games do not earn rewards.",
                Modifier.padding(start = 4.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** Level number with progress towards the next one. */
@Composable
internal fun LevelBar(state: GameUiState) {
    val p = state.progression
    val from = xpForLevel(p.level)
    val to = xpForLevel(p.level + 1)
    Row(Modifier.fillMaxWidth()) {
        Text("Level ${p.level}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(
            "${p.xp - from} / ${to - from} XP",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(6.dp))
    Bar((p.xp - from) / (to - from).toFloat())
}

@Composable
internal fun CoinCount(coins: Int) {
    Icon(Icons.Filled.MonetizationOn, contentDescription = "Coins", tint = Gold, modifier = Modifier.size(20.dp))
    Text("$coins", Modifier.padding(start = 4.dp, end = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun Bar(fraction: Float) {
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        drawStopIndicator = {},
    )
}

@Composable
private fun Heading(title: String, detail: String = "") {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp)) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = color)
        Text(detail, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp),
    ) { Column(Modifier.padding(16.dp)) { content() } }
}

@Composable
private fun MissionRow(m: MissionProgress) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (m.complete) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = if (m.complete) "Done" else "Not done",
            tint = if (m.complete) difficultyColor(1) else colors.outlineVariant,
        )
        Text(m.mission.label, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge)
        Text("${m.done}/${m.mission.target}", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun BadgeRow(badge: Badge, earned: Boolean, progress: Int) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (earned) Icons.Filled.MilitaryTech else Icons.Filled.Lock,
            contentDescription = if (earned) "Earned" else "Locked",
            tint = if (earned) Gold else colors.outlineVariant,
            modifier = Modifier.size(28.dp),
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(badge.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(badge.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (!earned && badge.target > 1) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Bar(progress / badge.target.toFloat()) }
                    Spacer(Modifier.width(10.dp))
                    Text("$progress/${badge.target}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}
