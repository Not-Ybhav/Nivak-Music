package com.nivak.player.data.listentogether

import kotlin.math.abs

enum class DriftCorrectionAction {
    NONE,
    SPEED_UP,
    SLOW_DOWN,
    SEEK
}

data class DriftEvaluation(
    val action: DriftCorrectionAction,
    val driftMs: Long,
    val recommendedSpeed: Float
)

object ListenTogetherSyncCalculator {

    const val SYNC_START_LEAD_MS = 1000L
    const val SYNC_WAIT_TIMEOUT_MS = 10_000L
    const val SMALL_DRIFT_MIN_MS = 65L
    const val LARGE_DRIFT_SEEK_MS = 450L
    const val SPEED_RESTORE_THRESHOLD_MS = 35L

    /**
     * Computes where local playback should currently be on the timeline given Firebase server time
     * and the user's optional Bluetooth latency offset.
     */
    fun computeTargetPositionMs(
        playback: RoomPlaybackState,
        serverNowMs: Long,
        bluetoothOffsetMs: Int = 0
    ): Long {
        val dur = playback.track?.durationMs ?: 0L
        val raw = when (playback.syncState) {
            SyncStartState.WAITING_FOR_BUFFER -> playback.positionMs
            SyncStartState.COUNTDOWN -> {
                if (serverNowMs < playback.syncStartAtServerMs) {
                    playback.positionMs
                } else {
                    val elapsed = serverNowMs - playback.syncStartAtServerMs
                    playback.positionMs + elapsed + bluetoothOffsetMs
                }
            }
            SyncStartState.IDLE,
            SyncStartState.LIVE -> {
                if (!playback.isPlaying) {
                    playback.positionMs
                } else {
                    val elapsed = (serverNowMs - playback.anchorServerTimeMs).coerceAtLeast(0L)
                    playback.positionMs + elapsed + bluetoothOffsetMs
                }
            }
        }
        val nonNegative = raw.coerceAtLeast(0L)
        return if (dur > 0L) nonNegative.coerceAtMost(dur) else nonNegative
    }

    /**
     * Decides whether to leave speed unchanged, nudge playback speed subtly for small drift,
     * or hard-seek for large drift.
     */
    fun evaluateDrift(
        localPositionMs: Long,
        targetPositionMs: Long,
        isPlaying: Boolean,
        currentlyAdjustingSpeed: Boolean = false
    ): DriftEvaluation {
        val drift = targetPositionMs - localPositionMs // + => local behind target
        val absDrift = abs(drift)

        if (!isPlaying) {
            return if (absDrift > 350L) {
                DriftEvaluation(DriftCorrectionAction.SEEK, drift, 1.0f)
            } else {
                DriftEvaluation(DriftCorrectionAction.NONE, drift, 1.0f)
            }
        }

        if (absDrift > LARGE_DRIFT_SEEK_MS) {
            return DriftEvaluation(DriftCorrectionAction.SEEK, drift, 1.0f)
        }

        val entryThreshold = if (currentlyAdjustingSpeed) SPEED_RESTORE_THRESHOLD_MS else SMALL_DRIFT_MIN_MS
        return when {
            drift >= entryThreshold -> {
                val speed = if (absDrift >= 220L) 1.05f else 1.03f
                DriftEvaluation(DriftCorrectionAction.SPEED_UP, drift, speed)
            }
            drift <= -entryThreshold -> {
                val speed = if (absDrift >= 220L) 0.95f else 0.97f
                DriftEvaluation(DriftCorrectionAction.SLOW_DOWN, drift, speed)
            }
            else -> DriftEvaluation(DriftCorrectionAction.NONE, drift, 1.0f)
        }
    }

    /**
     * Chooses the longest-tenured online non-host member if the current host drops out.
     */
    fun selectNextHostUid(members: List<RoomMember>, currentHostUid: String): String? {
        return members
            .asSequence()
            .filter { it.isOnline && it.uid.isNotBlank() && it.uid != currentHostUid }
            .sortedWith(compareBy<RoomMember> { it.joinedAt }.thenBy { it.uid })
            .firstOrNull()
            ?.uid
    }
}
