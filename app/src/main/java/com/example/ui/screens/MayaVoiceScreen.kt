package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SentimentDissatisfied
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.SentimentVeryDissatisfied
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MayaEmotion
import com.example.data.model.MayaUiState
import com.example.data.model.VoiceState
import com.example.ui.components.AudioWaveform
import com.example.ui.components.ConfirmationPill
import com.example.ui.components.MayaAvatar
import com.example.ui.components.VoiceControlsRow
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonIndigo
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonRose
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * 100% Voice-Only AI Companion screen.
 * Intentionally contains NO chat UI, NO text input, NO text messages, and NO transcript display.
 */
@Composable
fun MayaVoiceScreen(
    uiState: MayaUiState,
    onMicClick: () -> Unit,
    onMuteClick: () -> Unit,
    onStopClick: () -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMicPermission: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(NavyVoid, NavyDeep, Color(0xFF0D1030), NavyVoid)
                )
            )
    ) {
        // Subtle neon cosmic background glow pools (very lightweight for Vivo Y83)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(NeonViolet.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.2f, size.height * 0.22f),
                    radius = size.minDimension * 0.72f
                ),
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 0.2f, size.height * 0.22f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(NeonCyan.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.65f),
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.85f, size.height * 0.65f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Brand logo + status pill + settings button
            MayaTopBar(
                isOnline = uiState.isOnline,
                cameraActive = uiState.settings.cameraEmotionEnabled,
                onOpenSettings = onOpenSettings
            )

            // Compact mood + language indicator strip (status icons & single labels only)
            StatusBadgeStrip(
                emotion = uiState.activeEmotion,
                languageCode = uiState.activeLanguageCode,
                memoryEnabled = uiState.settings.memoryEnabled,
                usingElevenLabs = uiState.usingElevenLabs
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val containerMaxWidth = maxWidth
                val containerMaxHeight = maxHeight
                val isWide = containerMaxWidth >= 600.dp

                if (isWide) {
                    // Expanded / Landscape canonical split layout
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            MayaAvatar(
                                expression = uiState.activeExpression,
                                voiceState = uiState.voiceState,
                                audioLevel = uiState.audioLevel,
                                lipSyncPulse = uiState.lipSyncPulse,
                                lipSyncEnabled = uiState.settings.lipSyncEnabled,
                                cameraActive = uiState.settings.cameraEmotionEnabled,
                                modifier = Modifier.size(minOf(containerMaxWidth * 0.45f, containerMaxHeight * 0.88f))
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 420.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            VoiceStatePill(voiceState = uiState.voiceState, errorRes = uiState.errorMessageRes)
                            Spacer(modifier = Modifier.height(16.dp))
                            AudioWaveform(
                                voiceState = uiState.voiceState,
                                audioLevel = uiState.audioLevel,
                                lipSyncPulse = uiState.lipSyncPulse
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            ConfirmationPill(
                                pendingAction = uiState.pendingAction,
                                onConfirm = onConfirmAction,
                                onCancel = onCancelAction
                            )
                            if (uiState.errorMessageRes == R.string.error_mic_permission) {
                                Spacer(modifier = Modifier.height(12.dp))
                                MicGrantButton(onClick = onRequestMicPermission)
                            }
                            Spacer(modifier = Modifier.height(20.dp))
                            VoiceControlsRow(
                                voiceState = uiState.voiceState,
                                isLiveModeActive = uiState.isLiveModeActive,
                                isMuted = uiState.isMuted,
                                onMicClick = onMicClick,
                                onMuteClick = onMuteClick,
                                onStopClick = onStopClick
                            )
                        }
                    }
                } else {
                    // Portrait / Compact hero centerpiece layout
                    val avatarSize = minOf(maxWidth * 0.90f, maxHeight * 0.56f)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 520.dp)
                            .align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))

                        MayaAvatar(
                            expression = uiState.activeExpression,
                            voiceState = uiState.voiceState,
                            audioLevel = uiState.audioLevel,
                            lipSyncPulse = uiState.lipSyncPulse,
                            lipSyncEnabled = uiState.settings.lipSyncEnabled,
                            cameraActive = uiState.settings.cameraEmotionEnabled,
                            modifier = Modifier.size(avatarSize)
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnimatedVisibility(
                                visible = uiState.transientNoticeRes != null,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                uiState.transientNoticeRes?.let { resId ->
                                    Surface(
                                        modifier = Modifier.padding(bottom = 8.dp),
                                        shape = CircleShape,
                                        color = NeonCyan.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, GlassBorderCyan)
                                    ) {
                                        Text(
                                            text = stringResource(resId),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NeonCyan,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            VoiceStatePill(
                                voiceState = uiState.voiceState,
                                errorRes = uiState.errorMessageRes
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            AudioWaveform(
                                voiceState = uiState.voiceState,
                                audioLevel = uiState.audioLevel,
                                lipSyncPulse = uiState.lipSyncPulse
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            ConfirmationPill(
                                pendingAction = uiState.pendingAction,
                                onConfirm = onConfirmAction,
                                onCancel = onCancelAction
                            )

                            if (uiState.errorMessageRes == R.string.error_mic_permission) {
                                Spacer(modifier = Modifier.height(8.dp))
                                MicGrantButton(onClick = onRequestMicPermission)
                            } else if (uiState.errorMessageRes == R.string.error_app_check) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = onOpenSettings,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonAmber,
                                        contentColor = NavyVoid
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("open_setup_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.error_open_setup),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            VoiceControlsRow(
                                voiceState = uiState.voiceState,
                                isLiveModeActive = uiState.isLiveModeActive,
                                isMuted = uiState.isMuted,
                                onMicClick = onMicClick,
                                onMuteClick = onMuteClick,
                                onStopClick = onStopClick
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = stringResource(R.string.developer_credit),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MayaTopBar(
    isOnline: Boolean,
    cameraActive: Boolean,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        brush = Brush.linearGradient(listOf(NeonCyan, NeonViolet)),
                        shape = RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = NavyVoid,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = stringResource(R.string.brand_maya),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1
                )
                Text(
                    text = stringResource(R.string.brand_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Connection status pill
            Surface(
                shape = CircleShape,
                color = GlassPanel,
                border = BorderStroke(1.dp, if (isOnline) NeonEmerald.copy(alpha = 0.45f) else NeonRose.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isOnline) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(NeonEmerald, CircleShape)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = NeonRose,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = stringResource(if (isOnline) R.string.status_online else R.string.status_offline),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOnline) NeonEmerald else NeonRose,
                        maxLines = 1
                    )
                }
            }

            if (cameraActive) {
                Surface(
                    shape = CircleShape,
                    color = NeonCyan.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                ) {
                    Box(modifier = Modifier.padding(6.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = stringResource(R.string.status_camera_active),
                            tint = NeonCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.action_settings),
                    tint = TextPrimary
                )
            }
        }
    }
}

@Composable
private fun StatusBadgeStrip(
    emotion: MayaEmotion,
    languageCode: String,
    memoryEnabled: Boolean,
    usingElevenLabs: Boolean
) {
    val emotionIcon = when (emotion) {
        MayaEmotion.HAPPINESS -> Icons.Filled.SentimentSatisfiedAlt
        MayaEmotion.EXCITEMENT -> Icons.Filled.AutoAwesome
        MayaEmotion.SADNESS, MayaEmotion.LONELINESS -> Icons.Filled.SentimentDissatisfied
        MayaEmotion.ANGER, MayaEmotion.STRESS -> Icons.Filled.Spa
        MayaEmotion.FEAR -> Icons.Filled.Favorite
        MayaEmotion.CONFUSION -> Icons.Filled.Psychology
        MayaEmotion.NEUTRAL -> Icons.Filled.Mood
    }
    val emotionColor = when (emotion) {
        MayaEmotion.HAPPINESS -> NeonCyan
        MayaEmotion.EXCITEMENT -> NeonPink
        MayaEmotion.SADNESS, MayaEmotion.LONELINESS -> NeonIndigo
        MayaEmotion.ANGER -> NeonRose
        MayaEmotion.STRESS -> NeonEmerald
        MayaEmotion.FEAR -> NeonAmber
        MayaEmotion.CONFUSION -> NeonViolet
        MayaEmotion.NEUTRAL -> TextSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = GlassPanel,
            border = BorderStroke(1.dp, emotionColor.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = emotionIcon,
                    contentDescription = null,
                    tint = emotionColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(emotion.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = emotionColor
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = GlassPanel,
            border = BorderStroke(1.dp, GlassBorder)
        ) {
            Text(
                text = languageCode.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Surface(
            shape = CircleShape,
            color = GlassPanel,
            border = BorderStroke(1.dp, if (usingElevenLabs) NeonPink.copy(alpha = 0.45f) else GlassBorderCyan)
        ) {
            Text(
                text = if (usingElevenLabs) "HD" else stringResource(R.string.status_voice_only_badge),
                style = MaterialTheme.typography.labelSmall,
                color = if (usingElevenLabs) NeonPink else NeonCyan,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        if (!memoryEnabled) {
            Surface(
                shape = CircleShape,
                color = GlassPanel,
                border = BorderStroke(1.dp, MutedSlate)
            ) {
                Text(
                    text = stringResource(R.string.status_memory_paused),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceStatePill(
    voiceState: VoiceState,
    errorRes: Int?
) {
    val label = when {
        voiceState == VoiceState.ERROR && errorRes != null -> stringResource(errorRes)
        voiceState == VoiceState.LISTENING -> stringResource(R.string.status_listening)
        voiceState == VoiceState.PROCESSING -> stringResource(R.string.status_processing)
        voiceState == VoiceState.SPEAKING -> stringResource(R.string.status_speaking)
        voiceState == VoiceState.MUTED -> stringResource(R.string.status_muted)
        voiceState == VoiceState.AWAITING_CONFIRMATION -> stringResource(R.string.status_confirm)
        else -> stringResource(R.string.status_ready)
    }

    val accent = when (voiceState) {
        VoiceState.LISTENING -> NeonCyan
        VoiceState.PROCESSING -> NeonViolet
        VoiceState.SPEAKING -> NeonPink
        VoiceState.AWAITING_CONFIRMATION -> NeonAmber
        VoiceState.ERROR -> NeonRose
        VoiceState.MUTED -> TextMuted
        VoiceState.IDLE -> TextSecondary
    }

    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.testTag("voice_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (voiceState == VoiceState.ERROR) {
                Icon(
                    imageVector = Icons.Filled.SentimentVeryDissatisfied,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accent, CircleShape)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
        }
    }
}

@Composable
private fun MicGrantButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = NeonCyan,
            contentColor = NavyVoid
        ),
        shape = CircleShape,
        modifier = Modifier.testTag("grant_mic_button")
    ) {
        Text(
            text = stringResource(R.string.error_mic_grant),
            style = MaterialTheme.typography.labelLarge
        )
    }
}
