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
    val isVideo: Boolean = false,
    val durationMs: Long = 0L,
)

fun PhotoItem.contentUri(): Uri {
    val base = if (isVideo) {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    return ContentUris.withAppendedId(base, id)
}

fun PhotoItem.mimeType(): String = if (isVideo) "video/*" else "image/*"

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
