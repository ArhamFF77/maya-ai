package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VoiceChat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ai.getAppCheckDebugToken
import com.example.data.model.LanguageMode
import com.example.data.model.MayaUiState
import com.example.data.model.VoiceStyle
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonRose
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MayaSettingsSheet(
    uiState: MayaUiState,
    onDismiss: () -> Unit,
    onVoiceStyleChange: (VoiceStyle) -> Unit,
    onVoiceSpeedChange: (Float) -> Unit,
    onVoicePitchChange: (Float) -> Unit,
    onLanguageModeChange: (LanguageMode) -> Unit,
    onLiveAutoResumeChange: (Boolean) -> Unit,
    onLipSyncChange: (Boolean) -> Unit,
    onMemoryEnabledChange: (Boolean) -> Unit,
    onClearMemory: () -> Unit,
    onToggleCameraEmotion: (Boolean) -> Unit,
    onSaveElevenLabsConfig: (apiKey: String, voiceId: String) -> Unit,
    onClearElevenLabsKey: () -> Unit,
    onTestVoice: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var voiceIdDraft by remember(uiState.settings.elevenLabsVoiceId) {
        mutableStateOf(uiState.settings.elevenLabsVoiceId)
    }
    var revealKey by remember { mutableStateOf(false) }
    val debugAppCheckToken = remember(context) { getAppCheckDebugToken(context) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NavySurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close), color = NeonCyan)
                }
            }

            // Voice Engine section
            SettingsSectionCard(
                title = stringResource(R.string.settings_section_voice),
                icon = Icons.Filled.RecordVoiceOver
            ) {
                Text(
                    text = stringResource(R.string.settings_voice_style),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceStyle.entries.forEach { style ->
                        FilterChip(
                            selected = uiState.settings.voiceStyle == style,
                            onClick = { onVoiceStyleChange(style) },
                            label = { Text(stringResource(style.labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonViolet.copy(alpha = 0.28f),
                                selectedLabelColor = TextPrimary
                            ),
                            modifier = Modifier.testTag("style_${style.wireName}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.settings_voice_speed), style = MaterialTheme.typography.bodyMedium)
                    Text("${String.format("%.2f", uiState.settings.voiceSpeed)}x", color = NeonCyan)
                }
                Slider(
                    value = uiState.settings.voiceSpeed,
                    onValueChange = onVoiceSpeedChange,
                    valueRange = 0.70f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.settings_voice_pitch), style = MaterialTheme.typography.bodyMedium)
                    Text("${String.format("%.2f", uiState.settings.voicePitch)}x", color = NeonPink)
                }
                Slider(
                    value = uiState.settings.voicePitch,
                    onValueChange = onVoicePitchChange,
                    valueRange = 0.85f..1.45f,
                    colors = SliderDefaults.colors(thumbColor = NeonPink, activeTrackColor = NeonPink)
                )

                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanguageMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.settings.languageMode == mode,
                            onClick = { onLanguageModeChange(mode) },
                            label = { Text(stringResource(mode.labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                selectedLabelColor = NeonCyan
                            ),
                            modifier = Modifier.testTag("lang_${mode.wireName}")
                        )
                    }
                }

                ToggleRow(
                    title = stringResource(R.string.settings_live_auto),
                    subtitle = stringResource(R.string.settings_live_auto_desc),
                    checked = uiState.settings.liveAutoResume,
                    onCheckedChange = onLiveAutoResumeChange
                )
                ToggleRow(
                    title = stringResource(R.string.settings_lip_sync),
                    subtitle = stringResource(R.string.settings_lip_sync_desc),
                    checked = uiState.settings.lipSyncEnabled,
                    onCheckedChange = onLipSyncChange
                )
            }

            // Optional ElevenLabs TTS API config (not chat!)
            SettingsSectionCard(
                title = stringResource(R.string.settings_section_tts),
                icon = Icons.Filled.Key
            ) {
                Text(
                    text = stringResource(
                        if (uiState.settings.hasElevenLabsKey) R.string.settings_tts_status_eleven
                        else R.string.settings_tts_status_android
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.settings.hasElevenLabsKey) NeonPink else NeonCyan
                )
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text(stringResource(R.string.settings_eleven_key_label)) },
                    placeholder = { Text(stringResource(R.string.settings_eleven_key_hint)) },
                    singleLine = true,
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealKey = !revealKey }) {
                            Icon(
                                imageVector = if (revealKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = voiceIdDraft,
                    onValueChange = { voiceIdDraft = it },
                    label = { Text(stringResource(R.string.settings_eleven_voice_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onSaveElevenLabsConfig(apiKeyDraft, voiceIdDraft)
                            apiKeyDraft = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = NavyVoid),
                        modifier = Modifier.weight(1f).testTag("save_eleven_key_button")
                    ) {
                        Text(stringResource(R.string.settings_save_key))
                    }
                    if (uiState.settings.hasElevenLabsKey) {
                        OutlinedButton(
                            onClick = onClearElevenLabsKey,
                            border = BorderStroke(1.dp, NeonRose.copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.settings_clear_key), color = NeonRose)
                        }
                    }
                }
                OutlinedButton(
                    onClick = onTestVoice,
                    border = BorderStroke(1.dp, NeonPink.copy(alpha = 0.75f)),
                    modifier = Modifier.fillMaxWidth().testTag("test_voice_button")
                ) {
                    Text(stringResource(R.string.settings_test_voice), color = NeonPink)
                }
            }

            // Privacy & Memory section (count only, never shows stored text!)
            SettingsSectionCard(
                title = stringResource(R.string.settings_section_privacy),
                icon = Icons.Filled.Shield
            ) {
                ToggleRow(
                    title = stringResource(R.string.settings_memory_enabled),
                    subtitle = stringResource(R.string.settings_memory_desc),
                    checked = uiState.settings.memoryEnabled,
                    onCheckedChange = onMemoryEnabledChange
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_memory_count, uiState.memoryCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        border = BorderStroke(1.dp, NeonRose.copy(alpha = 0.75f)),
                        modifier = Modifier.testTag("clear_memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = NeonRose,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.settings_clear_memory), color = NeonRose)
                    }
                }
                HorizontalDivider(color = GlassBorder)
                ToggleRow(
                    title = stringResource(R.string.settings_camera_emotion),
                    subtitle = stringResource(R.string.settings_camera_emotion_desc),
                    checked = uiState.settings.cameraEmotionEnabled,
                    onCheckedChange = onToggleCameraEmotion
                )
            }

            if (BuildConfig.DEBUG && !debugAppCheckToken.isNullOrBlank()) {
                val copiedMessage = stringResource(R.string.settings_token_copied)
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_debug),
                    icon = Icons.Filled.BugReport
                ) {
                    Text(
                        text = stringResource(R.string.settings_debug_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("AppCheckDebugToken", debugAppCheckToken)
                            )
                            Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                        },
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth().testTag("copy_appcheck_token_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(R.string.settings_copy_token), color = NeonCyan)
                    }
                }
            }

            // Compact visual legend of spoken voice commands
            SettingsSectionCard(
                title = stringResource(R.string.settings_section_commands),
                icon = Icons.Filled.VoiceChat
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommandBadge(Icons.Filled.SmartDisplay, stringResource(R.string.cmd_youtube))
                    CommandBadge(Icons.Filled.Schedule, stringResource(R.string.cmd_time))
                    CommandBadge(Icons.Filled.Search, stringResource(R.string.cmd_search))
                    CommandBadge(Icons.Filled.Memory, stringResource(R.string.cmd_remember))
                    CommandBadge(Icons.Filled.RecordVoiceOver, stringResource(R.string.cmd_voice))
                    CommandBadge(Icons.Filled.StopCircle, stringResource(R.string.cmd_stop))
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.privacy_notice_short),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                Text(
                    text = stringResource(R.string.developer_credit),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan
                )
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = NavySurfaceHigh,
            title = { Text(stringResource(R.string.dialog_clear_title), color = TextPrimary) },
            text = { Text(stringResource(R.string.dialog_clear_body), color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearMemory()
                    }
                ) {
                    Text(stringResource(R.string.action_confirm_yes), color = NeonRose)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_confirm_no), color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = NavySurfaceHigh.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NavyVoid,
                checkedTrackColor = NeonCyan
            )
        )
    }
}

@Composable
private fun CommandBadge(icon: ImageVector, label: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NavySurface,
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(14.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
