/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import kotlinx.coroutines.ExperimentalCoroutinesApi

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.Log
import androidx.paging.InvalidatingPagingSourceFactory
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.akoshreyu.seiri.data.db.ItemFingerprint
import com.akoshreyu.seiri.data.db.SeiriDatabase
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.tags.ParsedSidecar
import com.akoshreyu.seiri.tags.search.BoundQuery
import com.akoshreyu.seiri.tags.search.BoundScope
import com.akoshreyu.seiri.tags.search.FilterSheet
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * Home, album, and viewer state comes from MediaStore. Room is only the tag index.
 * Index batches never republish the photo list. Hide and pin update [browse] before any disk I/O.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaRepository(
    context: Context,
    private val preferences: UserPreferences,
    index: SeiriDatabase = SeiriDatabase.create(context),
    private val mediaStore: MediaStoreReader = MediaStoreReader(context),
) {
    private val appContext = context.applicationContext
    private val database = index
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeGate = Mutex()
    private val indexer = LibraryIndexer(database, FileSidecarStore) { block ->
        writeGate.withLock { block() }
    }
    private val editor = SidecarEditor(
        database = database,
        sidecars = FileSidecarStore,
        gate = { block -> writeGate.withLock { block() } },
        openReferenceTsv = {
            try {
                appContext.assets.open(REFERENCE_TAGS_ASSET)
            } catch (_: Exception) {
                null
            }
        },
    )
    private val fileActions = FileActions(
        index = RoomActionIndex(database, editor),
        files = JavaPairIo(),
        media = AndroidMediaPort(appContext),
    )
    private var pendingAction: PendingAction? = null
    private val searchRunner = SearchRunner(database.library())
    private val searchGeneration = MutableStateFlow(0)
    @Volatile private var lexiconCache: Pair<Int, SearchLexicon>? = null
    private val signals = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    private val session = AtomicLong()
    private val lock = Any()
    private val ready = CompletableDeferred<Unit>()
    private val overlayThrottle = ProgressThrottle()
    private val badgeBuffer = HashMap<Long, TagBadge>()
    private var inputs = Inputs()
    @Volatile private var prefsApplied = false
    private var started = false
    private var registered = false
    private var indexJob: Job? = null

    private val _browse = MutableStateFlow(LibraryBrowse())
    val browse: StateFlow<LibraryBrowse> = _browse.asStateFlow()
    private val _hiddenFolders = MutableStateFlow<Set<String>>(emptySet())
    val hiddenFolders: StateFlow<Set<String>> = _hiddenFolders.asStateFlow()
    private val _indexStatus = MutableStateFlow(IndexStatus.Idle)
    val indexStatus: StateFlow<IndexStatus> = _indexStatus.asStateFlow()
    private val _tagBadges = MutableStateFlow<Map<Long, TagBadge>>(emptyMap())
    val tagBadges: StateFlow<Map<Long, TagBadge>> = _tagBadges.asStateFlow()
    private val _untaggedCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val untaggedCounts: StateFlow<Map<String, Int>> = _untaggedCounts.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private val _jobMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val jobMessages: SharedFlow<String> = _jobMessages.asSharedFlow()
    private val _tagCatalog = MutableStateFlow<List<TagCatalogEntry>?>(null)
    val tagCatalogFlow: StateFlow<List<TagCatalogEntry>?> = _tagCatalog.asStateFlow()
    private val generation = MutableStateFlow(0)

    /** Library generation at this moment. Header selection reads it at the tap and after the load. */
    fun libraryGeneration(): Int = generation.value

    /** Search-index generation at this moment. Search header selection reads it with [libraryGeneration]. */
    fun searchGenerationNow(): Int = searchGeneration.value

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            signals.tryEmit(Unit)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            signals.tryEmit(Unit)
        }
    }

    init {
        scope.launch {
            val prefs = preferences.currentLibraryPrefs()
            update { current ->
                if (prefsApplied) current
                else current.copy(hidden = prefs.hiddenFolders, pinned = prefs.pinnedPaths)
            }
            prefsApplied = true
            ready.complete(Unit)
            editor.ensureReferenceTagsSeeded()
        }
    }

    fun onAppVisible() {
        registerObserver()
        ensureWorker()
        val ticket = session.get()
        scope.launch {
            ready.await()
            if (session.get() != ticket) return@launch
            launch { tagCatalog() }
            reloadCatalog(invalidatePages = true)
            if (session.get() != ticket) return@launch
            launchIndex()
        }
    }

    fun onAppHidden() {
        // Keep observer and active indexing alive in the application IO scope so
        // background updates (such as newly detected files, folders, or tag edits)
        // can finish without aborting.
    }

    suspend fun refresh() {
        _refreshing.value = true
        try {
            ready.await()
            reloadCatalog(invalidatePages = true)
            launchIndex()
        } finally {
            _refreshing.value = false
        }
    }

    fun hideAlbum(path: String) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        if (!prefsApplied) {
            scope.launch {
                ready.await()
                hideAlbum(folder)
            }
            return
        }
        update { current ->
            val hiding = (current.catalog.albums + current.stashed.values).filter { coveredBy(it.path, folder) }
            current.copy(
                hidden = current.hidden + folder,
                pinned = current.pinned.filterNot { coveredBy(it, folder) },
                stashed = current.stashed + hiding.associateBy { it.path },
            )
        }
        scope.launch {
            writeGate.withLock { deleteIndexedFolder(folder) }
            preferences.hideFolder(folder)
            // The open photo pager captured the previous hidden set.
            reloadCatalog(invalidatePages = true)
            tagCatalog()
        }
    }

    fun unhideAlbum(path: String) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        if (!prefsApplied) {
            scope.launch {
                ready.await()
                unhideAlbum(folder)
            }
            return
        }
        update { it.copy(hidden = it.hidden - folder) }
        scope.launch {
            preferences.unhideFolder(folder)
            reloadCatalog(invalidatePages = true)
            val current = snapshot()
            val media = mediaStore.queryUnder(folder, current.hidden)
            indexMedia(
                media = media,
                hiddenAtQuery = current.hidden,
                pinned = current.pinned,
                pruneMissing = false,
                publishStatus = false,
                ticket = session.get(),
            )
        }
    }

    fun setAlbumColumns(path: String, columns: Int?) {
        if (columns != null && columns !in 2..8) return
        scope.launch {
            val folder = FolderRules.normalizeFolderPath(path)
            val applied = writeGate.withLock { database.library().setAlbumColumns(folder, columns) }
            if (applied) patchAlbum(folder) { it.copy(columns = columns) }
        }
    }

    fun setAlbumBackdrop(path: String, itemId: Long?) {
        scope.launch {
            val folder = FolderRules.normalizeFolderPath(path)
            val applied: Pair<String, MediaItem?> = writeGate.withLock {
                val dao = database.library()
                if (!dao.setAlbumBackdrop(folder, itemId)) return@withLock null
                val image = when (itemId) {
                    null -> null
                    else -> dao.item(itemId)?.takeIf { item ->
                        !item.isTrashed &&
                            AlbumGrouping.parentFolderPath(item.path)?.let(FolderRules::normalizeFolderPath) == folder
                    }?.toMediaItem()
                }
                folder to image
            } ?: return@launch
            patchAlbum(applied.first) { album ->
                album.copy(backdropItemId = itemId, backdrop = applied.second)
            }
        }
    }

    fun togglePin(path: String) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        if (!prefsApplied) {
            scope.launch {
                ready.await()
                togglePin(folder)
            }
            return
        }
        var nowPinned = false
        update { current ->
            val without = current.pinned.filterNot { FolderRules.normalizeFolderPath(it) == folder }
            val next = if (without.size != current.pinned.size) without else current.pinned + folder
            nowPinned = next.any { FolderRules.normalizeFolderPath(it) == folder }
            current.copy(pinned = next)
        }
        scope.launch { preferences.setPinned(folder, nowPinned) }
    }

    /**
     * Capture time of every item in [albumKey], in [sort] order, loaded off the caller thread.
     * Re-read when the library changes. Used to place the fast scrubber without paging every row in.
     */
    fun albumSortTimes(albumKey: String, sort: SearchSort = SearchSort.Newest): Flow<LongArray> = flow {
        var previous = LongArray(0)
        generation.collect {
            val hidden = snapshot().hidden
            val next = try {
                withContext(Dispatchers.IO) { mediaStore.sortTimes(albumKey, hidden, sort) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Album date index failed", error)
                previous
            }
            if (!next.contentEquals(previous)) {
                previous = next
                emit(next)
            }
        }
    }

    suspend fun idsInAlbum(albumKey: String, ids: Collection<Long>): Set<Long> =
        withContext(Dispatchers.IO) {
            try {
                mediaStore.idsInAlbum(albumKey, snapshot().hidden, ids)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Album id check failed", error)
                ids.toSet()
            }
        }

    suspend fun allIdsInAlbum(albumKey: String): List<Long> =
        withContext(Dispatchers.IO) {
            try {
                mediaStore.allIdsInAlbum(albumKey, snapshot().hidden)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Album full id query failed", error)
                emptyList()
            }
        }

    suspend fun trashItemIds(): List<Long> = allIdsInAlbum(AlbumSources.TRASH)

    suspend fun idsPresent(ids: Collection<Long>, trashed: Boolean): Set<Long> =
        withContext(Dispatchers.IO) {
            try {
                mediaStore.idsPresent(ids, trashed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Selection id check failed", error)
                ids.toSet()
            }
        }

    fun albumPages(
        albumKey: String,
        sort: SearchSort = SearchSort.Newest,
        randomSeed: Long = 0L,
    ): Flow<PagingData<MediaItem>> = flow {
        // One pager for the life of the collector. A new pager would load from offset 0 and the
        // grid would clamp its saved index onto that first page.
        val factory = InvalidatingPagingSourceFactory {
            AlbumPagingSource(
                reader = mediaStore,
                albumKey = albumKey,
                hiddenFolders = snapshot().hidden,
                sort = sort,
                pageSize = PAGE_SIZE,
                randomSeed = randomSeed,
                roomLoader = if (sort.usesRoomIndex) { limit, offset ->
                    val bound = boundScopeForAlbum(albumKey)
                    if (bound == null) mediaStore.page(albumKey, snapshot().hidden, limit, offset, SearchSort.Newest, randomSeed)
                    else searchRunner.page(bound.copy(sort = sort), limit, offset)
                } else null,
                roomCount = if (sort.usesRoomIndex) {
                    {
                        val bound = boundScopeForAlbum(albumKey)
                        if (bound == null) mediaStore.countAlbum(albumKey, snapshot().hidden)
                        else searchRunner.count(bound.copy(sort = sort)).toInt()
                    }
                } else null,
            )
        }
        coroutineScope {
            val watch = launch {
                val trigger = if (sort.usesRoomIndex) combine(generation, searchGeneration) { a, b -> a to b } else generation
                trigger.drop(1).collect { factory.invalidate() }
            }
            try {
                emitAll(
                    Pager(
                        config = PagingConfig(
                            pageSize = PAGE_SIZE,
                            // Two pages: the anchor page and the page above it (getRefreshKey).
                            initialLoadSize = PAGE_SIZE * 2,
                            prefetchDistance = PAGE_SIZE,
                            enablePlaceholders = true,
                            jumpThreshold = PAGE_SIZE * 3,
                        ),
                        pagingSourceFactory = factory,
                    ).flow,
                )
            } finally {
                watch.cancel()
            }
        }
    }

    fun searchPages(query: BoundQuery, randomSeed: Long = 0L): Flow<PagingData<MediaItem>> =
        combine(generation, searchGeneration) { library, index -> library to index }
            .flatMapLatest {
                Pager(
                    config = PagingConfig(
                        pageSize = PAGE_SIZE,
                        initialLoadSize = PAGE_SIZE,
                        prefetchDistance = PAGE_SIZE / 2,
                        enablePlaceholders = false,
                    ),
                    pagingSourceFactory = { SearchPagingSource(searchRunner, query, randomSeed) },
                ).flow
            }

    suspend fun searchCount(query: BoundQuery): Long = searchRunner.count(query)

    suspend fun allSearchIds(query: BoundQuery, randomSeed: Long = 0L): List<Long> = withContext(Dispatchers.IO) {
        try {
            searchRunner.list(query, randomSeed).map { it.id }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "Search id query failed", error)
            emptyList()
        }
    }

    /** Folders the destination picker can offer. Hidden folders are left out. */
    suspend fun destinationFolders(): List<LibraryFolder> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val volumes = readVolumeRoots()
        val storageLabel = appContext.getString(R.string.internal_storage)
        database.library().allFolders()
            .asSequence()
            .filter { !it.hidden }
            .map { folder ->
                LibraryFolder(
                    name = AlbumNames.displayName(folder.path, volumes, storageLabel),
                    path = folder.path,
                )
            }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.path }))
            .toList()
    }

    /** Parent folder of each indexed item. Missing ids are left out. */
    suspend fun itemFolderPaths(ids: Collection<Long>): List<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        database.library().folderPathsForItems(ids.toList())
    }

    /** Direct files in each album. Nested albums are not included. */
    suspend fun itemIdsIn(paths: Collection<String>): List<Long> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val dao = database.library()
        paths.flatMap { path ->
            val like = FolderRules.likePrefix(path)
            dao.directItemIds(like, "$like/%")
        }.distinct()
    }

    /** One pair on [Dispatchers.IO], under the library write lock. The same function the worker calls per file. */
    suspend fun relocateOne(id: Long, destination: String, copy: Boolean): ActionReport = withLibrary {
        val report = if (copy) fileActions.copy(id, destination) else fileActions.move(id, destination)
        if (report.changed) publishActions(report.affected)
        report
    }

    fun cleanTemps(directory: String) {
        fileActions.cleanTemps(directory)
    }

    fun publishJobMessage(text: String) {
        if (text.isNotBlank()) _jobMessages.tryEmit(text)
    }

    /** More than one file. The worker input is the ids and the destination path. */
    fun enqueueRelocate(ids: List<Long>, destination: String, copy: Boolean) {
        if (ids.isEmpty()) return
        val requests = ids.chunked(FileJobWorker.CHUNK).map { chunk ->
            OneTimeWorkRequestBuilder<FileJobWorker>()
                .setInputData(
                    workDataOf(
                        FileJobWorker.KEY_IDS to chunk.toLongArray(),
                        FileJobWorker.KEY_DEST to destination,
                        FileJobWorker.KEY_COPY to copy,
                    ),
                )
                .build()
        }
        var continuation = WorkManager.getInstance(appContext)
            .beginUniqueWork(FileJobWorker.NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, requests.first())
        for (request in requests.drop(1)) {
            continuation = continuation.then(request)
        }
        continuation.enqueue()
    }

    /** Display name without its extension, for the rename dialog. */
    suspend fun itemBaseName(id: Long): String? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        database.library().item(id)?.name?.let(FileActions::baseName)
    }

    suspend fun beginRename(id: Long, baseName: String): ActionReport = withLibrary {
        val report = fileActions.rename(id, baseName)
        if (report.changed) publishActions(report.affected)
        report
    }

    suspend fun beginRenameFolder(path: String, name: String): ActionReport = withLibrary {
        val report = fileActions.renameFolder(path, name)
        if (report.changed) {
            for ((from, to) in report.movedFolders) followFolderPath(from, to)
            publishActions(report.affected)
        }
        report
    }

    suspend fun beginTrashFolders(paths: Collection<String>): ActionReport = beginBatch(PendingKind.Trash, emptyList()) {
        fileActions.trashFolders(paths)
    }

    suspend fun beginFavorite(ids: List<Long>): ActionReport = beginBatch(PendingKind.Favorite, ids) {
        val rows = ids.mapNotNull { database.library().item(it) }
        val value = rows.isEmpty() || rows.any { !it.isFavorite }
        fileActions.favorite(ids, value)
    }

    suspend fun beginTrash(ids: List<Long>, trashed: Boolean): ActionReport = beginBatch(
        if (trashed) PendingKind.Trash else PendingKind.Restore,
        ids,
    ) {
        fileActions.trash(ids, trashed)
    }

    suspend fun beginDelete(ids: List<Long>): ActionReport = beginBatch(PendingKind.Delete, ids) {
        fileActions.delete(ids)
    }

    /** Share does not read or write sidecars. */
    suspend fun shareIntent(ids: List<Long>): Intent = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val uris = ids.map { Uri.parse(MediaUris.file(it)) }
        val singleMime = ids.singleOrNull()?.let { database.library().mimeOf(it) }
        val send = if (uris.size <= 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = singleMime ?: "*/*"
                if (uris.isNotEmpty()) {
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    clipData = ClipData.newRawUri("", uris.first())
                }
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                val clip = ClipData.newRawUri("", uris.first())
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                clipData = clip
            }
        }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        Intent.createChooser(send, null)
    }

    suspend fun finishPending(ok: Boolean): ActionReport = withLibrary {
        val pending = pendingAction
        pendingAction = null
        if (pending == null) return@withLibrary ActionReport()
        if (!ok) {
            return@withLibrary ActionReport(
                errors = listOf(FileActionError("", FileActions.ACTION_CANCELLED)),
            )
        }
        val report = when (pending.kind) {
            PendingKind.Favorite -> fileActions.finishFavorite(pending.ids)
            PendingKind.Trash, PendingKind.Restore -> fileActions.finishTrash(pending.ids)
            PendingKind.Delete -> fileActions.finishDelete(pending.ids)
        }
        if (report.changed) publishActions(report.affected)
        report
    }

    private suspend fun beginBatch(
        kind: PendingKind,
        ids: List<Long>,
        run: suspend () -> ActionReport,
    ): ActionReport = withLibrary {
        val report = run()
        pendingAction = if (report.launch == null) null else PendingAction(kind, report.affected)
        if (report.changed && report.launch == null) publishActions(report.affected)
        report
    }

    private suspend fun <T> withLibrary(block: suspend () -> T): T = kotlinx.coroutines.withContext(Dispatchers.IO) {
        writeGate.withLock { block() }
    }

    private suspend fun publishActions(ids: List<Long>) {
        val dao = database.library()
        dao.refreshFolderStats()
        val distinct = ids.distinct()
        val present = dao.badgesFor(distinct).associate { row ->
            row.id to TagBadge(row.tagCount, row.hasSidecar != 0)
        }
        val rows = dao.itemsByIds(distinct).associateBy { it.id }
        for (id in distinct) storeSeed(id, rows[id]?.toMediaItem())
        synchronized(lock) {
            for (id in distinct) if (id !in present) badgeBuffer.remove(id)
            badgeBuffer.putAll(present)
        }
        _tagBadges.value = synchronized(lock) { badgeBuffer.toMap() }
        _untaggedCounts.value = dao.untaggedByFolder().associate { it.path to it.count }
        searchGeneration.update { it + 1 }
        generation.update { it + 1 }
        tagCatalog()
    }

    /** Untagged ids in [scope], from the search binder. Does not scan files. */
    suspend fun untaggedIds(scope: SearchScope): List<Long> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val lexicon = searchLexicon()
        val folderId = (scope as? SearchScope.Folder)?.let { folderId(it.path) }
        val tags = database.library().tagKeys()
        searchRunner.untaggedIds(scope, folderId, lexicon) { name, category ->
            tags.filter { it.name == name && (category == null || it.category == category) }.map { it.id }
        }
    }

    suspend fun loadSearch(query: BoundQuery, randomSeed: Long = 0L): List<MediaItem> =
        searchRunner.list(query, randomSeed)

    suspend fun searchSuggestions(
        category: String?,
        prefix: String,
        scope: SearchScope = SearchScope.Global,
        limit: Int = 8,
    ): List<TagSuggestion> {
        val scopedFolder = (scope as? SearchScope.Folder)?.let { folderId(it.path) }
        return searchRunner.suggest(category, prefix, limit, scope, scopedFolder)
    }

    suspend fun folderId(path: String): Long? =
        database.library().folderId(FolderRules.normalizeFolderPath(path))

    suspend fun bindSearch(chips: List<SearchChip>, scope: SearchScope, sort: SearchSort): BoundQuery? {
        val lexicon = searchLexicon()
        val folderId = (scope as? SearchScope.Folder)?.let { folderId(it.path) }
        val tags = database.library().tagKeys()
        return searchRunner.prepare(chips, lexicon, scope, folderId, sort) { name, category ->
            tags.filter { it.name == name && (category == null || it.category == category) }.map { it.id }
        }
    }

    /** Distinct extensions on visible items. Queried off the main thread when the filter sheet opens. */
    suspend fun visibleExtensions(): List<String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        FilterSheet.extensionsIn(database.library().visibleItemNames())
    }

    suspend fun searchLexicon(): SearchLexicon {
        val ticket = generation.value + searchGeneration.value
        lexiconCache?.takeIf { it.first == ticket }?.second?.let { return it }
        val dao = database.library()
        val tags = dao.tagKeys().map { SearchLexicon.TagHit(it.name, it.category) }
        val visible = dao.allFolders().filter { !it.hidden }
        val volumes = readVolumeRoots()
        val storageLabel = appContext.getString(R.string.internal_storage)
        val labels = visible.groupBy { it.name }.mapValues { (name, rows) ->
            AlbumNames.sharedDisplayName(name, rows.map { it.path }, volumes, storageLabel)
        }
        val lexicon = SearchLexicon(tags, visible.map { it.name }.distinct(), labels)
        lexiconCache = ticket to lexicon
        return lexicon
    }

    private val itemSeedCache = java.util.concurrent.ConcurrentHashMap<Long, MediaItem>()

    fun seedItem(item: MediaItem) {
        itemSeedCache[item.id] = item
    }

    fun cachedItem(id: Long): MediaItem? = itemSeedCache[id]

    suspend fun loadAlbum(
        albumKey: String,
        sort: SearchSort = SearchSort.Newest,
        randomSeed: Long = 0L,
    ): List<MediaItem> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            if (sort.usesRoomIndex) {
                val bound = boundScopeForAlbum(albumKey)
                if (bound == null) mediaStore.listAlbum(albumKey, snapshot().hidden, SearchSort.Newest, randomSeed)
                else searchRunner.list(bound.copy(sort = sort), randomSeed)
            } else {
                mediaStore.listAlbum(albumKey, snapshot().hidden, sort, randomSeed)
            }
        }

    private suspend fun boundScopeForAlbum(albumKey: String): BoundQuery? = when (val scope = SearchScope.fromKey(albumKey)) {
        SearchScope.Global, SearchScope.All -> BoundQuery(scope = BoundScope.Library)
        SearchScope.Favorites -> BoundQuery(scope = BoundScope.Favorites)
        SearchScope.Trash -> BoundQuery(scope = BoundScope.Trash)
        is SearchScope.Folder -> folderId(scope.path)?.let { BoundQuery(scope = BoundScope.Folder(it)) }
    }

    suspend fun item(id: Long): MediaItem? = itemSeedCache[id] ?: kotlinx.coroutines.withContext(Dispatchers.IO) {
        database.library().item(id)?.toMediaItem()?.also { itemSeedCache[id] = it }
    }

    /** Library row only. A deleted id is dropped from [itemSeedCache] and comes back null. */
    suspend fun freshItem(id: Long): MediaItem? = withContext(Dispatchers.IO) {
        val fresh = database.library().item(id)?.toMediaItem()
        storeSeed(id, fresh)
        fresh
    }

    suspend fun itemsByIds(ids: Collection<Long>): List<MediaItem> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val dao = database.library()
        val byId = LinkedHashMap<Long, MediaItem>(ids.size)
        for (chunk in ids.distinct().chunked(500)) {
            for (row in dao.itemsByIds(chunk)) {
                val item = row.toMediaItem()
                itemSeedCache[item.id] = item
                byId[item.id] = item
            }
        }
        for (id in ids) {
            if (id !in byId) {
                itemSeedCache[id]?.let { byId[id] = it }
            }
        }
        ids.mapNotNull { byId[it] }
    }

    suspend fun loadSidecar(mediaPath: String): LoadedSidecar = editor.load(mediaPath)

    suspend fun suggestTags(category: String, prefix: String, limit: Int = 8): List<TagSuggestion> =
        editor.suggest(category, prefix, limit)

    suspend fun suggestCategorizedTags(
        category: String,
        prefix: String,
        excludedNames: Set<String> = emptySet(),
    ): CategorizedTagSuggestions = editor.suggestCategorized(category, prefix, excludedNames)

    /** Tags in use. Reads strictly from `tags` off the main thread and updates [tagCatalogFlow]. */
    suspend fun tagCatalog(): List<TagCatalogEntry> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val entries = database.library().tagCatalog().map { row ->
            TagCatalogEntry(
                name = row.name,
                displayName = row.displayName.ifBlank { row.name },
                category = row.category,
                count = row.usageCount,
                cover = null,
            )
        }
        _tagCatalog.value = entries
        entries
    }

    /** Writes the sidecar and publishes the new badge immediately. A failed write changes nothing. */
    suspend fun saveSidecar(itemId: Long, mediaPath: String, text: String): SidecarSaveResult {
        val result = editor.save(itemId, mediaPath, text)
        when (result) {
            is SidecarSaveResult.Saved -> publishEdit(itemId, result.parsed, result.stat)
            is SidecarSaveResult.Conflict -> publishEdit(itemId, result.parsed, result.stat)
            SidecarSaveResult.Failed -> Unit
        }
        if (result !is SidecarSaveResult.Failed) {
            searchGeneration.update { it + 1 }
            scope.launch { tagCatalog() }
        }
        return result
    }

    /**
     * Writes multiple sidecars through [SidecarEditor.save] and publishes badges, untagged counts,
     * search generation, and the tag catalog in ~50-item chunks rather than once per item.
     */
    suspend fun saveSidecarsBatch(writes: List<SidecarWrite>): List<SidecarBatchResult> {
        if (writes.isEmpty()) return emptyList()
        val results = ArrayList<SidecarBatchResult>(writes.size)
        for (chunk in writes.chunked(SIDECAR_BATCH_PUBLISH_SIZE)) {
            val batchBadges = HashMap<Long, TagBadge>(chunk.size)
            var anyChanged = false
            for (write in chunk) {
                val res = editor.save(write.itemId, write.mediaPath, write.text)
                results += SidecarBatchResult(write.itemId, res)
                when (res) {
                    is SidecarSaveResult.Saved -> {
                        batchBadges[write.itemId] = TagBadge(res.parsed.tagCount, res.stat.exists)
                        rememberSeed(write.itemId)
                        anyChanged = true
                    }
                    is SidecarSaveResult.Conflict -> {
                        batchBadges[write.itemId] = TagBadge(res.parsed.tagCount, res.stat.exists)
                        rememberSeed(write.itemId)
                        anyChanged = true
                    }
                    SidecarSaveResult.Failed -> Unit
                }
            }
            if (anyChanged) {
                mergeBadges(batchBadges)
                _tagBadges.value = synchronized(lock) { badgeBuffer.toMap() }
                _untaggedCounts.value = database.library().untaggedByFolder().associate { it.path to it.count }
                searchGeneration.update { it + 1 }
                tagCatalog()
            }
        }
        return results
    }

    private suspend fun publishEdit(itemId: Long, parsed: ParsedSidecar, stat: SidecarStat) {
        rememberSeed(itemId)
        mergeBadges(mapOf(itemId to TagBadge(tagCount = parsed.tagCount, hasSidecar = stat.exists)))
        _tagBadges.value = synchronized(lock) { badgeBuffer.toMap() }
        _untaggedCounts.value = database.library().untaggedByFolder().associate { it.path to it.count }
    }

    /** Replaces the scroll cache with the current row, or drops it when the row is gone. */
    private suspend fun rememberSeed(id: Long) {
        storeSeed(id, database.library().item(id)?.toMediaItem())
    }

    private fun storeSeed(id: Long, fresh: MediaItem?) {
        if (fresh == null) itemSeedCache.remove(id) else itemSeedCache[id] = fresh
    }

    private fun ensureWorker() {
        if (started) return
        started = true
        scope.launch {
            var pending: Job? = null
            signals.collect {
                pending?.cancel()
                val ticket = session.get()
                pending = launch {
                    delay(REFRESH_DEBOUNCE_MS)
                    if (session.get() != ticket) return@launch
                    reloadCatalog(invalidatePages = true)
                    if (session.get() != ticket) return@launch
                    launchIndex()
                }
            }
        }
    }

    private fun launchIndex() {
        val ticket = session.get()
        indexJob?.cancel()
        indexJob = scope.launch {
            if (session.get() != ticket) return@launch
            try {
                val current = snapshot()
                indexMedia(
                    media = mediaStore.query(current.hidden),
                    hiddenAtQuery = current.hidden,
                    pinned = current.pinned,
                    pruneMissing = true,
                    publishStatus = true,
                    ticket = ticket,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Library index failed", error)
                if (session.get() == ticket) _indexStatus.value = IndexStatus.Idle
            }
        }
    }

    private suspend fun indexMedia(
        media: List<ScannedMedia>,
        hiddenAtQuery: Set<String>,
        pinned: List<String>,
        pruneMissing: Boolean,
        publishStatus: Boolean,
        ticket: Long,
    ) {
        if (session.get() != ticket) return
        val firstScan = isFirstLibraryScan(
            databaseEmpty = database.library().itemCount() == 0,
            markedComplete = preferences.isInitialIndexComplete(),
        )
        if (publishStatus) loadStoredBadges(ticket)
        indexer.index(
            media = media,
            sync = FolderSync(hiddenAtQuery, pinned),
            pruneMissing = pruneMissing,
            include = { item ->
                val parent = AlbumGrouping.parentFolderPath(item.path) ?: return@index false
                snapshot().hidden.none { coveredBy(parent, it) }
            },
            retainMissing = { fingerprint -> stillUnhidden(fingerprint, hiddenAtQuery) },
            onBadges = { batch ->
                if (session.get() == ticket) mergeBadges(batch)
            },
        ) { indexed, total, running ->
            if (session.get() != ticket) return@index
            val status = if (publishStatus) {
                IndexStatus(indexed, total, running, firstScan)
            } else {
                null
            }
            publishOverlay(force = !running, status = status)
        }
        if (session.get() != ticket) return
        searchGeneration.update { it + 1 }
        tagCatalog()
        if (publishStatus && shouldStoreInitialIndex(Environment.isExternalStorageManager())) {
            preferences.setInitialIndexComplete(true)
        }
    }

    private fun stillUnhidden(fingerprint: ItemFingerprint, hiddenAtQuery: Set<String>): Boolean {
        val parent = AlbumGrouping.parentFolderPath(fingerprint.path) ?: return false
        val wasHidden = hiddenAtQuery.any { coveredBy(parent, it) }
        val nowHidden = snapshot().hidden.any { coveredBy(parent, it) }
        return wasHidden && !nowHidden
    }

    private suspend fun loadStoredBadges(ticket: Long) {
        val stored = database.library().storedBadges()
        if (stored.isEmpty() || session.get() != ticket) return
        mergeBadges(stored.associate { row -> row.id to TagBadge(row.tagCount, row.hasSidecar != 0) })
        _tagBadges.value = synchronized(lock) { badgeBuffer.toMap() }
        _untaggedCounts.value = database.library().untaggedByFolder().associate { it.path to it.count }
    }

    private fun mergeBadges(batch: Map<Long, TagBadge>) {
        if (batch.isEmpty()) return
        synchronized(lock) { badgeBuffer.putAll(batch) }
    }

    private suspend fun publishOverlay(force: Boolean, status: IndexStatus?) {
        val allowed = synchronized(lock) { overlayThrottle.allow(force) }
        if (!allowed) return
        if (status != null) _indexStatus.value = status
        _tagBadges.value = synchronized(lock) { badgeBuffer.toMap() }
        _untaggedCounts.value = database.library().untaggedByFolder().associate { it.path to it.count }
    }

    private suspend fun reloadCatalog(invalidatePages: Boolean) {
        val ticket = session.get()
        val hidden = snapshot().hidden
        val loaded = try {
            mediaStore.queryCatalog(hidden)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "MediaStore catalog failed", error)
            update { current -> current.copy(catalog = current.catalog.copy(loading = false)) }
            return
        }
        if (session.get() != ticket) return
        val named = loaded.toBrowse(readVolumeRoots(), appContext.getString(R.string.internal_storage))
        val layouts = database.library().allFolders().associate { folder ->
            FolderRules.normalizeFolderPath(folder.path) to FolderLayout(folder.columns, folder.backdropItemId)
        }
        val laidOut = named.copy(albums = attachBackdrops(overlayFolderLayout(named.albums, layouts)))
        update { current ->
            if (current.hidden != hidden) return@update current
            val present = laidOut.albums.map { it.path }.toSet()
            current.copy(catalog = laidOut, stashed = current.stashed.filterKeys { it !in present })
        }
        if (snapshot().hidden != hidden) {
            reloadCatalog(invalidatePages)
            return
        }
        if (invalidatePages) generation.update { it + 1 }
    }

    private suspend fun attachBackdrops(albums: List<Album>): List<Album> {
        if (albums.none { it.backdropItemId != null }) return albums
        val dao = database.library()
        return albums.map { album ->
            val id = album.backdropItemId ?: return@map album
            val row = dao.item(id) ?: return@map album
            val parent = AlbumGrouping.parentFolderPath(row.path)?.let(FolderRules::normalizeFolderPath)
            if (row.isTrashed || parent != FolderRules.normalizeFolderPath(album.path)) {
                album.copy(backdrop = null)
            } else {
                album.copy(backdrop = row.toMediaItem())
            }
        }
    }

    private fun patchAlbum(path: String, block: (Album) -> Album) {
        val folder = FolderRules.normalizeFolderPath(path)
        if (folder.isEmpty()) return
        update { current ->
            fun Album.patched() = if (FolderRules.normalizeFolderPath(this.path) == folder) block(this) else this
            current.copy(
                catalog = current.catalog.copy(albums = current.catalog.albums.map { it.patched() }),
                stashed = current.stashed.mapValues { (_, album) -> album.patched() },
            )
        }
    }

    private suspend fun deleteIndexedFolder(folder: String) {
        val dao = database.library()
        val like = FolderRules.likePrefix(folder)
        dao.deleteTagsUnder(like)
        dao.deleteItemsUnder(like)
        dao.deleteFoldersUnder(folder, like)
        dao.recomputeUsage()
        dao.deleteUnusedTags()
    }

    private suspend fun followFolderPath(from: String, to: String) {
        val source = FolderRules.normalizeFolderPath(from)
        val dest = FolderRules.normalizeFolderPath(to)
        val renamed = dest.substringAfterLast('/')
        update { current ->
            val albums = current.catalog.albums.map { album ->
                val next = FolderRules.rewriteRoot(album.path, source, dest)
                val currentPath = FolderRules.normalizeFolderPath(album.path)
                when {
                    next == currentPath -> album
                    currentPath == source -> album.copy(path = next, name = renamed)
                    else -> album.copy(path = next)
                }
            }
            current.copy(
                catalog = current.catalog.copy(albums = albums),
                hidden = current.hidden.map { FolderRules.rewriteRoot(it, source, dest) }.toSet(),
                pinned = current.pinned.map { FolderRules.rewriteRoot(it, source, dest) }.distinct(),
                stashed = current.stashed.entries.associate { (path, album) ->
                    val next = FolderRules.rewriteRoot(path, source, dest)
                    val currentPath = FolderRules.normalizeFolderPath(path)
                    val updated = when {
                        next == currentPath -> album
                        currentPath == source -> album.copy(path = next, name = renamed)
                        else -> album.copy(path = next)
                    }
                    next to updated
                },
            )
        }
        preferences.rewriteFolder(source, dest)
    }

    private fun update(block: (Inputs) -> Inputs) {
        synchronized(lock) {
            inputs = block(inputs)
            _browse.value = AlbumVisibility.apply(
                catalog = inputs.catalog,
                hidden = inputs.hidden,
                pinned = inputs.pinned,
                stashed = inputs.stashed.values.toList(),
            )
            _hiddenFolders.value = inputs.hidden
        }
    }

    private fun snapshot(): Inputs = synchronized(lock) { inputs }

    private fun registerObserver() {
        if (registered) return
        appContext.contentResolver.registerContentObserver(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            true,
            observer,
        )
        registered = true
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

    private fun LibraryCatalog.toBrowse(volumes: List<VolumeRoot>, label: String) = LibraryBrowse(
        loading = false,
        allCount = allCount,
        allSizeBytes = allSizeBytes,
        allCover = allCover,
        favoritesCount = favoritesCount,
        favoritesSizeBytes = favoritesSizeBytes,
        favoritesCover = favoritesCover,
        trashCount = trashCount,
        trashSizeBytes = trashSizeBytes,
        trashCover = trashCover,
        albums = albums.map { album ->
            album.copy(name = AlbumNames.displayName(album.path, volumes, label))
        },
        volumeRoots = volumes,
        internalStorageLabel = label,
    )

    private data class Inputs(
        val catalog: LibraryBrowse = LibraryBrowse(),
        val hidden: Set<String> = emptySet(),
        val pinned: List<String> = emptyList(),
        val stashed: Map<String, Album> = emptyMap(),
    )

    private data class PendingAction(val kind: PendingKind, val ids: List<Long>)

    private enum class PendingKind { Favorite, Trash, Restore, Delete }

    private companion object {
        const val TAG = "SeiriMedia"
        const val REFRESH_DEBOUNCE_MS = 300L
        const val PAGE_SIZE = 100
        const val SIDECAR_BATCH_PUBLISH_SIZE = 50
        const val REFERENCE_TAGS_ASSET = "danbooru_tags.tsv"
    }
}

data class SidecarWrite(
    val itemId: Long,
    val mediaPath: String,
    val text: String,
)

data class SidecarBatchResult(
    val itemId: Long,
    val result: SidecarSaveResult,
)

private fun coveredBy(path: String, folder: String): Boolean {
    val normal = FolderRules.normalizeFolderPath(path)
    val hidden = FolderRules.normalizeFolderPath(folder)
    if (hidden.isEmpty()) return false
    return normal == hidden || normal.startsWith("$hidden/")
}
