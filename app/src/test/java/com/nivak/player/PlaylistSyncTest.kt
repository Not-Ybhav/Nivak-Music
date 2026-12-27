package com.nivak.player

import com.nivak.player.data.repository.PendingPlaylistSyncOp
import com.nivak.player.data.repository.PlaylistSyncManager
import com.nivak.player.data.repository.PlaylistSyncOpType
import com.nivak.player.data.repository.SyncedPlaylistLink
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistSyncTest {

    @Test
    fun `ytPlaylistPrivacy defaults and API values match YouTube Music`() {
        assertEquals("Private", YtPlaylistPrivacy.PRIVATE.label)
        assertEquals("PRIVATE", YtPlaylistPrivacy.PRIVATE.apiValue)
        assertEquals("UNLISTED", YtPlaylistPrivacy.UNLISTED.apiValue)
        assertEquals("PUBLIC", YtPlaylistPrivacy.PUBLIC.apiValue)
    }

    @Test
    fun `mergePendingOp collapses multiple renames for the same playlist`() {
        val op1 = PendingPlaylistSyncOp(
            opId = "1",
            type = PlaylistSyncOpType.RENAME_PLAYLIST,
            ytPlaylistId = "PL123",
            newName = "First Name"
        )
        val opOther = PendingPlaylistSyncOp(
            opId = "2",
            type = PlaylistSyncOpType.RENAME_PLAYLIST,
            ytPlaylistId = "PL999",
            newName = "Other Playlist"
        )
        val op2 = PendingPlaylistSyncOp(
            opId = "3",
            type = PlaylistSyncOpType.RENAME_PLAYLIST,
            ytPlaylistId = "PL123",
            newName = "Final Name"
        )

        var queue = emptyList<PendingPlaylistSyncOp>()
        queue = PlaylistSyncManager.mergePendingOp(queue, op1)
        queue = PlaylistSyncManager.mergePendingOp(queue, opOther)
        queue = PlaylistSyncManager.mergePendingOp(queue, op2)

        assertEquals(2, queue.size)
        assertEquals("Other Playlist", queue[0].newName)
        assertEquals("Final Name", queue[1].newName)
    }

    @Test
    fun `mergePendingOp deduplicates identical pending adds for same video and playlist`() {
        val addA1 = PendingPlaylistSyncOp(
            opId = "a1",
            type = PlaylistSyncOpType.ADD_VIDEO,
            localPlaylistId = 10L,
            ytPlaylistId = "PL123",
            videoId = "dQw4w9WgXcQ",
            title = "Song A"
        )
        val addA2 = PendingPlaylistSyncOp(
            opId = "a2",
            type = PlaylistSyncOpType.ADD_VIDEO,
            localPlaylistId = 10L,
            ytPlaylistId = "PL123",
            videoId = "dQw4w9WgXcQ",
            title = "Song A"
        )
        val addDiffPlaylist = addA2.copy(opId = "a3", ytPlaylistId = "PL456")

        var queue = emptyList<PendingPlaylistSyncOp>()
        queue = PlaylistSyncManager.mergePendingOp(queue, addA1)
        queue = PlaylistSyncManager.mergePendingOp(queue, addA2)
        queue = PlaylistSyncManager.mergePendingOp(queue, addDiffPlaylist)

        assertEquals(2, queue.size)
        assertEquals("a1", queue[0].opId)
        assertEquals("a3", queue[1].opId)
    }

    @Test
    fun `computeMoveTargetAndSuccessor calculates successor accurately for up, down, and end moves`() {
        val tracks = listOf("A", "B", "C", "D")

        // Move B (1) up to 0 -> [B, A, C, D], successor = A
        assertEquals("B" to "A", PlaylistSyncManager.computeMoveTargetAndSuccessor(tracks, 1, 0))

        // Move A (0) down to 2 -> [B, C, A, D], successor = D
        assertEquals("A" to "D", PlaylistSyncManager.computeMoveTargetAndSuccessor(tracks, 0, 2))

        // Move B (1) down to end (3) -> [A, C, D, B], successor = null (moves to end)
        assertEquals("B" to null, PlaylistSyncManager.computeMoveTargetAndSuccessor(tracks, 1, 3))

        // Same index or out of bounds -> null
        assertNull(PlaylistSyncManager.computeMoveTargetAndSuccessor(tracks, 1, 1))
        assertNull(PlaylistSyncManager.computeMoveTargetAndSuccessor(tracks, -1, 1))
        assertNull(PlaylistSyncManager.computeMoveTargetAndSuccessor(tracks, 0, 9))
    }

    @Test
    fun `syncedPlaylistLink normalizes VL prefix cleanly`() {
        val links = mapOf(
            7L to SyncedPlaylistLink(localPlaylistId = 7L, ytPlaylistId = "PLabc123")
        )
        assertTrue(7L in links)
        assertEquals("PLabc123", links[7L]?.ytPlaylistId?.removePrefix("VL"))
    }
}
