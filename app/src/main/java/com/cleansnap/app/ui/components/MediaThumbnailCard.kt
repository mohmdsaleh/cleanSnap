package com.cleansnap.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.MediaType
import com.cleansnap.app.ui.theme.DeleteRed
import com.cleansnap.app.util.FormatUtils

@Composable
fun MediaThumbnailCard(
    item: MediaItem,
    isSelected: Boolean,
    isQuickMarkMode: Boolean,
    targetPx: Int = 720,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isSelected && isQuickMarkMode -> DeleteRed
        isSelected -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }

    Card(
        modifier = modifier.aspectRatio(1f),
        shape = RoundedCornerShape(6.dp),
        border = if (isSelected) BorderStroke(2.5.dp, borderColor) else null
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.uri)
                    .size(targetPx)
                    .precision(Precision.EXACT)
                    .crossfade(120)
                    .build(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = FormatUtils.formatFileSize(item.sizeBytes),
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (item.mediaType == MediaType.VIDEO) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(1.dp))
                    Text(
                        text = FormatUtils.formatDuration(item.durationMs),
                        color = Color.White,
                        fontSize = 9.5.sp
                    )
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isQuickMarkMode) DeleteRed.copy(alpha = 0.28f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        )
                )
                Icon(
                    imageVector = if (isQuickMarkMode) Icons.Rounded.Delete else Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .background(borderColor, CircleShape)
                        .padding(2.5.dp)
                        .size(15.dp)
                )
            }
        }
    }
}
