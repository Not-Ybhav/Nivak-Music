package com.nivak.player

import com.nivak.player.data.backup.BackupAndRestoreRepository
import com.nivak.player.data.backup.BackupCategory
import com.nivak.player.data.local.entity.ListeningStatsEntity
import com.nivak.player.data.social.FriendIdHelper
import com.nivak.player.data.social.FriendPresenceStatus
import com.nivak.player.data.social.RoomInvitePolicy
import com.nivak.player.data.social.RoomInviteRecord
import com.nivak.player.data.social.SocialUserProfile
import com.nivak.player.data.stats.ListeningStatsAggregator
import com.nivak.player.data.stats.StatsTimeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialAndStatsTest {

    @Test
    fun `friend ID derivation is deterministic 9-digit integer per Google account`() {
        val id1 = FriendIdHelper.deriveCandidateId("@SillyAnimals")
        val id1Repeat = FriendIdHelper.deriveCandidateId(" @sillyanimals ")
        val id2 = FriendIdHelper.deriveCandidateId("@otheruser")
        val idRetry = FriendIdHelper.deriveCandidateId("@SillyAnimals", attempt = 1)

        assertEquals(id1, id1Repeat)
        assertNotEquals(id1, id2)
        assertNotEquals(id1, idRetry)
        assertTrue(FriendIdHelper.isValidFriendId(id1))
        assertTrue(FriendIdHelper.isValidFriendId(id2))
        assertTrue(FriendIdHelper.isValidFriendId(idRetry))
        assertEquals("4829104", FriendIdHelper.normalizeInput("482-910a4"))
        assertFalse(FriendIdHelper.isValidFriendId("012345678"))
        assertFalse(FriendIdHelper.isValidFriendId("12345678"))
    }

    @Test
    fun `friend effectiveStatus and invite eligibility honor DND Invisible and active room`() {
        val online = SocialUserProfile(
            friendId = "123456789",
            status = FriendPresenceStatus.ONLINE,
            isConnected = true
        )
        assertEquals(FriendPresenceStatus.ONLINE, online.effectiveStatus)
        assertTrue(online.canBeInvited)

        val offline = online.copy(isConnected = false)
        assertEquals(FriendPresenceStatus.OFFLINE, offline.effectiveStatus)
        assertTrue(offline.canBeInvited)

        val dnd = online.copy(status = FriendPresenceStatus.DND)
        assertEquals(FriendPresenceStatus.DND, dnd.effectiveStatus)
        assertFalse(dnd.canBeInvited)

        val inRoom = online.copy(activeRoomCode = "A7K9P2", activeRoomName = "Night Vibes")
        assertTrue(inRoom.isInAnotherRoomVisible)
        assertFalse(inRoom.canBeInvited)

        val invisibleInRoom = inRoom.copy(status = FriendPresenceStatus.INVISIBLE)
        assertEquals(FriendPresenceStatus.INVISIBLE, invisibleInRoom.effectiveStatus)
        assertFalse(invisibleInRoom.isInAnotherRoomVisible)
    }

    @Test
    fun `listening stats aggregator computes minutes plays split artists albums and genres`() {
        val now = 1_767_000_000_000L
        val entries = listOf(
            ListeningStatsEntity(
                trackKey = "yt:abc12345678",
                title = "Admirin' You",
                artist = "Karan Aujla, Ikky",
                album = "Making Memories",
                genre = "Hip-Hop",
                durationListenedMs = 180_000L,
                playCountDelta = 2,
                playedAtMs = now - 60_000L
            ),
            ListeningStatsEntity(
                trackKey = "yt:def12345678",
                title = "Bandook 2",
                artist = "Karan Aujla",
                album = "Single",
                genre = "Bollywood",
                durationListenedMs = 120_000L,
                playCountDelta = 1,
                playedAtMs = now - 40L * 24 * 60 * 60 * 1000L
            )
        )

        val allTime = ListeningStatsAggregator.aggregate(
            entries = entries,
            range = StatsTimeRange.LIFETIME,
            displayName = "Vaibhav",
            memberSinceMs = now,
            nowMs = now
        )
        assertEquals(5L, allTime.totalMinutes)
        assertEquals(3, allTime.totalPlays)
        assertEquals(2, allTime.uniqueSongs)
        assertEquals("Karan Aujla", allTime.topArtists.first().name)
        assertEquals("Admirin' You", allTime.topArtists.first().topSong?.title)
        assertEquals(300_000L, allTime.topArtists.first().durationListenedMs)
        assertEquals("Making Memories", allTime.topAlbums.first().album)
        assertEquals("Admirin' You", allTime.topAlbums.first().topSong?.title)
        assertEquals("Hip-Hop", allTime.topGenres.first().genre)
        assertEquals(2, allTime.uniqueAlbums)
        assertTrue(allTime.biggestDayLabel.isNotBlank())
        assertTrue(allTime.peakHourLabel.isNotBlank())

        val thisWeek = ListeningStatsAggregator.aggregate(
            entries = entries,
            range = StatsTimeRange.WEEKLY,
            displayName = "Vaibhav",
            memberSinceMs = now,
            nowMs = now
        )
        assertEquals(3L, thisWeek.totalMinutes)
        assertEquals(2, thisWeek.totalPlays)
        assertEquals(1, thisWeek.uniqueSongs)
    }

    @Test
    fun `backup stats verification blocks imports from different or missing 9-digit user IDs`() {
        assertNull(BackupAndRestoreRepository.validateStatsOwnerMatch("987654321", "987654321"))
        assertNotNull(BackupAndRestoreRepository.validateStatsOwnerMatch("111111111", "987654321"))
        assertNotNull(BackupAndRestoreRepository.validateStatsOwnerMatch("", "987654321"))
        assertNotNull(BackupAndRestoreRepository.validateStatsOwnerMatch("987654321", ""))

        val csv = buildString {
            appendLine("#NIVAK_BACKUP_V1,exported_at=1700000000000,app_version=2.0,user_id=987654321")
            appendLine("section,key,val1,val2,val3,val4,val5,val6,val7,val8")
            appendLine("STATS_OWNER,987654321")
            appendLine("LISTENING_STAT,yt:abc12345678,Song A,Artist A,Album A,Pop,,120000,1,1700000000000")
        }
        val inspected = BackupAndRestoreRepository.inspectBackupCsv(csv)
        assertTrue(inspected.isValid)
        assertEquals("987654321", inspected.backupOwnerId)
        assertTrue(BackupCategory.LISTENING_STATS in inspected.availableCategories)
        assertEquals(1, inspected.categoryCounts[BackupCategory.LISTENING_STATS])
    }

    @Test
    fun `room invite policy enforces 1-minute expiry and 15-second cooldown`() {
        val sentAt = 1_767_000_000_000L
        val invite = RoomInviteRecord(
            id = "inv1",
            roomCode = "ABC234",
            roomName = "Late Night",
            fromFriendId = "123456789",
            fromName = "Friend",
            createdAtMs = sentAt
        )
        assertFalse(RoomInvitePolicy.isExpired(invite, nowMs = sentAt))
        assertFalse(RoomInvitePolicy.isExpired(invite, nowMs = sentAt + 59_999L))
        assertTrue(RoomInvitePolicy.isExpired(invite, nowMs = sentAt + 60_000L))
        assertEquals(60, RoomInvitePolicy.remainingExpirySeconds(invite, nowMs = sentAt))
        assertEquals(1, RoomInvitePolicy.remainingExpirySeconds(invite, nowMs = sentAt + 59_001L))
        assertEquals(0, RoomInvitePolicy.remainingExpirySeconds(invite, nowMs = sentAt + 60_000L))

        assertEquals(15_000L, RoomInvitePolicy.remainingCooldownMs(sentAt, nowMs = sentAt))
        assertEquals(1L, RoomInvitePolicy.remainingCooldownMs(sentAt, nowMs = sentAt + 14_999L))
        assertEquals(0L, RoomInvitePolicy.remainingCooldownMs(sentAt, nowMs = sentAt + 15_000L))
        assertEquals(0L, RoomInvitePolicy.remainingCooldownMs(0L, nowMs = sentAt))
    }
}
