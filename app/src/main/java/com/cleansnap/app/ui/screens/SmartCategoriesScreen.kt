package com.cleansnap.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleansnap.app.data.ai.AiScanProgress
import com.cleansnap.app.data.ai.BlurResult
import com.cleansnap.app.data.ai.SimilarGroup
import com.cleansnap.app.data.mediastore.MediaAlbum
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.SmartCategory
import com.cleansnap.app.ui.theme.DeleteRed
import com.cleansnap.app.util.FormatUtils

/**
 * On-Demand AI Categorization (People, Buildings, Documents/Text, Nature, etc.)
 * on a chosen folder OR custom selected batch, plus optional Blur & Similar Cleanup tab.
 */
@Composable
fun SmartCategoriesScreen(
    albums: List<MediaAlbum>,
    allMedia: List<MediaItem>,
    categorizedMap: Map<Long, SmartCategory>,
    lastScopeIds: Set<Long>,
    lastScopeLabel: String?,
    aiProgress: AiScanProgress,
    qualityProgress: AiScanProgress,
    blurResults: List<BlurResult>,
    similarGroups: List<SimilarGroup>,
    onStartAiCategorization: (MediaAlbum) -> Unit,
    onStartBlurAndSimilarScan: (MediaAlbum) -> Unit,
    onOpenCategoryInGrid: (SmartCategory) -> Unit,
    onOpenCategoryInQuickReview: (SmartCategory) -> Unit,
    onTrashItems: (List<MediaItem>) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var chosenAlbum by remember(albums) { mutableStateOf(albums.firstOrNull()) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("AI Categories") },
                icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Blur & Similar") },
                icon = { Icon(Icons.Rounded.FilterNone, contentDescription = null) }
            )
        }

        // Folder Selector (On-Demand)
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "Select Folder for On-Demand Scan",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(albums, key = { it.bucketId }) { album ->
                    FilterChip(
                        selected = chosenAlbum?.bucketId == album.bucketId,
                        onClick = { chosenAlbum = album },
                        label = { Text("${album.name} (${album.itemCount})") }
                    )
                }
            }
        }

        if (selectedTab == 0) {
            AiCategoriesTab(
                chosenAlbum = chosenAlbum,
                allMedia = allMedia,
                categorizedMap = categorizedMap,
                lastScopeIds = lastScopeIds,
                lastScopeLabel = lastScopeLabel,
                aiProgress = aiProgress,
                onStartAiCategorization = onStartAiCategorization,
                onOpenCategoryInGrid = onOpenCategoryInGrid,
                onOpenCategoryInQuickReview = onOpenCategoryInQuickReview
            )
        } else {
            BlurAndSimilarTab(
                chosenAlbum = chosenAlbum,
                qualityProgress = qualityProgress,
                blurResults = blurResults,
                similarGroups = similarGroups,
                onStartScan = onStartBlurAndSimilarScan,
                onTrashItems = onTrashItems
            )
        }
    }
}

@Composable
private fun AiCategoriesTab(
    chosenAlbum: MediaAlbum?,
    allMedia: List<MediaItem>,
    categorizedMap: Map<Long, SmartCategory>,
    lastScopeIds: Set<Long>,
    lastScopeLabel: String?,
    aiProgress: AiScanProgress,
    onStartAiCategorization: (MediaAlbum) -> Unit,
    onOpenCategoryInGrid: (SmartCategory) -> Unit,
    onOpenCategoryInQuickReview: (SmartCategory) -> Unit
) {
    val activeItems = remember(allMedia, lastScopeIds, categorizedMap) {
        if (lastScopeIds.isNotEmpty()) {
            allMedia.filter { it.id in lastScopeIds && it.id in categorizedMap }
        } else {
            allMedia.filter { it.id in categorizedMap }
        }
    }

    val grouped = remember(activeItems, categorizedMap) {
        SmartCategory.entries.map { category ->
            val itemsInCat = activeItems.filter { categorizedMap[it.id] == category }
            category to itemsInCat
        }.filter { it.second.isNotEmpty() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "On-Device Photo Categorization",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Splits photos into People, Buildings, Documents/Text, Nature, Food, and Vehicles. You can also select specific photos in Grid View and tap 'AI Split'.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { chosenAlbum?.let(onStartAiCategorization) },
                        enabled = chosenAlbum != null && !aiProgress.isRunning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (aiProgress.isRunning) {
                                "Categorizing ${aiProgress.processed} / ${aiProgress.total}..."
                            } else {
                                "Categorize '${chosenAlbum?.name ?: "Folder"}'"
                            }
                        )
                    }
                    if (aiProgress.isRunning && aiProgress.total > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { aiProgress.processed.toFloat() / aiProgress.total.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (lastScopeLabel != null) {
            item {
                Text(
                    text = "Results for: $lastScopeLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (grouped.isEmpty()) {
            item {
                Text(
                    text = "No categorized photos yet. Choose a folder above and tap Categorize to start.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            items(grouped, key = { it.first.name }) { (category, catItems) ->
                val catSize = catItems.sumOf { it.sizeBytes }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(category.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${catItems.size} photos • ${FormatUtils.formatFileSize(catSize)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onOpenCategoryInQuickReview(category) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Swipe, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Quick Review")
                            }
                            Button(
                                onClick = { onOpenCategoryInGrid(category) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Grid")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlurAndSimilarTab(
    chosenAlbum: MediaAlbum?,
    qualityProgress: AiScanProgress,
    blurResults: List<BlurResult>,
    similarGroups: List<SimilarGroup>,
    onStartScan: (MediaAlbum) -> Unit,
    onTrashItems: (List<MediaItem>) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Optional Quality Cleanup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "On-demand scan to detect blurry/out-of-focus photos and similar burst shots (keeps the sharpest shot).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { chosenAlbum?.let(onStartScan) },
                        enabled = chosenAlbum != null && !qualityProgress.isRunning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.BlurOn, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (qualityProgress.isRunning) {
                                "Scanning ${qualityProgress.processed} / ${qualityProgress.total}..."
                            } else {
                                "Scan '${chosenAlbum?.name ?: "Folder"}' for Blur & Duplicates"
                            }
                        )
                    }
                    if (qualityProgress.isRunning && qualityProgress.total > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { qualityProgress.processed.toFloat() / qualityProgress.total.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (blurResults.isNotEmpty()) {
            item {
                val totalBlurSize = blurResults.sumOf { it.item.sizeBytes }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Blurry Photos (${blurResults.size})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Reclaim ${FormatUtils.formatFileSize(totalBlurSize)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onTrashItems(blurResults.map { it.item }) },
                            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Trash All")
                        }
                    }
                }
            }
        }

        if (similarGroups.isNotEmpty()) {
            item {
                val extraDuplicates = similarGroups.flatMap { it.duplicates }
                val dupSize = extraDuplicates.sumOf { it.sizeBytes }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${similarGroups.size} Similar Groups (${extraDuplicates.size} extras)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Keeps sharpest Best Shot • Saves ${FormatUtils.formatFileSize(dupSize)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onTrashItems(extraDuplicates) },
                            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed)
                        ) {
                            Text("Clean Extras", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
