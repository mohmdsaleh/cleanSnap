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
    private val themePrefs = app.themePreferences

    val themeMode: StateFlow<ThemeMode> = themePrefs.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    private val _allMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    val allMedia: StateFlow<List<MediaItem>> = _allMedia.asStateFlow()

    private val _albums = MutableStateFlow<List<MediaAlbum>>(emptyList())
    val albums: StateFlow<List<MediaAlbum>> = _albums.asStateFlow()

    private val _trashedMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    val trashedMedia: StateFlow<List<MediaItem>> = _trashedMedia.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Filter & sort state shared across Grid & Quick Review
    private val _filterState = MutableStateFlow(FilterState())
    val filterState: StateFlow<FilterState> = _filterState.asStateFlow()

    // Grid View state
    private val _gridColumns = MutableStateFlow(3)
    val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

    private val _quickTapMarkMode = MutableStateFlow(false)
    val quickTapMarkMode: StateFlow<Boolean> = _quickTapMarkMode.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    // Quick Review staging queue (batch-committed to Android System Trash in 1 system dialog)
    private val _stagedForTrashIds = MutableStateFlow<Set<Long>>(emptySet())
    val stagedForTrashIds: StateFlow<Set<Long>> = _stagedForTrashIds.asStateFlow()

    private val _keptInSessionIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _reviewHistory = ArrayDeque<Pair<Long, Boolean>>() // mediaId to wasTrashed

    // AI Categorization cache observed from Room DB
    val categorizedMap: StateFlow<Map<Long, SmartCategory>> = categoryDao.observeAll()
        .combine(_allMedia) { entities, _ ->
            entities.mapNotNull { entity ->
                runCatching { entity.mediaId to SmartCategory.valueOf(entity.categoryName) }.getOrNull()
            }.toMap()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _aiScanProgress = MutableStateFlow(AiScanProgress(0, 0, false))
    val aiScanProgress: StateFlow<AiScanProgress> = _aiScanProgress.asStateFlow()

    // Track which scope (folder or custom selection) was last categorized on-demand
    private val _lastCategorizedScopeIds = MutableStateFlow<Set<Long>>(emptySet())
    val lastCategorizedScopeIds: StateFlow<Set<Long>> = _lastCategorizedScopeIds.asStateFlow()

    private val _lastCategorizedScopeLabel = MutableStateFlow<String?>(null)
    val lastCategorizedScopeLabel: StateFlow<String?> = _lastCategorizedScopeLabel.asStateFlow()

    // Optional on-demand Blur & Similar detection results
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

    /**
     * Filtered & sorted media list used by Grid View and Quick Review.
     */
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
     * Items remaining in Quick Review (excludes items already kept or staged in this session).
     */
    val quickReviewQueue: StateFlow<List<MediaItem>> = combine(
        filteredMedia,
        _keptInSessionIds
    ) { items, kept ->
        items.filter { it.id !in kept }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun refreshAllMedia() {
        viewModelScope.launch {
            _isLoading.value = true
            val media = repo.loadAllMedia()
            _allMedia.value = media
            _albums.value = repo.buildAlbums(media)
            _trashedMedia.value = repo.loadSystemTrashedMedia()
            // Clean up any staged/selected IDs that no longer exist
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
            themePrefs.setThemeMode(next)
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
        _keptInSessionIds.value = emptySet()
        _reviewHistory.clear()
    }

    fun selectSmartCategoryScope(category: SmartCategory, scopeBucketId: Long? = null, scopeTitle: String? = null) {
        _filterState.update {
            it.copy(
                selectedBucketId = scopeBucketId,
                selectedBucketTitle = scopeTitle ?: category.displayName,
                selectedCategory = category
            )
        }
        _keptInSessionIds.value = emptySet()
        _reviewHistory.clear()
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
        _gridColumns.value = columns.coerceIn(2, 6)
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

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    // --- Quick Review Actions ---

    fun markKeepInQuickReview(item: MediaItem) {
        _keptInSessionIds.update { it + item.id }
        _reviewHistory.addLast(item.id to false)
    }

    fun stageDeleteInQuickReview(item: MediaItem) {
        _stagedForTrashIds.update { it + item.id }
        _reviewHistory.addLast(item.id to true)
    }

    fun undoLastQuickReviewAction() {
        val last = _reviewHistory.removeLastOrNull() ?: return
        val (id, wasTrashed) = last
        if (wasTrashed) {
            _stagedForTrashIds.update { it - id }
        } else {
            _keptInSessionIds.update { it - id }
        }
    }

    fun canUndoQuickReview(): Boolean = _reviewHistory.isNotEmpty()

    fun clearStagedTrash() {
        _stagedForTrashIds.value = emptySet()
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
            refreshAllMedia()
        }
    }

    // --- On-Demand AI Categorization (Folder OR Selected Batch) ---

    fun runAiCategorizationForAlbum(album: MediaAlbum) {
        val items = _allMedia.value.filter { it.bucketId == album.bucketId && it.mediaType == MediaType.PHOTO }
        runAiCategorizationOnItems(items, scopeLabel = "Folder: ${album.name}")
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
        runAiCategorizationOnItems(items, scopeLabel = "Selected Batch (${items.size} photos)")
    }

    private fun runAiCategorizationOnItems(items: List<MediaItem>, scopeLabel: String) {
        if (_aiScanProgress.value.isRunning) return
        if (items.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("No photos found in $scopeLabel."))
            }
            return
        }
        viewModelScope.launch {
            _lastCategorizedScopeLabel.value = scopeLabel
            _lastCategorizedScopeIds.value = items.map { it.id }.toSet()
            aiCategorizer.categorizeOnDemand(items) { progress ->
                _aiScanProgress.value = progress
            }
            _events.emit(UiEvent.ShowMessage("Categorization complete for $scopeLabel"))
        }
    }

    // --- Optional On-Demand Blur & Similar Scan ---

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
