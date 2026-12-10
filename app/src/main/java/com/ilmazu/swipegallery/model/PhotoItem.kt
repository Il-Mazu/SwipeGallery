package com.ilmazu.swipegallery.model

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import java.util.Locale

data class PhotoItem(
    val id: Long,
    val displayName: String,
    val bucketName: String,
    val dateTakenMs: Long,
    val sizeBytes: Long,
)

fun PhotoItem.contentUri(): Uri =
    ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
