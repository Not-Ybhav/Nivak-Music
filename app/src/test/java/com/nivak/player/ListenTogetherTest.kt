package com.nivak.player

import com.nivak.player.data.listentogether.ChatAntiSpam
import com.nivak.player.data.listentogether.DriftCorrectionAction
import com.nivak.player.data.listentogether.ListenTogetherConnectionState
import com.nivak.player.data.listentogether.ListenTogetherRoomTab
import com.nivak.player.data.listentogether.ListenTogetherSyncCalculator
import com.nivak.player.data.listentogether.ListenTogetherUiState
import com.nivak.player.data.listentogether.ListenTrack
import com.nivak.player.data.listentogether.RoomCodeGenerator
import com.nivak.player.data.listentogether.RoomCreateCooldown
import com.nivak.player.data.listentogether.RoomMember
import com.nivak.player.data.listentogether.RoomMessage
import com.nivak.player.data.listentogether.RoomMeta
import com.nivak.player.data.listentogether.RoomPlaybackState
import com.nivak.player.data.listentogether.SyncStartState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ListenTogetherTest {

    @Test
    fun `generated room codes are 6 uppercase unambiguous chars excluding 0 O 1 I`() {
        val rng = Random(42L)
        val generated = List(200) { RoomCodeGenerator.generateCode(rng) }
        assertTrue(generated.distinct().size > 195)
        generated.forEach { code ->
            assertEquals(6, code.length)
            assertTrue(RoomCodeGenerator.isValidCode(code))
            assertFalse(code.contains('0'))
            assertFalse(code.contains('O'))
            assertFalse(code.contains('1'))
            assertFalse(code.contains('I'))
        }
        assertFalse(RoomCodeGenerator.isValidCode("A0B2C3"))
        assertFalse(RoomCodeGenerator.isValidCode("AOB2C3"))
        assertFalse(RoomCodeGenerator.isValidCode("A1B2C3"))
        assertFalse(RoomCodeGenerator.isValidCode("AIB2C3"))
        assertEquals("A7K9P2", RoomCodeGenerator.normalizeInput(" a7k-9p2 "))
    }

    @Test
    fun `room meta defaults enable Sync Start and Require approval`() {
        val meta = RoomMeta()
        assertTrue(meta.syncStartEnabled)
        assertTrue(meta.requireApproval)
        val connected = ListenTogetherUiState(
            connectionState = ListenTogetherConnectionState.CONNECTED,
            roomCode = "A7K9P2"
        )
        assertTrue(connected.isInRoom)
    }

    @Test
    fun `computeTargetPositionMs handles waiting countdown live and bluetooth offset`() {
        val track = ListenTrack(trackKey = "yt:abc12345678", videoId = "abc12345678", durationMs = 180_000L)

        // Waiting for buffer stays anchored
        val waiting = RoomPlaybackState(
            track = track,
            isPlaying = false,
            positionMs = 0L,
            syncState = SyncStartState.WAITING_FOR_BUFFER
        )
        assertEquals(0L, ListenTogetherSyncCalculator.computeTargetPositionMs(waiting, serverNowMs = 50_000L, bluetoothOffsetMs = 200))

        // Countdown holds at 0 before startAt, then advances after startAt + BT offset
        val countdown = RoomPlaybackState(
            track = track,
            isPlaying = true,
            positionMs = 0L,
            syncState = SyncStartState.COUNTDOWN,
            syncStartAtServerMs = 10_000L
        )
        assertEquals(0L, ListenTogetherSyncCalculator.computeTargetPositionMs(countdown, serverNowMs = 9_500L, bluetoothOffsetMs = 150))
        assertEquals(650L, ListenTogetherSyncCalculator.computeTargetPositionMs(countdown, serverNowMs = 10_500L, bluetoothOffsetMs = 150))

        // Live calculates elapsed since anchorServerTimeMs + BT offset
        val live = RoomPlaybackState(
            track = track,
            isPlaying = true,
            positionMs = 30_000L,
            anchorServerTimeMs = 100_000L,
            syncState = SyncStartState.LIVE
        )
        assertEquals(35_120L, ListenTogetherSyncCalculator.computeTargetPositionMs(live, serverNowMs = 105_000L, bluetoothOffsetMs = 120))
    }

    @Test
    fun `evaluateDrift uses speed adjustments for small drift and seek for large drift`() {
        // Within tolerance -> NONE at 1.0f
        val ok = ListenTogetherSyncCalculator.evaluateDrift(10_000L, 10_030L, isPlaying = true)
        assertEquals(DriftCorrectionAction.NONE, ok.action)
        assertEquals(1.0f, ok.recommendedSpeed, 0.0001f)

        // Small positive drift -> SPEED_UP
        val behind = ListenTogetherSyncCalculator.evaluateDrift(10_000L, 10_150L, isPlaying = true)
        assertEquals(DriftCorrectionAction.SPEED_UP, behind.action)
        assertTrue(behind.recommendedSpeed > 1.0f)

        // Small negative drift -> SLOW_DOWN
        val ahead = ListenTogetherSyncCalculator.evaluateDrift(10_250L, 10_000L, isPlaying = true)
        assertEquals(DriftCorrectionAction.SLOW_DOWN, ahead.action)
        assertTrue(ahead.recommendedSpeed < 1.0f)

        // Large drift -> SEEK
        val far = ListenTogetherSyncCalculator.evaluateDrift(10_000L, 11_000L, isPlaying = true)
        assertEquals(DriftCorrectionAction.SEEK, far.action)
        assertEquals(1.0f, far.recommendedSpeed, 0.0001f)
    }

    @Test
    fun `selectNextHostUid picks oldest online non-host member on host dropout`() {
        val members = listOf(
            RoomMember(uid = "host", name = "Host", joinedAt = 100L, isOnline = false),
            RoomMember(uid = "g_off", name = "Offline", joinedAt = 150L, isOnline = false),
            RoomMember(uid = "g2", name = "Late", joinedAt = 300L, isOnline = true),
            RoomMember(uid = "g1", name = "Early", joinedAt = 200L, isOnline = true)
        )
        assertEquals("g1", ListenTogetherSyncCalculator.selectNextHostUid(members, "host"))
    }

    @Test
    fun `room creation cooldown allows 5 rooms per hour then locks for 1 hour`() {
        var timestamps = emptyList<Long>()
        var cooldownUntil = 0L
        val t0 = 1_000_000_000L

        // Create 4 rooms spaced by 1 minute -> still unlocked with 1 left
        for (i in 0 until 4) {
            val now = t0 + i * 60_000L
            val evalBefore = RoomCreateCooldown.evaluate(timestamps, cooldownUntil, now)
            assertFalse(evalBefore.isLocked)
            assertEquals(5 - i, evalBefore.remainingRoomsInWindow)
            val rec = RoomCreateCooldown.recordCreation(timestamps, cooldownUntil, now)
            timestamps = rec.first
            cooldownUntil = rec.second
            assertEquals(0L, cooldownUntil)
        }

        // 5th room triggers a 1-hour cooldown from the 5th creation
        val t5 = t0 + 4 * 60_000L
        val fifth = RoomCreateCooldown.recordCreation(timestamps, cooldownUntil, t5)
        timestamps = fifth.first
        cooldownUntil = fifth.second
        assertEquals(t5 + RoomCreateCooldown.ONE_HOUR_MS, cooldownUntil)

        val lockedMid = RoomCreateCooldown.evaluate(timestamps, cooldownUntil, t5 + 30 * 60_000L)
        assertTrue(lockedMid.isLocked)
        assertEquals(0, lockedMid.remainingRoomsInWindow)
        assertEquals(30 * 60_000L, lockedMid.remainingCooldownMs)

        // After 1 hour -> cooldown clears and full 5 rooms are available again
        val unlockedAfter = RoomCreateCooldown.evaluate(timestamps, cooldownUntil, t5 + RoomCreateCooldown.ONE_HOUR_MS)
        assertFalse(unlockedAfter.isLocked)
        assertEquals(5, unlockedAfter.remainingRoomsInWindow)
    }

    @Test
    fun `room message preserves mentions reply metadata and attached song`() {
        val track = ListenTrack(trackKey = "yt:abc12345678", videoId = "abc12345678", title = "Song")
        val msg = RoomMessage(
            id = "m1",
            senderUid = "u1",
            senderName = "Ansh",
            text = "@Vaibhav play this next!",
            mentionedUids = listOf("u2"),
            mentionedNames = listOf("Vaibhav"),
            replyToId = "m0",
            replyToSenderName = "Vaibhav",
            replyToSenderUid = "u2",
            replyToText = "What next?",
            attachedTrack = track
        )
        assertEquals(listOf("u2"), msg.mentionedUids)
        assertEquals("m0", msg.replyToId)
        assertEquals("u2", msg.replyToSenderUid)
        assertEquals("Song", msg.attachedTrack?.title)
    }

    @Test
    fun `chat anti-spam allows 8 messages in 10s then times out on 9th`() {
        var timestamps = emptyList<Long>()
        var timedOutUntil = 0L
        val t0 = 5_000_000L

        for (i in 0 until 8) {
            val res = ChatAntiSpam.tryConsumeSend(timestamps, timedOutUntil, t0 + i * 500L)
            assertTrue("Message ${i + 1} should be allowed", res.allowed)
            timestamps = res.recentTimestampsMs
            timedOutUntil = res.timedOutUntilMs
            assertEquals(0L, timedOutUntil)
        }

        // 9th message within 10s triggers anti-spam timeout
        val ninth = ChatAntiSpam.tryConsumeSend(timestamps, timedOutUntil, t0 + 4_500L)
        assertFalse(ninth.allowed)
        assertEquals(ChatAntiSpam.TIMEOUT_MS, ninth.remainingTimeoutMs)
        assertTrue(ninth.timedOutUntilMs > t0 + 4_500L)

        // Blocked while timeout is active
        val duringTimeout = ChatAntiSpam.evaluate(ninth.recentTimestampsMs, ninth.timedOutUntilMs, t0 + 10_000L)
        assertTrue(duringTimeout.isTimedOut)

        // Allowed again once timeout expires
        val afterTimeout = ChatAntiSpam.tryConsumeSend(ninth.recentTimestampsMs, ninth.timedOutUntilMs, ninth.timedOutUntilMs + 1L)
        assertTrue(afterTimeout.allowed)
    }

    @Test
    fun `room tab defaults to overview and supports switching plus mention badge`() {
        val initial = ListenTogetherUiState(
            connectionState = ListenTogetherConnectionState.CONNECTED,
            roomCode = "A7K9P2"
        )
        assertEquals(ListenTogetherRoomTab.OVERVIEW, initial.selectedRoomTab)
        assertFalse(initial.hasUnreadMention)
        assertFalse(initial.isChatTimedOut)

        val chatState = initial.copy(
            selectedRoomTab = ListenTogetherRoomTab.CHAT,
            hasUnreadMention = true,
            chatCooldownRemainingMs = 5_000L
        )
        assertEquals(ListenTogetherRoomTab.CHAT, chatState.selectedRoomTab)
        assertTrue(chatState.hasUnreadMention)
        assertTrue(chatState.isChatTimedOut)
    }
}
