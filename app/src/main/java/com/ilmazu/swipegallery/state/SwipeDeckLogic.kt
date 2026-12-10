package com.ilmazu.swipegallery.state

import com.ilmazu.swipegallery.model.PhotoItem

enum class SwipeAction {
    KEEP,
    TRASH,
}

data class HistoryEntry(
    val photoId: Long,
    val action: SwipeAction,
)

data class DeckState(
    val allPhotos: List<PhotoItem> = emptyList(),
    val keptIds: Set<Long> = emptySet(),
    val trashedIds: List<Long> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val selectedBucket: String? = null,
    val anchorPhotoId: Long? = null,
) {
    private val photosById: Map<Long, PhotoItem> by lazy(LazyThreadSafetyMode.NONE) {
        allPhotos.associateBy { it.id }
    }

    private val trashedIdSet: Set<Long> by lazy(LazyThreadSafetyMode.NONE) {
        trashedIds.toSet()
    }

    val buckets: List<Pair<String, Int>>
        get() = allPhotos
            .asSequence()
            .filter { it.bucketName.isNotBlank() }
            .groupingBy { it.bucketName }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

    val scopedPhotos: List<PhotoItem> by lazy(LazyThreadSafetyMode.NONE) {
        if (selectedBucket == null) {
            allPhotos
        } else {
            allPhotos.filter { it.bucketName == selectedBucket }
        }
    }

    val remainingPhotos: List<PhotoItem> by lazy(LazyThreadSafetyMode.NONE) {
        val base = scopedPhotos.filter { it.id !in keptIds && it.id !in trashedIdSet }
        val anchor = anchorPhotoId ?: return@lazy base
        val idx = base.indexOfFirst { it.id == anchor }
        if (idx > 0) base.drop(idx) + base.take(idx) else base
    }

    val currentPhoto: PhotoItem?
        get() = remainingPhotos.firstOrNull()

    val nextPhoto: PhotoItem?
        get() = remainingPhotos.getOrNull(1)

    val trashedPhotos: List<PhotoItem>
        get() = trashedIds.mapNotNull { photosById[it] }

    val trashedSizeBytes: Long
        get() = trashedPhotos.sumOf { it.sizeBytes }

    val totalCountInScope: Int
        get() = scopedPhotos.size

    val reviewedCountInScope: Int
        get() = totalCountInScope - remainingPhotos.size

    fun withLoadedPhotos(
        photos: List<PhotoItem>,
        savedKept: Set<Long>,
        savedTrashed: List<Long>,
        savedBucket: String? = selectedBucket,
        savedAnchorPhotoId: Long? = anchorPhotoId,
        savedHistory: List<HistoryEntry> = history,
    ): DeckState {
        val validIds = photos.asSequence().map { it.id }.toHashSet()
        val cleanTrashed = savedTrashed.asSequence().filter { it in validIds }.distinct().toList()
        val cleanTrashedSet = cleanTrashed.toHashSet()
        val cleanKept = savedKept.asSequence().filter { it in validIds && it !in cleanTrashedSet }.toSet()
        val cleanBucket = savedBucket?.takeIf { bucket -> photos.any { it.bucketName == bucket } }
        val cleanHistory = savedHistory.filter { it.photoId in validIds }.takeLast(MAX_HISTORY)
        val cleanAnchor = savedAnchorPhotoId?.takeIf {
            it in validIds && it !in cleanKept && it !in cleanTrashedSet
        }
        return copy(
            allPhotos = photos,
            keptIds = cleanKept,
            trashedIds = cleanTrashed,
            history = cleanHistory,
            selectedBucket = cleanBucket,
            anchorPhotoId = cleanAnchor,
        )
    }

    fun swipeCurrent(action: SwipeAction): DeckState {
        val photo = currentPhoto ?: return this
        val next = when (action) {
            SwipeAction.KEEP -> copy(
                keptIds = keptIds + photo.id,
                trashedIds = trashedIds.filterNot { it == photo.id },
                history = (history + HistoryEntry(photo.id, SwipeAction.KEEP)).takeLast(MAX_HISTORY),
            )
            SwipeAction.TRASH -> copy(
                keptIds = keptIds - photo.id,
                trashedIds = if (photo.id in trashedIdSet) trashedIds else trashedIds + photo.id,
                history = (history + HistoryEntry(photo.id, SwipeAction.TRASH)).takeLast(MAX_HISTORY),
            )
        }
        return next.copy(anchorPhotoId = next.remainingPhotos.firstOrNull()?.id)
    }

    fun undo(): DeckState {
        val last = history.lastOrNull() ?: return this
        val restoredPhoto = photosById[last.photoId]
        val nextBucket = if (selectedBucket != null && restoredPhoto?.bucketName != selectedBucket) {
            null
        } else {
            selectedBucket
        }
        return when (last.action) {
            SwipeAction.KEEP -> copy(
                keptIds = keptIds - last.photoId,
                history = history.dropLast(1),
                selectedBucket = nextBucket,
                anchorPhotoId = last.photoId,
            )
            SwipeAction.TRASH -> copy(
                trashedIds = trashedIds.filterNot { it == last.photoId },
                history = history.dropLast(1),
                selectedBucket = nextBucket,
                anchorPhotoId = last.photoId,
            )
        }
    }

    fun restoreFromTrash(photoId: Long): DeckState {
        val next = copy(
            trashedIds = trashedIds.filterNot { it == photoId },
            history = history.filterNot { it.photoId == photoId && it.action == SwipeAction.TRASH },
        )
        return if (next.anchorPhotoId == null) {
            next.copy(anchorPhotoId = photoId)
        } else {
            next
        }
    }

    fun restoreAllFromTrash(): DeckState = copy(
        trashedIds = emptyList(),
        history = history.filterNot { it.action == SwipeAction.TRASH },
    )

    fun commitTrashSuccess(deletedIds: Set<Long>): DeckState {
        val nextAnchor = anchorPhotoId?.takeUnless { it in deletedIds }
        return copy(
            allPhotos = allPhotos.filterNot { it.id in deletedIds },
            keptIds = keptIds - deletedIds,
            trashedIds = trashedIds.filterNot { it in deletedIds },
            history = history.filterNot { it.photoId in deletedIds },
            anchorPhotoId = nextAnchor,
        )
    }

    fun resetKept(): DeckState = copy(
        keptIds = emptySet(),
        history = history.filterNot { it.action == SwipeAction.KEEP },
        anchorPhotoId = null,
    )

    fun selectBucket(bucket: String?): DeckState = copy(
        selectedBucket = bucket,
        anchorPhotoId = null,
    )

    private companion object {
        const val MAX_HISTORY = 100
    }
}

fun encodeIds(ids: Collection<Long>): String = ids.joinToString(",")

fun decodeIds(raw: String?): List<Long> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(',').mapNotNull { it.trim().toLongOrNull() }
}

fun encodeHistory(entries: List<HistoryEntry>): String =
    entries.takeLast(100).joinToString(",") { entry ->
        val code = if (entry.action == SwipeAction.KEEP) "K" else "T"
        "${entry.photoId}:$code"
    }

fun decodeHistory(raw: String?): List<HistoryEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(',').mapNotNull { token ->
        val parts = token.trim().split(':')
        if (parts.size != 2) return@mapNotNull null
        val id = parts[0].toLongOrNull() ?: return@mapNotNull null
        val action = when (parts[1]) {
            "K" -> SwipeAction.KEEP
            "T" -> SwipeAction.TRASH
            else -> return@mapNotNull null
        }
        HistoryEntry(id, action)
    }
}

fun resolveSwipeGesture(
    offsetX: Float,
    velocityX: Float,
    distanceThresholdPx: Float,
    flingVelocityPx: Float,
    minFlingDistancePx: Float,
): SwipeAction? = when {
    offsetX >= distanceThresholdPx || (velocityX >= flingVelocityPx && offsetX >= minFlingDistancePx) ->
        SwipeAction.KEEP
    offsetX <= -distanceThresholdPx || (velocityX <= -flingVelocityPx && offsetX <= -minFlingDistancePx) ->
        SwipeAction.TRASH
    else -> null
}
