package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.model.ComplianceLevel
import com.example.domain.AdobeStockCompliance
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.MonoTimecodeStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalFailContainer
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalPassContainer
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.SignalWarnContainer
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.viewmodel.RenderStatus
import com.example.video.HtmlSandbox

@Composable
fun StudioSectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = TallyAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (trailing != null) {
                    trailing()
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun ComplianceBadge(
    level: ComplianceLevel,
    modifier: Modifier = Modifier,
    customLabel: String? = null
) {
    val (bg, fg, icon, text) = when (level) {
        ComplianceLevel.PASS -> Quad(SignalPassContainer, SignalPass, Icons.Rounded.CheckCircle, customLabel ?: "Lolos")
        ComplianceLevel.WARNING -> Quad(SignalWarnContainer, SignalWarn, Icons.Rounded.Warning, customLabel ?: "Perhatian")
        ComplianceLevel.FAIL -> Quad(SignalFailContainer, SignalFail, Icons.Rounded.Error, customLabel ?: "Ditolak")
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun SpecPill(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    val bg = if (accent) MaterialTheme.colorScheme.primaryContainer else StudioSurfaceVariant
    val fg = if (accent) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = if (accent) TallyAmber.copy(alpha = 0.45f) else StudioBorder
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MonoSpecStyle,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun HtmlLiveMonitor(
    htmlCode: String,
    reloadToken: Int,
    aspectRatio: Float,
    resolutionBadge: String,
    fpsBadge: String,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
    isPaused: Boolean = false,
    colorGrade: com.example.data.model.CinemaColorGrade = com.example.data.model.CinemaColorGrade.NONE,
    vignetteEnabled: Boolean = false
) {
    val wrappedHtml = remember(htmlCode, reloadToken, colorGrade, vignetteEnabled) {
        HtmlSandbox.wrapHtml(
            rawHtml = htmlCode,
            deterministicClock = false,
            colorGrade = colorGrade,
            vignetteEnabled = vignetteEnabled
        )
    }
    val monitorAspect = when {
        aspectRatio < 0.8f -> 0.82f // keep vertical preview compact & scannable in mobile scroll
        aspectRatio > 1.3f -> 16f / 9f
        else -> 1.35f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Color.Black)
            .border(1.dp, StudioBorder, MaterialTheme.shapes.large)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(monitorAspect),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF07080B)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(aspectRatio.coerceIn(0.5f, 2f))
                        .fillMaxSize()
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.BLACK)
                                HtmlSandbox.applySandboxSettings(this)
                                loadDataWithBaseURL(
                                    HtmlSandbox.SAFE_BASE_URL,
                                    wrappedHtml,
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                                tag = Pair(htmlCode.hashCode(), reloadToken)
                            }
                        },
                        update = { webView ->
                            val key = Pair(htmlCode.hashCode(), reloadToken)
                            if (webView.tag != key) {
                                webView.tag = key
                                webView.loadDataWithBaseURL(
                                    HtmlSandbox.SAFE_BASE_URL,
                                    wrappedHtml,
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                            if (isPaused) {
                                webView.onPause()
                            } else {
                                webView.onResume()
                            }
                        },
                        onRelease = { webView ->
                            runCatching {
                                webView.stopLoading()
                                webView.clearHistory()
                                webView.clearCache(true)
                                webView.destroy()
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Top broadcast spec overlay scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SpecPill(resolutionBadge, accent = true)
                    SpecPill(fpsBadge)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(
                        1.dp,
                        if (isPaused) TallyAmber.copy(alpha = 0.55f) else SignalPass.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isPaused) TallyAmber else SignalPass)
                        )
                        Text(
                            text = if (isPaused) "DIJEDA" else "LIVE",
                            style = MonoSpecStyle.copy(fontSize = 10.sp),
                            color = Color.White
                        )
                    }
                }
            }

            // Reload control (bottom right, 48dp touch target)
            IconButton(
                onClick = onReload,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .testTag("reload_preview_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, StudioBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Muat ulang pratinjau HTML",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun RenderStatusDialog(
    status: RenderStatus,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onOpenHistory: () -> Unit,
    onShareVideo: (uri: String, fileName: String) -> Unit
) {
    if (status is RenderStatus.Idle) return

    Dialog(
        onDismissRequest = {
            if (status !is RenderStatus.Rendering) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = status !is RenderStatus.Rendering,
            dismissOnClickOutside = status !is RenderStatus.Rendering
        )
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            when (status) {
                is RenderStatus.Rendering -> {
                    val pulse = rememberInfiniteTransition(label = "tally")
                    val dotAlpha by pulse.animateFloat(
                        initialValue = 1f,
                        targetValue = 0.25f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(700, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "dot"
                    )
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .alpha(dotAlpha)
                                    .clip(CircleShape)
                                    .background(SignalFail)
                            )
                            Text(
                                text = "MERENDER FRAME HTML",
                                style = MonoSpecStyle,
                                color = TallyAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))

                        // Live captured frame monitor
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(MaterialTheme.shapes.medium)
                                .background(Color.Black)
                                .border(1.dp, StudioBorder, MaterialTheme.shapes.medium),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = status.previewBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Frame render aktif",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = "Menyiapkan encoder...",
                                    style = MonoSpecStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "${status.percent}%",
                                    style = MonoTimecodeStyle,
                                    color = TallyAmber
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { (status.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = TallyAmber,
                            trackColor = StudioSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Frame ${status.currentFrame}/${status.totalFrames}",
                                style = MonoSpecStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (status.etaMs > 0) "Sisa ~${AdobeStockCompliance.formatDurationTimecode(status.etaMs)}" else "Menghitung...",
                                style = MonoSpecStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = status.targetSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cancel_render_button"),
                            border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = SignalFail,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Batalkan Render", color = SignalFail)
                        }
                    }
                }

                is RenderStatus.Success -> {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(SignalPassContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Render berhasil",
                                tint = SignalPass,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Render Selesai",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = status.fileName,
                            style = MonoSpecStyle,
                            color = TallyAmber,
                            maxLines = 2
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SpecPill("${status.width}×${status.height}")
                            SpecPill("${status.actualFps} fps")
                            SpecPill(AdobeStockCompliance.formatFileSize(status.fileSizeBytes))
                        }
                        status.fallbackNote?.let { note ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = SignalWarn
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Disimpan ke Movies/StockRender",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = onOpenHistory,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("success_open_history_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TallyAmber,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Lengkapi Metadata CSV")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onShareVideo(status.outputUri, status.fileName) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("success_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bagikan")
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("success_close_button")
                            ) {
                                Text("Tutup")
                            }
                        }
                    }
                }

                is RenderStatus.Error -> {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(SignalFailContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Error,
                                contentDescription = "Render gagal",
                                tint = SignalFail,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Render Gagal",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("error_close_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceVariant)
                        ) {
                            Text("Mengerti", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                RenderStatus.Idle -> Unit
            }
        }
    }
}

@Composable
fun VideoPlaybackDialog(
    uriString: String,
    title: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = StudioBackground,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup pemutar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val context = LocalContext.current
                val player = remember(uriString) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(Uri.parse(uriString)))
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(player) {
                    onDispose { player.release() }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(Color.Black)
                )
            }
        }
    }
}
