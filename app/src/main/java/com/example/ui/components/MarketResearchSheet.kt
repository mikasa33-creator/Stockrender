package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.market.AppliedMetadataPack
import com.example.market.MarketCompetitionLevel
import com.example.market.MarketFilter
import com.example.market.MarketFormat
import com.example.market.MarketNicheCardState
import com.example.market.MarketResearchEngine
import com.example.market.MarketTab
import com.example.market.MarketWindowStatus
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.OnTallyAmber
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalPassContainer
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.SignalWarnContainer
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberBright
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.MarketResearchUiState
import com.example.ui.viewmodel.MarketResearchViewModel

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun MarketResearchSheet(
    uiState: MarketResearchUiState,
    isPro: Boolean,
    viewModel: MarketResearchViewModel,
    onRequirePro: (String) -> Unit,
    onSendPromptToStudioAi: (String) -> Unit,
    onApplyMetadataForQc: (AppliedMetadataPack) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val filtered = remember(uiState.allCards, uiState.activeFilter, uiState.searchQuery) {
        viewModel.filteredCards(uiState)
    }
    val uploadNowCount = remember(uiState.allCards) {
        uiState.allCards.count { it.windowStatus == MarketWindowStatus.UPLOAD_NOW }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler(onBack = {
            if (uiState.selectedNiche != null) viewModel.dismissNiche() else onDismiss()
        })

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StudioBackground)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                // Header
                Surface(
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.market_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.market_tagline),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("market_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // Segmented Tabs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MarketTab.entries.forEach { tab ->
                                val selected = uiState.activeTab == tab
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) TallyAmberContainer else StudioSurfaceVariant,
                                    border = BorderStroke(1.dp, if (selected) TallyAmber else StudioBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.selectTab(tab) }
                                        .testTag("market_tab_${tab.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) TallyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.activeTab == MarketTab.RADAR) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // H-60 Window Hero Banner
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.large)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(TallyAmberContainer, StudioSurfaceVariant)
                                        )
                                    )
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = TallyAmberBright,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Target Upload H-60: ${MarketResearchEngine.targetUploadWindowLabel(uiState.currentMonth)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Bulan ini (${MarketResearchEngine.monthName(uiState.currentMonth)}) adalah waktu ideal upload untuk musim 1–2 bulan ke depan. $uploadNowCount niche prioritas aktif!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Search & Filters
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = viewModel::updateSearchQuery,
                                    placeholder = { Text("Cari niche, event, atau keyword...") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = TallyAmber,
                                        unfocusedBorderColor = StudioBorder,
                                        focusedContainerColor = StudioSurface,
                                        unfocusedContainerColor = StudioSurface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("market_search_input")
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MarketFilter.entries.forEach { filter ->
                                        FilterChip(
                                            selected = uiState.activeFilter == filter,
                                            onClick = { viewModel.selectFilter(filter) },
                                            label = { Text(filter.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = TallyAmberContainer,
                                                selectedLabelColor = TallyAmber
                                            ),
                                            modifier = Modifier.testTag("market_filter_${filter.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }

                        items(filtered, key = { it.niche.id }) { card ->
                            val locked = card.niche.isPro && !isPro
                            MarketNicheCard(
                                card = card,
                                locked = locked,
                                onClick = {
                                    if (locked) {
                                        onRequirePro("Buka semua ${MarketResearchEngine.CURATED_NICHES.size} niche musiman & evergreen dengan StockRender Pro.")
                                    } else {
                                        viewModel.openNiche(card)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    MarketBriefBuilderTab(
                        uiState = uiState,
                        isPro = isPro,
                        viewModel = viewModel,
                        onRequirePro = onRequirePro,
                        onCopy = { label, text ->
                            copyTextToClipboard(context, label, text)
                            onShowMessage("$label disalin ke clipboard.")
                        },
                        onSendPromptToStudioAi = { prompt ->
                            onDismiss()
                            onSendPromptToStudioAi(prompt)
                        },
                        onApplyMetadataForQc = { pack ->
                            viewModel.applyMetadataPackForQc(pack)
                            onApplyMetadataForQc(pack)
                            onShowMessage("Metadata \"${pack.label}\" siap dipakai di ekspor CSV QC.")
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Niche Detail Dialog
        val selected = uiState.selectedNiche
        if (selected != null) {
            NicheDetailDialog(
                card = selected,
                onCopy = { label, text ->
                    copyTextToClipboard(context, label, text)
                    onShowMessage("$label disalin ke clipboard.")
                },
                onSendPromptToStudioAi = { prompt ->
                    viewModel.dismissNiche()
                    onDismiss()
                    onSendPromptToStudioAi(prompt)
                },
                onApplyMetadataForQc = {
                    val pack = viewModel.buildPackFromNiche(selected.niche)
                    viewModel.applyMetadataPackForQc(pack)
                    onApplyMetadataForQc(pack)
                    onShowMessage("Metadata \"${selected.niche.title}\" siap dipakai di ekspor CSV QC.")
                },
                onDismiss = viewModel::dismissNiche
            )
        }
    }
}

@Composable
private fun MarketNicheCard(
    card: MarketNicheCardState,
    locked: Boolean,
    onClick: () -> Unit
) {
    val niche = card.niche
    val (winBg, winFg) = when (card.windowStatus) {
        MarketWindowStatus.UPLOAD_NOW -> SignalPassContainer to SignalPass
        MarketWindowStatus.NEXT_MONTH -> SignalWarnContainer to SignalWarn
        MarketWindowStatus.EVERGREEN -> TallyAmberContainer to TallyAmber
        MarketWindowStatus.UPCOMING -> StudioSurfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val compColor = when (niche.competition) {
        MarketCompetitionLevel.LOW -> SignalPass
        MarketCompetitionLevel.MEDIUM -> SignalWarn
        MarketCompetitionLevel.HIGH -> SignalFail
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = StudioSurface,
        border = BorderStroke(1.dp, if (card.windowStatus == MarketWindowStatus.UPLOAD_NOW) SignalPass.copy(alpha = 0.45f) else StudioBorder.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("market_niche_${niche.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = winBg,
                    border = BorderStroke(1.dp, winFg.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = card.windowLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = winFg,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (locked) {
                    SpecPill("PRO", accent = true)
                } else {
                    SpecPill(niche.format.label, accent = niche.format == MarketFormat.VIDEO_LOOP)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = niche.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (locked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Fitur Pro",
                        tint = TallyAmber,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = niche.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TrendingUp,
                    contentDescription = null,
                    tint = TallyAmber,
                    modifier = Modifier.size(16.dp)
                )
                LinearProgressIndicator(
                    progress = { niche.demandScore / 100f },
                    color = TallyAmber,
                    trackColor = StudioSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Text(
                    text = "Minat ${niche.demandScore}%",
                    style = MonoSpecStyle,
                    color = TallyAmber
                )
                Text(
                    text = "• Saingan ${niche.competition.label}",
                    style = MonoSpecStyle,
                    color = compColor
                )
            }
        }
    }
}

@Composable
private fun NicheDetailDialog(
    card: MarketNicheCardState,
    onCopy: (String, String) -> Unit,
    onSendPromptToStudioAi: (String) -> Unit,
    onApplyMetadataForQc: () -> Unit,
    onDismiss: () -> Unit
) {
    val niche = card.niche
    val keywordsJoined = niche.keywords.joinToString(", ")
    val readyPrompt = "${niche.basePromptSubject}, ${niche.format.promptTag}, soft natural lighting, generous copy space, zero text, no logos"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = niche.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${card.windowLabel} • ${niche.format.label} • Saingan ${niche.competition.label}",
                            style = MonoSpecStyle,
                            color = TallyAmber
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Text(
                    text = "Pembeli & Kegunaan: ${niche.buyerUseCase}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = SignalPassContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, SignalPass.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "3 Sudut Anti-Similar Content",
                            style = MaterialTheme.typography.labelLarge,
                            color = SignalPass,
                            fontWeight = FontWeight.Bold
                        )
                        niche.antiSimilarAngles.forEachIndexed { idx, angle ->
                            Text(
                                text = "${idx + 1}. $angle",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = SignalWarnContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, SignalWarn.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = SignalWarn,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Waspada Reject",
                                style = MaterialTheme.typography.labelLarge,
                                color = SignalWarn,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        niche.rejectRisks.forEach { risk ->
                            Text(
                                text = "• $risk",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Prompt Siap Pakai",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = StudioSurfaceVariant,
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Text(
                            text = readyPrompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCopy("Prompt AI", readyPrompt) },
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin Prompt", maxLines = 1)
                        }
                        Button(
                            onClick = { onSendPromptToStudioAi(readyPrompt) },
                            colors = ButtonDefaults.buttonColors(containerColor = TallyAmber, contentColor = OnTallyAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ke Studio AI", maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Starter Keywords (${niche.keywords.size} kata)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = keywordsJoined,
                        style = MonoSpecStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCopy("Keyword SEO", keywordsJoined) },
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin Keyword", maxLines = 1)
                        }
                        Button(
                            onClick = onApplyMetadataForQc,
                            colors = ButtonDefaults.buttonColors(containerColor = SignalPass, contentColor = OnTallyAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("niche_apply_qc_csv")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pakai di CSV QC", maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
