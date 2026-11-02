package com.akoshreyu.seiri.data

data class MediaItem(
    val id: Long,
    val path: String,
    val relativePath: String,
    val bucketName: String,
    val displayName: String,
    val mimeType: String,
    val dateTakenMillis: Long,
    val dateModifiedMillis: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMillis: Long,
    val isFavorite: Boolean,
    val isTrashed: Boolean,
    val contentUri: String,
) {
    val isVideo: Boolean get() = mimeType.startsWith("video/")

    /** [dateTakenMillis] when MediaStore has one, otherwise [dateModifiedMillis]. */
    fun sortTimeMillis(): Long = if (dateTakenMillis > 0L) dateTakenMillis else dateModifiedMillis
}

/** Older captures compare as less. Equal timestamps break ties toward the lower id. */
internal val BY_CAPTURE_TIME: Comparator<MediaItem> =
    compareBy<MediaItem> { it.sortTimeMillis() }.thenBy { it.id }

/** Newest capture first. Equal timestamps break ties toward the higher id. */
val NEWEST_FIRST: Comparator<MediaItem> = BY_CAPTURE_TIME.reversed()

fun Iterable<MediaItem>.newestOrNull(): MediaItem? = maxWithOrNull(BY_CAPTURE_TIME)
