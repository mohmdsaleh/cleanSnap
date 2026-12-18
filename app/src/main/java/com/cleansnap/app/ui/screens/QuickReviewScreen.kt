package com.cleansnap.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.MediaType
import com.cleansnap.app.data.mediastore.MediaTypeFilter
import com.cleansnap.app.data.mediastore.MinSizeFilter
import com.cleansnap.app.data.mediastore.SortOption
import com.cleansnap.app.ui.components.FilterSortBar
import com.cleansnap.app.ui.components.VideoPlayerBox
import com.cleansnap.app.ui.theme.DeleteRed
import com.cleansnap.app.ui.theme.KeepGreen
import com.cleansnap.app.ui.viewmodel.FilterState
import com.cleansnap.app.util.FormatUtils
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Mode 1: Quick Review (Single View)
 * - Full-screen preview of one photo or video (muted auto-play) at a time
 * - Prominent Keep & Delete buttons + Swipe Left (Delete) / Swipe Right (Keep)
 * - Batch commits marked items to Android System Trash in one OS confirmation dialog
 */
@Composable
fun QuickReviewScreen(
    queue: List<MediaItem>,
    filterState: FilterState,
    stagedCount: Int,
    canUndo: Boolean,
    onKeep: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit,
    onUndo: () -> Unit,
    onCommitStagedToSystemTrash: () -> Unit,
    onSortChange: (SortOption) -> Unit,
    onMinSizeChange: (MinSizeFilter) -> Unit,
    onMediaTypeChange: (MediaTypeFilter) -> Unit,
    onClearCategory: () -> Unit
) {
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize()) {
        FilterSortBar(
            filterState = filterState,
            onSortChange = onSortChange,
            onMinSizeChange = onMinSizeChange,
            onMediaTypeChange = onMediaTypeChange,
            onClearCategory = onClearCategory
        )

        if (stagedCount > 0) {
            Surface(
                color = DeleteRed.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$stagedCount marked for System Trash",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = DeleteRed
                    )
                    Button(
                        onClick = onCommitStagedToSystemTrash,
                        colors = ButtonDefaults.buttonColors(containerColor = DeleteRed)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Move to Trash")
                    }
                }
            }
        }

        val currentItem = queue.firstOrNull()
        if (currentItem == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        tint = KeepGreen,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("All caught up!", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "No remaining items in ${filterState.selectedBucketTitle}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val offsetX = remember(currentItem.id) { Animatable(0f) }
            val swipeThreshold = 220f

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .rotate((offsetX.value / 40f).coerceIn(-12f, 12f))
                    .pointerInput(currentItem.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    when {
                                        offsetX.value > swipeThreshold -> {
                                            offsetX.animateTo(900f, tween(180))
                                            onKeep(currentItem)
                                        }
                                        offsetX.value < -swipeThreshold -> {
                                            offsetX.animateTo(-900f, tween(180))
                                            onDelete(currentItem)
                                        }
                                        else -> offsetX.animateTo(0f, tween(180))
                                    }
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    offsetX.snapTo(offsetX.value + dragAmount)
                                }
                            }
                        )
                    }
            ) {
                Card(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                        if (currentItem.mediaType == MediaType.VIDEO) {
                            VideoPlayerBox(uri = currentItem.uri)
                        } else {
                            AsyncImage(
                                model = currentItem.uri,
                                contentDescription = currentItem.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Swipe indicator overlay
                        if (offsetX.value > 50f) {
                            SwipeBadge(
                                text = "KEEP",
                                color = KeepGreen,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(16.dp)
                            )
                        } else if (offsetX.value < -50f) {
                            SwipeBadge(
                                text = "TRASH",
                                color = DeleteRed,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(16.dp)
                            )
                        }

                        // Metadata footer
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = currentItem.displayName,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            Text(
                                text = "${FormatUtils.formatFileSize(currentItem.sizeBytes)} • ${currentItem.bucketName} • ${FormatUtils.formatDate(currentItem.dateAddedSeconds)} • ${queue.size} left",
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            // Prominent Keep & Delete action controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onDelete(currentItem) },
                    colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete", fontWeight = FontWeight.Bold)
                }

                IconButton(
                    onClick = onUndo,
                    enabled = canUndo
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                }

                Button(
                    onClick = { onKeep(currentItem) },
                    colors = ButtonDefaults.buttonColors(containerColor = KeepGreen),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Keep")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Keep", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SwipeBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.9f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}
