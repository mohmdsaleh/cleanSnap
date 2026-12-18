package com.cleansnap.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cleansnap.app.data.local.ThemeMode
import com.cleansnap.app.data.mediastore.SortOption
import com.cleansnap.app.ui.components.PermissionScreen
import com.cleansnap.app.ui.screens.AlbumsHomeScreen
import com.cleansnap.app.ui.screens.GridGalleryScreen
import com.cleansnap.app.ui.screens.QuickReviewScreen
import com.cleansnap.app.ui.screens.SmartCategoriesScreen
import com.cleansnap.app.ui.screens.TrashBinScreen
import com.cleansnap.app.ui.theme.CleanSnapTheme
import com.cleansnap.app.ui.viewmodel.CleanSnapViewModel
import com.cleansnap.app.ui.viewmodel.UiEvent
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: CleanSnapViewModel = viewModel()
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()

            CleanSnapTheme(themeMode = themeMode) {
                CleanSnapRoot(vm = vm, themeMode = themeMode)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CleanSnapRoot(
    vm: CleanSnapViewModel,
    themeMode: ThemeMode
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Foldable detection: unfolded inner screens (e.g. Fold / Fold Ultra) are >= 600dp wide
    val configuration = LocalConfiguration.current
    val isExpandedScreen = configuration.screenWidthDp >= 600

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    var hasMediaPermission by remember {
        mutableStateOf(
            requiredPermissions.all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMediaPermission = results.values.any { it } ||
            requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        if (hasMediaPermission) {
            vm.refreshAllMedia()
        }
    }

    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        vm.onSystemMediaRequestCompleted(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(hasMediaPermission) {
        if (hasMediaPermission) {
            vm.refreshAllMedia()
        }
    }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is UiEvent.LaunchPendingIntent -> {
                    val req = IntentSenderRequest.Builder(event.pendingIntent.intentSender).build()
                    intentSenderLauncher.launch(req)
                }
                is UiEvent.ShareZipIntent -> {
                    context.startActivity(event.intent)
                }
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    val allMedia by vm.allMedia.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val filteredMedia by vm.filteredMedia.collectAsStateWithLifecycle()
    val quickReviewQueue by vm.quickReviewQueue.collectAsStateWithLifecycle()
    val reviewTotalCount by vm.reviewTotalCount.collectAsStateWithLifecycle()
    val trashedMedia by vm.trashedMedia.collectAsStateWithLifecycle()
    val filterState by vm.filterState.collectAsStateWithLifecycle()
    val gridColumns by vm.gridColumns.collectAsStateWithLifecycle()
    val quickTapMarkMode by vm.quickTapMarkMode.collectAsStateWithLifecycle()
    val selectedIds by vm.selectedIds.collectAsStateWithLifecycle()
    val stagedForTrashIds by vm.stagedForTrashIds.collectAsStateWithLifecycle()
    val lastReviewAction by vm.lastReviewAction.collectAsStateWithLifecycle()
    val reviewUndoCount by vm.reviewUndoCount.collectAsStateWithLifecycle()
    val categorizedMap by vm.categorizedMap.collectAsStateWithLifecycle()
    val aiScanProgress by vm.aiScanProgress.collectAsStateWithLifecycle()
    val qualityScanProgress by vm.qualityScanProgress.collectAsStateWithLifecycle()
    val lastScopeIds by vm.lastCategorizedScopeIds.collectAsStateWithLifecycle()
    val lastScopeLabel by vm.lastCategorizedScopeLabel.collectAsStateWithLifecycle()
    val blurResults by vm.blurResults.collectAsStateWithLifecycle()
    val similarGroups by vm.similarGroups.collectAsStateWithLifecycle()
    val zipProgress by vm.zipProgress.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }
    val tabBackStack = remember { mutableStateListOf<Int>() }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    fun navigateToTab(target: Int) {
        if (target == currentTab) return
        tabBackStack.remove(target)
        tabBackStack.add(currentTab)
        currentTab = target
    }

    fun handleBackPress() {
        when {
            currentTab == 2 && selectedIds.isNotEmpty() -> vm.clearSelection()
            currentTab == 2 && quickTapMarkMode -> vm.toggleQuickTapMarkMode()
            tabBackStack.isNotEmpty() -> currentTab = tabBackStack.removeAt(tabBackStack.lastIndex)
            currentTab != 0 -> currentTab = 0
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    activity?.finish()
                } else {
                    lastBackPressTime = now
                    scope.launch {
                        snackbarHostState.showSnackbar("Press back again to exit CleanSnap")
                    }
                }
            }
        }
    }

    BackHandler(enabled = hasMediaPermission) {
        handleBackPress()
    }

    val screenTitle = when (currentTab) {
        0 -> "CleanSnap"
        1 -> "Review • ${filterState.selectedBucketTitle}"
        2 -> "Grid • ${filterState.selectedBucketTitle}"
        3 -> "Smart AI Split"
        else -> "System Trash (${trashedMedia.size})"
    }

    val navItems = listOf(
        Triple(0, "Home", Icons.Rounded.Folder),
        Triple(1, "Review", Icons.Rounded.Swipe),
        Triple(2, "Grid", Icons.Rounded.GridView),
        Triple(3, "AI Split", Icons.Rounded.AutoAwesome),
        Triple(4, "Trash", Icons.Rounded.DeleteOutline)
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (hasMediaPermission && currentTab != 0) {
                        IconButton(onClick = { handleBackPress() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = { Text(screenTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    if (hasMediaPermission) {
                        IconButton(onClick = { vm.refreshAllMedia() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    }
                    IconButton(onClick = { vm.cycleThemeMode() }) {
                        Icon(
                            imageVector = when (themeMode) {
                                ThemeMode.DARK -> Icons.Rounded.DarkMode
                                ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                            },
                            contentDescription = "Switch Theme (${themeMode.label})"
                        )
                    }
                }
            )
        },
        bottomBar = {
            // Compact / folded cover screen uses Bottom NavigationBar
            if (hasMediaPermission && !isExpandedScreen) {
                NavigationBar {
                    navItems.forEach { (index, label, icon) ->
                        NavigationBarItem(
                            selected = currentTab == index,
                            onClick = { navigateToTab(index) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            // Unfolded / wide screen uses side NavigationRail for maximum gallery space
            if (hasMediaPermission && isExpandedScreen) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    navItems.forEach { (index, label, icon) ->
                        NavigationRailItem(
                            selected = currentTab == index,
                            onClick = { navigateToTab(index) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (!hasMediaPermission) {
                    PermissionScreen(
                        onRequestPermission = { permissionLauncher.launch(requiredPermissions) }
                    )
                } else {
                    when (currentTab) {
                        0 -> AlbumsHomeScreen(
                            allMedia = allMedia,
                            albums = albums,
                            trashedCount = trashedMedia.size,
                            savedAiCount = categorizedMap.size,
                            onOpenAllInGrid = {
                                vm.selectAlbumScope(null, "All Media")
                                navigateToTab(2)
                            },
                            onOpenAllInQuickReview = {
                                vm.selectAlbumScope(null, "All Media")
                                navigateToTab(1)
                            },
                            onOpenHeavyFiles = {
                                vm.selectAlbumScope(null, "Heavy Files")
                                vm.setSortOption(SortOption.SIZE_DESC)
                                navigateToTab(2)
                            },
                            onOpenAlbumInGrid = { album ->
                                vm.selectAlbumScope(album.bucketId, album.name)
                                navigateToTab(2)
                            },
                            onOpenSmartAi = { navigateToTab(3) },
                            onOpenTrash = { navigateToTab(4) }
                        )

                        1 -> QuickReviewScreen(
                            queue = quickReviewQueue,
                            totalCount = reviewTotalCount,
                            filterState = filterState,
                            categorizedMap = categorizedMap,
                            stagedCount = stagedForTrashIds.size,
                            undoCount = reviewUndoCount,
                            lastAction = lastReviewAction,
                            onKeep = vm::markKeepInQuickReview,
                            onDelete = vm::stageDeleteInQuickReview,
                            onUndo = vm::undoLastQuickReviewAction,
                            onShareCurrent = { item -> vm.zipAndShareItems(listOf(item)) },
                            onCommitStagedToSystemTrash = vm::requestMoveStagedToSystemTrash,
                            onSortChange = vm::setSortOption,
                            onMinSizeChange = vm::setMinSizeFilter,
                            onMediaTypeChange = vm::setMediaTypeFilter,
                            onClearCategory = vm::clearCategoryFilter
                        )

                        2 -> GridGalleryScreen(
                            items = filteredMedia,
                            filterState = filterState,
                            columns = if (isExpandedScreen) (gridColumns + 1).coerceIn(3, 8) else gridColumns,
                            isQuickTapMarkMode = quickTapMarkMode,
                            selectedIds = selectedIds,
                            onColumnsChange = vm::setGridColumns,
                            onToggleQuickTapMarkMode = vm::toggleQuickTapMarkMode,
                            onToggleSelect = vm::toggleSelection,
                            onSetItemSelected = vm::setItemSelected,
                            onSelectAll = vm::selectAllFiltered,
                            onClearSelection = vm::clearSelection,
                            onTrashSelected = vm::requestMoveSelectedToSystemTrash,
                            onAiCategorizeSelected = {
                                vm.runAiCategorizationForSelected()
                                navigateToTab(3)
                            },
                            onZipAndShareSelected = vm::zipAndShareSelected,
                            onOpenItemInQuickReview = { mediaId ->
                                vm.startQuickReviewFrom(mediaId)
                                navigateToTab(1)
                            },
                            onSortChange = vm::setSortOption,
                            onMinSizeChange = vm::setMinSizeFilter,
                            onMediaTypeChange = vm::setMediaTypeFilter,
                            onClearCategory = vm::clearCategoryFilter
                        )

                        3 -> SmartCategoriesScreen(
                            albums = albums,
                            allMedia = allMedia,
                            categorizedMap = categorizedMap,
                            lastScopeIds = lastScopeIds,
                            lastScopeLabel = lastScopeLabel,
                            aiProgress = aiScanProgress,
                            qualityProgress = qualityScanProgress,
                            blurResults = blurResults,
                            similarGroups = similarGroups,
                            onStartAiCategorization = vm::runAiCategorizationForAlbum,
                            onClearSavedCategories = vm::clearSavedAiCategories,
                            onStartBlurAndSimilarScan = vm::runBlurAndSimilarScanForAlbum,
                            onOpenCategoryInGrid = { category ->
                                vm.selectSmartCategoryScope(category)
                                navigateToTab(2)
                            },
                            onOpenCategoryInQuickReview = { category ->
                                vm.selectSmartCategoryScope(category)
                                navigateToTab(1)
                            },
                            onTrashItems = vm::requestMoveItemsToSystemTrash
                        )

                        4 -> TrashBinScreen(
                            trashedItems = trashedMedia,
                            stagedCount = stagedForTrashIds.size,
                            onCommitStagedToSystemTrash = vm::requestMoveStagedToSystemTrash,
                            onRestoreItems = vm::requestRestoreFromSystemTrash,
                            onDeletePermanently = vm::requestPermanentDeleteFromTrash
                        )
                    }
                }
            }
        }
    }

    if (zipProgress.isZipping) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Creating ZIP Archive...") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Compressing ${zipProgress.processed} of ${zipProgress.total} items")
                    Spacer(modifier = Modifier.height(10.dp))
                    if (zipProgress.total > 0) {
                        LinearProgressIndicator(
                            progress = { zipProgress.processed.toFloat() / zipProgress.total.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        )
    }
}
