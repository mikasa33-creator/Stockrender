package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.EnergySavingsLeaf
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ComplianceLevel
import com.example.domain.AdobeStockCompliance
import com.example.image.GpuImageUpscaler
import com.example.image.UpscaleEngineMode
import com.example.image.UpscaleFactor
import com.example.image.UpscaleOutputFormat
import com.example.image.UpscaleProfile
import com.example.ui.components.ComplianceBadge
import com.example.ui.components.SpecPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.MonoTimecodeStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalFailContainer
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.UpscaleStatus
import com.example.ui.viewmodel.UpscaleUiState
import com.example.ui.viewmodel.UpscaleViewModel
import com.example.video.ShareHelper
import kotlin.math.roundToInt

@Composable
fun UpscaleScreen(
    uiState: UpscaleUiState,
    isPro: Boolean,
    viewModel: UpscaleViewModel,
    onRequirePro: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenLogcat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var inspectZoom by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.message) {
        val msg = uiState.message ?: return@LaunchedEffect
        onShowMessage(msg)
        viewModel.clearMessage()
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.pickImage(uri)
    }

    val doneResult = (uiState.status as? UpscaleStatus.Done)?.result
    val targetInfo = remember(uiState.sourceBitmap, uiState.factor, uiState.lowCpuMode, context) {
        val src = uiState.sourceBitmap?.takeIf { !it.isRecycled }
        if (src != null) {
            val (tw, th, capped) = GpuImageUpscaler.resolveTargetDimensionsForDevice(
                context = context,
                srcW = src.width,
                srcH = src.height,
                factor = uiState.factor,
                lowCpuMode = uiState.lowCpuMode
            )
            val mp = (tw.toLong() * th.toLong()) / 1_000_000.0
            Triple(tw, th, mp to capped)
        } else null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header with live GPU / Vulkan hardware badge
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.upscale_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.upscale_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        SpecPill(
                            text = when (uiState.engineMode) {
                                UpscaleEngineMode.CPU_UNIVERSAL -> "CPU UNIVERSAL"
                                UpscaleEngineMode.VULKAN_1_2 -> "VULKAN 1.2"
                                UpscaleEngineMode.VULKAN_1_3 -> "VULKAN 1.3"
                                UpscaleEngineMode.AUTO -> if (uiState.gpuCapability.supportsVulkan) {
                                    "VULKAN ${uiState.gpuCapability.vulkanVersionLabel}"
                                } else {
                                    "CPU UNIVERSAL"
                                }
                            },
                            accent = uiState.engineMode != UpscaleEngineMode.CPU_UNIVERSAL &&
                                uiState.gpuCapability.supportsAgslGpuShader
                        )
                    }
                }

                // Hardware Pipeline Info Banner
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = if (uiState.engineMode != UpscaleEngineMode.CPU_UNIVERSAL && uiState.gpuCapability.supportsVulkan) SignalPass else TallyAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.gpuCapability.effectiveEngineLabel(uiState.engineMode),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "RAM ${"%.1f".format(uiState.gpuCapability.totalRamGb)} GB • ${uiState.gpuCapability.cpuCores} core • Shader ringan tanpa model berat, aman untuk chipset kentang & driver Vulkan mod.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Interactive Before / After Preview Area
                item {
                    val srcBmp = uiState.sourceBitmap
                    if (srcBmp == null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(MaterialTheme.shapes.large)
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("upscale_pick_image_empty"),
                            shape = MaterialTheme.shapes.large,
                            color = StudioSurface,
                            border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(TallyAmberContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = "Pilih gambar untuk upscale",
                                        tint = TallyAmber,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.upscale_pick_image),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.upscale_pick_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BeforeAfterComparator(
                                original = srcBmp,
                                upscaled = doneResult?.previewBitmap,
                                splitFraction = splitFraction,
                                inspectZoom = inspectZoom,
                                factorLabel = uiState.factor.label,
                                onSplitChange = { splitFraction = it }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .weight(1f)
                                        .testTag("upscale_change_image_button"),
                                    border = BorderStroke(1.dp, StudioBorder)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ganti Foto", maxLines = 1)
                                }
                                if (doneResult != null) {
                                    OutlinedButton(
                                        onClick = { inspectZoom = !inspectZoom },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .weight(1f)
                                            .testTag("upscale_zoom_toggle"),
                                        border = BorderStroke(
                                            1.dp,
                                            if (inspectZoom) TallyAmber else StudioBorder
                                        ),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (inspectZoom) TallyAmberContainer else Color.Transparent,
                                            contentColor = if (inspectZoom) TallyAmber else MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ZoomIn,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (inspectZoom) "Fit Layar" else "Cek Detail 2×", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Error Banner
                if (uiState.status is UpscaleStatus.Error) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = SignalFailContainer,
                            border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = uiState.status.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SignalFail
                                )
                                OutlinedButton(
                                    onClick = onOpenLogcat,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("upscale_error_open_logcat"),
                                    border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalFail)
                                ) {
                                    Text("Buka Logcat & Diagnostik", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Processing Progress Card
                if (uiState.status is UpscaleStatus.Processing) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = StudioSurface,
                            border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = uiState.status.stageLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${uiState.status.percent}%",
                                        style = MonoTimecodeStyle,
                                        color = TallyAmber
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { uiState.status.percent / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = TallyAmber,
                                    trackColor = StudioSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Output Resolution & Adobe Stock Compliance Card
                if (targetInfo != null) {
                    item {
                        val (tw, th, mpPair) = targetInfo
                        val (mp, capped) = mpPair
                        val level = when {
                            mp >= 4.0 && mp <= 100.0 -> ComplianceLevel.PASS
                            else -> ComplianceLevel.WARNING
                        }
                        StudioSectionCard(
                            title = "Target Resolusi & Kepatuhan",
                            icon = Icons.Rounded.Compare,
                            trailing = {
                                ComplianceBadge(
                                    level = level,
                                    customLabel = if (mp >= 4.0) "Siap Adobe Stock" else "Perbesar Lagi"
                                )
                            }
                        ) {
                            val src = uiState.sourceBitmap?.takeIf { !it.isRecycled }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Asli",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (src != null) "${src.width}×${src.height}" else "—",
                                        style = MonoTimecodeStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Hasil (${uiState.factor.label})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${tw}×${th} • ${"%.1f".format(mp)} MP",
                                        style = MonoTimecodeStyle,
                                        color = TallyAmber
                                    )
                                }
                            }
                            if (capped || doneResult?.wasCapped == true) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Dibatasi otomatis ke ${tw}×${th} px agar bebas force close & aman untuk RAM perangkat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SignalWarn
                                )
                            }
                            if (doneResult != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                val tileInfo = if (doneResult.tileGridLabel.isNotBlank()) {
                                    " • Ubin ${doneResult.tileGridLabel} (${doneResult.tilesRendered})"
                                } else ""
                                Text(
                                    text = "Engine: ${doneResult.engineUsed}$tileInfo • ${"%.2f".format(doneResult.elapsedMs / 1000.0)} dtk",
                                    style = MonoSpecStyle,
                                    color = SignalPass
                                )
                            }
                        }
                    }
                }

                // Upscale Scale & Profile Controls
                item {
                    StudioSectionCard(
                        title = "Pengaturan Upscale",
                        icon = Icons.Rounded.AutoFixHigh
                    ) {
                        Text(
                            text = "Skala Perbesaran",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UpscaleFactor.entries.forEach { factor ->
                                val selected = uiState.factor == factor
                                val locked = factor == UpscaleFactor.X4 && !isPro
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { viewModel.setFactor(factor, onRequirePro) }
                                        .testTag("upscale_factor_${factor.multiplier}x"),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (selected) TallyAmberContainer else StudioSurfaceVariant,
                                    border = BorderStroke(1.dp, if (selected) TallyAmber else StudioBorder)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (locked) {
                                                "${factor.label} ★ PRO"
                                            } else {
                                                "${factor.label} (${if (factor == UpscaleFactor.X2) "Cepat" else "Ekstra Tajam"})"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected || locked) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Mode Shader (Gaya Upscayl)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            UpscaleProfile.entries.forEach { profile ->
                                val selected = uiState.profile == profile
                                val locked = (profile == UpscaleProfile.DIGITAL_ART || profile == UpscaleProfile.ULTRA_SHARP) && !isPro
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { viewModel.setProfile(profile, onRequirePro) }
                                        .testTag("upscale_profile_${profile.id}"),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (selected) TallyAmberContainer else StudioSurfaceVariant,
                                    border = BorderStroke(1.dp, if (selected) TallyAmber else StudioBorder)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = profile.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) TallyAmber else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                            )
                                            Text(
                                                text = profile.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (locked) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            SpecPill("PRO", accent = true)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Format Penyimpanan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UpscaleOutputFormat.entries.forEach { fmt ->
                                val selected = uiState.outputFormat == fmt
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { viewModel.setOutputFormat(fmt) }
                                        .testTag("upscale_fmt_${fmt.extension}"),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (selected) TallyAmberContainer else StudioSurfaceVariant,
                                    border = BorderStroke(1.dp, if (selected) TallyAmber else StudioBorder)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    ) {
                                        Text(
                                            text = fmt.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Engine / Versi Vulkan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            UpscaleEngineMode.entries.chunked(2).forEach { rowModes ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowModes.forEach { mode ->
                                        val selected = uiState.engineMode == mode
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(MaterialTheme.shapes.small)
                                                .clickable { viewModel.setEngineMode(mode) }
                                                .testTag("upscale_engine_${mode.id}"),
                                            shape = MaterialTheme.shapes.small,
                                            color = if (selected) TallyAmberContainer else StudioSurfaceVariant,
                                            border = BorderStroke(1.dp, if (selected) TallyAmber else StudioBorder)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                            ) {
                                                Text(
                                                    text = mode.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (selected) TallyAmber else MaterialTheme.colorScheme.onSurface,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = mode.subtitle,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Mode Vulkan 1.2/1.3 mengatur profil tile & kompatibilitas shader AGSL (aman untuk driver mod). Driver .so sistem tetap diatur perangkat.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))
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
                                    imageVector = Icons.Rounded.EnergySavingsLeaf,
                                    contentDescription = null,
                                    tint = SignalPass,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Mode Hemat CPU (Universal / Kentang)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Tile lebih kecil, RAM aman & jeda mikro agar semua HP tetap adem",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.lowCpuMode,
                                onCheckedChange = viewModel::setLowCpuMode,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = TallyAmber
                                ),
                                modifier = Modifier.testTag("upscale_low_cpu_switch")
                            )
                        }
                    }
                }

                // Save / Share result card when ready
                if (doneResult != null) {
                    item {
                        StudioSectionCard(
                            title = "Simpan & Bagikan",
                            icon = Icons.Rounded.SaveAlt
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.saveResult() },
                                    enabled = !uiState.isSaving,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("upscale_save_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TallyAmber,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    if (uiState.isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.SaveAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (uiState.savedFile != null) "Simpan Ulang" else "Simpan Galeri",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (uiState.savedFile != null) {
                                    OutlinedButton(
                                        onClick = {
                                            ShareHelper.shareImage(
                                                context = context,
                                                uriString = uiState.savedFile.uri.toString(),
                                                title = uiState.savedFile.fileName,
                                                mimeType = uiState.outputFormat.mimeType
                                            )
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("upscale_share_button"),
                                        border = BorderStroke(1.dp, StudioBorder)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = "Bagikan gambar upscale",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (uiState.savedFile != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tersimpan: ${uiState.savedFile.fileName} (${AdobeStockCompliance.formatFileSize(uiState.savedFile.fileSizeBytes)})",
                                    style = MonoSpecStyle,
                                    color = SignalPass
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(6.dp)) }
            }

            // Sticky Upscale Action Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (targetInfo != null) {
                                "${targetInfo.first}×${targetInfo.second}"
                            } else {
                                "Siap Upscale"
                            },
                            style = MonoTimecodeStyle,
                            color = TallyAmber
                        )
                        Text(
                            text = "${uiState.factor.label} • ${uiState.profile.label}",
                            style = MonoSpecStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (uiState.status is UpscaleStatus.Processing) {
                        OutlinedButton(
                            onClick = { viewModel.cancelUpscale() },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("upscale_cancel_button"),
                            border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalFail)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Batal")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.startUpscale() },
                            enabled = uiState.sourceBitmap?.isRecycled == false,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("start_upscale_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TallyAmber,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Upscale", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterComparator(
    original: Bitmap,
    upscaled: Bitmap?,
    splitFraction: Float,
    inspectZoom: Boolean,
    factorLabel: String,
    onSplitChange: (Float) -> Unit
) {
    val safeOriginal = original.takeIf { !it.isRecycled }
    val safeUpscaled = upscaled?.takeIf { !it.isRecycled }
    val origImg = remember(safeOriginal) { safeOriginal?.asImageBitmap() }
    val upImg = remember(safeUpscaled) { safeUpscaled?.asImageBitmap() }
    val aspect = if (safeOriginal != null && safeOriginal.height > 0) {
        (safeOriginal.width.toFloat() / safeOriginal.height.toFloat()).coerceIn(0.65f, 1.85f)
    } else {
        16f / 10f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(MaterialTheme.shapes.large)
            .background(Color.Black)
            .border(1.dp, StudioBorder, MaterialTheme.shapes.large)
            .pointerInput(safeUpscaled != null) {
                if (safeUpscaled != null) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (change.position.x / w).coerceIn(0.05f, 0.95f)
                        onSplitChange(f)
                    }
                }
            }
            .testTag("upscale_before_after_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasW = size.width.roundToInt()
            val canvasH = size.height.roundToInt()
            if (canvasW <= 0 || canvasH <= 0) return@Canvas

            fun drawFit(img: androidx.compose.ui.graphics.ImageBitmap, srcW: Int, srcH: Int) {
                val safeW = srcW.coerceAtLeast(1)
                val safeH = srcH.coerceAtLeast(1)
                val cropW = if (inspectZoom) (safeW / 2).coerceAtLeast(1) else safeW
                val cropH = if (inspectZoom) (safeH / 2).coerceAtLeast(1) else safeH
                val cropX = if (inspectZoom) (safeW - cropW) / 2 else 0
                val cropY = if (inspectZoom) (safeH - cropH) / 2 else 0
                drawImage(
                    image = img,
                    srcOffset = IntOffset(cropX, cropY),
                    srcSize = IntSize(cropW, cropH),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(canvasW, canvasH)
                )
            }

            if (origImg == null || safeOriginal == null) return@Canvas
            if (upImg == null || safeUpscaled == null) {
                drawFit(origImg, safeOriginal.width, safeOriginal.height)
            } else {
                // Draw upscaled right side full frame using the lightweight preview bitmap
                drawFit(upImg, safeUpscaled.width, safeUpscaled.height)
                // Draw original on the left clipped to split line
                val splitX = size.width * splitFraction
                clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                    drawFit(origImg, safeOriginal.width, safeOriginal.height)
                }
                // Divider line & handle
                drawLine(
                    color = TallyAmber,
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, size.height),
                    strokeWidth = 3.dp.toPx()
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.72f),
                    radius = 16.dp.toPx(),
                    center = Offset(splitX, size.height / 2f)
                )
                drawCircle(
                    color = TallyAmber,
                    radius = 12.dp.toPx(),
                    center = Offset(splitX, size.height / 2f)
                )
            }
        }

        // Top badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Text(
                    text = when {
                        safeUpscaled != null -> "ASLI"
                        safeOriginal != null -> "${safeOriginal.width}×${safeOriginal.height}"
                        else -> "ASLI"
                    },
                    style = MonoSpecStyle.copy(fontSize = 10.sp),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            if (safeUpscaled != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = "$factorLabel UPSCALE",
                        style = MonoSpecStyle.copy(fontSize = 10.sp),
                        color = TallyAmber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (safeUpscaled != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.66f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Geser garis kuning untuk membandingkan",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}
