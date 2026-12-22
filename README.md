# Sudoku (Android)

Kotlin + Jetpack Compose (Material 3). minSdk 26, targetSdk 36.

## Open & run
1. Unzip into `P:\Android\Projects\Sudoku`.
2. Android Studio → File → Open → select the `Sudoku` folder; let Gradle sync.
3. Run on a device/emulator (▶). For an installable file: Build → Build App Bundle(s) / APK(s) → Build APK(s).

## Features
- 6 difficulties (Beginner to Extreme), graded by the solving techniques a puzzle needs; every puzzle has exactly one solution and never needs guessing
- Daily challenge, the same for everyone on a date, with a calendar and a day streak
- Classic and Zen modes; each mode keeps its own unfinished game
- Notes, automatic notes, erase, unlimited undo and redo, 3 hints per game
- Mistake counter (3 = game over), wrong entries shown in red
- Highlights the row/column/box and matching numbers
- Number pad shows how many of each digit are left
- Timer with pause; auto-pauses and saves when you leave the app; Continue from the menu
- Statistics and best time per difficulty; light/dark theme; optional sound and vibration

## Code map
- `game/SudokuGenerator.kt` – puzzle generator
- `game/LogicalSolver.kt` – solving techniques, used to grade puzzles
- `game/Progress.kt` – daily challenge, streak and statistics rules
- `game/HistoryDb.kt` – every finished game (SQLite)
- `game/GameViewModel.kt` – game rules, timer, undo, hints
- `game/GameStore.kt` – save/resume, totals and settings (SharedPreferences)
- `ui/SudokuScreen.kt` – menu, board, controls, dialogs
- `ui/CalendarScreen.kt` – challenge calendar

## Tests
`./gradlew testDebugUnitTest`
