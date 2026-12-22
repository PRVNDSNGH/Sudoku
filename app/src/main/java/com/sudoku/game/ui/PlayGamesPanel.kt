package com.sudoku.game.ui

import com.sudoku.game.game.Board
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.PlayGamesActions
import com.sudoku.game.game.SyncStatus

/** Null where there is no activity to sign in from, such as in previews. */
val LocalPlayGames = staticCompositionLocalOf<PlayGamesActions?> { null }

/** Connects and disconnects Google Play Games, in Settings. */
@Composable
internal fun PlayGamesSettings(state: GameUiState, games: PlayGamesActions) {
    val connected = state.settings.playGames
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val failed = state.sync in listOf(SyncStatus.NOT_SIGNED_IN, SyncStatus.APP_TOO_OLD, SyncStatus.FAILED)
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(
            when (state.sync) {
                SyncStatus.SYNCING -> "Syncing..."
                SyncStatus.DONE -> "Your progress is saved to your Google account."
                SyncStatus.NOT_SIGNED_IN -> "Could not sign in. Check that Google Play Games is installed and set up on this device, then try again."
                SyncStatus.APP_TOO_OLD -> "Your progress was saved by a newer version. Update Sudoku to sync."
                SyncStatus.FAILED -> "Could not reach Google Play Games. Your progress is safe on this device."
                SyncStatus.OFF -> if (connected) "Connected." else "Keep your progress on all your devices and compare scores on leaderboards."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "Finished games, statistics, rewards, themes, lessons and settings are synced. Unfinished games and replays stay on this device.",
            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted,
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val idle = state.sync != SyncStatus.SYNCING
            if (connected) {
                Button(onClick = games::sync, enabled = idle) { Text("Sync now") }
                TextButton(onClick = games::disconnect, enabled = idle) { Text("Disconnect") }
            } else {
                Button(onClick = games::connect, enabled = idle) { Text("Connect Play Games") }
            }
        }
    }
}

/** One row per leaderboard. Shown once Play Games is connected. */
@Composable
internal fun LeaderboardButtons(games: PlayGamesActions) {
    Board.entries.forEach { board ->
        Text(board.label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { games.show(board, friendsOnly = false) }, Modifier.weight(1f)) { Text("Everyone") }
            OutlinedButton(onClick = { games.show(board, friendsOnly = true) }, Modifier.weight(1f)) { Text("Friends") }
        }
    }
    Text(
        "Switch between today, this week and all time on the next screen.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
