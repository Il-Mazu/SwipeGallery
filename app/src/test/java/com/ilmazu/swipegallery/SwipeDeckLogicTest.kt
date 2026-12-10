package com.ilmazu.swipegallery

import com.ilmazu.swipegallery.model.PhotoItem
import com.ilmazu.swipegallery.model.formatDuration
import com.ilmazu.swipegallery.state.DeckState
import com.ilmazu.swipegallery.state.HistoryEntry
import com.ilmazu.swipegallery.state.SwipeAction
import com.ilmazu.swipegallery.state.decodeHistory
import com.ilmazu.swipegallery.state.decodeIds
import com.ilmazu.swipegallery.state.encodeHistory
import com.ilmazu.swipegallery.state.encodeIds
import com.ilmazu.swipegallery.state.resolveSwipeGesture
import com.ilmazu.swipegallery.update.isNewerVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeDeckLogicTest {
    private val samplePhotos = listOf(
        PhotoItem(id = 1L, displayName = "a.jpg", bucketName = "Camera", dateTakenMs = 3000L, sizeBytes = 1000L),
        PhotoItem(id = 2L, displayName = "b.jpg", bucketName = "WhatsApp", dateTakenMs = 2000L, sizeBytes = 2000L),
        PhotoItem(id = 3L, displayName = "c.jpg", bucketName = "Camera", dateTakenMs = 1000L, sizeBytes = 3000L),
    )

    @Test
    fun swipeKeepAndTrashUpdatesRemainingAndHistory() {
        val initial = DeckState(allPhotos = samplePhotos)

        val afterKeep = initial.swipeCurrent(SwipeAction.KEEP)
        assertEquals(setOf(1L), afterKeep.keptIds)
        assertEquals(2L, afterKeep.currentPhoto?.id)

        val afterTrash = afterKeep.swipeCurrent(SwipeAction.TRASH)
        assertEquals(listOf(2L), afterTrash.trashedIds)
        assertEquals(3L, afterTrash.currentPhoto?.id)
        assertEquals(2, afterTrash.history.size)
        assertEquals(2000L, afterTrash.trashedSizeBytes)
    }

    @Test
    fun multiStepUndoRestoresInReverseOrderAndClearsBucketIfNeeded() {
        val state = DeckState(allPhotos = samplePhotos)
            .swipeCurrent(SwipeAction.KEEP)
            .swipeCurrent(SwipeAction.TRASH)
            .selectBucket("Camera")

        val afterFirstUndo = state.undo()
        assertEquals(emptyList<Long>(), afterFirstUndo.trashedIds)
        assertNull(afterFirstUndo.selectedBucket)
        assertEquals(2L, afterFirstUndo.currentPhoto?.id)

        val afterSecondUndo = afterFirstUndo.undo()
        assertEquals(emptySet<Long>(), afterSecondUndo.keptIds)
        assertEquals(1L, afterSecondUndo.currentPhoto?.id)
    }

    @Test
    fun bucketFilteringScopesRemainingWithoutLosingGlobalState() {
        val state = DeckState(allPhotos = samplePhotos)
            .swipeCurrent(SwipeAction.TRASH)
            .selectBucket("Camera")

        assertEquals(listOf(3L), state.remainingPhotos.map { it.id })
        assertEquals(1, state.reviewedCountInScope)
        assertEquals(2, state.totalCountInScope)
        assertEquals(listOf(1L), state.trashedIds)
    }

    @Test
    fun restoreAndCommitTrashSuccessUpdateDeck() {
        val state = DeckState(allPhotos = samplePhotos)
            .swipeCurrent(SwipeAction.TRASH)
            .swipeCurrent(SwipeAction.TRASH)

        val afterSingleRestore = state.restoreFromTrash(1L)
        assertEquals(listOf(2L), afterSingleRestore.trashedIds)

        val afterCommit = afterSingleRestore.commitTrashSuccess(setOf(2L))
        assertEquals(listOf(1L, 3L), afterCommit.allPhotos.map { it.id })
        assertEquals(emptyList<Long>(), afterCommit.trashedIds)

        val afterRestoreAll = state.restoreAllFromTrash()
        assertEquals(emptyList<Long>(), afterRestoreAll.trashedIds)
    }

    @Test
    fun withLoadedPhotosResumesExactAnchorEvenWhenNewerPhotosArrive() {
        val newerPhoto = PhotoItem(id = 99L, displayName = "new.jpg", bucketName = "Camera", dateTakenMs = 5000L, sizeBytes = 500L)
        val reloaded = DeckState().withLoadedPhotos(
            photos = listOf(newerPhoto) + samplePhotos,
            savedKept = setOf(1L),
            savedTrashed = emptyList(),
            savedBucket = "Camera",
            savedAnchorPhotoId = 3L,
            savedHistory = listOf(HistoryEntry(1L, SwipeAction.KEEP)),
        )

        assertEquals("Camera", reloaded.selectedBucket)
        assertEquals(3L, reloaded.currentPhoto?.id)
        assertEquals(listOf(3L, 99L), reloaded.remainingPhotos.map { it.id })
        assertEquals(listOf(HistoryEntry(1L, SwipeAction.KEEP)), reloaded.history)
    }

    @Test
    fun withLoadedPhotosPrunesMissingAndResolvesConflicts() {
        val loaded = DeckState().withLoadedPhotos(
            photos = samplePhotos,
            savedKept = setOf(1L, 2L, 99L),
            savedTrashed = listOf(2L, 88L),
        )
        assertEquals(setOf(1L), loaded.keptIds)
        assertEquals(listOf(2L), loaded.trashedIds)
    }

    @Test
    fun encodeAndDecodeIdsAndHistoryRoundTrip() {
        assertEquals(emptyList<Long>(), decodeIds(null))
        assertEquals(emptyList<Long>(), decodeIds("  "))
        val encoded = encodeIds(listOf(10L, 20L, 30L))
        assertEquals(listOf(10L, 20L, 30L), decodeIds(encoded))

        val entries = listOf(HistoryEntry(10L, SwipeAction.KEEP), HistoryEntry(20L, SwipeAction.TRASH))
        assertEquals(entries, decodeHistory(encodeHistory(entries)))
        assertEquals(emptyList<HistoryEntry>(), decodeHistory(null))
    }

    @Test
    fun versionComparisonHandlesSemverAndTags() {
        assertTrue(isNewerVersion("v1.2.0", "1.1.0"))
        assertTrue(isNewerVersion("v2.0", "1.9.9"))
        assertTrue(isNewerVersion("v1.1.1-rc1", "1.1.0"))
        assertFalse(isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(isNewerVersion("v1.0.9", "1.1.0"))
    }

    @Test
    fun resolveSwipeGestureSupportsShortFlicksAndDistanceThreshold() {
        val threshold = 180f
        val flingVel = 1000f
        val minFlingDist = 50f

        assertNull(resolveSwipeGesture(40f, 200f, threshold, flingVel, minFlingDist))
        assertNull(resolveSwipeGesture(20f, 1500f, threshold, flingVel, minFlingDist))
        assertEquals(SwipeAction.KEEP, resolveSwipeGesture(190f, 0f, threshold, flingVel, minFlingDist))
        assertEquals(SwipeAction.TRASH, resolveSwipeGesture(-190f, 0f, threshold, flingVel, minFlingDist))
        assertEquals(SwipeAction.KEEP, resolveSwipeGesture(65f, 1200f, threshold, flingVel, minFlingDist))
        assertEquals(SwipeAction.TRASH, resolveSwipeGesture(-65f, -1200f, threshold, flingVel, minFlingDist))
    }

    @Test
    fun formatDurationAndMixedMediaDeckWork() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:09", formatDuration(9_000L))
        assertEquals("1:05", formatDuration(65_000L))
        assertEquals("1:02:05", formatDuration(3_725_000L))

        val mixed = listOf(
            PhotoItem(id = 10L, displayName = "clip.mp4", bucketName = "Camera", dateTakenMs = 4000L, sizeBytes = 5000L, isVideo = true, durationMs = 14_000L),
            PhotoItem(id = 11L, displayName = "pic.jpg", bucketName = "Camera", dateTakenMs = 3000L, sizeBytes = 1000L),
        )
        val afterTrash = DeckState(allPhotos = mixed).swipeCurrent(SwipeAction.TRASH)
        assertEquals(11L, afterTrash.currentPhoto?.id)
        assertEquals(true, afterTrash.trashedPhotos.single().isVideo)
    }
}
