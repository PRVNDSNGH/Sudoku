package com.sudoku.game

import com.sudoku.game.ui.LocalPlayGames
import com.sudoku.game.game.PlayGamesLink
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.ui.SudokuApp
import com.sudoku.game.ui.SudokuTheme

class MainActivity : ComponentActivity() {

    private val vm: GameViewModel by viewModels()

    /** Google's leaderboard screens only open for a caller that expects a result. */
    private val playGamesScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val games = PlayGamesLink(this, lifecycleScope, vm, open = { playGamesScreen.launch(it) })
        setContent {
            val state by vm.state.collectAsState()
            // Syncs at start, after every finished game and after a change to something that is synced.
            LaunchedEffect(state.settings.playGames, state.history.size, state.ownedPalettes, state.lessonsDone) {
                if (state.settings.playGames) games.sync()
            }
            SudokuTheme(state.settings) {
                CompositionLocalProvider(LocalPlayGames provides games) { SudokuApp(vm) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshToday() // the date may have changed while the app was away
    }

    override fun onPause() {
        super.onPause()
        vm.onAppBackground() // auto-pause the clock and save progress
    }
}
