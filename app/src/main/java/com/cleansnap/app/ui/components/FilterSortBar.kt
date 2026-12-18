package com.cleansnap.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cleansnap.app.data.mediastore.MediaTypeFilter
import com.cleansnap.app.data.mediastore.MinSizeFilter
import com.cleansnap.app.data.mediastore.SortOption
import com.cleansnap.app.ui.viewmodel.FilterState

@Composable
fun FilterSortBar(
    filterState: FilterState,
    onSortChange: (SortOption) -> Unit,
    onMinSizeChange: (MinSizeFilter) -> Unit,
    onMediaTypeChange: (MediaTypeFilter) -> Unit,
    onClearCategory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sortExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box {
            FilterChip(
                selected = true,
                onClick = { sortExpanded = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(32.dp),
                label = { Text(filterState.sortOption.label, maxLines = 1) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Sort,
                        contentDescription = "Sort",
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
            DropdownMenu(
                expanded = sortExpanded,
                onDismissRequest = { sortExpanded = false }
            ) {
                SortOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            onSortChange(option)
                            sortExpanded = false
                        }
                    )
                }
            }
        }

        if (filterState.selectedCategory != null) {
            InputChip(
                selected = true,
                onClick = onClearCategory,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(32.dp),
                label = { Text(filterState.selectedCategory.displayName, maxLines = 1) },
                trailingIcon = {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear category",
                        modifier = Modifier.size(15.dp)
                    )
                }
            )
        }

        MediaTypeFilter.entries.forEach { typeFilter ->
            FilterChip(
                selected = filterState.mediaTypeFilter == typeFilter,
                onClick = { onMediaTypeChange(typeFilter) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(32.dp),
                label = { Text(typeFilter.label, maxLines = 1) }
            )
        }

        MinSizeFilter.entries.forEach { sizeFilter ->
            FilterChip(
                selected = filterState.minSizeFilter == sizeFilter,
                onClick = { onMinSizeChange(sizeFilter) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(32.dp),
                label = { Text(sizeFilter.label, maxLines = 1) }
            )
        }
    }
}
