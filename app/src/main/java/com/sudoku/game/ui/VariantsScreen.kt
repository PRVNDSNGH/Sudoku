package com.sudoku.game.ui

import androidx.compose.foundation.layout.PaddingValues
import android.content.Intent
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.GameMode
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.NO_SEED
import com.sudoku.game.game.Rival
import com.sudoku.game.game.ShareCode
import com.sudoku.game.game.VARIANTS

private fun rules(kind: GameMode) = when (kind) {
    GameMode.MINI_4 -> "Numbers 1 to 4 on a small board. Good for a one-minute break."
    GameMode.MINI_6 -> "Numbers 1 to 6. Boxes are two rows high and three columns wide."
    GameMode.DIAGONAL -> "Ordinary Sudoku, but both shaded diagonals must also hold 1 to 9."
    else -> "The numbers in each dashed cage add up to its total and never repeat inside it."
}

@Composable
internal fun VariantsScreen(state: GameUiState, vm: GameViewModel) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeVariants) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Variants", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((kind, levels) in VARIANTS) {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(kind.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(rules(kind), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        val save = state.saves[kind]
                        if (save != null) {
                            Button(onClick = { vm.continueGame(kind) }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                Text("Continue  ·  ${save.difficulty.label}  ·  ${formatTime(save.elapsed)}")
                            }
                            Text("Or start over with a new one:", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            levels.forEach { d ->
                                OutlinedButton(onClick = { vm.playVariant(kind, d) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text(if (levels.size == 1) "Play" else d.label, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- Puzzles shared between players ----

/** Opens a dialog for a code from another player. A whole pasted message works too. */
@Composable
internal fun FriendCodeButton(vm: GameViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) { Text("Play a friend's puzzle") }
    if (!open) return
    var text by rememberSaveable { mutableStateOf("") }
    val code = remember(text) { ShareCode.find(text) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Play a friend's puzzle") },
        text = {
            Column {
                Text("Paste your friend's message, or type the 15-character code.")
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text("Code") },
                    isError = code == null && text.count { it.isLetterOrDigit() } >= 15,
                    supportingText = {
                        Text(
                            when {
                                code != null -> "${boardName(code.kind)} ${code.difficulty.label}. ${resultText(code.result)}"
                                text.count { it.isLetterOrDigit() } >= 15 -> "That code is not right. Check for a typing mistake."
                                else -> ""
                            },
                        )
                    },
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { open = false; vm.playShared(code!!) }, enabled = code != null) { Text("Play") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
    )
}

private fun boardName(kind: GameMode) = if (kind == GameMode.CLASSIC) "Sudoku" else "${kind.label} Sudoku"

private fun count(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"

private fun resultText(r: Rival) =
    if (r.won) "To beat: ${formatTime(r.seconds)} with ${count(r.mistakes, "mistake")}." else "Your friend did not finish it."

/** Sends the finished puzzle and this player's result as text. */
@Composable
internal fun ShareResultButton(state: GameUiState) {
    if (state.seed == NO_SEED || state.mode == GameMode.ZEN) return
    val context = LocalContext.current
    TextButton(onClick = {
        val result = Rival(true, state.elapsed, state.mistakes, state.hintsAtStart - state.hintsLeft)
        val code = ShareCode(state.kind, state.difficulty, state.seed, result).encode()
        val message = "I solved this ${state.difficulty.label} ${boardName(state.kind)} in ${formatTime(state.elapsed)} with " +
            "${count(state.mistakes, "mistake")}. Can you beat that?\n\nIn the Sudoku app, tap \"Play a friend's puzzle\" and enter:\n$code"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
        runCatching { context.startActivity(Intent.createChooser(send, "Challenge a friend")) }
    }) { Text("Challenge a friend", color = Color.White) }
}

/** The player's result next to the friend's, on the win screen. */
@Composable
internal fun RivalResult(state: GameUiState, rival: Rival) {
    val gap = rival.seconds - state.elapsed
    Column(Modifier.padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                !rival.won -> "Your friend did not finish this one"
                gap > 0 -> "You beat your friend by ${formatTime(gap)}"
                gap < 0 -> "Your friend was ${formatTime(-gap)} faster"
                else -> "A tie with your friend"
            },
            style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        fun line(who: String, seconds: Long, mistakes: Int, hints: Int) = "$who: ${formatTime(seconds)}, ${count(mistakes, "mistake")}, ${count(hints, "hint")}"
        Text(line("You", state.elapsed, state.mistakes, state.hintsAtStart - state.hintsLeft), style = MaterialTheme.typography.bodyMedium, color = Color.White)
        if (rival.won) Text(line("Friend", rival.seconds, rival.mistakes, rival.hints), style = MaterialTheme.typography.bodyMedium, color = Color.White)
    }
}
