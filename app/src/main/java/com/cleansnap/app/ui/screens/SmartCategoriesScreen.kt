package com.cleansnap.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Restaurant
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansnap.app.data.ai.AiScanProgress
import com.cleansnap.app.data.ai.BlurResult
import com.cleansnap.app.data.ai.SimilarGroup
import com.cleansnap.app.data.mediastore.MediaAlbum
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.SmartCategory
import com.cleansnap.app.ui.theme.DeleteRed
import com.cleansnap.app.util.FormatUtils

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
    onClearSavedCategories: () -> Unit,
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
                text = { Text("Categories", maxLines = 1) },
                icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Blur & Similar", maxLines = 1) },
                icon = { Icon(Icons.Rounded.FilterNone, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(albums, key = { it.bucketId }) { album ->
                    FilterChip(
                        selected = chosenAlbum?.bucketId == album.bucketId,
                        onClick = { chosenAlbum = album },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(32.dp),
                        label = { Text("${album.name} (${album.itemCount})", maxLines = 1) }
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
                onClearSavedCategories = onClearSavedCategories,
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
    onClearSavedCategories: () -> Unit,
    onOpenCategoryInGrid: (SmartCategory) -> Unit,
    onOpenCategoryInQuickReview: (SmartCategory) -> Unit
) {
    var showAllSaved by remember(lastScopeIds) { mutableStateOf(lastScopeIds.isEmpty()) }

    val activeItems = remember(allMedia, lastScopeIds, categorizedMap, showAllSaved) {
        if (!showAllSaved && lastScopeIds.isNotEmpty()) {
            allMedia.filter { it.id in lastScopeIds && it.id in categorizedMap }
        } else {
            allMedia.filter { it.id in categorizedMap }
        }
    }

    val grouped = remember(activeItems, categorizedMap) {
        SmartCategory.entries.map { category ->
            category to activeItems.filter { categorizedMap[it.id] == category }
        }.filter { it.second.isNotEmpty() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "On-Device AI Split",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Groups photos into People, Buildings, Documents, Nature & more. Saved on-device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { chosenAlbum?.let(onStartAiCategorization) },
                        enabled = chosenAlbum != null && !aiProgress.isRunning,
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (aiProgress.isRunning) {
                                "Categorizing ${aiProgress.processed}/${aiProgress.total}..."
                            } else {
                                "Categorize '${chosenAlbum?.name ?: "Folder"}'"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (aiProgress.isRunning && aiProgress.total > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { aiProgress.processed.toFloat() / aiProgress.total.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }

        if (categorizedMap.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (lastScopeIds.isNotEmpty() && lastScopeLabel != null) {
                            FilterChip(
                                selected = !showAllSaved,
                                onClick = { showAllSaved = false },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(30.dp),
                                label = { Text(lastScopeLabel, maxLines = 1) }
                            )
                        }
                        FilterChip(
                            selected = showAllSaved,
                            onClick = { showAllSaved = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(30.dp),
                            label = { Text("All (${categorizedMap.size})", maxLines = 1) }
                        )
                    }
                    TextButton(
                        onClick = onClearSavedCategories,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Clear", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item {
                Text(
                    text = "No categorized photos yet. Select a folder above and tap Categorize.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
        } else {
            items(grouped, key = { it.first.name }) { (category, catItems) ->
                val catSize = catItems.sumOf { it.sizeBytes }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = categoryIcon(category),
                                    contentDescription = category.displayName,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = category.displayName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${catItems.size} photos • ${FormatUtils.formatFileSize(catSize)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            catItems.take(4).forEach { item ->
                                AsyncImage(
                                    model = item.uri,
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            repeat((4 - catItems.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onOpenCategoryInQuickReview(category) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                            ) {
                                Icon(Icons.Rounded.Swipe, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Review", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = { onOpenCategoryInGrid(category) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                            ) {
                                Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Grid", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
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
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Quality Cleanup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Detects blurry photos and similar burst shots on-demand.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { chosenAlbum?.let(onStartScan) },
                        enabled = chosenAlbum != null && !qualityProgress.isRunning,
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        Icon(Icons.Rounded.BlurOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (qualityProgress.isRunning) {
                                "Scanning ${qualityProgress.processed}/${qualityProgress.total}..."
                            } else {
                                "Scan '${chosenAlbum?.name ?: "Folder"}'"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (qualityProgress.isRunning && qualityProgress.total > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { qualityProgress.processed.toFloat() / qualityProgress.total.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }

        if (blurResults.isNotEmpty()) {
            item {
                val totalBlurSize = blurResults.sumOf { it.item.sizeBytes }
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Blurry Photos (${blurResults.size})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Save ${FormatUtils.formatFileSize(totalBlurSize)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onTrashItems(blurResults.map { it.item }) },
                            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Trash", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (similarGroups.isNotEmpty()) {
            item {
                val extraDuplicates = similarGroups.flatMap { it.duplicates }
                val dupSize = extraDuplicates.sumOf { it.sizeBytes }
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${similarGroups.size} Similar Groups (${extraDuplicates.size} extras)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Save ${FormatUtils.formatFileSize(dupSize)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onTrashItems(extraDuplicates) },
                            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Clean", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun categoryIcon(category: SmartCategory): ImageVector = when (category) {
    SmartCategory.PEOPLE -> Icons.Rounded.People
    SmartCategory.DOCUMENTS -> Icons.Rounded.Description
    SmartCategory.BUILDINGS -> Icons.Rounded.Apartment
    SmartCategory.NATURE -> Icons.Rounded.Park
    SmartCategory.FOOD -> Icons.Rounded.Restaurant
    SmartCategory.VEHICLES -> Icons.Rounded.DirectionsCar
    SmartCategory.OTHER -> Icons.Rounded.Category
}
