package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiProvider
import com.example.ui.theme.MonoSpecStyle
import com.example.ui.theme.SignalFail
import com.example.ui.theme.SignalPass
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TallyAmber

@Composable
internal fun AiApiKeyConfigCard(
    provider: AiProvider,
    isSaved: Boolean,
    draftKey: String,
    showKey: Boolean,
    statusMessage: String?,
    isErrorMessage: Boolean,
    onDraftChange: (String) -> Unit,
    onToggleShowKey: () -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = StudioSurfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSaved) SignalPass.copy(alpha = 0.45f) else TallyAmber.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_api_key_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = if (isSaved) SignalPass else TallyAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.ai_api_key_title, provider.shortLabel),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (isSaved) {
                        stringResource(R.string.ai_api_key_saved)
                    } else {
                        stringResource(R.string.ai_api_key_missing)
                    },
                    style = MonoSpecStyle,
                    color = if (isSaved) SignalPass else TallyAmber,
                    modifier = Modifier.testTag("ai_api_key_status")
                )
            }

            OutlinedTextField(
                value = draftKey,
                onValueChange = onDraftChange,
                label = {
                    Text(
                        if (isSaved) {
                            stringResource(R.string.ai_api_key_replace_label)
                        } else {
                            stringResource(R.string.ai_api_key_input_label)
                        }
                    )
                },
                placeholder = { Text(provider.keyHint) },
                singleLine = true,
                visualTransformation = if (showKey) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false
                ),
                trailingIcon = {
                    IconButton(
                        onClick = onToggleShowKey,
                        modifier = Modifier.testTag("ai_api_key_toggle_visibility")
                    ) {
                        Icon(
                            imageVector = if (showKey) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = stringResource(
                                if (showKey) R.string.ai_api_key_hide else R.string.ai_api_key_show
                            ),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TallyAmber,
                    unfocusedBorderColor = StudioBorder,
                    cursorColor = TallyAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_api_key_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSave,
                    enabled = draftKey.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ai_api_key_save_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TallyAmber,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = stringResource(R.string.ai_api_key_save),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isSaved) {
                    OutlinedButton(
                        onClick = onClear,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("ai_api_key_clear_button"),
                        border = BorderStroke(1.dp, SignalFail.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = SignalFail,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = SignalFail
                        )
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isErrorMessage) SignalFail else SignalPass,
                    modifier = Modifier.testTag("ai_api_key_feedback")
                )
            }

            Text(
                text = stringResource(R.string.ai_api_key_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
