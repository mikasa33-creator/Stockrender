package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.example.R
import com.example.market.AppliedMetadataPack
import com.example.market.MarketResearchEngine
import com.example.video.ShareHelper
import kotlinx.coroutines.launch
import com.example.quality.QcAssetReport
import com.example.quality.QcCluster
import com.example.quality.QcFilter
import com.example.quality.QcIssueSeverity
import com.example.quality.QcVerdict
import com.example.quality.SimilaritySensitivity
import com.example.ui.components.QcZoomInspectorDialog
import com.example.ui.components.SpecPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.OnTallyAmber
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
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.QualityCheckUiState
import com.example.ui.viewmodel.QualityCheckViewModel

@Composable
fun QualityCheckScreen(
    uiState: QualityCheckUiState,
    isPro: Boolean,
    viewModel: QualityCheckViewModel,
    appliedMetadataPack: AppliedMetadataPack? = null,
    onOpenMarketResearch: () -> Unit = {},
    onSendToUpscale: (Uri) -> Unit = {},
    onRequirePro: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = QualityCheckViewModel.PRO_MAX_BATCH)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.analyzeUris(uris, onRequirePro)
        }
    }

    LaunchedEffect(uiState.message) {
        val msg = uiState.message ?: return@LaunchedEffect
        onShowMessage(msg)
        viewModel.clearMessage()
    }

    val filtered = remember(uiState.reports, uiState.activeFilter) {
        viewModel.filteredReports(uiState)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.qc_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.qc_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SpecPill(
                        text = if (isPro) "PRO • 30" else "GRATIS • 3",
                        accent = isPro
                    )
                }
            }

            // Pick batch card
            item {
                StudioSectionCard(
                    title = "Inspeksi Batch Sebelum Upload",
                    icon = Icons.Rounded.Collections,
                    trailing = {
                        if (uiState.reports.isNotEmpty() && !uiState.isAnalyzing) {
                            OutlinedButton(
                                onClick = { viewModel.clearBatch() },
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("qc_clear_button")
                            ) {
                                Text("Bersihkan", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                ) {
                    Text(
                        text = if (isPro) {
                            "Pilih hingga ${QualityCheckViewModel.PRO_MAX_BATCH} gambar sekaligus (JPG/PNG/WebP). Semua analisis berjalan offline di perangkat — deteksi Similar Content, blur, noise, eksposur, & banding."
                        } else {
                            "Mode Gratis menganalisis hingga ${QualityCheckViewModel.FREE_MAX_BATCH} gambar per batch. Upgrade ke StockRender Pro untuk batch hingga ${QualityCheckViewModel.PRO_MAX_BATCH} gambar sekaligus."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                pickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !uiState.isAnalyzing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TallyAmber,
                                contentColor = OnTallyAmber
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("qc_pick_batch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Collections,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.reports.isEmpty()) "Pilih Batch Gambar" else "Ganti Batch",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!isPro) {
                            OutlinedButton(
                                onClick = {
                                    onRequirePro("StockRender Pro membuka Batch QC hingga ${QualityCheckViewModel.PRO_MAX_BATCH} gambar sekaligus.")
                                },
                                border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("qc_upgrade_pro_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = TallyAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pro", color = TallyAmber)
                            }
                        }
                    }

                    if (uiState.isAnalyzing) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val progress = if (uiState.progressTotal > 0) {
                            uiState.progressDone.toFloat() / uiState.progressTotal.toFloat()
                        } else 0f
                        LinearProgressIndicator(
                            progress = { progress },
                            color = TallyAmber,
                            trackColor = StudioSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Memindai gambar ${uiState.progressDone}/${uiState.progressTotal}…",
                            style = MonoSpecStyle,
                            color = TallyAmber
                        )
                    }
                }
            }

            // Empty state
            if (uiState.reports.isEmpty() && !uiState.isAnalyzing) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(TallyAmberContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = TallyAmber,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = "Saring Gambar AI Sebelum Ditolak",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "1. Deteksi pasangan gambar yang rawan kena Similar Content.\n2. Otomatis pilih 1 file terbaik di tiap kelompok mirip.\n3. Cek resolusi 4 MP+, blur, noise, eksposur, banding & zoom 4×.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Summary metrics
            if (uiState.reports.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryStatCard("Siap", uiState.summary.readyCount, SignalPass, Modifier.weight(1f))
                        SummaryStatCard("Cek", uiState.summary.checkCount, SignalWarn, Modifier.weight(1f))
                        SummaryStatCard("Mirip", uiState.summary.duplicateCount, TallyAmber, Modifier.weight(1f))
                        SummaryStatCard("Risiko", uiState.summary.rejectRiskCount, SignalFail, Modifier.weight(1f))
                    }
                }

                // Export Winners CSV Card (bridges Riset Pasar metadata -> QC winners -> Adobe Stock upload)
                item {
                    val winnerCount = remember(uiState.reports) {
                        uiState.reports.count { rep ->
                            rep.verdict == QcVerdict.READY ||
                                (rep.verdict == QcVerdict.CHECK && rep.clusterId == null) ||
                                (rep.clusterId != null && rep.isClusterWinner && rep.verdict != QcVerdict.REJECT_RISK)
                        }
                    }
                    StudioSectionCard(
                        title = "Ekspor CSV Adobe Stock (Lolos QC)",
                        icon = Icons.Rounded.Description,
                        trailing = {
                            SpecPill(
                                text = if (winnerCount > 0) "$winnerCount ASET" else "0 ASET",
                                accent = winnerCount > 0
                            )
                        }
                    ) {
                        Text(
                            text = if (appliedMetadataPack != null) {
                                "Paket SEO aktif: \"${appliedMetadataPack.label}\" (Kategori #${appliedMetadataPack.categoryId}). Hanya aset non-duplikat yang dimasukkan."
                            } else {
                                "Otomatis menyaring duplikat Similar Content. Pilih niche atau buat brief di Riset Pasar untuk mengisi judul & keyword SEO otomatis."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenMarketResearch,
                                border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("qc_open_market_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Insights,
                                    contentDescription = null,
                                    tint = TallyAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Riset SEO", color = TallyAmber, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val maxRows = if (isPro) Int.MAX_VALUE else MarketResearchEngine.FREE_MAX_CSV_ROWS
                                    if (!isPro && winnerCount > MarketResearchEngine.FREE_MAX_CSV_ROWS) {
                                        onRequirePro("Ekspor semua $winnerCount pemenang QC ke CSV Adobe Stock tersedia di StockRender Pro (Gratis 1 baris pratinjau).")
                                    }
                                    val (csv, exportedCount) = MarketResearchEngine.buildQcWinnersCsv(
                                        reports = uiState.reports,
                                        metadataPack = appliedMetadataPack,
                                        maxRows = maxRows
                                    )
                                    if (exportedCount == 0) {
                                        onShowMessage("Belum ada aset lolos QC untuk diekspor.")
                                    } else {
                                        coroutineScope.launch {
                                            runCatching {
                                                ShareHelper.shareCsv(context, csv, "stockrender_qc_winners.csv")
                                            }.onFailure { err ->
                                                onShowMessage("Gagal ekspor CSV: ${err.localizedMessage ?: "error"}")
                                            }
                                        }
                                    }
                                },
                                enabled = winnerCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = SignalPass, contentColor = OnTallyAmber),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("qc_export_csv_button")
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isPro || winnerCount <= 1) "Ekspor CSV" else "CSV (1 Gratis)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Sensitivity & Filter controls
                item {
                    StudioSectionCard(
                        title = "Sensitivitas Similar Content",
                        icon = Icons.Rounded.Compare
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SimilaritySensitivity.entries.forEach { level ->
                                FilterChip(
                                    selected = uiState.sensitivity == level,
                                    onClick = { viewModel.setSensitivity(level) },
                                    label = { Text("${level.label} (${level.thresholdPercent}%)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TallyAmberContainer,
                                        selectedLabelColor = TallyAmber
                                    ),
                                    modifier = Modifier.testTag("qc_sensitivity_${level.name.lowercase()}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                QcFilter.ALL to "Semua (${uiState.summary.totalCount})",
                                QcFilter.READY to "Siap (${uiState.summary.readyCount})",
                                QcFilter.SIMILAR to "Mirip (${uiState.clusters.sumOf { it.memberIds.size }})",
                                QcFilter.ISSUES to "Masalah (${uiState.summary.checkCount + uiState.summary.rejectRiskCount})"
                            ).forEach { (filter, label) ->
                                FilterChip(
                                    selected = uiState.activeFilter == filter,
                                    onClick = { viewModel.setFilter(filter) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioSurfaceVariant,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.testTag("qc_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Cluster comparison cards
                if (uiState.clusters.isNotEmpty() &&
                    (uiState.activeFilter == QcFilter.ALL || uiState.activeFilter == QcFilter.SIMILAR)
                ) {
                    items(uiState.clusters, key = { "cluster_${it.clusterId}" }) { cluster ->
                        SimilarClusterCard(
                            cluster = cluster,
                            reportsById = uiState.reports.associateBy { it.id },
                            onInspect = { viewModel.openZoomInspector(it) }
                        )
                    }
                }

                // Individual asset cards
                items(filtered, key = { it.id }) { report ->
                    QcAssetCard(
                        report = report,
                        onInspect = { viewModel.openZoomInspector(report) },
                        onSendToUpscale = { onSendToUpscale(report.uri) },
                        onRemove = { viewModel.removeAsset(report.id) }
                    )
                }
            }
        }
    }

    val zoomTarget = uiState.selectedForZoom
    if (zoomTarget != null) {
        QcZoomInspectorDialog(
            report = zoomTarget,
            zoomBitmap = uiState.zoomBitmap,
            isLoading = uiState.isLoadingZoom,
            onDismiss = { viewModel.closeZoomInspector() }
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = StudioSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SimilarClusterCard(
    cluster: QcCluster,
    reportsById: Map<String, QcAssetReport>,
    onInspect: (QcAssetReport) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = TallyAmberContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kelompok Mirip #${cluster.clusterId} (${cluster.memberIds.size} gambar)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TallyAmber,
                    fontWeight = FontWeight.Bold
                )
                SpecPill("Mirip ${cluster.maxSimilarityPercent}%", accent = true)
            }
            Text(
                text = "Rekomendasi: upload 1 gambar bertanda TERBAIK saja agar aman dari penolakan Similar Content.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cluster.memberIds.forEach { id ->
                    val item = reportsById[id] ?: return@forEach
                    val isWinner = id == cluster.winnerId
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = StudioSurface,
                        border = BorderStroke(
                            width = if (isWinner) 1.5.dp else 1.dp,
                            color = if (isWinner) SignalPass else StudioBorder
                        ),
                        modifier = Modifier
                            .width(104.dp)
                            .clickable { onInspect(item) }
                    ) {
                        Column(modifier = Modifier.padding(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(StudioSurfaceVariant)
                            ) {
                                val thumb = item.thumbnail
                                if (thumb != null && !thumb.isRecycled) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isWinner) SignalPass else StudioBackground.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        text = if (isWinner) "TERBAIK" else "SKIP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isWinner) OnTallyAmber else SignalWarn,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Skor ${item.qualityScore}",
                                style = MonoSpecStyle,
                                color = if (isWinner) SignalPass else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QcAssetCard(
    report: QcAssetReport,
    onInspect: () -> Unit,
    onSendToUpscale: () -> Unit,
    onRemove: () -> Unit
) {
    val (badgeBg, badgeFg, badgeIcon) = when (report.verdict) {
        QcVerdict.READY -> Triple(SignalPassContainer, SignalPass, Icons.Rounded.CheckCircle)
        QcVerdict.CHECK -> Triple(SignalWarnContainer, SignalWarn, Icons.Rounded.Warning)
        QcVerdict.DUPLICATE -> Triple(TallyAmberContainer, TallyAmber, Icons.Rounded.Compare)
        QcVerdict.REJECT_RISK -> Triple(SignalFailContainer, SignalFail, Icons.Rounded.Error)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("qc_asset_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurfaceVariant)
                ) {
                    val thumb = report.thumbnail
                    if (thumb != null && !thumb.isRecycled) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = report.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(16.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = report.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${report.metrics.width}×${report.metrics.height} • ${String.format("%.1f MP", report.metrics.megapixels)} • Skor ${report.qualityScore}/100",
                        style = MonoSpecStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeBg,
                        border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = report.verdict.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus dari batch",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Compact issue pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                report.issues.forEach { issue ->
                    val fg = when (issue.severity) {
                        QcIssueSeverity.PASS -> SignalPass
                        QcIssueSeverity.WARN -> SignalWarn
                        QcIssueSeverity.FAIL -> SignalFail
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = fg.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, fg.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = issue.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (report.highestSimilarityPercent >= 65 && report.mostSimilarName != null) {
                Text(
                    text = "Mirip ${report.highestSimilarityPercent}% dengan ${report.mostSimilarName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (report.verdict == QcVerdict.DUPLICATE) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (report.metrics.megapixels < 4.0) {
                OutlinedButton(
                    onClick = onSendToUpscale,
                    border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("qc_send_upscale_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = TallyAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Kirim ke Upscale (Lolos 4 MP+)",
                        color = TallyAmber,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
