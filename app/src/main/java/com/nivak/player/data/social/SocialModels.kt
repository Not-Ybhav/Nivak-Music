package com.nivak.player.data.social

import java.security.MessageDigest
import java.util.Locale

enum class FriendPresenceStatus(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    DND("Do Not Disturb"),
    INVISIBLE("Invisible");

    companion object {
        fun fromString(raw: String?): FriendPresenceStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ONLINE
    }
}

object FriendIdHelper {
    const val MIN_ID = 100_000_000L
    const val RANGE = 900_000_000L

    fun normalizeInput(raw: String): String = raw.filter { it.isDigit() }.take(9)

    fun isValidFriendId(id: String): Boolean {
        if (id.length != 9) return false
        if (id[0] !in '1'..'9') return false
        return id.all { it.isDigit() }
    }

    fun accountHash(accountKey: String): String {
        val normalized = accountKey.trim().lowercase(Locale.ROOT)
        val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    fun deriveCandidateId(accountKey: String, attempt: Int = 0): String {
        val input = if (attempt <= 0) {
            accountKey.trim().lowercase(Locale.ROOT)
        } else {
            "${accountKey.trim().lowercase(Locale.ROOT)}#$attempt"
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        var unsigned = 0L
        for (i in 0 until 8) {
            unsigned = (unsigned shl 8) or (digest[i].toLong() and 0xFFL)
        }
        val positive = unsigned and Long.MAX_VALUE
        val num = MIN_ID + (positive % RANGE)
        return num.toString()
    }
}

data class FriendNowPlaying(
    val trackKey: String = "",
    val videoId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val contextType: String = "SONG", // SONG | ALBUM | PLAYLIST
    val contextTitle: String = "",
    val artworkUrl: String? = null,
    val updatedAtMs: Long = 0L
)

data class SocialUserProfile(
    val friendId: String = "",
    val ownerUid: String = "",
    val displayName: String = "Listener",
    val avatar: String = "",
    val status: FriendPresenceStatus = FriendPresenceStatus.ONLINE,
    val isConnected: Boolean = false,
    val lastSeenMs: Long = 0L,
    val nowPlaying: FriendNowPlaying? = null,
    val activeRoomCode: String = "",
    val activeRoomName: String = ""
) {
    val effectiveStatus: FriendPresenceStatus
        get() = when (status) {
            FriendPresenceStatus.INVISIBLE -> FriendPresenceStatus.INVISIBLE
            FriendPresenceStatus.DND -> FriendPresenceStatus.DND
            FriendPresenceStatus.OFFLINE -> FriendPresenceStatus.OFFLINE
            FriendPresenceStatus.ONLINE -> if (isConnected) FriendPresenceStatus.ONLINE else FriendPresenceStatus.OFFLINE
        }

    val isInAnotherRoomVisible: Boolean
        get() = effectiveStatus != FriendPresenceStatus.INVISIBLE && activeRoomCode.isNotBlank()

    val canBeInvited: Boolean
        get() = effectiveStatus != FriendPresenceStatus.DND && !isInAnotherRoomVisible
}

data class FriendRequestRecord(
    val fromFriendId: String = "",
    val fromUid: String = "",
    val fromName: String = "",
    val fromAvatar: String = "",
    val createdAtMs: Long = 0L
)

data class OutgoingFriendRequestRecord(
    val targetFriendId: String = "",
    val targetUid: String = "",
    val targetName: String = "",
    val targetAvatar: String = "",
    val createdAtMs: Long = 0L
)

enum class SocialFriendsTab {
    FRIENDS,
    PENDING
}

object RoomInvitePolicy {
    const val INVITE_EXPIRY_MS = 60_000L // 1 minute
    const val INVITE_COOLDOWN_MS = 15_000L // 1 invite per 15 seconds

    fun isExpired(invite: RoomInviteRecord, nowMs: Long): Boolean {
        val ts = invite.createdAtMs
        if (ts <= 0L) return false
        return (nowMs - ts) >= INVITE_EXPIRY_MS
    }

    fun remainingExpirySeconds(invite: RoomInviteRecord, nowMs: Long): Int {
        if (invite.createdAtMs <= 0L) return 60
        val rem = (INVITE_EXPIRY_MS - (nowMs - invite.createdAtMs)).coerceAtLeast(0L)
        return ((rem + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    fun remainingCooldownMs(lastInviteSentAtMs: Long, nowMs: Long): Long {
        if (lastInviteSentAtMs <= 0L) return 0L
        return (INVITE_COOLDOWN_MS - (nowMs - lastInviteSentAtMs)).coerceAtLeast(0L)
    }
}

data class RoomInviteRecord(
    val id: String = "",
    val roomCode: String = "",
    val roomName: String = "",
    val fromFriendId: String = "",
    val fromName: String = "",
    val fromAvatar: String = "",
    val createdAtMs: Long = 0L
)

data class SocialUiState(
    val firebaseConfigured: Boolean = true,
    val isYtSignedIn: Boolean = false,
    val selfFriendId: String = "",
    val selfUid: String = "",
    val selfDisplayName: String = "",
    val selfAvatar: String = "",
    val preferredStatus: FriendPresenceStatus = FriendPresenceStatus.ONLINE,
    val effectiveStatus: FriendPresenceStatus = FriendPresenceStatus.OFFLINE,
    val friends: List<SocialUserProfile> = emptyList(),
    val incomingRequests: List<FriendRequestRecord> = emptyList(),
    val outgoingRequests: List<OutgoingFriendRequestRecord> = emptyList(),
    val outgoingRequestIds: Set<String> = emptySet(),
    val pendingRoomInvites: List<RoomInviteRecord> = emptyList(),
    val selectedFriendsTab: SocialFriendsTab = SocialFriendsTab.FRIENDS,
    val inviteCooldownRemainingMs: Long = 0L,
    val searchResult: SocialUserProfile? = null,
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val isBusy: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val myActiveRoomCode: String = "",
    val myActiveRoomName: String = "",
    val serverTimeOffsetMs: Long = 0L
) {
    val unreadPendingCount: Int
        get() = incomingRequests.size + pendingRoomInvites.size

    val unreadSocialDotCount: Int
        get() = incomingRequests.size + pendingRoomInvites.size
}
