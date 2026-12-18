package com.cleansnap.app.ui.viewmodel

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cleansnap.app.CleanSnapApplication
import com.cleansnap.app.data.ai.AiScanProgress
import com.cleansnap.app.data.ai.BlurResult
import com.cleansnap.app.data.ai.SimilarGroup
import com.cleansnap.app.data.local.ThemeMode
import com.cleansnap.app.data.mediastore.MediaAlbum
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.MediaType
import com.cleansnap.app.data.mediastore.MediaTypeFilter
import com.cleansnap.app.data.mediastore.MinSizeFilter
import com.cleansnap.app.data.mediastore.SmartCategory
import com.cleansnap.app.data.mediastore.SortOption
import com.cleansnap.app.util.ZipShareHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FilterState(
    val selectedBucketId: Long? = null,
    val selectedBucketTitle: String = "All Media",
    val selectedCategory: SmartCategory? = null,
    val sortOption: SortOption = SortOption.SIZE_DESC,
    val minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
    val mediaTypeFilter: MediaTypeFilter = MediaTypeFilter.ALL
)

data class ReviewActionRecord(
    val mediaId: Long,
    val displayName: String,
    val wasTrashed: Boolean
)

data class ZipProgressState(
    val isZipping: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0
)

sealed interface UiEvent {
    data class LaunchPendingIntent(val pendingIntent: PendingIntent, val actionLabel: String) : UiEvent
    data class ShareZipIntent(val intent: Intent) : UiEvent
    data class ShowMessage(val message: String) : UiEvent
}

class CleanSnapViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CleanSnapApplication
    private val repo = app.mediaRepository
    private val categoryDao = app.database.mediaCategoryDao()
    private val aiCategorizer = app.aiCategorizer
    private val blurDetector = app.blurDetector
    private val similarDetector = app.similarPhotoDetector
    private val prefs = app.themePreferences

    val themeMode: StateFlow<ThemeMode> = prefs.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    private val _allMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    val allMedia: StateFlow<List<MediaItem>> = _allMedia.asStateFlow()

    private val _albums = MutableStateFlow<List<MediaAlbum>>(emptyList())
    val albums: StateFlow<List<MediaAlbum>> = _albums.asStateFlow()

    private val _trashedMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    val trashedMedia: StateFlow<List<MediaItem>> = _trashedMedia.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _filterState = MutableStateFlow(FilterState())
    val filterState: StateFlow<FilterState> = _filterState.asStateFlow()

    private val _gridColumns = MutableStateFlow(3)
    val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

    private val _quickTapMarkMode = MutableStateFlow(false)
    val quickTapMarkMode: StateFlow<Boolean> = _quickTapMarkMode.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _stagedForTrashIds = MutableStateFlow<Set<Long>>(emptySet())
    val stagedForTrashIds: StateFlow<Set<Long>> = _stagedForTrashIds.asStateFlow()

    private val _keptInSessionIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _reviewHistory = ArrayDeque<ReviewActionRecord>()

    private val _lastReviewAction = MutableStateFlow<ReviewActionRecord?>(null)
    val lastReviewAction: StateFlow<ReviewActionRecord?> = _lastReviewAction.asStateFlow()

    private val _reviewUndoCount = MutableStateFlow(0)
    val reviewUndoCount: StateFlow<Int> = _reviewUndoCount.asStateFlow()

    // Anchor ID so Quick Review starts directly from any photo tapped in the Grid
    private val _reviewStartAnchorId = MutableStateFlow<Long?>(null)

    val categorizedMap: StateFlow<Map<Long, SmartCategory>> = categoryDao.observeAll()
        .combine(_allMedia) { entities, _ ->
            entities.mapNotNull { entity ->
                runCatching { entity.mediaId to SmartCategory.valueOf(entity.categoryName) }.getOrNull()
            }.toMap()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _aiScanProgress = MutableStateFlow(AiScanProgress(0, 0, false))
    val aiScanProgress: StateFlow<AiScanProgress> = _aiScanProgress.asStateFlow()

    private val _lastCategorizedScopeIds = MutableStateFlow<Set<Long>>(emptySet())
    val lastCategorizedScopeIds: StateFlow<Set<Long>> = _lastCategorizedScopeIds.asStateFlow()

    private val _lastCategorizedScopeLabel = MutableStateFlow<String?>(null)
    val lastCategorizedScopeLabel: StateFlow<String?> = _lastCategorizedScopeLabel.asStateFlow()

    private val _lastCategorizedBucketId = MutableStateFlow<Long?>(null)
    val lastCategorizedBucketId: StateFlow<Long?> = _lastCategorizedBucketId.asStateFlow()

    private val _blurResults = MutableStateFlow<List<BlurResult>>(emptyList())
    val blurResults: StateFlow<List<BlurResult>> = _blurResults.asStateFlow()

    private val _similarGroups = MutableStateFlow<List<SimilarGroup>>(emptyList())
    val similarGroups: StateFlow<List<SimilarGroup>> = _similarGroups.asStateFlow()

    private val _qualityScanProgress = MutableStateFlow(AiScanProgress(0, 0, false))
    val qualityScanProgress: StateFlow<AiScanProgress> = _qualityScanProgress.asStateFlow()

    private val _zipProgress = MutableStateFlow(ZipProgressState())
    val zipProgress: StateFlow<ZipProgressState> = _zipProgress.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            _gridColumns.value = prefs.gridColumns.first()
            val savedScope = prefs.savedAiScope.first()
            _lastCategorizedScopeLabel.value = savedScope.label
            _lastCategorizedBucketId.value = savedScope.bucketId
            _lastCategorizedScopeIds.value = savedScope.mediaIds
        }
    }

    val filteredMedia: StateFlow<List<MediaItem>> = combine(
        _allMedia,
        _filterState,
        categorizedMap,
        _stagedForTrashIds
    ) { media, filter, categories, staged ->
        media.asSequence()
            .filter { it.id !in staged }
            .filter { filter.selectedBucketId == null || it.bucketId == filter.selectedBucketId }
            .filter { filter.selectedCategory == null || categories[it.id] == filter.selectedCategory }
            .filter { it.sizeBytes >= filter.minSizeFilter.minBytes }
            .filter {
                when (filter.mediaTypeFilter) {
                    MediaTypeFilter.ALL -> true
                    MediaTypeFilter.PHOTOS -> it.mediaType == MediaType.PHOTO
                    MediaTypeFilter.VIDEOS -> it.mediaType == MediaType.VIDEO
                }
            }
            .let { seq ->
                when (filter.sortOption) {
                    SortOption.SIZE_DESC -> seq.sortedByDescending { it.sizeBytes }
                    SortOption.SIZE_ASC -> seq.sortedBy { it.sizeBytes }
                    SortOption.DATE_DESC -> seq.sortedByDescending { it.dateAddedSeconds }
                    SortOption.DATE_ASC -> seq.sortedBy { it.dateAddedSeconds }
                }
            }
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Ordered Quick Review queue. If the user tapped a specific photo in Grid,
     * the queue starts at that photo and wraps smoothly through the remaining items.
     */
    val quickReviewQueue: StateFlow<List<MediaItem>> = combine(
        filteredMedia,
        _keptInSessionIds,
        _reviewStartAnchorId
    ) { items, kept, anchorId ->
        val ordered = if (anchorId != null) {
            val anchorIdx = items.indexOfFirst { it.id == anchorId }
            if (anchorIdx > 0) {
                items.subList(anchorIdx, items.size) + items.subList(0, anchorIdx)
            } else {
                items
            }
        } else {
            items
        }
        ordered.filter { it.id !in kept }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reviewTotalCount: StateFlow<Int> = combine(
        filteredMedia,
        _stagedForTrashIds
    ) { items, staged ->
        items.size + staged.size
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun refreshAllMedia() {
        viewModelScope.launch {
            _isLoading.value = true
            val media = repo.loadAllMedia()
            _allMedia.value = media
            _albums.value = repo.buildAlbums(media)
            _trashedMedia.value = repo.loadSystemTrashedMedia()

            val existingIds = media.map { it.id }.toSet()
            _selectedIds.update { it.intersect(existingIds) }
            _stagedForTrashIds.update { it.intersect(existingIds) }
            _isLoading.value = false
        }
    }

    fun cycleThemeMode() {
        viewModelScope.launch {
            val next = when (themeMode.value) {
                ThemeMode.SYSTEM -> ThemeMode.DARK
                ThemeMode.DARK -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.SYSTEM
            }
            prefs.setThemeMode(next)
        }
    }

    fun selectAlbumScope(bucketId: Long?, title: String) {
        _filterState.update {
            it.copy(
                selectedBucketId = bucketId,
                selectedBucketTitle = title,
                selectedCategory = null
            )
        }
        resetReviewSession()
    }

    fun selectSmartCategoryScope(category: SmartCategory, scopeBucketId: Long? = null, scopeTitle: String? = null) {
        _filterState.update {
            it.copy(
                selectedBucketId = scopeBucketId,
                selectedBucketTitle = scopeTitle ?: category.displayName,
                selectedCategory = category
            )
        }
        resetReviewSession()
    }

    fun startQuickReviewFrom(mediaId: Long) {
        _keptInSessionIds.update { it - mediaId }
        _reviewStartAnchorId.value = mediaId
    }

    fun clearCategoryFilter() {
        _filterState.update { it.copy(selectedCategory = null) }
    }

    fun setSortOption(option: SortOption) {
        _filterState.update { it.copy(sortOption = option) }
    }

    fun setMinSizeFilter(filter: MinSizeFilter) {
        _filterState.update { it.copy(minSizeFilter = filter) }
    }

    fun setMediaTypeFilter(filter: MediaTypeFilter) {
        _filterState.update { it.copy(mediaTypeFilter = filter) }
    }

    fun setGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 6)
        _gridColumns.value = clamped
        viewModelScope.launch { prefs.setGridColumns(clamped) }
    }

    fun toggleQuickTapMarkMode() {
        _quickTapMarkMode.update { !it }
    }

    fun toggleSelection(mediaId: Long) {
        _selectedIds.update { current ->
            if (mediaId in current) current - mediaId else current + mediaId
        }
    }

    fun setItemSelected(mediaId: Long, selected: Boolean) {
        _selectedIds.update { current ->
            if (selected) current + mediaId else current - mediaId
        }
    }

    fun selectAllFiltered() {
        _selectedIds.value = filteredMedia.value.map { it.id }.toSet()
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    // --- Quick Review Actions & Undo ---

    private fun resetReviewSession() {
        _keptInSessionIds.value = emptySet()
        _reviewStartAnchorId.value = null
        _reviewHistory.clear()
        _lastReviewAction.value = null
        _reviewUndoCount.value = 0
    }

    fun markKeepInQuickReview(item: MediaItem) {
        _keptInSessionIds.update { it + item.id }
        val record = ReviewActionRecord(
            mediaId = item.id,
            displayName = item.displayName,
            wasTrashed = false
        )
        _reviewHistory.addLast(record)
        _lastReviewAction.value = record
        _reviewUndoCount.value = _reviewHistory.size
    }

    fun stageDeleteInQuickReview(item: MediaItem) {
        _stagedForTrashIds.update { it + item.id }
        val record = ReviewActionRecord(
            mediaId = item.id,
            displayName = item.displayName,
            wasTrashed = true
        )
        _reviewHistory.addLast(record)
        _lastReviewAction.value = record
        _reviewUndoCount.value = _reviewHistory.size
    }

    fun undoLastQuickReviewAction() {
        val last = _reviewHistory.removeLastOrNull() ?: return
        if (last.wasTrashed) {
            _stagedForTrashIds.update { it - last.mediaId }
        } else {
            _keptInSessionIds.update { it - last.mediaId }
        }
        // Bring the undone item straight back to the front of Quick Review
        _reviewStartAnchorId.value = last.mediaId
        _lastReviewAction.value = _reviewHistory.lastOrNull()
        _reviewUndoCount.value = _reviewHistory.size
    }

    fun dismissUndoBanner() {
        _lastReviewAction.value = null
    }

    // --- System Trash & Delete Actions (Android 11+ MediaStore) ---

    fun requestMoveStagedToSystemTrash() {
        val ids = _stagedForTrashIds.value
        val uris = _allMedia.value.filter { it.id in ids }.map { it.uri }
        requestMoveUrisToSystemTrash(uris)
    }

    fun requestMoveSelectedToSystemTrash() {
        val ids = _selectedIds.value
        val uris = _allMedia.value.filter { it.id in ids }.map { it.uri }
        requestMoveUrisToSystemTrash(uris)
    }

    fun requestMoveItemsToSystemTrash(items: List<MediaItem>) {
        requestMoveUrisToSystemTrash(items.map { it.uri })
    }

    private fun requestMoveUrisToSystemTrash(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val intent = repo.createTrashRequest(uris, moveToTrash = true)
                _events.emit(UiEvent.LaunchPendingIntent(intent, "Move to System Trash"))
            }.onFailure {
                _events.emit(UiEvent.ShowMessage("Unable to request trash: ${it.localizedMessage}"))
            }
        }
    }

    fun requestRestoreFromSystemTrash(items: List<MediaItem>) {
        val uris = items.map { it.uri }
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val intent = repo.createTrashRequest(uris, moveToTrash = false)
                _events.emit(UiEvent.LaunchPendingIntent(intent, "Restore from Trash"))
            }.onFailure {
                _events.emit(UiEvent.ShowMessage("Unable to restore items: ${it.localizedMessage}"))
            }
        }
    }

    fun requestPermanentDeleteFromTrash(items: List<MediaItem>) {
        val uris = items.map { it.uri }
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val intent = repo.createPermanentDeleteRequest(uris)
                _events.emit(UiEvent.LaunchPendingIntent(intent, "Delete Permanently"))
            }.onFailure {
                _events.emit(UiEvent.ShowMessage("Unable to delete items: ${it.localizedMessage}"))
            }
        }
    }

    fun onSystemMediaRequestCompleted(succeeded: Boolean) {
        if (succeeded) {
            _selectedIds.value = emptySet()
            _stagedForTrashIds.value = emptySet()
            _lastReviewAction.value = null
            _reviewHistory.clear()
            _reviewUndoCount.value = 0
            refreshAllMedia()
        }
    }

    // --- On-Demand AI Categorization ---

    fun runAiCategorizationForAlbum(album: MediaAlbum) {
        val items = _allMedia.value.filter { it.bucketId == album.bucketId && it.mediaType == MediaType.PHOTO }
        runAiCategorizationOnItems(
            items = items,
            scopeLabel = album.name,
            bucketId = album.bucketId
        )
    }

    fun runAiCategorizationForSelected() {
        val ids = _selectedIds.value
        val items = _allMedia.value.filter { it.id in ids && it.mediaType == MediaType.PHOTO }
        if (items.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("Select at least one photo to categorize."))
            }
            return
        }
        runAiCategorizationOnItems(
            items = items,
            scopeLabel = "Selected Batch (${items.size} photos)",
            bucketId = null
        )
    }

    private fun runAiCategorizationOnItems(items: List<MediaItem>, scopeLabel: String, bucketId: Long?) {
        if (_aiScanProgress.value.isRunning) return
        if (items.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("No photos found in $scopeLabel."))
            }
            return
        }
        viewModelScope.launch {
            val idSet = items.map { it.id }.toSet()
            _lastCategorizedScopeLabel.value = scopeLabel
            _lastCategorizedBucketId.value = bucketId
            _lastCategorizedScopeIds.value = idSet
            prefs.saveLastAiScope(label = scopeLabel, bucketId = bucketId, mediaIds = idSet)

            aiCategorizer.categorizeOnDemand(items) { progress ->
                _aiScanProgress.value = progress
            }
            _events.emit(UiEvent.ShowMessage("Saved AI categories for $scopeLabel"))
        }
    }

    fun clearSavedAiCategories() {
        viewModelScope.launch {
            categoryDao.clearAll()
            prefs.clearLastAiScope()
            _lastCategorizedScopeLabel.value = null
            _lastCategorizedBucketId.value = null
            _lastCategorizedScopeIds.value = emptySet()
            _events.emit(UiEvent.ShowMessage("Cleared saved categories"))
        }
    }

    // --- Optional Blur & Similar Scan ---

    fun runBlurAndSimilarScanForAlbum(album: MediaAlbum) {
        if (_qualityScanProgress.value.isRunning) return
        val photos = _allMedia.value.filter { it.bucketId == album.bucketId && it.mediaType == MediaType.PHOTO }
        if (photos.isEmpty()) return

        viewModelScope.launch {
            _qualityScanProgress.value = AiScanProgress(0, photos.size, isRunning = true)
            val blurry = blurDetector.findBlurryPhotos(photos) { done, total ->
                _qualityScanProgress.value = AiScanProgress(done, total, isRunning = true)
            }
            _blurResults.value = blurry

            val similar = similarDetector.findSimilarGroups(photos) { done, total ->
                _qualityScanProgress.value = AiScanProgress(done, total, isRunning = true)
            }
            _similarGroups.value = similar
            _qualityScanProgress.value = AiScanProgress(photos.size, photos.size, isRunning = false)
            _events.emit(
                UiEvent.ShowMessage("Found ${blurry.size} blurry photos and ${similar.size} similar groups")
            )
        }
    }

    // --- Zip & Share ---

    fun zipAndShareSelected() {
        val ids = _selectedIds.value
        val items = _allMedia.value.filter { it.id in ids }
        zipAndShareItems(items)
    }

    fun zipAndShareItems(items: List<MediaItem>) {
        if (items.isEmpty() || _zipProgress.value.isZipping) return
        viewModelScope.launch {
            _zipProgress.value = ZipProgressState(isZipping = true, processed = 0, total = items.size)
            val result = ZipShareHelper.createZipAndShareIntent(getApplication(), items) { done, total ->
                _zipProgress.value = ZipProgressState(isZipping = true, processed = done, total = total)
            }
            _zipProgress.value = ZipProgressState(isZipping = false)
            result.onSuccess { shareIntent ->
                _events.emit(UiEvent.ShareZipIntent(shareIntent))
            }.onFailure { err ->
                _events.emit(UiEvent.ShowMessage("ZIP export failed: ${err.localizedMessage}"))
            }
        }
    }
}
