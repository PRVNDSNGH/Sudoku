package com.sudoku.game.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.Hint
import com.sudoku.game.game.Layout
import com.sudoku.game.game.Step

/** Takes the place of the controls while a hint is on screen. */
@Composable
internal fun HintPanel(state: GameUiState, hint: Hint, vm: GameViewModel) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(hint.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(hint.text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            val removed = hint.step?.let { removalText(state.layout, it) }
            if (removed != null) {
                Text(removed, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = vm::closeHint) { Text("I'll do it") }
                Button(onClick = vm::applyHint, Modifier.padding(start = 8.dp)) {
                    val place = hint.step?.place
                    Text(
                        when {
                            hint.step == null -> "Clear it"
                            place != null -> "Fill in ${place.second}"
                            else -> "Update my notes"
                        },
                    )
                }
            }
        }
    }
}

/** "Remove 4 from row 2, column 3 ...", or null for a step that fills a cell. */
internal fun removalText(layout: Layout, step: Step): String? {
    if (step.removals.isEmpty()) return null
    val cells = step.removals.groupBy({ it.first }, { it.second }).entries.toList()
    val shown = cells.take(3).joinToString("; ") { (i, numbers) -> "${numbers.joinToString(", ")} from ${layout.cellName(i)}" }
    val more = cells.size - 3
    return "Remove $shown" + (if (more > 0) "; and from $more more ${if (more == 1) "cell" else "cells"}" else "") + "."
}
