package com.ilmazu.swipegallery.data

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.provider.MediaStore
import com.ilmazu.swipegallery.model.PhotoItem
import com.ilmazu.swipegallery.model.contentUri
import com.ilmazu.swipegallery.state.DeckState
import com.ilmazu.swipegallery.state.HistoryEntry
import com.ilmazu.swipegallery.state.decodeHistory
import com.ilmazu.swipegallery.state.decodeIds
import com.ilmazu.swipegallery.state.encodeHistory
import com.ilmazu.swipegallery.state.encodeIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object GalleryRepository {
    suspend fun loadPhotos(context: Context): List<PhotoItem> = withContext(Dispatchers.IO) {
        val items = ArrayList<PhotoItem>()
        items.addAll(
            queryMedia(
                context = context,
                uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                isVideo = false,
            )
        )
        items.addAll(
            queryMedia(
                context = context,
                uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                isVideo = true,
            )
        )
        items.sortByDescending { it.dateTakenMs }
        items
    }

    private fun queryMedia(
        context: Context,
        uri: Uri,
        isVideo: Boolean,
    ): List<PhotoItem> {
        val projection = if (isVideo) {
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_TAKEN,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.SIZE,
                MediaStore.Video.VideoColumns.DURATION,
            )
        } else {
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_TAKEN,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.SIZE,
            )
        }
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        val items = ArrayList<PhotoItem>()

        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val dateTakenCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val durationCol = if (isVideo) {
                    cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val fallbackPrefix = if (isVideo) "Video" else "Foto"
                    val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: "${fallbackPrefix}_$id"
                    val bucket = cursor.getString(bucketCol)?.takeIf { it.isNotBlank() } ?: "Galleria"
                    val dateTaken = cursor.getLong(dateTakenCol)
                    val dateAdded = cursor.getLong(dateAddedCol)
                    val size = cursor.getLong(sizeCol)
                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    val timestampMs = if (dateTaken > 0L) dateTaken else dateAdded * 1000L

                    items.add(
                        PhotoItem(
                            id = id,
                            displayName = name,
                            bucketName = bucket,
                            dateTakenMs = timestampMs,
                            sizeBytes = size,
                            isVideo = isVideo,
                            durationMs = durationMs,
                        )
                    )
                }
            }
        }
        return items
    }

    fun createTrashIntentSender(context: Context, items: List<PhotoItem>): IntentSender? {
        if (items.isEmpty()) return null
        val uris = items.map { it.contentUri() }
        return MediaStore.createTrashRequest(context.contentResolver, uris, true).intentSender
    }
}

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("swipe_gallery_session", Context.MODE_PRIVATE)

    fun loadKeptIds(): Set<Long> = decodeIds(prefs.getString(KEY_KEPT_IDS, null)).toSet()

    fun loadTrashedIds(): List<Long> = decodeIds(prefs.getString(KEY_TRASHED_IDS, null))

    fun loadSelectedBucket(): String? = prefs.getString(KEY_SELECTED_BUCKET, null)

    fun loadAnchorPhotoId(): Long? =
        prefs.getLong(KEY_ANCHOR_PHOTO_ID, NO_ANCHOR).takeIf { it != NO_ANCHOR }

    fun loadHistory(): List<HistoryEntry> = decodeHistory(prefs.getString(KEY_HISTORY, null))

    fun save(deck: DeckState) {
        val anchorToSave = deck.anchorPhotoId ?: deck.currentPhoto?.id ?: NO_ANCHOR
        prefs.edit()
            .putString(KEY_KEPT_IDS, encodeIds(deck.keptIds))
            .putString(KEY_TRASHED_IDS, encodeIds(deck.trashedIds))
            .putString(KEY_SELECTED_BUCKET, deck.selectedBucket)
            .putLong(KEY_ANCHOR_PHOTO_ID, anchorToSave)
            .putString(KEY_HISTORY, encodeHistory(deck.history))
            .apply()
    }

    private companion object {
        const val KEY_KEPT_IDS = "kept_ids"
        const val KEY_TRASHED_IDS = "trashed_ids"
        const val KEY_SELECTED_BUCKET = "selected_bucket"
        const val KEY_ANCHOR_PHOTO_ID = "anchor_photo_id"
        const val KEY_HISTORY = "history"
        const val NO_ANCHOR = -1L
    }
}
