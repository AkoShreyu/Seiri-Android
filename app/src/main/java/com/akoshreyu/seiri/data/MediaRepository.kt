package com.akoshreyu.seiri.data

// Adapted from Coon Gallery (https://github.com/BOTPanzer/Coon-Gallery)
// Library.kt — MediaStore files query that includes trashed items.

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.Log
import com.akoshreyu.seiri.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class MediaLibrary(
    val loading: Boolean = true,
    val items: List<MediaItem> = emptyList(),
    val albums: List<Album> = emptyList(),
    val pinnedPaths: List<String> = emptyList(),
    val volumeRoots: List<VolumeRoot> = emptyList(),
    val internalStorageLabel: String = "",
)

class MediaRepository(
    private val context: Context,
    private val preferences: UserPreferences,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val signals = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    private val generation = AtomicLong()
    private val _library = MutableStateFlow(MediaLibrary())
    val library: StateFlow<MediaLibrary> = _library.asStateFlow()

    private var registered = false
    private var prefsJob: kotlinx.coroutines.Job? = null
    private var signalJob: kotlinx.coroutines.Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            signals.tryEmit(Unit)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            signals.tryEmit(Unit)
        }
    }

    fun onAppVisible() {
        if (prefsJob?.isActive == true) return
        registerObserver()
        prefsJob = scope.launch {
            preferences.snapshots.collect { snapshot -> load(snapshot) }
        }
        signalJob = scope.launch {
            var pending: kotlinx.coroutines.Job? = null
            signals.collect {
                pending?.cancel()
                pending = launch {
                    delay(REFRESH_DEBOUNCE_MS)
                    load(preferences.current())
                }
            }
        }
    }

    fun onAppHidden() {
        prefsJob?.cancel()
        signalJob?.cancel()
        prefsJob = null
        signalJob = null
        generation.incrementAndGet()
        if (registered) {
            appContext.contentResolver.unregisterContentObserver(observer)
            registered = false
        }
    }

    private fun registerObserver() {
        if (registered) return
        appContext.contentResolver.registerContentObserver(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            true,
            observer,
        )
        registered = true
    }

    private suspend fun load(snapshot: PreferenceSnapshot) {
        val ticket = generation.incrementAndGet()
        val loaded = try {
            withContext(Dispatchers.IO) {
                LoadedMedia(query(snapshot.hiddenFolders), readVolumeRoots())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "MediaStore query failed", error)
            if (generation.get() == ticket) {
                _library.value = _library.value.copy(loading = false)
            }
            return
        }
        if (generation.get() != ticket) return
        val internalStorageLabel = appContext.getString(R.string.internal_storage)
        val albums = AlbumGrouping.group(
            loaded.items.filter { !it.isTrashed },
            loaded.volumeRoots,
            internalStorageLabel,
        )
        _library.value = MediaLibrary(
            loading = false,
            items = loaded.items,
            albums = albums,
            pinnedPaths = snapshot.pinnedPaths,
            volumeRoots = loaded.volumeRoots,
            internalStorageLabel = internalStorageLabel,
        )
    }

    private fun readVolumeRoots(): List<VolumeRoot> {
        val manager = appContext.getSystemService(StorageManager::class.java) ?: return emptyList()
        return manager.storageVolumes.mapNotNull { volume ->
            val directory = volume.directory ?: return@mapNotNull null
            VolumeRoot(
                path = directory.absolutePath,
                isPrimary = volume.isPrimary,
                description = volume.getDescription(appContext),
            )
        }
    }

    private fun query(hiddenFolders: Set<String>): List<MediaItem> {
        val visibility = FolderRules.visibilitySelection(MediaStore.MediaColumns.DATA, hiddenFolders)
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?) AND ${visibility.clause}"
        val selectionArgs = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
        ) + visibility.args.toTypedArray()
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }
        val cursor = appContext.contentResolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            PROJECTION,
            queryArgs,
            null,
        ) ?: return emptyList()
        cursor.use { rows ->
            val idIndex = rows.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val dataIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
            val nameIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val takenIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val modifiedIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val durationIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val favoriteIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_FAVORITE)
            val trashedIndex = rows.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)
            val items = ArrayList<MediaItem>(rows.count.coerceAtLeast(0))
            while (rows.moveToNext()) {
                val path = rows.optionalString(dataIndex) ?: continue
                if (!FolderRules.isPathVisible(path, hiddenFolders)) continue
                val mime = rows.optionalString(mimeIndex) ?: continue
                if (!mime.startsWith("image/") && !mime.startsWith("video/")) continue
                val id = rows.getLong(idIndex)
                val displayName = rows.optionalString(nameIndex).orEmpty().ifBlank { path.substringAfterLast('/') }
                // DATE_MODIFIED is unix seconds. DATE_TAKEN is milliseconds.
                val modifiedSeconds = rows.optionalLong(modifiedIndex)
                items += MediaItem(
                    id = id,
                    path = path,
                    displayName = displayName,
                    mimeType = mime,
                    dateTakenMillis = rows.optionalLong(takenIndex),
                    dateModifiedMillis = modifiedSeconds * 1000L,
                    durationMillis = rows.optionalLong(durationIndex),
                    isFavorite = rows.optionalInt(favoriteIndex) == 1,
                    isTrashed = rows.optionalInt(trashedIndex) == 1,
                    contentUri = android.content.ContentUris.withAppendedId(
                        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                        id,
                    ).toString(),
                )
            }
            return items
        }
    }

    private fun android.database.Cursor.optionalString(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun android.database.Cursor.optionalLong(index: Int): Long =
        if (isNull(index)) 0L else getLong(index)

    private fun android.database.Cursor.optionalInt(index: Int): Int =
        if (isNull(index)) 0 else getInt(index)

    private data class LoadedMedia(val items: List<MediaItem>, val volumeRoots: List<VolumeRoot>)

    private companion object {
        const val TAG = "SeiriMedia"
        const val REFRESH_DEBOUNCE_MS = 300L
        val PROJECTION = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.IS_FAVORITE,
            MediaStore.MediaColumns.IS_TRASHED,
        )
    }
}
