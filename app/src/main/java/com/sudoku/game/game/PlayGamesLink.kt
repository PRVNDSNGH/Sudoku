package com.sudoku.game.game

import android.app.Activity
import android.content.Intent
import androidx.lifecycle.LifecycleCoroutineScope
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.SnapshotsClient
import com.google.android.gms.games.leaderboard.LeaderboardVariant
import com.google.android.gms.games.snapshot.Snapshot
import com.google.android.gms.games.snapshot.SnapshotMetadataChange
import com.google.android.gms.tasks.Task
import com.sudoku.game.R
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Leaderboards set up in Play Console. */
enum class Board(val label: String, val id: Int) {
    TOTAL_XP("Total XP", R.string.leaderboard_total_xp),
    DAILY_SCORE("Daily challenge", R.string.leaderboard_daily_score),
}

enum class SyncStatus { OFF, SYNCING, DONE, NOT_SIGNED_IN, APP_TOO_OLD, FAILED }

/** What the screens can ask of Google Play Games. */
interface PlayGamesActions {
    fun connect()
    fun disconnect()
    fun sync()
    fun show(board: Board, friendsOnly: Boolean)
}

/** Signs in to Google Play Games, keeps one saved game in step with this device and sends leaderboard scores. */
class PlayGamesLink(
    private val activity: Activity,
    private val scope: LifecycleCoroutineScope,
    private val vm: GameViewModel,
    private val open: (Intent) -> Unit,
) : PlayGamesActions {

    /** Only one sync may have the saved game open at a time. */
    private val lock = Mutex()

    override fun connect() = run(signIn = true)

    override fun sync() = run(signIn = false)

    override fun disconnect() {
        vm.updateSettings { it.copy(playGames = false) }
        vm.syncStatus(SyncStatus.OFF)
    }

    private fun run(signIn: Boolean) {
        scope.launch {
            lock.withLock {
                vm.syncStatus(SyncStatus.SYNCING)
                vm.syncStatus(
                    try {
                        val client = PlayGames.getGamesSignInClient(activity)
                        val known = client.isAuthenticated.await().isAuthenticated
                        if (known || signIn && client.signIn().await().isAuthenticated) {
                            vm.updateSettings { it.copy(playGames = true) }
                            syncSavedGame()
                            submitScores()
                            SyncStatus.DONE
                        } else {
                            SyncStatus.NOT_SIGNED_IN
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: CloudState.TooNew) {
                        SyncStatus.APP_TOO_OLD
                    } catch (e: Exception) {
                        SyncStatus.FAILED
                    },
                )
            }
        }
    }

    private suspend fun syncSavedGame() {
        val client = PlayGames.getSnapshotsClient(activity)
        var result = client.open(SAVE_NAME, true, SnapshotsClient.RESOLUTION_POLICY_MANUAL).await()
        var tries = 0
        // Two devices saved without seeing each other. Keep the games of both, then look again.
        while (result.isConflict) {
            if (++tries > MAX_CONFLICTS) throw IOException("Too many conflicting saves")
            val conflict = result.conflict!!
            val merged = listOf(conflict.snapshot, conflict.conflictingSnapshot).mapNotNull { it.read() }.fold(vm.cloudState(), CloudState::merge)
            val contents = conflict.resolutionSnapshotContents
            if (!contents.writeBytes(merged.encode())) throw IOException("Could not write the merged save")
            result = client.resolveConflict(conflict.conflictId, conflict.snapshot.metadata.snapshotId, describe(merged), contents).await()
        }
        val snapshot = result.data!!
        val saved = try {
            snapshot.read()
        } catch (e: Exception) {
            client.discardAndClose(snapshot)
            throw e
        }
        val merged = if (saved == null) vm.cloudState() else vm.mergeCloud(saved)
        if (merged == saved) {
            client.discardAndClose(snapshot).await()
        } else {
            if (!snapshot.snapshotContents.writeBytes(merged.encode())) throw IOException("Could not write the save")
            client.commitAndClose(snapshot, describe(merged)).await()
        }
    }

    private fun Snapshot.read(): CloudState? = snapshotContents.readFully().takeIf { it.isNotEmpty() }?.let(CloudState::decode)

    private fun describe(s: CloudState) =
        SnapshotMetadataChange.Builder().setDescription("${s.history.count { it.won }} puzzles finished").build()

    private suspend fun submitScores() {
        val s = vm.state.value
        val client = PlayGames.getLeaderboardsClient(activity)
        client.submitScoreImmediate(activity.getString(Board.TOTAL_XP.id), s.progression.xp.toLong()).await()
        val daily = s.history.firstOrNull { it.mode == GameMode.DAILY && it.won && it.dailyDate == s.today && it.day == s.today }
        if (daily != null) {
            client.submitScoreImmediate(activity.getString(Board.DAILY_SCORE.id), dailyScore(daily)).await()
        }
    }

    /** Opens Google's own leaderboard screen, which also asks for permission to see the player's friends. */
    override fun show(board: Board, friendsOnly: Boolean) {
        scope.launch {
            try {
                val who = if (friendsOnly) LeaderboardVariant.COLLECTION_FRIENDS else LeaderboardVariant.COLLECTION_PUBLIC
                val span = if (board == Board.DAILY_SCORE) LeaderboardVariant.TIME_SPAN_DAILY else LeaderboardVariant.TIME_SPAN_ALL_TIME
                open(PlayGames.getLeaderboardsClient(activity).getLeaderboardIntent(activity.getString(board.id), span, who).await())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                vm.syncStatus(SyncStatus.FAILED)
            }
        }
    }

    private companion object {
        const val SAVE_NAME = "progress"
        const val MAX_CONFLICTS = 10
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) c.resume(task.result) else c.resumeWithException(task.exception ?: CancellationException())
    }
}
