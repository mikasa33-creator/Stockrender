package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RenderJobEntity
import com.example.data.model.AdobeStockCategories
import com.example.data.model.ComplianceLevel
import com.example.domain.AdobeStockCompliance
import com.example.ui.components.ComplianceBadge
import com.example.ui.components.SpecPill
import com.example.ui.components.VideoPlaybackDialog
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.StockRenderViewModel
import com.example.video.ShareHelper
import com.example.video.VideoInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    jobs: List<RenderJobEntity>,
    isPro: Boolean,
    viewModel: StockRenderViewModel,
    onRequirePro: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playbackJob by remember { mutableStateOf<RenderJobEntity?>(null) }
    var editingJob by remember { mutableStateOf<RenderJobEntity?>(null) }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && jobs.isNotEmpty()) {
            val exportTargets = if (isPro) jobs else jobs.take(1)
            scope.launch(Dispatchers.IO) {
                val csv = viewModel.buildBatchCsv(exportTargets)
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        if (jobs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 460.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_history),
                    contentDescription = "Belum ada video hasil render",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.history_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = { viewModel.selectTab(AppTab.STUDIO) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TallyAmber,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("empty_history_go_studio_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MovieCreation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buka Studio Render")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.history_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${jobs.size} klip tersimpan di Movies/StockRender",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Batch Adobe Stock CSV Export Bar
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = StudioSurface,
                            border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = TallyAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.history_export_csv),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isPro || jobs.size <= 1) {
                                            "Filename, Title, Keywords, Category, Releases"
                                        } else {
                                            "Gratis: 1 klip terbaru • Batch (${jobs.size}) butuh Pro"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (!isPro && jobs.size > 1) {
                                            onRequirePro("Export CSV Batch (${jobs.size} klip) eksklusif untuk StockRender Pro.")
                                        } else {
                                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            saveCsvLauncher.launch("adobe_stock_$stamp.csv")
                                        }
                                    },
                                    modifier = Modifier.testTag("save_csv_button"),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Simpan file CSV",
                                        modifier = Modifier.size(16.dp),
                                        tint = TallyAmber
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (!isPro && jobs.size > 1) "Batch PRO" else "Simpan", color = TallyAmber)
                                }
                                IconButton(
                                    onClick = {
                                        if (!isPro && jobs.size > 1) {
                                            onRequirePro("Bagikan CSV Batch eksklusif untuk StockRender Pro.")
                                        } else {
                                            scope.launch {
                                                val csv = withContext(Dispatchers.Default) {
                                                    viewModel.buildBatchCsv(if (isPro) jobs else jobs.take(1))
                                                }
                                                ShareHelper.shareCsv(context, csv)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("share_csv_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Bagikan file CSV",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                items(jobs, key = { it.id }) { job ->
                    HistoryJobCard(
                        job = job,
                        onPlay = { playbackJob = job },
                        onEditMetadata = { editingJob = job },
                        onShare = { ShareHelper.shareVideo(context, job.outputUri, job.outputFileName) },
                        onDelete = { viewModel.deleteJob(job) }
                    )
                }
            }
        }
    }

    playbackJob?.let { job ->
        VideoPlaybackDialog(
            uriString = job.outputUri,
            title = job.outputFileName,
            onDismiss = { playbackJob = null }
        )
    }

    editingJob?.let { job ->
        MetadataEditorSheet(
            job = job,
            onDismiss = { editingJob = null },
            onSave = { updated ->
                viewModel.updateJobMetadata(updated)
                editingJob = null
            }
        )
    }
}

@Composable
private fun HistoryJobCard(
    job: RenderJobEntity,
    onPlay: () -> Unit,
    onEditMetadata: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var thumb by remember(job.outputUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(job.outputUri) {
        thumb = VideoInspector.loadThumbnail(context, job.outputUri)
    }

    val compliance = runCatching { ComplianceLevel.valueOf(job.complianceStatus) }
        .getOrDefault(ComplianceLevel.PASS)
    val keywordCount = remember(job.keywords) {
        job.keywords.split(',').map { it.trim() }.count { it.isNotEmpty() }
    }
    val category = remember(job.categoryId) { AdobeStockCategories.byId(job.categoryId) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_card_${job.id}"),
        shape = MaterialTheme.shapes.large,
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 68.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(StudioSurfaceVariant)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumb
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Thumbnail ${job.outputFileName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Putar hasil render",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = job.outputFileName,
                        style = MonoSpecStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${job.width}×${job.height} • ${job.codecLabel} • ${job.fpsLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ComplianceBadge(level = compliance)
                        SpecPill(AdobeStockCompliance.formatSeconds(job.durationMs))
                        SpecPill(AdobeStockCompliance.formatFileSize(job.fileSizeBytes))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(StudioSurfaceVariant.copy(alpha = 0.6f))
                    .clickable(onClick = onEditMetadata)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.title.ifBlank { "Ketuk untuk isi judul Adobe Stock" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${category.nameId} • $keywordCount kata kunci",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (keywordCount in 5..49) SignalPass else SignalWarn
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = "Edit metadata CSV",
                    tint = TallyAmber,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Bagikan video",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus riwayat",
                        tint = SignalFail,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetadataEditorSheet(
    job: RenderJobEntity,
    onDismiss: () -> Unit,
    onSave: (RenderJobEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(job.id) { mutableStateOf(job.title) }
    var keywords by remember(job.id) { mutableStateOf(job.keywords) }
    var categoryId by remember(job.id) { mutableIntStateOf(job.categoryId) }
    var releases by remember(job.id) { mutableStateOf(job.releases) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    val selectedCategory = AdobeStockCategories.byId(categoryId)
    val keywordCount = remember(keywords) {
        keywords.split(',').map { it.trim() }.count { it.isNotEmpty() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Metadata CSV Adobe Stock",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = job.outputFileName,
                style = MonoSpecStyle,
                color = TallyAmber
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 200) title = it },
                label = { Text("Judul (Bahasa Inggris disarankan)") },
                supportingText = { Text("${title.length}/200 karakter") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metadata_title_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TallyAmber,
                    unfocusedBorderColor = StudioBorder
                )
            )

            ExposedDropdownMenuBox(
                expanded = dropdownExpanded,
                onExpandedChange = { dropdownExpanded = !dropdownExpanded }
            ) {
                OutlinedTextField(
                    value = "${selectedCategory.id}. ${selectedCategory.nameId} (${selectedCategory.nameEn})",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Kategori Adobe Stock") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TallyAmber,
                        unfocusedBorderColor = StudioBorder
                    )
                )
                ExposedDropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    AdobeStockCategories.ALL.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text("${cat.id}. ${cat.nameId} (${cat.nameEn})") },
                            onClick = {
                                categoryId = cat.id
                                dropdownExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = keywords,
                onValueChange = { keywords = it },
                label = { Text("Kata Kunci (pisahkan dengan koma)") },
                placeholder = { Text("sunset, ocean, bali, drone, nature, tropical") },
                minLines = 3,
                supportingText = {
                    Text(
                        text = "$keywordCount kata kunci (rekomendasi Adobe Stock: 5–49)",
                        color = if (keywordCount in 5..49) SignalPass else SignalWarn
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metadata_keywords_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TallyAmber,
                    unfocusedBorderColor = StudioBorder
                )
            )

            OutlinedTextField(
                value = releases,
                onValueChange = { releases = it },
                label = { Text("Nama Release (Opsional)") },
                placeholder = { Text("Model atau Property Release") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TallyAmber,
                    unfocusedBorderColor = StudioBorder
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        onSave(
                            job.copy(
                                title = title.trim(),
                                keywords = keywords.trim(),
                                categoryId = categoryId,
                                releases = releases.trim()
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("metadata_save_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TallyAmber,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Simpan CSV")
                }
            }
        }
    }
}
