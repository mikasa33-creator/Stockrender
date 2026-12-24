package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.quality.QcAssetReport
import com.example.quality.QcIssueSeverity
import com.example.quality.QcVerdict
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer

@Composable
fun QcZoomInspectorDialog(
    report: QcAssetReport,
    zoomBitmap: Bitmap?,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    var scale by remember(report.id) { mutableFloatStateOf(1f) }
    var offset by remember(report.id) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(StudioBackground)
        ) {
            // Top bar
            Surface(
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = report.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${report.metrics.width}×${report.metrics.height} • ${String.format("%.1f MP", report.metrics.megapixels)} • Zoom ${String.format("%.1f×", scale)}",
                            style = MonoSpecStyle,
                            color = TallyAmber
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("qc_zoom_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup inspeksi zoom",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Zoomable loupe canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(StudioBackground)
                    .clipToBounds()
                    .pointerInput(report.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 3f
                                    offset = Offset.Zero
                                }
                            }
                        )
                    }
                    .pointerInput(report.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = nextScale
                            offset = if (nextScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                val maxPan = (nextScale - 1f) * 520f
                                Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxPan, maxPan),
                                    y = (offset.y + pan.y).coerceIn(-maxPan, maxPan)
                                )
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = zoomBitmap ?: report.thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Pratinjau zoom ${report.displayName}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }
                if (isLoading) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StudioSurface.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = TallyAmber
                            )
                            Text("Memuat piksel penuh…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                // Hint pill
                if (!isLoading && scale <= 1.05f) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StudioSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomIn,
                                contentDescription = null,
                                tint = TallyAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Cubit atau ketuk 2× untuk cek cacat AI di zoom 3×–5×",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Quick zoom preset chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Fit 1×" to Pair(1f, Offset.Zero),
                    "2.5× Tengah" to Pair(2.5f, Offset.Zero),
                    "4× Atas-Kiri" to Pair(4f, Offset(520f, 520f)),
                    "4× Bawah-Kanan" to Pair(4f, Offset(-520f, -520f))
                ).forEach { (label, target) ->
                    FilterChip(
                        selected = kotlin.math.abs(scale - target.first) < 0.2f && offset == target.second,
                        onClick = {
                            scale = target.first
                            offset = target.second
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TallyAmberContainer,
                            selectedLabelColor = TallyAmber
                        )
                    )
                }
            }

            // Quality breakdown sheet
            Surface(
                color = StudioSurfaceVariant,
                border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Skor Kualitas: ${report.qualityScore}/100",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val accentColor = when (report.verdict) {
                            QcVerdict.READY -> SignalPass
                            QcVerdict.CHECK -> SignalWarn
                            QcVerdict.DUPLICATE -> TallyAmber
                            QcVerdict.REJECT_RISK -> SignalFail
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accentColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = report.verdict.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (report.highestSimilarityPercent >= 60 && report.mostSimilarName != null) {
                        Text(
                            text = "Kemiripan tertinggi: ${report.highestSimilarityPercent}% dengan ${report.mostSimilarName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (report.verdict == QcVerdict.DUPLICATE) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    report.issues.forEach { issue ->
                        val (icon, color) = when (issue.severity) {
                            QcIssueSeverity.PASS -> Icons.Rounded.CheckCircle to SignalPass
                            QcIssueSeverity.WARN -> Icons.Rounded.Warning to SignalWarn
                            QcIssueSeverity.FAIL -> Icons.Rounded.Error to SignalFail
                        }
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Column {
                                Text(
                                    text = issue.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = issue.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}
