/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.Log
import com.akoshreyu.seiri.data.db.FolderEntity
import com.akoshreyu.seiri.data.db.ItemEntity
import com.akoshreyu.seiri.data.db.SeiriDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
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
    val indexStatus: IndexStatus = IndexStatus.Idle,
)

class MediaRepository(
    context: Context,
    private val preferences: UserPreferences,
    index: SeiriDatabase = SeiriDatabase.create(context),
    private val mediaStore: MediaStoreReader = MediaStoreReader(context),
    private val indexer: LibraryIndexer = LibraryIndexer(index, FileSidecarStore),
) {
    private val appContext = context.applicationContext
    private val database = index
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val signals = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    private val queue = Channel<CompletableDeferred<Unit>>(Channel.UNLIMITED)
    private val session = AtomicLong()
    private val _library = MutableStateFlow(MediaLibrary())
    val library: StateFlow<MediaLibrary> = _library.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private var registered = false
    private var started = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            signals.tryEmit(Unit)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            signals.tryEmit(Unit)
        }
    }

    fun onAppVisible() {
        registerObserver()
        ensureWorker()
        requestScan()
    }

    fun onAppHidden() {
        session.incrementAndGet()
        if (registered) {
            appContext.contentResolver.unregisterContentObserver(observer)
            registered = false
        }
    }

    fun requestScan() {
        scope.launch { scanNow() }
    }

    suspend fun refresh() {
        _refreshing.value = true
        try {
            scanNow()
        } finally {
            _refreshing.value = false
        }
    }

    private fun ensureWorker() {
        if (started) return
        started = true
        scope.launch {
            preferences.libraryPrefs.collect { requestScan() }
        }
        scope.launch {
            var pending: Job? = null
            signals.collect {
                pending?.cancel()
                pending = launch {
                    delay(REFRESH_DEBOUNCE_MS)
                    requestScan()
                }
            }
        }
        scope.launch {
            while (isActive) {
                val first = queue.receive()
                val waiting = mutableListOf(first)
                while (true) {
                    val extra = queue.tryReceive().getOrNull() ?: break
                    waiting += extra
                }
                try {
                    runScan()
                    waiting.forEach { it.complete(Unit) }
                } catch (cancelled: CancellationException) {
                    waiting.forEach { it.completeExceptionally(cancelled) }
                    throw cancelled
                } catch (error: Exception) {
                    Log.e(TAG, "Library scan failed", error)
                    _library.value = _library.value.copy(loading = false, indexStatus = IndexStatus.Idle)
                    waiting.forEach { it.complete(Unit) }
                }
            }
        }
    }

    private suspend fun scanNow() {
        val done = CompletableDeferred<Unit>()
        queue.send(done)
        done.await()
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

    private suspend fun runScan() {
        val ticket = session.get()
        val prefs = preferences.currentLibraryPrefs()
        // A scan before All files access returns no media and must not consume the first scan.
        // An empty database is still the first scan even if that flag was set early.
        val firstScan = isFirstLibraryScan(
            databaseEmpty = database.library().itemCount() == 0,
            markedComplete = preferences.isInitialIndexComplete(),
        )
        val volumes = withContext(Dispatchers.IO) { readVolumeRoots() }
        if (session.get() != ticket) return
        val media = try {
            withContext(Dispatchers.IO) { mediaStore.query(prefs.hiddenFolders) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "MediaStore query failed", error)
            if (session.get() == ticket) {
                _library.value = _library.value.copy(loading = false, indexStatus = IndexStatus.Idle)
            }
            return
        }
        if (session.get() != ticket) return
        indexer.index(media, FolderSync(prefs.hiddenFolders, prefs.pinnedPaths)) { indexed, total, running ->
            if (session.get() != ticket) return@index
            val status = IndexStatus(indexed, total, running, firstScan)
            publish(prefs, volumes, status)
        }
        if (session.get() != ticket) return
        if (shouldStoreInitialIndex(Environment.isExternalStorageManager())) {
            preferences.setInitialIndexComplete(true)
        }
    }

    private suspend fun publish(prefs: LibraryPrefs, volumes: List<VolumeRoot>, status: IndexStatus) {
        val label = appContext.getString(R.string.internal_storage)
        val snapshot = withContext(Dispatchers.IO) {
            val dao = database.library()
            val items = dao.allItems().map { it.toMediaItem() }
            val folders = dao.allFolders()
            val albums = albumsFrom(folders, items, volumes, label)
            MediaLibrary(
                loading = false,
                items = items,
                albums = albums,
                pinnedPaths = prefs.pinnedPaths,
                volumeRoots = volumes,
                internalStorageLabel = label,
                indexStatus = status,
            )
        }
        _library.value = snapshot.copy(loading = snapshot.items.isEmpty() && status.running)
    }

    private fun albumsFrom(
        folders: List<FolderEntity>,
        items: List<MediaItem>,
        volumes: List<VolumeRoot>,
        label: String,
    ): List<Album> {
        val grouped = AlbumGrouping.group(items.filter { !it.isTrashed }, volumes, label)
        if (folders.isEmpty()) return grouped
        val byPath = grouped.associateBy { it.path }
        val indexed = folders.mapNotNull { folder ->
            if (folder.hidden || folder.itemCount <= 0) return@mapNotNull null
            val derived = byPath[folder.path] ?: return@mapNotNull null
            derived.copy(count = folder.itemCount, totalSizeBytes = folder.totalSize)
        }
        if (indexed.size != grouped.size) return grouped
        return indexed.sortedWith(compareByDescending<Album> { it.cover.sortTimeMillis() }.thenBy { it.path })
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

    private fun ItemEntity.toMediaItem(): MediaItem = MediaItem(
        id = id,
        path = path,
        displayName = name,
        mimeType = mime,
        dateTakenMillis = dateTaken,
        dateModifiedMillis = dateModified,
        durationMillis = duration,
        isFavorite = isFavorite,
        isTrashed = isTrashed,
        contentUri = ContentUris.withAppendedId(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            id,
        ).toString(),
        sizeBytes = size,
        width = width,
        height = height,
        sidecarPath = sidecarPath,
        sidecarMtimeMillis = sidecarMtime,
        sidecarSizeBytes = sidecarSize,
        rating = rating,
        tagCount = tagCount,
        hasSidecar = sidecarPath != null,
    )

    private companion object {
        const val TAG = "SeiriMedia"
        const val REFRESH_DEBOUNCE_MS = 300L
    }
}
