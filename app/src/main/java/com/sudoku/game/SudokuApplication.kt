package com.sudoku.game

import android.app.Application
import com.google.android.gms.games.PlayGamesSdk

class SudokuApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Google asks for this at every start. Nothing is synced until the player connects in Settings.
        PlayGamesSdk.initialize(this)
    }
}
