package com.sudoku.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.JOURNEY_STAGES
import com.sudoku.game.game.journeyCleared
import com.sudoku.game.game.journeyDifficulty

@Composable
fun JourneyScreen(state: GameUiState, vm: GameViewModel) {
    val cleared = remember(state.history) { journeyCleared(state.history) }
    val next = cleared + 1
    val groups = remember { (1..JOURNEY_STAGES).groupBy(::journeyDifficulty) }
    // Open at the group being played: each earlier group takes one heading plus its stages.
    val first = groups.values.takeWhile { it.last() < next }.sumOf { it.size + 1 }
    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeJourney) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Journey", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("$cleared of $JOURNEY_STAGES cleared", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyVerticalGrid(
            GridCells.Fixed(5),
            Modifier.weight(1f),
            state = rememberLazyGridState(first.coerceAtMost(JOURNEY_STAGES)),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for ((difficulty, stages) in groups) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        difficulty.label,
                        Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = difficultyColor(difficulty.ordinal),
                    )
                }
                items(stages.size) { i -> StageCell(stages[i], next, difficultyColor(difficulty.ordinal)) }
            }
        }
        if (next <= JOURNEY_STAGES) {
            val started = state.saves[GameMode.JOURNEY]?.stage == next
            Button(
                onClick = vm::playJourney,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 56.dp),
                shape = RoundedCornerShape(18.dp),
            ) { Text(if (started) "Continue stage $next" else "Play stage $next", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun StageCell(stage: Int, next: Int, accent: Color) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val status = when {
        stage < next -> "cleared"
        stage == next -> "next"
        else -> "locked"
    }
    val look = when (status) {
        "cleared" -> Modifier.background(accent)
        "next" -> Modifier.background(colors.surface).border(3.dp, accent, shape)
        else -> Modifier.background(colors.surfaceVariant.copy(alpha = 0.6f))
    }
    Box(
        Modifier.aspectRatio(1f).clip(shape).then(look).clearAndSetSemantics { contentDescription = "Stage $stage, $status" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$stage",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = when (status) {
                "cleared" -> Color.White
                "next" -> colors.onSurface
                else -> colors.onSurfaceVariant
            },
        )
    }
}
