package com.cleansnap.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
    val snackbarHostState = remember { SnackbarHostState() }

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

    // Handles Android 11+ MediaStore.createTrashRequest & createDeleteRequest system dialogs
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
    val trashedMedia by vm.trashedMedia.collectAsStateWithLifecycle()
    val filterState by vm.filterState.collectAsStateWithLifecycle()
    val gridColumns by vm.gridColumns.collectAsStateWithLifecycle()
    val quickTapMarkMode by vm.quickTapMarkMode.collectAsStateWithLifecycle()
    val selectedIds by vm.selectedIds.collectAsStateWithLifecycle()
    val stagedForTrashIds by vm.stagedForTrashIds.collectAsStateWithLifecycle()
    val categorizedMap by vm.categorizedMap.collectAsStateWithLifecycle()
    val aiScanProgress by vm.aiScanProgress.collectAsStateWithLifecycle()
    val qualityScanProgress by vm.qualityScanProgress.collectAsStateWithLifecycle()
    val lastScopeIds by vm.lastCategorizedScopeIds.collectAsStateWithLifecycle()
    val lastScopeLabel by vm.lastCategorizedScopeLabel.collectAsStateWithLifecycle()
    val blurResults by vm.blurResults.collectAsStateWithLifecycle()
    val similarGroups by vm.similarGroups.collectAsStateWithLifecycle()
    val zipProgress by vm.zipProgress.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }

    val screenTitle = when (currentTab) {
        0 -> "CleanSnap"
        1 -> "Quick Review • ${filterState.selectedBucketTitle}"
        2 -> "Grid • ${filterState.selectedBucketTitle}"
        3 -> "Smart AI Split"
        else -> "System Trash (${trashedMedia.size})"
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(screenTitle, maxLines = 1) },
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
            if (hasMediaPermission) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentTab == 0,
                        onClick = { currentTab = 0 },
                        icon = { Icon(Icons.Rounded.Folder, contentDescription = "Folders") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 1,
                        onClick = { currentTab = 1 },
                        icon = { Icon(Icons.Rounded.Swipe, contentDescription = "Quick Review") },
                        label = { Text("Review") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 2,
                        onClick = { currentTab = 2 },
                        icon = { Icon(Icons.Rounded.GridView, contentDescription = "Grid") },
                        label = { Text("Grid") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 3,
                        onClick = { currentTab = 3 },
                        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = "Smart AI") },
                        label = { Text("AI Split") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 4,
                        onClick = { currentTab = 4 },
                        icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Trash") },
                        label = { Text("Trash") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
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
                        onOpenAllInGrid = {
                            vm.selectAlbumScope(null, "All Media")
                            currentTab = 2
                        },
                        onOpenAllInQuickReview = {
                            vm.selectAlbumScope(null, "All Media")
                            currentTab = 1
                        },
                        onOpenHeavyFiles = {
                            vm.selectAlbumScope(null, "Heavy Files")
                            vm.setSortOption(SortOption.SIZE_DESC)
                            currentTab = 2
                        },
                        onOpenAlbumInGrid = { album ->
                            vm.selectAlbumScope(album.bucketId, album.name)
                            currentTab = 2
                        },
                        onOpenSmartAi = { currentTab = 3 },
                        onOpenTrash = { currentTab = 4 }
                    )

                    1 -> QuickReviewScreen(
                        queue = quickReviewQueue,
                        filterState = filterState,
                        stagedCount = stagedForTrashIds.size,
                        canUndo = vm.canUndoQuickReview(),
                        onKeep = vm::markKeepInQuickReview,
                        onDelete = vm::stageDeleteInQuickReview,
                        onUndo = vm::undoLastQuickReviewAction,
                        onCommitStagedToSystemTrash = vm::requestMoveStagedToSystemTrash,
                        onSortChange = vm::setSortOption,
                        onMinSizeChange = vm::setMinSizeFilter,
                        onMediaTypeChange = vm::setMediaTypeFilter,
                        onClearCategory = vm::clearCategoryFilter
                    )

                    2 -> GridGalleryScreen(
                        items = filteredMedia,
                        filterState = filterState,
                        columns = gridColumns,
                        isQuickTapMarkMode = quickTapMarkMode,
                        selectedIds = selectedIds,
                        onColumnsChange = vm::setGridColumns,
                        onToggleQuickTapMarkMode = vm::toggleQuickTapMarkMode,
                        onToggleSelect = vm::toggleSelection,
                        onSetItemSelected = vm::setItemSelected,
                        onClearSelection = vm::clearSelection,
                        onTrashSelected = vm::requestMoveSelectedToSystemTrash,
                        onAiCategorizeSelected = {
                            vm.runAiCategorizationForSelected()
                            currentTab = 3
                        },
                        onZipAndShareSelected = vm::zipAndShareSelected,
                        onOpenInQuickReview = { currentTab = 1 },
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
                        onStartBlurAndSimilarScan = vm::runBlurAndSimilarScanForAlbum,
                        onOpenCategoryInGrid = { category ->
                            vm.selectSmartCategoryScope(category)
                            currentTab = 2
                        },
                        onOpenCategoryInQuickReview = { category ->
                            vm.selectSmartCategoryScope(category)
                            currentTab = 1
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
