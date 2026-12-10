package com.ilmazu.swipegallery.data

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.provider.MediaStore
import com.ilmazu.swipegallery.model.PhotoItem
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
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val items = ArrayList<PhotoItem>()

        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateTakenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: "Foto_$id"
                val bucket = cursor.getString(bucketCol)?.takeIf { it.isNotBlank() } ?: "Galleria"
                val dateTaken = cursor.getLong(dateTakenCol)
                val dateAdded = cursor.getLong(dateAddedCol)
                val size = cursor.getLong(sizeCol)
                val timestampMs = if (dateTaken > 0L) dateTaken else dateAdded * 1000L

                items.add(
                    PhotoItem(
                        id = id,
                        displayName = name,
                        bucketName = bucket,
                        dateTakenMs = timestampMs,
                        sizeBytes = size,
                    )
                )
            }
        }

        items.sortByDescending { it.dateTakenMs }
        items
    }

    fun createTrashIntentSender(context: Context, photoIds: List<Long>): IntentSender? {
        if (photoIds.isEmpty()) return null
        val uris = photoIds.map { id ->
            ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
        }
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
