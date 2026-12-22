package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.RenderPresetEntity
import com.example.data.local.SavedHtmlTemplateEntity
import com.example.data.model.AspectTarget
import com.example.data.model.FrameRateOption
import com.example.data.model.ResolutionTier
import com.example.data.model.VideoCodec
import com.example.ui.components.SpecPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.MonoTimecodeStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.StockRenderViewModel
import kotlin.math.roundToInt

@Composable
fun PresetsScreen(
    presets: List<RenderPresetEntity>,
    savedTemplates: List<SavedHtmlTemplateEntity>,
    activePresetId: String?,
    viewModel: StockRenderViewModel,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.presets_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.presets_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { viewModel.openAiSheet() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TallyAmberContainer,
                            contentColor = TallyAmber
                        ),
                        border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("presets_ai_generator_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Buat animasi AI",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AI")
                    }
                }
            }

            if (savedTemplates.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.presets_ai_saved),
                        style = MaterialTheme.typography.titleMedium,
                        color = TallyAmber
                    )
                }
                items(savedTemplates, key = { it.id }) { item ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = StudioSurface,
                        border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = TallyAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                SpecPill("GEMINI AI", accent = true)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { viewModel.deleteSavedTemplate(item.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Hapus animasi tersimpan",
                                        tint = SignalFail
                                    )
                                }
                                Button(
                                    onClick = { viewModel.selectSavedTemplate(item, navigateToStudio = true) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TallyAmber,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pakai di Studio")
                                }
                            }
                        }
                    }
                }
            }

            items(presets, key = { it.id }) { preset ->
                val isSelected = activePresetId == preset.id
                PresetCard(
                    preset = preset,
                    isSelected = isSelected,
                    onApply = { viewModel.applyPreset(preset, navigateToStudio = true) },
                    onDelete = if (!preset.isBuiltIn) {
                        { viewModel.deleteCustomPreset(preset.id) }
                    } else null
                )
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                StudioSectionCard(
                    title = stringResource(R.string.presets_tips),
                    icon = Icons.Rounded.FactCheck
                ) {
                    val tips = listOf(
                        "Gunakan ukuran responsif 100vw × 100vh atau window.innerWidth/innerHeight agar otomatis pas di 1080p, 4K, 9:16, dan 1:1.",
                        "Animasikan menggunakan requestAnimationFrame(now) atau CSS @keyframes — engine otomatis mengunci waktu tiap frame supaya video mulus tanpa patah-patah.",
                        "Hindari URL CDN/gambar/font eksternal karena proses render berjalan di sandbox offline.",
                        "Pastikan durasi 5–60 detik, resolusi minimal 1080p (bukan Draf 720p), dan hindari logo/merek berhak cipta.",
                        "Setelah render selesai, buka tab Riwayat untuk melengkapi Judul, Kategori, dan 5–49 Kata Kunci lalu ekspor CSV."
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tips.forEachIndexed { index, tip ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "0${index + 1}",
                                    style = MonoSpecStyle,
                                    color = TallyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tip,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showCreateDialog = true },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_create_preset)) },
            containerColor = TallyAmber,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_preset_fab")
        )
    }

    if (showCreateDialog) {
        CreatePresetDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { name, desc, res, aspect, codec, fps, bitrate, duration ->
                viewModel.saveCustomPreset(
                    name = name,
                    description = desc,
                    resolutionTier = res,
                    aspectTarget = aspect,
                    codec = codec,
                    frameRate = fps,
                    bitrateMbps = bitrate,
                    durationSeconds = duration
                )
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun PresetCard(
    preset: RenderPresetEntity,
    isSelected: Boolean,
    onApply: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preset_card_${preset.id}"),
        shape = MaterialTheme.shapes.large,
        color = if (isSelected) TallyAmberContainer.copy(alpha = 0.45f) else StudioSurface,
        border = BorderStroke(1.dp, if (isSelected) TallyAmber else StudioBorder.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = if (isSelected) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                SpecPill(
                    text = if (preset.isBuiltIn) "BAWAAN" else "KUSTOM",
                    accent = !preset.isBuiltIn
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = preset.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpecPill(preset.toResolutionTier().shortLabel, accent = isSelected)
                SpecPill(preset.toAspectTarget().shortLabel)
                SpecPill(preset.toCodec().shortLabel)
                SpecPill(preset.toFrameRate().label)
                SpecPill("${preset.bitrateMbps} Mbps")
                SpecPill("${preset.durationSeconds} dtk")
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_preset_${preset.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus preset kustom",
                            tint = SignalFail
                        )
                    }
                } else {
                    Text(
                        text = "Rec.709 SDR • Bisu otomatis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onApply,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) StudioSurfaceVariant else TallyAmber,
                        contentColor = if (isSelected) TallyAmber else MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("apply_preset_${preset.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSelected) "Buka Studio" else "Terapkan")
                }
            }
        }
    }
}

@Composable
private fun CreatePresetDialog(
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        desc: String,
        res: ResolutionTier,
        aspect: AspectTarget,
        codec: VideoCodec,
        fps: FrameRateOption,
        bitrateMbps: Int,
        durationSeconds: Int
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var res by remember { mutableStateOf(ResolutionTier.FHD_1080) }
    var aspect by remember { mutableStateOf(AspectTarget.LANDSCAPE_16_9) }
    var codec by remember { mutableStateOf(VideoCodec.H264) }
    var fps by remember { mutableStateOf(FrameRateOption.FPS_30) }
    var bitrate by remember { mutableIntStateOf(25) }
    var duration by remember { mutableIntStateOf(10) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Preset Kustom Baru",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Preset") },
                    placeholder = { Text("Misal: Loop Abstrak 4K") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TallyAmber,
                        unfocusedBorderColor = StudioBorder
                    )
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Catatan Singkat (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TallyAmber,
                        unfocusedBorderColor = StudioBorder
                    )
                )

                Text("Resolusi", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ResolutionTier.entries.forEach { tier ->
                        FilterChip(
                            selected = res == tier,
                            onClick = { res = tier },
                            label = { Text(tier.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TallyAmberContainer,
                                selectedLabelColor = TallyAmber
                            )
                        )
                    }
                }

                Text("Rasio Aspek", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AspectTarget.entries.forEach { item ->
                        FilterChip(
                            selected = aspect == item,
                            onClick = { aspect = item },
                            label = { Text(item.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TallyAmberContainer,
                                selectedLabelColor = TallyAmber
                            )
                        )
                    }
                }

                Text("Codec & FPS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VideoCodec.entries.forEach { c ->
                        FilterChip(
                            selected = codec == c,
                            onClick = { codec = c },
                            label = { Text(c.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TallyAmberContainer,
                                selectedLabelColor = TallyAmber
                            )
                        )
                    }
                    FrameRateOption.entries.forEach { f ->
                        FilterChip(
                            selected = fps == f,
                            onClick = { fps = f },
                            label = { Text(f.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TallyAmberContainer,
                                selectedLabelColor = TallyAmber
                            )
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Durasi", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$duration dtk", style = MonoTimecodeStyle, color = TallyAmber)
                }
                Slider(
                    value = duration.toFloat(),
                    onValueChange = { duration = it.roundToInt() },
                    valueRange = 5f..60f,
                    colors = SliderDefaults.colors(thumbColor = TallyAmber, activeTrackColor = TallyAmber)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Bitrate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$bitrate Mbps", style = MonoTimecodeStyle, color = TallyAmber)
                }
                Slider(
                    value = bitrate.toFloat(),
                    onValueChange = { bitrate = it.roundToInt() },
                    valueRange = 12f..100f,
                    colors = SliderDefaults.colors(thumbColor = TallyAmber, activeTrackColor = TallyAmber)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Batal")
                    }
                    Button(
                        onClick = { onSave(name, description, res, aspect, codec, fps, bitrate, duration) },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TallyAmber,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Simpan")
                    }
                }
            }
        }
    }
}
