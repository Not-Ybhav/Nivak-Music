package com.nivak.player.data.listentogether

import java.security.SecureRandom
import java.util.Random

object RoomCodeGenerator {
    /**
     * 32 unambiguous uppercase alphanumeric characters (excludes 0/O and 1/I).
     */
    const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    const val CODE_LENGTH = 6

    private val secureRandom = SecureRandom()

    fun generateCode(random: Random = secureRandom): String {
        val sb = StringBuilder(CODE_LENGTH)
        repeat(CODE_LENGTH) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    fun normalizeInput(raw: String): String {
        return raw.uppercase()
            .filter { it.isLetterOrDigit() }
            .take(CODE_LENGTH)
    }

    fun isValidCode(code: String): Boolean {
        val clean = code.trim().uppercase()
        return clean.length == CODE_LENGTH && clean.all { it in ALPHABET }
    }
}

data class ListenTrack(
    val trackKey: String = "",
    val videoId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val addedByUid: String = "",
    val addedByName: String = ""
)

enum class RoomMemberStatus {
    READY,
    BUFFERING,
    PAUSED_LOCAL
}

data class RoomMember(
    val uid: String = "",
    val friendId: String = "",
    val name: String = "Listener",
    val avatar: String = "",
    val joinedAt: Long = 0L,
    val lastSeenMs: Long = 0L,
    val status: RoomMemberStatus = RoomMemberStatus.READY,
    val readyGen: Long = 0L,
    val isOnline: Boolean = true
)

enum class JoinRequestStatus {
    PENDING,
    APPROVED,
    REJECTED
}

data class JoinRequest(
    val uid: String = "",
    val name: String = "Listener",
    val avatar: String = "",
    val requestedAt: Long = 0L,
    val status: JoinRequestStatus = JoinRequestStatus.PENDING
)

enum class SuggestionStatus {
    PENDING,
    ACCEPTED,
    DECLINED
}

data class TrackSuggestion(
    val id: String = "",
    val track: ListenTrack = ListenTrack(),
    val suggestedByUid: String = "",
    val suggestedByName: String = "",
    val createdAt: Long = 0L,
    val status: SuggestionStatus = SuggestionStatus.PENDING
)

data class RoomMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderFriendId: String = "",
    val senderName: String = "Listener",
    val senderAvatar: String = "",
    val text: String = "",
    val mentionedUids: List<String> = emptyList(),
    val mentionedNames: List<String> = emptyList(),
    val replyToId: String = "",
    val replyToSenderName: String = "",
    val replyToSenderUid: String = "",
    val replyToText: String = "",
    val attachedTrack: ListenTrack? = null,
    val createdAt: Long = 0L
)

enum class ListenTogetherRoomTab {
    OVERVIEW,
    CHAT
}

object ChatAntiSpam {
    const val MAX_MESSAGES_IN_WINDOW = 8
    const val WINDOW_MS = 10_000L
    const val TIMEOUT_MS = 30_000L

    data class Status(
        val recentTimestampsMs: List<Long>,
        val timedOutUntilMs: Long,
        val remainingTimeoutMs: Long,
        val remainingInWindow: Int
    ) {
        val isTimedOut: Boolean
            get() = remainingTimeoutMs > 0L
    }

    data class AttemptResult(
        val allowed: Boolean,
        val recentTimestampsMs: List<Long>,
        val timedOutUntilMs: Long,
        val remainingTimeoutMs: Long
    )

    fun evaluate(
        timestampsMs: List<Long>,
        timedOutUntilMs: Long,
        nowMs: Long
    ): Status {
        val activeTimeout = (timedOutUntilMs - nowMs).coerceAtLeast(0L)
        if (activeTimeout > 0L) {
            return Status(
                recentTimestampsMs = emptyList(),
                timedOutUntilMs = timedOutUntilMs,
                remainingTimeoutMs = activeTimeout,
                remainingInWindow = 0
            )
        }
        val windowStart = nowMs - WINDOW_MS
        val recent = timestampsMs.filter { it >= windowStart && it <= nowMs }.sorted()
        return Status(
            recentTimestampsMs = recent,
            timedOutUntilMs = 0L,
            remainingTimeoutMs = 0L,
            remainingInWindow = (MAX_MESSAGES_IN_WINDOW - recent.size).coerceAtLeast(0)
        )
    }

    fun tryConsumeSend(
        timestampsMs: List<Long>,
        timedOutUntilMs: Long,
        nowMs: Long
    ): AttemptResult {
        val current = evaluate(timestampsMs, timedOutUntilMs, nowMs)
        if (current.isTimedOut) {
            return AttemptResult(
                allowed = false,
                recentTimestampsMs = emptyList(),
                timedOutUntilMs = current.timedOutUntilMs,
                remainingTimeoutMs = current.remainingTimeoutMs
            )
        }
        if (current.recentTimestampsMs.size >= MAX_MESSAGES_IN_WINDOW) {
            val until = nowMs + TIMEOUT_MS
            return AttemptResult(
                allowed = false,
                recentTimestampsMs = emptyList(),
                timedOutUntilMs = until,
                remainingTimeoutMs = TIMEOUT_MS
            )
        }
        return AttemptResult(
            allowed = true,
            recentTimestampsMs = (current.recentTimestampsMs + nowMs).sorted(),
            timedOutUntilMs = 0L,
            remainingTimeoutMs = 0L
        )
    }
}

object RoomCreateCooldown {
    const val MAX_ROOMS_PER_HOUR = 5
    const val ONE_HOUR_MS = 60L * 60L * 1000L

    data class Status(
        val recentTimestampsMs: List<Long>,
        val cooldownUntilMs: Long,
        val remainingCooldownMs: Long,
        val remainingRoomsInWindow: Int
    ) {
        val isLocked: Boolean
            get() = remainingCooldownMs > 0L
    }

    fun evaluate(
        timestampsMs: List<Long>,
        cooldownUntilMs: Long,
        nowMs: Long
    ): Status {
        val activeCooldown = (cooldownUntilMs - nowMs).coerceAtLeast(0L)
        if (activeCooldown > 0L) {
            return Status(
                recentTimestampsMs = timestampsMs.filter { nowMs - it in 0L until ONE_HOUR_MS },
                cooldownUntilMs = cooldownUntilMs,
                remainingCooldownMs = activeCooldown,
                remainingRoomsInWindow = 0
            )
        }
        val windowStart = nowMs - ONE_HOUR_MS
        val recent = timestampsMs.filter { it > windowStart && it <= nowMs }.sorted()
        return if (recent.size >= MAX_ROOMS_PER_HOUR) {
            // Legacy/unclosed 5th timestamp in window -> lock 1 hour from that 5th creation
            val lockedUntil = recent.last() + ONE_HOUR_MS
            val rem = (lockedUntil - nowMs).coerceAtLeast(0L)
            if (rem > 0L) {
                Status(recent, lockedUntil, rem, 0)
            } else {
                Status(emptyList(), 0L, 0L, MAX_ROOMS_PER_HOUR)
            }
        } else {
            Status(recent, 0L, 0L, (MAX_ROOMS_PER_HOUR - recent.size).coerceAtLeast(0))
        }
    }

    fun recordCreation(
        timestampsMs: List<Long>,
        cooldownUntilMs: Long,
        nowMs: Long
    ): Pair<List<Long>, Long> {
        val current = evaluate(timestampsMs, cooldownUntilMs, nowMs)
        val updated = (current.recentTimestampsMs + nowMs).sorted()
        return if (updated.size >= MAX_ROOMS_PER_HOUR) {
            emptyList<Long>() to (nowMs + ONE_HOUR_MS)
        } else {
            updated to 0L
        }
    }
}

enum class SyncStartState {
    IDLE,
    WAITING_FOR_BUFFER,
    COUNTDOWN,
    LIVE
}

data class RoomPlaybackState(
    val track: ListenTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val anchorServerTimeMs: Long = 0L,
    val syncState: SyncStartState = SyncStartState.IDLE,
    val syncStartAtServerMs: Long = 0L,
    val syncGeneration: Long = 0L
)

data class RoomMeta(
    val roomCode: String = "",
    val roomName: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val requireApproval: Boolean = true,
    val syncStartEnabled: Boolean = true,
    val createdAt: Long = 0L,
    val hostLastSeenMs: Long = 0L
)

enum class ListenTogetherRole {
    NONE,
    HOST,
    GUEST
}

enum class ListenTogetherConnectionState {
    IDLE,
    CONNECTING,
    WAITING_APPROVAL,
    CONNECTED,
    REJECTED,
    KICKED_OR_BLOCKED,
    ROOM_CLOSED,
    NEEDS_FIREBASE_SETUP,
    ERROR
}

data class ListenTogetherUiState(
    val firebaseConfigured: Boolean = true,
    val connectionState: ListenTogetherConnectionState = ListenTogetherConnectionState.IDLE,
    val roomCode: String = "",
    val role: ListenTogetherRole = ListenTogetherRole.NONE,
    val selfUid: String = "",
    val selfName: String = "",
    val selfAvatar: String = "",
    val meta: RoomMeta = RoomMeta(),
    val playback: RoomPlaybackState = RoomPlaybackState(),
    val members: List<RoomMember> = emptyList(),
    val joinRequests: List<JoinRequest> = emptyList(),
    val queue: List<ListenTrack> = emptyList(),
    val suggestions: List<TrackSuggestion> = emptyList(),
    val messages: List<RoomMessage> = emptyList(),
    val waitingForMemberNames: List<String> = emptyList(),
    val canStartWithoutWaiting: Boolean = false,
    val serverTimeOffsetMs: Long = 0L,
    val bluetoothOffsetMs: Int = 0,
    val driftMs: Long = 0L,
    val isPausedLocally: Boolean = false,
    val isHostPaused: Boolean = false,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val savedLastRoomCode: String = "",
    val cooldownRemainingMs: Long = 0L,
    val cooldownUntilMs: Long = 0L,
    val remainingRoomCreates: Int = RoomCreateCooldown.MAX_ROOMS_PER_HOUR,
    val selectedRoomTab: ListenTogetherRoomTab = ListenTogetherRoomTab.OVERVIEW,
    val hasUnreadMention: Boolean = false,
    val chatCooldownRemainingMs: Long = 0L
) {
    val isInRoom: Boolean
        get() = connectionState == ListenTogetherConnectionState.CONNECTED && roomCode.isNotBlank()

    val isChatTimedOut: Boolean
        get() = chatCooldownRemainingMs > 0L
}
