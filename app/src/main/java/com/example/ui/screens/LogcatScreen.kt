package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.diagnostics.AppLogEntry
import com.example.diagnostics.LogLevel
import com.example.ui.theme.InkMuted
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalFailContainer
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.SignalWarnContainer
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.LogSourceMode
import com.example.ui.viewmodel.LogcatUiState
import com.example.ui.viewmodel.LogcatViewModel
import com.example.video.ShareHelper
import kotlinx.coroutines.launch

@Composable
fun LogcatScreen(
    uiState: LogcatUiState,
    viewModel: LogcatViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        viewModel.onTabOpened()
    }

    LaunchedEffect(uiState.message) {
        val msg = uiState.message ?: return@LaunchedEffect
        onShowMessage(msg)
        viewModel.clearMessage()
    }

    LaunchedEffect(uiState.filteredEntries.size, uiState.sourceMode) {
        if (uiState.filteredEntries.isNotEmpty() && !listState.isScrollInProgress) {
            listState.scrollToItem((uiState.filteredEntries.size - 1).coerceAtLeast(0))
        }
    }

    fun copyText(label: String, content: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, content))
        onShowMessage("$label disalin ke clipboard.")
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
                .widthIn(max = 820.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.logcat_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = uiState.deviceSummary.ifBlank { stringResource(R.string.logcat_tagline) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.refreshSystemLogcat() },
                        enabled = !uiState.isRefreshing,
                        modifier = Modifier.testTag("logcat_refresh_button")
                    ) {
                        if (uiState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = TallyAmber
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Muat ulang logcat sistem",
                                tint = TallyAmber
                            )
                        }
                    }
                    IconButton(
                        onClick = { copyText("Log StockRender", viewModel.buildExportReport()) },
                        modifier = Modifier.testTag("logcat_copy_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin semua log",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                ShareHelper.shareTextFile(
                                    context = context,
                                    content = viewModel.buildExportReport(),
                                    fileName = "stockrender_logcat.txt",
                                    chooserTitle = "Bagikan Logcat StockRender"
                                )
                            }
                        },
                        modifier = Modifier.testTag("logcat_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Ekspor dan bagikan logcat",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { viewModel.clearLogs() },
                        modifier = Modifier.testTag("logcat_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Bersihkan log",
                            tint = SignalFail
                        )
                    }
                }
            }

            // Last crash / force close report card
            val crashReport = uiState.lastCrashReport
            if (!crashReport.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("logcat_crash_banner"),
                    shape = MaterialTheme.shapes.medium,
                    color = SignalFailContainer,
                    border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                    imageVector = Icons.Rounded.BugReport,
                                    contentDescription = null,
                                    tint = SignalFail,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Laporan Force Close Terakhir",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SignalFail,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = { viewModel.dismissCrashReport() },
                                modifier = Modifier.testTag("logcat_dismiss_crash_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus laporan crash",
                                    tint = SignalFail,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = StudioBackground
                        ) {
                            Text(
                                text = crashReport.lines().take(12).joinToString("\n"),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                maxLines = 12,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { copyText("Crash Report StockRender", crashReport) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("logcat_copy_crash_button"),
                                border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalFail)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Salin Crash", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        ShareHelper.shareTextFile(
                                            context = context,
                                            content = viewModel.buildExportReport(),
                                            fileName = "stockrender_crash_report.txt",
                                            chooserTitle = "Kirim Laporan Crash"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("logcat_share_crash_button"),
                                border = BorderStroke(1.dp, StudioBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kirim .txt", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // GPU Safe Fallback Toggle
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = if (uiState.gpuSafeFallbackEnabled) SignalWarnContainer else StudioSurface,
                border = BorderStroke(
                    1.dp,
                    if (uiState.gpuSafeFallbackEnabled) SignalWarn.copy(alpha = 0.6f) else StudioBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = if (uiState.gpuSafeFallbackEnabled) SignalWarn else SignalPass,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.gpuSafeFallbackEnabled) {
                                "CPU Ubin Aman Aktif (GPU AGSL Dilewati)"
                            } else {
                                "Proteksi Auto GPU AGSL"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Aktif otomatis bila HP pernah force close saat upscale GPU. Matikan untuk mencoba GPU lagi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                    Switch(
                        checked = uiState.gpuSafeFallbackEnabled,
                        onCheckedChange = viewModel::setGpuSafeFallback,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = SignalWarn
                        ),
                        modifier = Modifier.testTag("logcat_gpu_safe_switch")
                    )
                }
            }

            // Source selector & level filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LogSourceMode.entries.forEach { mode ->
                    val selected = uiState.sourceMode == mode
                    FilterChipBox(
                        label = mode.label,
                        selected = selected,
                        accent = TallyAmber,
                        onClick = { viewModel.setSourceMode(mode) },
                        testTag = "logcat_source_${mode.name.lowercase()}"
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(StudioBorder)
                )
                FilterChipBox(
                    label = "SEMUA",
                    selected = uiState.selectedLevel == null,
                    accent = TallyAmber,
                    onClick = { viewModel.setLevelFilter(null) },
                    testTag = "logcat_level_all"
                )
                FilterChipBox(
                    label = "ERR",
                    selected = uiState.selectedLevel == LogLevel.ERROR,
                    accent = SignalFail,
                    onClick = { viewModel.setLevelFilter(LogLevel.ERROR) },
                    testTag = "logcat_level_error"
                )
                FilterChipBox(
                    label = "WARN+",
                    selected = uiState.selectedLevel == LogLevel.WARN,
                    accent = SignalWarn,
                    onClick = { viewModel.setLevelFilter(LogLevel.WARN) },
                    testTag = "logcat_level_warn"
                )
                FilterChipBox(
                    label = "INFO+",
                    selected = uiState.selectedLevel == LogLevel.INFO,
                    accent = SignalPass,
                    onClick = { viewModel.setLevelFilter(LogLevel.INFO) },
                    testTag = "logcat_level_info"
                )
            }

            // Search bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = {
                    Text(
                        "Cari tag atau pesan (mis: Upscale, OOM, Vulkan)...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus pencarian",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TallyAmber,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioSurface,
                    unfocusedContainerColor = StudioSurface
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("logcat_search_input")
            )

            // Log stream container
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = MaterialTheme.shapes.medium,
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                if (uiState.filteredEntries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = InkMuted,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (uiState.sourceMode == LogSourceMode.SYSTEM_LOGCAT) {
                                "Belum ada baris logcat PID"
                            } else {
                                "Belum ada log yang cocok"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.sourceMode == LogSourceMode.SYSTEM_LOGCAT) {
                                "Ketuk tombol Muat Ulang untuk membaca log sistem milik aplikasi ini."
                            } else {
                                "Jalankan Upscale / QC / Render, lalu semua jejak memori & error akan tampil di sini."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.sourceMode == LogSourceMode.SYSTEM_LOGCAT) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(onClick = { viewModel.refreshSystemLogcat() }) {
                                Text("Muat Ulang Logcat", color = TallyAmber)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = uiState.filteredEntries,
                            key = { it.id }
                        ) { entry ->
                            LogRow(
                                entry = entry,
                                onClick = { copyText("Baris Log", entry.formatLine()) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipBox(
    label: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else StudioSurfaceVariant,
        border = BorderStroke(1.dp, if (selected) accent else StudioBorder)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LogRow(
    entry: AppLogEntry,
    onClick: () -> Unit
) {
    val levelColor = when (entry.level) {
        LogLevel.ERROR -> SignalFail
        LogLevel.WARN -> SignalWarn
        LogLevel.INFO -> SignalPass
        LogLevel.DEBUG -> SteelBlue
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(StudioBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(levelColor.copy(alpha = 0.18f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = entry.level.code,
                    color = levelColor,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = entry.timestamp,
                color = InkMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
            Text(
                text = entry.tag,
                color = TallyAmber,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = entry.message,
            color = if (entry.level == LogLevel.ERROR) SignalFail else MaterialTheme.colorScheme.onSurface,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
    }
}
