package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EnergySavingsLeaf
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.example.R
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.RenderPresetEntity
import com.example.data.local.SavedHtmlTemplateEntity
import com.example.data.model.AspectTarget
import com.example.data.model.CinemaColorGrade
import com.example.data.model.ComplianceLevel
import com.example.data.model.FrameRateOption
import com.example.data.model.HtmlStockTemplates
import com.example.data.model.ResolutionTier
import com.example.data.model.VideoCodec
import com.example.license.ProLicenseManager
import com.example.domain.AdobeStockCompliance
import com.example.ui.components.ComplianceBadge
import com.example.ui.components.HtmlLiveMonitor
import com.example.ui.components.SpecPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.MonoTimecodeStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.RenderStatus
import com.example.ui.viewmodel.StockRenderViewModel
import com.example.ui.viewmodel.StudioUiState
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    uiState: StudioUiState,
    isPro: Boolean,
    presets: List<RenderPresetEntity>,
    savedTemplates: List<SavedHtmlTemplateEntity>,
    viewModel: StockRenderViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rootView = LocalView.current.rootView as? ViewGroup
    var showFullscreenEditor by remember { mutableStateOf(false) }
    var checksExpanded by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }

    // Dedicated render WebView placed BEHIND the opaque Compose UI (index 0 of rootView)
    // so it stays within window bounds (avoiding Chromium tile culling / blackscreen)
    // while remaining completely invisible and non-interactive to the user.
    val renderWebView = remember(context) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
            setWillNotDraw(false)
            alpha = 1f
            translationX = 0f
            translationY = 0f
            isFocusable = false
            isFocusableInTouchMode = false
            isClickable = false
            isEnabled = false
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            layoutParams = FrameLayout.LayoutParams(1280, 720)
        }
    }
    DisposableEffect(rootView, renderWebView) {
        if (rootView != null && renderWebView.parent == null) {
            runCatching { rootView.addView(renderWebView, 0) }
        }
        onDispose {
            runCatching {
                (renderWebView.parent as? ViewGroup)?.removeView(renderWebView)
                renderWebView.stopLoading()
                renderWebView.clearCache(true)
                renderWebView.destroy()
            }
        }
    }

    val htmlImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importHtmlFromUri(uri)
    }

    val (targetW, targetH) = remember(uiState.config.resolutionTier, uiState.config.aspectTarget) {
        AdobeStockCompliance.resolveHtmlTargetDimensions(uiState.config)
    }
    val estimatedBytes = remember(uiState.config.bitrateMbps, uiState.config.durationSeconds) {
        AdobeStockCompliance.estimateOutputSizeBytes(uiState.config)
    }
    val lineCount = remember(uiState.htmlCode) {
        uiState.htmlCode.count { it == '\n' } + 1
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
                // Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "StockRender",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.studio_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isPro) TallyAmberContainer else StudioSurfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (isPro) TallyAmber else TallyAmber.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { viewModel.openProSheet() }
                                    .testTag("studio_pro_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WorkspacePremium,
                                        contentDescription = "StockRender Pro",
                                        tint = TallyAmber,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isPro) "PRO" else "UPGRADE",
                                        style = MonoSpecStyle,
                                        color = TallyAmber,
                                        maxLines = 1
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { showLanguageMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = stringResource(R.string.language),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DropdownMenu(
                                    expanded = showLanguageMenu,
                                    onDismissRequest = { showLanguageMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (isPro) "Lisensi Pro (Aktif)" else "Aktivasi StockRender Pro") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.WorkspacePremium,
                                                contentDescription = null,
                                                tint = TallyAmber
                                            )
                                        },
                                        onClick = {
                                            showLanguageMenu = false
                                            viewModel.openProSheet()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.language_indonesian)) },
                                        onClick = {
                                            showLanguageMenu = false
                                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("id"))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.language_english)) },
                                        onClick = {
                                            showLanguageMenu = false
                                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Market Research Radar H-60 quick entry banner
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = StudioSurface,
                        border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.45f)),
                        onClick = { viewModel.openMarketSheet() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_open_market_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TallyAmberContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Insights,
                                    contentDescription = "Riset Pasar",
                                    tint = TallyAmber,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.market_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.market_studio_entry),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SpecPill("H-60", accent = true)
                        }
                    }
                }

                // Live Sandboxed Animation Monitor
                item {
                    HtmlLiveMonitor(
                        htmlCode = uiState.htmlCode,
                        reloadToken = uiState.previewReloadToken,
                        aspectRatio = uiState.config.aspectTarget.ratio,
                        resolutionBadge = "${targetW}×${targetH}",
                        fpsBadge = uiState.config.frameRate.label,
                        onReload = { viewModel.reloadPreview() },
                        isPaused = uiState.renderStatus is RenderStatus.Rendering,
                        colorGrade = uiState.config.colorGrade,
                        vignetteEnabled = uiState.config.vignetteEnabled
                    )
                }

                // Template Strip + Gemini AI Generator Trigger
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.studio_templates),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { viewModel.openAiSheet() }
                                    .testTag("open_ai_generator_button"),
                                shape = RoundedCornerShape(999.dp),
                                color = TallyAmberContainer,
                                border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "Buat animasi dengan Gemini AI",
                                        tint = TallyAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "AI Generator",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TallyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(savedTemplates, key = { it.id }) { saved ->
                                val selected = uiState.activeTemplateId == saved.id
                                Surface(
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { viewModel.selectSavedTemplate(saved) }
                                        .testTag("saved_template_${saved.id}"),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (selected) TallyAmberContainer else StudioSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) TallyAmber else TallyAmber.copy(alpha = 0.4f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = TallyAmber,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = saved.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) TallyAmber else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = "Koleksi AI Tersimpan",
                                            style = MonoSpecStyle.copy(fontSize = 10.sp),
                                            color = TallyAmber.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                            items(HtmlStockTemplates.ALL, key = { it.id }) { tpl ->
                                val selected = uiState.activeTemplateId == tpl.id
                                Surface(
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { viewModel.selectTemplate(tpl) }
                                        .testTag("template_${tpl.id}"),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (selected) TallyAmberContainer else StudioSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) TallyAmber else StudioBorder
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = tpl.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) TallyAmber else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = tpl.tag,
                                            style = MonoSpecStyle.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // HTML Code Editor Card
                item {
                    StudioSectionCard(
                        title = stringResource(R.string.studio_html_editor),
                        icon = Icons.Rounded.Code,
                        trailing = {
                            SpecPill("$lineCount baris")
                        }
                    ) {
                        // Editor Action Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EditorToolbarButton(
                                icon = Icons.Rounded.ContentPaste,
                                label = stringResource(R.string.action_paste),
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                    if (!clipText.isNullOrBlank()) {
                                        viewModel.updateHtmlCode(clipText)
                                        viewModel.reloadPreview()
                                    }
                                },
                                tag = "paste_html_button"
                            )
                            EditorToolbarButton(
                                icon = Icons.Rounded.UploadFile,
                                label = stringResource(R.string.action_import_html),
                                onClick = {
                                    htmlImporter.launch(arrayOf("text/html", "text/plain"))
                                },
                                tag = "import_html_button"
                            )
                            EditorToolbarButton(
                                icon = Icons.Rounded.Fullscreen,
                                label = stringResource(R.string.action_fullscreen),
                                onClick = { showFullscreenEditor = true },
                                tag = "fullscreen_editor_button"
                            )
                            EditorToolbarButton(
                                icon = Icons.Rounded.DeleteOutline,
                                label = stringResource(R.string.action_clear),
                                onClick = { viewModel.clearHtmlCode() },
                                tag = "clear_html_button"
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = uiState.htmlCode,
                            onValueChange = viewModel::updateHtmlCode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .testTag("html_code_input"),
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = Color(0xFFE5EAF2)
                            ),
                            placeholder = {
                                Text(
                                    "Tempel kode <!DOCTYPE html>... dengan <canvas> / CSS @keyframes / JS di sini",
                                    style = MonoSpecStyle
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TallyAmber,
                                unfocusedBorderColor = StudioBorder,
                                focusedContainerColor = Color(0xFF0A0C10),
                                unfocusedContainerColor = Color(0xFF0A0C10),
                                cursorColor = TallyAmber
                            ),
                            shape = MaterialTheme.shapes.small
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.studio_offline_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Quick Mastering Presets Row
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.studio_export_presets),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(presets, key = { it.id }) { preset ->
                                val selected = uiState.config.presetId == preset.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.applyPreset(preset) },
                                    label = { Text(preset.name, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = StudioSurface,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        selectedContainerColor = TallyAmberContainer,
                                        selectedLabelColor = TallyAmber
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = StudioBorder,
                                        selectedBorderColor = TallyAmber.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier.testTag("studio_preset_${preset.id}")
                                )
                            }
                        }
                    }
                }

                // Duration Card (5 - 60s strictly Adobe Stock)
                item {
                    val totalFrames = uiState.config.durationSeconds * uiState.config.frameRate.fps.roundToInt()
                    StudioSectionCard(
                        title = "Durasi Footage",
                        icon = Icons.Rounded.Timer,
                        trailing = {
                            Text(
                                text = "${uiState.config.durationSeconds} dtk • $totalFrames frame",
                                style = MonoTimecodeStyle,
                                color = TallyAmber
                            )
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(6, 10, 15, 20, 30, 60).forEach { sec ->
                                val selected = uiState.config.durationSeconds == sec
                                SelectableChipBox(
                                    label = "${sec}s",
                                    selected = selected,
                                    onClick = { viewModel.setDurationSeconds(sec) },
                                    modifier = Modifier.widthIn(min = 56.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Slider(
                            value = uiState.config.durationSeconds.toFloat(),
                            onValueChange = { viewModel.setDurationSeconds(it.roundToInt()) },
                            valueRange = 5f..60f,
                            steps = 54,
                            colors = SliderDefaults.colors(
                                thumbColor = TallyAmber,
                                activeTrackColor = TallyAmber,
                                inactiveTrackColor = StudioSurfaceVariant
                            ),
                            modifier = Modifier.testTag("duration_slider")
                        )
                        Text(
                            text = "Standar Adobe Stock: wajib 5–60 detik. Tiap frame dirender akurat sesuai FPS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Render Parameters
                item {
                    StudioSectionCard(
                        title = "Pengaturan Render MP4",
                        icon = Icons.Rounded.Tune
                    ) {
                        Text(
                            text = "Resolusi Output",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ResolutionTier.entries.forEach { tier ->
                                val locked = tier == ResolutionTier.UHD_4K && !isPro
                                SelectableChipBox(
                                    label = if (locked) "${tier.shortLabel} ★" else tier.shortLabel,
                                    selected = uiState.config.resolutionTier == tier,
                                    onClick = { viewModel.setResolutionTier(tier) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("res_${tier.name.lowercase()}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Rasio Aspek",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AspectTarget.entries.forEach { aspect ->
                                SelectableChipBox(
                                    label = aspect.shortLabel,
                                    selected = uiState.config.aspectTarget == aspect,
                                    onClick = { viewModel.setAspectTarget(aspect) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Frame Rate (FPS)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FrameRateOption.entries.forEach { option ->
                                val locked = option == FrameRateOption.FPS_60 && !isPro
                                SelectableChipBox(
                                    label = if (locked) "${option.label} ★" else option.label,
                                    selected = uiState.config.frameRate == option,
                                    onClick = { viewModel.setFrameRate(option) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Codec Video",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VideoCodec.entries.forEach { codec ->
                                SelectableChipBox(
                                    label = codec.shortLabel,
                                    selected = uiState.config.codec == codec,
                                    onClick = { viewModel.setCodec(codec) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Target Bitrate",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isPro) {
                                    "${uiState.config.bitrateMbps} Mbps"
                                } else {
                                    "${uiState.config.bitrateMbps} Mbps (maks ${ProLicenseManager.FREE_MAX_BITRATE_MBPS} Gratis)"
                                },
                                style = MonoTimecodeStyle,
                                color = TallyAmber
                            )
                        }
                        Slider(
                            value = uiState.config.bitrateMbps.toFloat(),
                            onValueChange = { viewModel.setBitrateMbps(it.roundToInt()) },
                            valueRange = 10f..(if (isPro) ProLicenseManager.PRO_MAX_BITRATE_MBPS else ProLicenseManager.FREE_MAX_BITRATE_MBPS).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = TallyAmber,
                                activeTrackColor = TallyAmber,
                                inactiveTrackColor = StudioSurfaceVariant
                            ),
                            modifier = Modifier.testTag("bitrate_slider")
                        )

                        Spacer(modifier = Modifier.height(10.dp))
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
                                        text = "Ringankan render WebView & RAM agar adem di Helio G99 maupun chipset kentang.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.config.lowCpuMode,
                                onCheckedChange = viewModel::setLowCpuMode,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = TallyAmber
                                ),
                                modifier = Modifier.testTag("studio_low_cpu_switch")
                            )
                        }
                    }
                }

                // Pro Exclusive: Cinema Color Grading & Vignette Studio
                item {
                    StudioSectionCard(
                        title = "Color Grading & Vignette",
                        icon = Icons.Rounded.ColorLens,
                        trailing = {
                            SpecPill(if (isPro) "PRO AKTIF" else "EKSKLUSIF PRO", accent = true)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CinemaColorGrade.entries.forEach { grade ->
                                val selected = uiState.config.colorGrade == grade
                                val locked = grade.isPro && !isPro
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setColorGrade(grade) },
                                    label = {
                                        Text(
                                            text = if (locked) "${grade.label} ★" else grade.label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    leadingIcon = if (locked) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = "Fitur Pro",
                                                tint = TallyAmber,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    } else null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = StudioSurfaceVariant,
                                        selectedContainerColor = TallyAmberContainer,
                                        selectedLabelColor = TallyAmber
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = StudioBorder,
                                        selectedBorderColor = TallyAmber.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier.testTag("studio_grade_${grade.id}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.config.colorGrade.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isPro) "Cinema Vignette" else "Cinema Vignette ★ PRO",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Bingkai gelap halus di tepi frame, ikut terekam di preview & hasil MP4.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.config.vignetteEnabled,
                                onCheckedChange = viewModel::setVignetteEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = TallyAmber
                                ),
                                modifier = Modifier.testTag("studio_vignette_switch")
                            )
                        }
                    }
                }

                // Compliance Check Card
                item {
                    val report = uiState.complianceReport
                    StudioSectionCard(
                        title = "Cek Kepatuhan Adobe Stock",
                        icon = Icons.Rounded.Verified,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ComplianceBadge(
                                    level = report.overallLevel,
                                    customLabel = when (report.overallLevel) {
                                        ComplianceLevel.PASS -> "Siap Unggah"
                                        ComplianceLevel.WARNING -> "${report.warningCount} Catatan"
                                        ComplianceLevel.FAIL -> "${report.failCount} Masalah"
                                    }
                                )
                                IconButton(
                                    onClick = { checksExpanded = !checksExpanded },
                                    modifier = Modifier.testTag("toggle_checks_expand")
                                ) {
                                    Icon(
                                        imageVector = if (checksExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (checksExpanded) "Sembunyikan cek" else "Tampilkan cek",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    ) {
                        AnimatedVisibility(visible = checksExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                report.checks.forEach { check ->
                                    val (icon, tint) = when (check.level) {
                                        ComplianceLevel.PASS -> Icons.Rounded.CheckCircle to SignalPass
                                        ComplianceLevel.WARNING -> Icons.Rounded.Warning to SignalWarn
                                        ComplianceLevel.FAIL -> Icons.Rounded.Error to SignalFail
                                    }
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Column {
                                            Text(
                                                text = check.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = check.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (!checksExpanded) {
                            Text(
                                text = "${report.passCount}/${report.checks.size} syarat lolos — ketuk panah untuk detail lengkap.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Output Filename
                item {
                    StudioSectionCard(
                        title = "Nama File Output",
                        icon = Icons.Rounded.Settings
                    ) {
                        OutlinedTextField(
                            value = uiState.config.outputFileName,
                            onValueChange = viewModel::setOutputFileName,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("output_filename_input"),
                            placeholder = { Text("gelombang_emas_1080p_30fps.mp4") },
                            supportingText = {
                                val sanitized = AdobeStockCompliance.sanitizeOutputFilename(
                                    uiState.config.outputFileName.ifBlank { "html_footage.mp4" }
                                )
                                Text("Disimpan ke Movies/StockRender/$sanitized")
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TallyAmber,
                                unfocusedBorderColor = StudioBorder,
                                cursorColor = TallyAmber
                            )
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(6.dp)) }
            }

            // Sticky Render Bar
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
                            text = "EST. ${AdobeStockCompliance.formatFileSize(estimatedBytes)}",
                            style = MonoTimecodeStyle,
                            color = TallyAmber
                        )
                        Text(
                            text = "${targetW}×${targetH} • ${uiState.config.codec.shortLabel} • ${uiState.config.frameRate.label} • ${uiState.config.durationSeconds}s",
                            style = MonoSpecStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { viewModel.startHtmlRender(renderWebView) },
                        enabled = uiState.renderStatus !is RenderStatus.Rendering && uiState.htmlCode.isNotBlank(),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("start_render_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TallyAmber,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Render MP4", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showFullscreenEditor) {
        FullscreenHtmlEditorDialog(
            htmlCode = uiState.htmlCode,
            onCodeChange = viewModel::updateHtmlCode,
            onDismiss = {
                viewModel.reloadPreview()
                showFullscreenEditor = false
            }
        )
    }
}

@Composable
private fun EditorToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = MaterialTheme.shapes.small,
        color = StudioSurfaceVariant,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TallyAmber,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SelectableChipBox(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = if (selected) TallyAmberContainer else StudioSurfaceVariant,
        border = BorderStroke(1.dp, if (selected) TallyAmber else StudioBorder)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun FullscreenHtmlEditorDialog(
    htmlCode: String,
    onCodeChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = StudioBackground
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurface)
                        .border(1.dp, StudioBorder)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = TallyAmber
                        )
                        Text(
                            text = "Editor Kode HTML",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TallyAmber,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Selesai & Muat")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup editor layar penuh",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = htmlCode,
                    onValueChange = onCodeChange,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp)
                        .testTag("fullscreen_html_input"),
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = Color(0xFFE5EAF2)
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TallyAmber,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = Color(0xFF090B0F),
                        unfocusedContainerColor = Color(0xFF090B0F),
                        cursorColor = TallyAmber
                    )
                )
            }
        }
    }
}
