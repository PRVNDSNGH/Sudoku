@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sudoku.game.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.Review
import com.sudoku.game.game.weakTechniques
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Replays a finished game move by move and explains its mistakes. */
@Composable
internal fun ReviewScreen(review: Review, vm: GameViewModel) {
    val last = review.log.entries.size
    var at by rememberSaveable(review.game.id) { mutableIntStateOf(0) }
    var tab by rememberSaveable(review.game.id) { mutableIntStateOf(0) }
    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeReview) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("${review.game.mode.label}  ·  ${review.game.difficulty.label}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            listOf("Replay", "Mistakes (${review.mistakes.size})").forEachIndexed { i, label ->
                SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}) { Text(label) }
            }
        }
        if (tab == 0) Replay(review, at.coerceIn(0, last)) { at = it } else Mistakes(review, vm) { at = it; tab = 0 }
    }
}

@Composable
private fun Replay(review: Review, at: Int, onMove: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val log = review.log
    val last = log.entries.size
    val board = log.boards[at]
    val changed = remember(log, at) { if (at == 0) emptyList() else board.indices.filter { board[it] != log.boards[at - 1][it] } }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing, at) {
        if (!playing) return@LaunchedEffect
        if (at == last) playing = false else { delay(700); onMove(at + 1) }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Board(
            log.layout, board, Modifier.fillMaxWidth().aspectRatio(1f),
            background = { i -> if (i in changed) colors.primary.copy(alpha = if (changed.size == 1) 0.40f else 0.16f) else Color.Transparent },
            wrong = { board[it].value != log.solution[it] },
        )
        val time = if (at == 0 || review.game.mode == GameMode.ZEN) "" else "  ·  " + formatTime(log.entries[at - 1].at)
        Text("Move $at of $last$time", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        Slider(
            value = at.toFloat(), onValueChange = { playing = false; onMove(it.roundToInt()) },
            valueRange = 0f..maxOf(1, last).toFloat(), modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { playing = false; onMove(at - 1) }, enabled = at > 0) { Icon(Icons.Filled.SkipPrevious, "Previous move") }
            FilledIconButton(onClick = {
                if (!playing && at == last) onMove(0)
                playing = !playing
            }) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play") }
            IconButton(onClick = { playing = false; onMove(at + 1) }, enabled = at < last) { Icon(Icons.Filled.SkipNext, "Next move") }
        }
    }
}

@Composable
private fun Mistakes(review: Review, vm: GameViewModel, onShow: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val notes = review.mistakes
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (notes.isEmpty()) {
            Text("No mistakes in this game. Well played!", Modifier.padding(8.dp), style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        val clashes = notes.count { it.clash }
        val practise = weakTechniques(notes).filter { t -> t in LESSONS }.take(2)
        Note {
            Text("What to work on", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (clashes > 0) {
                Text(
                    "${if (clashes == 1) "1 mistake" else "$clashes mistakes"} repeated a number that was already in the same row, column, box or cage. " +
                        "Check those before you enter a number.",
                    Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (practise.isNotEmpty()) {
                Text("These lessons cover the steps you needed:", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                practise.forEach { t -> TextButton(onClick = { vm.openLesson(t) }) { Text(t.label) } }
            }
            if (clashes == 0 && practise.isEmpty()) {
                Text("These entries were guesses. Notes can help you wait until only one number fits.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        notes.forEach { n ->
            Note {
                Text(n.text, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("The right number is ${n.right}.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    TextButton(onClick = { onShow(n.move) }) { Text("Show on board") }
                }
            }
        }
    }
}

@Composable
private fun Note(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp),
    ) { Column(Modifier.padding(16.dp)) { content() } }
}
