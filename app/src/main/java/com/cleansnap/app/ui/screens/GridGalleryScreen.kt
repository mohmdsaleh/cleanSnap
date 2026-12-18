package com.cleansnap.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.MediaTypeFilter
import com.cleansnap.app.data.mediastore.MinSizeFilter
import com.cleansnap.app.data.mediastore.SortOption
import com.cleansnap.app.ui.components.FilterSortBar
import com.cleansnap.app.ui.components.MediaThumbnailCard
import com.cleansnap.app.ui.theme.DeleteRed
import com.cleansnap.app.ui.viewmodel.FilterState
import com.cleansnap.app.util.FormatUtils
import kotlin.math.roundToInt

@Composable
fun GridGalleryScreen(
    items: List<MediaItem>,
    filterState: FilterState,
    columns: Int,
    isQuickTapMarkMode: Boolean,
    selectedIds: Set<Long>,
    onColumnsChange: (Int) -> Unit,
    onToggleQuickTapMarkMode: () -> Unit,
    onToggleSelect: (Long) -> Unit,
    onSetItemSelected: (Long, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onTrashSelected: () -> Unit,
    onAiCategorizeSelected: () -> Unit,
    onZipAndShareSelected: () -> Unit,
    onOpenItemInQuickReview: (Long) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onMinSizeChange: (MinSizeFilter) -> Unit,
    onMediaTypeChange: (MediaTypeFilter) -> Unit,
    onClearCategory: () -> Unit
) {
    val gridState = rememberLazyGridState()
    var dragSelectTargetState by remember { mutableStateOf(true) }
    var lastDraggedKey by remember { mutableStateOf<Long?>(null) }

    val selectedSizeBytes = remember(items, selectedIds) {
        items.filter { it.id in selectedIds }.sumOf { it.sizeBytes }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FilterSortBar(
            filterState = filterState,
            onSortChange = onSortChange,
            onMinSizeChange = onMinSizeChange,
            onMediaTypeChange = onMediaTypeChange,
            onClearCategory = onClearCategory
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = isQuickTapMarkMode,
                onClick = onToggleQuickTapMarkMode,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(32.dp),
                label = { Text("Quick Mark", maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            Text(
                text = "${columns}x",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Slider(
                value = columns.toFloat(),
                onValueChange = { onColumnsChange(it.roundToInt()) },
                valueRange = 2f..6f,
                steps = 3,
                modifier = Modifier.weight(1f)
            )
        }

        if (selectedIds.isNotEmpty()) {
            Surface(
                tonalElevation = 4.dp,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedIds.size} • ${FormatUtils.formatFileSize(selectedSizeBytes)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val firstId = items.firstOrNull { it.id in selectedIds }?.id
                                if (firstId != null) onOpenItemInQuickReview(firstId)
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Rounded.Swipe, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Review", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        IconButton(onClick = onSelectAll, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "Select all", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onClearSelection, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onTrashSelected,
                            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Trash", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onAiCategorizeSelected,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("AI Split", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onZipAndShareSelected,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Zip", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        } else {
            Text(
                text = "Tap to start Review • Long-press & drag to select",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No media matches the active filters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(columns) {
                        var zoomAccumulator = 1f
                        detectTransformGestures { _, _, zoom, _ ->
                            zoomAccumulator *= zoom
                            if (zoomAccumulator > 1.25f) {
                                onColumnsChange(columns - 1)
                                zoomAccumulator = 1f
                            } else if (zoomAccumulator < 0.8f) {
                                onColumnsChange(columns + 1)
                                zoomAccumulator = 1f
                            }
                        }
                    }
            ) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(items, selectedIds) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    val hitId = gridState.findItemIdAtPosition(startOffset)
                                    if (hitId != null) {
                                        dragSelectTargetState = hitId !in selectedIds
                                        onSetItemSelected(hitId, dragSelectTargetState)
                                        lastDraggedKey = hitId
                                    }
                                },
                                onDragEnd = { lastDraggedKey = null },
                                onDragCancel = { lastDraggedKey = null },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val hitId = gridState.findItemIdAtPosition(change.position)
                                    if (hitId != null && hitId != lastDraggedKey) {
                                        onSetItemSelected(hitId, dragSelectTargetState)
                                        lastDraggedKey = hitId
                                    }
                                }
                            )
                        }
                ) {
                    itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
                        val isSelected = item.id in selectedIds
                        MediaThumbnailCard(
                            item = item,
                            isSelected = isSelected,
                            isQuickMarkMode = isQuickTapMarkMode,
                            targetPx = if (columns <= 2) 1080 else if (columns <= 4) 720 else 480,
                            modifier = Modifier.clickable {
                                if (isQuickTapMarkMode || selectedIds.isNotEmpty()) {
                                    onToggleSelect(item.id)
                                } else {
                                    onOpenItemInQuickReview(item.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun LazyGridState.findItemIdAtPosition(position: Offset): Long? {
    val hit = layoutInfo.visibleItemsInfo.firstOrNull { info ->
        val left = info.offset.x.toFloat()
        val top = info.offset.y.toFloat()
        val right = left + info.size.width
        val bottom = top + info.size.height
        position.x in left..right && position.y in top..bottom
    }
    return hit?.key as? Long
}
