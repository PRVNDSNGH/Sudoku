# Sudoku (Android)

Kotlin + Jetpack Compose (Material 3). minSdk 26, targetSdk 35.

## Open & run
1. Unzip into `P:\Android\Projects\Sudoku`.
2. Android Studio → File → Open → select the `Sudoku` folder; let Gradle sync.
3. Run on a device/emulator (▶). For an installable file: Build → Build App Bundle(s) / APK(s) → Build APK(s).

## Features
- 4 difficulties (Easy 40 clues → Expert ~23), every puzzle has exactly one solution
- Notes (pencil marks), erase, undo, 3 hints per game
- Mistake counter (3 = game over), wrong entries shown in red
- Highlights the row/column/box and matching numbers
- Number pad shows how many of each digit are left
- Timer with pause; auto-pauses and saves when you leave the app; Continue from the menu
- Best time per difficulty; light/dark + Material You colours

## Code map
- `game/SudokuGenerator.kt` – puzzle generator + uniqueness solver
- `game/GameViewModel.kt` – game rules, timer, undo, hints
- `game/GameStore.kt` – save/resume and best times (SharedPreferences)
- `ui/SudokuScreen.kt` – menu, board, controls, dialogs
