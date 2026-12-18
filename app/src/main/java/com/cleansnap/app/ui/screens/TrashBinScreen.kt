package com.cleansnap.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.ui.theme.DeleteRed
import com.cleansnap.app.ui.theme.KeepGreen
import com.cleansnap.app.util.FormatUtils

/**
 * Android System Trash Bin (MediaStore IS_TRASHED = 1).
 * Items remain recoverable for 30 days via Android's native Trash API.
 */
@Composable
fun TrashBinScreen(
    trashedItems: List<MediaItem>,
    stagedCount: Int,
    onCommitStagedToSystemTrash: () -> Unit,
    onRestoreItems: (List<MediaItem>) -> Unit,
    onDeletePermanently: (List<MediaItem>) -> Unit
) {
    var selectedTrashIds by remember(trashedItems) { mutableStateOf<Set<Long>>(emptySet()) }
    val totalTrashBytes = trashedItems.sumOf { it.sizeBytes }

    Column(modifier = Modifier.fillMaxSize()) {
        if (stagedCount > 0) {
            Surface(
                color = DeleteRed.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$stagedCount staged from Quick Review",
                        fontWeight = FontWeight.SemiBold,
                        color = DeleteRed
                    )
                    Button(
                        onClick = onCommitStagedToSystemTrash,
                        colors = ButtonDefaults.buttonColors(containerColor = DeleteRed)
                    ) {
                        Text("Move to System Trash")
                    }
                }
            }
        }

        if (trashedItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("System Trash is Empty", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Deleted photos & videos stay here for 30 days before auto-removal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val activeTargets = if (selectedTrashIds.isNotEmpty()) {
                trashedItems.filter { it.id in selectedTrashIds }
            } else {
                trashedItems
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onRestoreItems(activeTargets) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, tint = KeepGreen)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (selectedTrashIds.isEmpty()) "Restore All" else "Restore (${selectedTrashIds.size})"
                    )
                }
                Button(
                    onClick = { onDeletePermanently(activeTargets) },
                    colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (selectedTrashIds.isEmpty()) "Empty (${FormatUtils.formatFileSize(totalTrashBytes)})"
                        else "Delete (${selectedTrashIds.size})"
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(trashedItems, key = { it.id }) { item ->
                    val checked = item.id in selectedTrashIds
                    val daysLeft = FormatUtils.daysUntilExpiry(item.dateExpiresSeconds)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedTrashIds = if (checked) selectedTrashIds - item.id else selectedTrashIds + item.id
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedTrashIds = if (isChecked) selectedTrashIds + item.id else selectedTrashIds - item.id
                                }
                            )
                            AsyncImage(
                                model = item.uri,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(
                                    text = "${FormatUtils.formatFileSize(item.sizeBytes)} • Auto-deletes in $daysLeft days",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
