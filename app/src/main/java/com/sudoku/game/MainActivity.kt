package com.sudoku.game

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by vm.state.collectAsState()
            SudokuTheme(state.settings.themeMode) {
                SudokuApp(vm)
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
