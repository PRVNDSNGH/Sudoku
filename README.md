# Sudoku (Android)

Kotlin + Jetpack Compose (Material 3). minSdk 26, targetSdk 36.

## Open & run
1. Unzip into `P:\Android\Projects\Sudoku`.
2. Android Studio → File → Open → select the `Sudoku` folder; let Gradle sync.
3. Run on a device/emulator (▶). For an installable file: Build → Build App Bundle(s) / APK(s) → Build APK(s).

## Features
- 6 difficulties (Beginner to Extreme), graded by the solving techniques a puzzle needs; every puzzle has exactly one solution and never needs guessing
- Daily challenge, the same for everyone on a date, with a calendar and a day streak with freezes
- Classic, Timed, Zen, Survival and a 100-stage Journey; each mode keeps its own unfinished game
- Mini 4×4 and 6×6, Diagonal and Killer variants
- XP, levels, ranks, coins, missions, badges, monthly trophies and themes
- Hints that explain the next logical step, and an Academy with 14 technique lessons
- Replay and mistake analysis of finished games
- Share a puzzle as a code and compare results
- Optional Google Play Games: progress on every device and leaderboards
- Optional reminders for the daily challenge and the streak
- Notes, automatic notes, erase, unlimited undo and redo, 3 hints per game
- Mistake counter (3 = game over), wrong entries shown in red
- Highlights the row/column/box and matching numbers
- Number pad shows how many of each digit are left
- Timer with pause; auto-pauses and saves when you leave the app; Continue from the menu
- Statistics and best time per difficulty; light/dark theme; optional sound and vibration

## Code map
- `game/SudokuGenerator.kt` – puzzle generator
- `game/Layout.kt` – board shapes and rules (boxes, diagonals, Killer cages)
- `game/LogicalSolver.kt` – solving techniques, used to grade puzzles
- `game/Techniques.kt` – the same techniques with explanations, for hints and lessons
- `game/VariantGenerator.kt` – Mini, Diagonal and Killer puzzles; puzzles from a seed
- `game/ShareCode.kt` – codes for shared puzzles
- `game/GameLog.kt` – move log, replay and mistake analysis
- `game/Rewards.kt`, `game/Modes.kt`, `game/Trends.kt`, `game/Reminders.kt` – rules for those features
- `game/CloudState.kt` – what is synced and how two devices are merged
- `game/PlayGamesLink.kt` – Google Play Games sign-in, saved game and leaderboards
- `game/Progress.kt` – daily challenge, streak and statistics rules
- `game/HistoryDb.kt` – every finished game (SQLite)
- `game/GameViewModel.kt` – game rules, timer, undo, hints
- `game/GameStore.kt` – save/resume, totals and settings (SharedPreferences)
- `ui/SudokuScreen.kt` – menu, board, controls, dialogs
- other files in `ui/` – one per screen

## Rules to keep
- A change to `SudokuGenerator` or `LogicalSolver` changes everyone's daily puzzle and stages. A change to any generator breaks shared codes, so raise `ShareCode.VERSION`.
- Raise `CloudState.FORMAT` when older versions could not read the synced data, such as after adding a game mode.
- Saved data uses enum names. Never rename an entry of `GameMode`, `Difficulty`, `Technique`, `Palette` or `ThemeMode`.
- The ids in `res/values/play_games.xml` come from Play Console.

## Tests
`./gradlew testDebugUnitTest`
