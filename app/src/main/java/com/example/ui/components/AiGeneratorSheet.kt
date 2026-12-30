package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.ai.AiAnimationStyle
import com.example.data.ai.AiGeneratedPreset
import com.example.data.ai.AiProvider
import com.example.data.model.AdobeStockCategories
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalFailContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber
import com.example.ui.theme.TallyAmberContainer
import com.example.ui.viewmodel.AiGenerationState

private val AI_QUICK_PROMPTS = listOf(
    "Denyut neon futuristik untuk teknologi",
    "Gelombang sutra biru tenang",
    "Orbit lingkaran CSS minimalis emas",
    "Sinar cahaya matahari hangat sinematik",
    "Partikel geometri emas elegan",
    "Jalur data matriks zamrud modern"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiGeneratorSheet(
    aiState: AiGenerationState,
    selectedProvider: AiProvider,
    hasGeminiKey: Boolean,
    hasOpenAiKey: Boolean,
    aiKeyMessage: String?,
    aiKeyMessageIsError: Boolean,
    aspectRatio: Float,
    resolutionBadge: String,
    fpsBadge: String,
    onSelectProvider: (AiProvider) -> Unit,
    onSaveApiKey: (AiProvider, String) -> Boolean,
    onClearApiKey: (AiProvider) -> Unit,
    onGenerate: (prompt: String, style: AiAnimationStyle) -> Unit,
    onApplyToStudio: (AiGeneratedPreset) -> Unit,
    onSaveAsTemplate: (AiGeneratedPreset) -> Unit,
    onDismiss: () -> Unit,
    initialPrompt: String = ""
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var prompt by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var selectedStyle by remember { mutableStateOf(AiAnimationStyle.CANVAS_PARTICLES) }
    var apiKeyDraft by remember(selectedProvider) { mutableStateOf("") }
    var showApiKey by remember(selectedProvider) { mutableStateOf(false) }

    val hasKeyForSelected = when (selectedProvider) {
        AiProvider.FIREBASE_GEMINI -> true
        AiProvider.GEMINI_API -> hasGeminiKey
        AiProvider.OPENAI_CHATGPT -> hasOpenAiKey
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
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.ai_generator_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                SpecPill(selectedProvider.badgeLabel, accent = true)
            }

            Text(
                text = stringResource(R.string.ai_generator_intro),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.ai_provider_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiProvider.entries.forEach { provider ->
                    val selected = selectedProvider == provider
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectProvider(provider) },
                        label = { Text(provider.shortLabel) },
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
                        modifier = Modifier.testTag("ai_provider_${provider.id}")
                    )
                }
            }

            if (selectedProvider.supportsKeyInput) {
                AiApiKeyConfigCard(
                    provider = selectedProvider,
                    isSaved = hasKeyForSelected,
                    draftKey = apiKeyDraft,
                    showKey = showApiKey,
                    statusMessage = aiKeyMessage,
                    isErrorMessage = aiKeyMessageIsError,
                    onDraftChange = { apiKeyDraft = it },
                    onToggleShowKey = { showApiKey = !showApiKey },
                    onSave = {
                        if (onSaveApiKey(selectedProvider, apiKeyDraft)) {
                            apiKeyDraft = ""
                            showApiKey = false
                        }
                    },
                    onClear = {
                        apiKeyDraft = ""
                        showApiKey = false
                        onClearApiKey(selectedProvider)
                    }
                )
            }

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text(stringResource(R.string.ai_prompt_label)) },
                placeholder = { Text("Misal: Partikel emas abstrak lembut untuk latar presentasi...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_prompt_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TallyAmber,
                    unfocusedBorderColor = StudioBorder,
                    cursorColor = TallyAmber
                )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AI_QUICK_PROMPTS.forEach { idea ->
                    FilterChip(
                        selected = prompt == idea,
                        onClick = { prompt = idea },
                        label = { Text(idea, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = StudioSurfaceVariant,
                            selectedContainerColor = TallyAmberContainer,
                            selectedLabelColor = TallyAmber
                        )
                    )
                }
            }

            Text(
                text = stringResource(R.string.ai_technical_style),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiAnimationStyle.entries.forEach { style ->
                    val selected = selectedStyle == style
                    FilterChip(
                        selected = selected,
                        onClick = { selectedStyle = style },
                        label = { Text(style.label) },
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
                        )
                    )
                }
            }

            Button(
                onClick = { onGenerate(prompt, selectedStyle) },
                enabled = prompt.isNotBlank() &&
                    hasKeyForSelected &&
                    aiState !is AiGenerationState.Generating,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ai_generate_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TallyAmber,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                if (aiState is AiGenerationState.Generating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.ai_generating_with, selectedProvider.shortLabel),
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.ai_generate_with, selectedProvider.shortLabel),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            when (aiState) {
                is AiGenerationState.Error -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = SignalFailContainer,
                        border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_error_banner")
                    ) {
                        Text(
                            text = aiState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = SignalFail,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                is AiGenerationState.Success -> {
                    val result = aiState.preset
                    val category = remember(result.suggestedCategoryId) {
                        AdobeStockCategories.byId(result.suggestedCategoryId)
                    }
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = StudioSurfaceVariant,
                        border = BorderStroke(1.dp, TallyAmber.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_result_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = result.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TallyAmber,
                                    modifier = Modifier.weight(1f)
                                )
                                SpecPill("SIAP RENDER", accent = true)
                            }
                            Text(
                                text = result.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HtmlLiveMonitor(
                                htmlCode = result.htmlCode,
                                reloadToken = result.htmlCode.hashCode(),
                                aspectRatio = aspectRatio,
                                resolutionBadge = resolutionBadge,
                                fpsBadge = fpsBadge,
                                onReload = {}
                            )
                            Text(
                                text = "Kategori: ${category.nameId} • ${result.htmlCode.count { it == '\n' } + 1} baris kode",
                                style = MonoSpecStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onSaveAsTemplate(result) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_save_preset_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.ai_save_collection))
                                }
                                Button(
                                    onClick = { onApplyToStudio(result) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_apply_studio_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TallyAmber,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.ai_use_studio))
                                }
                            }
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}
