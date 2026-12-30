package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.market.AppliedMetadataPack
import com.example.market.MarketBuyerPersona
import com.example.market.MarketFormat
import com.example.market.MarketMoodStyle
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.OnTallyAmber
import com.example.ui.theme.SignalPass
import com.example.ui.theme.SignalWarn
import com.example.ui.theme.SignalWarnContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.MarketResearchUiState
import com.example.ui.viewmodel.MarketResearchViewModel

@Composable
internal fun MarketBriefBuilderTab(
    uiState: MarketResearchUiState,
    isPro: Boolean,
    viewModel: MarketResearchViewModel,
    onRequirePro: (String) -> Unit,
    onCopy: (String, String) -> Unit,
    onSendPromptToStudioAi: (String) -> Unit,
    onApplyMetadataForQc: (AppliedMetadataPack) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionCard(
                title = "Generator Brief Anti-Similar & SEO",
                icon = Icons.Rounded.Insights,
                trailing = {
                    SpecPill(
                        text = if (isPro) "PRO" else if (uiState.freeBriefUsed) "HABIS" else "1× GRATIS",
                        accent = isPro || !uiState.freeBriefUsed
                    )
                }
            ) {
                Text(
                    text = "Ketik topik dalam bahasa Inggris/Indonesia. Mesin offline akan menyaring kata terlarang Adobe Stock, membuat 3 sudut prompt anti-similar, 3 judul SEO, & hingga 40 keyword siap upload.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = uiState.briefTopic,
                    onValueChange = viewModel::updateBriefTopic,
                    label = { Text("Topik / Subjek Utama") },
                    placeholder = { Text("contoh: ramadan lantern minimal cream") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TallyAmber,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = StudioSurfaceVariant,
                        unfocusedContainerColor = StudioSurfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("brief_topic_input")
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Format Aset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarketFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = uiState.briefFormat == fmt,
                            onClick = { viewModel.setBriefFormat(fmt) },
                            label = { Text(fmt.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TallyAmberContainer,
                                selectedLabelColor = TallyAmber
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Target Pembeli", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarketBuyerPersona.entries.forEach { buyer ->
                        FilterChip(
                            selected = uiState.briefBuyer == buyer,
                            onClick = { viewModel.setBriefBuyer(buyer) },
                            label = { Text(buyer.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TallyAmberContainer,
                                selectedLabelColor = TallyAmber
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Mood & Pencahayaan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarketMoodStyle.entries.forEach { mood ->
                        FilterChip(
                            selected = uiState.briefMood == mood,
                            onClick = { viewModel.setBriefMood(mood) },
                            label = { Text(mood.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TallyAmberContainer,
                                selectedLabelColor = TallyAmber
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.generateBrief(isPro, onRequirePro) },
                    colors = ButtonDefaults.buttonColors(containerColor = TallyAmber, contentColor = OnTallyAmber),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("brief_generate_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buat Brief Anti-Similar & SEO", fontWeight = FontWeight.Bold)
                }
            }
        }

        val brief = uiState.generatedBrief
        if (brief != null) {
            item {
                StudioSectionCard(
                    title = "Hasil Brief Siap Pakai",
                    icon = Icons.Rounded.Description,
                    trailing = {
                        SpecPill("Skor ${brief.readinessScore}/100", accent = brief.readinessScore >= 80)
                    }
                ) {
                    if (brief.bannedWordsRemoved.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = SignalWarnContainer,
                            border = BorderStroke(1.dp, SignalWarn.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = SignalWarn, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Kata terlarang/merek otomatis dibuang: ${brief.bannedWordsRemoved.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SignalWarn
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Text(
                        text = "3 Judul Adobe Stock (ketuk untuk salin)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        brief.titles.forEachIndexed { idx, title ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = StudioSurfaceVariant,
                                border = BorderStroke(1.dp, StudioBorder),
                                onClick = { onCopy("Judul #${idx + 1}", title) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Salin judul",
                                        tint = TallyAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    val kwString = brief.keywords.joinToString(", ")
                    Text(
                        text = "Keyword SEO (${brief.keywords.size} kata unik • Kategori #${brief.categoryId})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = kwString,
                        style = MonoSpecStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCopy("Keyword SEO", kwString) },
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
                            onClick = { onApplyMetadataForQc(viewModel.buildPackFromBrief(brief)) },
                            colors = ButtonDefaults.buttonColors(containerColor = SignalPass, contentColor = OnTallyAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("brief_apply_qc_csv")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pakai di CSV QC", maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "3 Konsep Prompt Anti-Similar (Beda Sudut Kamera)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TallyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    brief.promptVariants.forEachIndexed { idx, variant ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = StudioSurface,
                            border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.75f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = variant.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = variant.angleSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SignalPass
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = StudioSurfaceVariant,
                                    border = BorderStroke(1.dp, StudioBorder)
                                ) {
                                    Text(
                                        text = variant.promptText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onCopy("Prompt #${idx + 1}", variant.promptText) },
                                        border = BorderStroke(1.dp, StudioBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Salin", maxLines = 1)
                                    }
                                    Button(
                                        onClick = { onSendPromptToStudioAi(variant.promptText) },
                                        colors = ButtonDefaults.buttonColors(containerColor = TallyAmber, contentColor = OnTallyAmber),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Studio AI", maxLines = 1, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
