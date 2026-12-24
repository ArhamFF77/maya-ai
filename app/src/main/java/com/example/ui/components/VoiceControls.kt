package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PendingAction
import com.example.data.model.VoiceState
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonRose
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TextPrimary

@Composable
fun VoiceControlsRow(
    voiceState: VoiceState,
    isLiveModeActive: Boolean,
    isMuted: Boolean,
    onMicClick: () -> Unit,
    onMuteClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "mic_pulse")
    val ringScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_scale"
    )
    val ringAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_alpha"
    )

    val primaryBrush = when (voiceState) {
        VoiceState.LISTENING -> Brush.linearGradient(listOf(NeonCyan, NeonViolet))
        VoiceState.SPEAKING -> Brush.linearGradient(listOf(NeonPink, NeonViolet))
        VoiceState.PROCESSING -> Brush.linearGradient(listOf(NeonViolet, NeonCyan))
        VoiceState.ERROR -> Brush.linearGradient(listOf(NeonRose, NeonViolet))
        VoiceState.MUTED -> Brush.linearGradient(listOf(MutedSlate, MutedSlate))
        VoiceState.AWAITING_CONFIRMATION -> Brush.linearGradient(listOf(NeonAmber, NeonPink))
        VoiceState.IDLE -> Brush.linearGradient(listOf(NeonCyan, NeonViolet))
    }

    val micIcon = when {
        voiceState == VoiceState.SPEAKING -> Icons.Filled.TouchApp
        voiceState == VoiceState.LISTENING -> Icons.Filled.GraphicEq
        isMuted -> Icons.Filled.MicOff
        else -> Icons.Filled.Mic
    }

    val micContentDescription = when (voiceState) {
        VoiceState.SPEAKING -> stringResource(R.string.action_interrupt)
        VoiceState.MUTED -> stringResource(R.string.action_unmute)
        else -> stringResource(R.string.action_start_mic)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Mute toggle button (56.dp accessible target)
        Surface(
            modifier = Modifier
                .size(56.dp)
                .testTag("mute_button"),
            shape = CircleShape,
            color = if (isMuted) NeonAmber.copy(alpha = 0.22f) else GlassPanel,
            border = BorderStroke(1.dp, if (isMuted) NeonAmber else GlassBorder),
            onClick = onMuteClick
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isMuted) Icons.Filled.MicOff else Icons.Outlined.MicOff,
                    contentDescription = if (isMuted) stringResource(R.string.action_unmute) else stringResource(R.string.action_mute),
                    tint = if (isMuted) NeonAmber else TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Central glowing Mic / Interrupt button (84.dp target)
        Box(
            modifier = Modifier.size(104.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLiveModeActive || voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .graphicsLayer {
                            scaleX = ringScale
                            scaleY = ringScale
                            alpha = ringAlpha
                        }
                        .background(
                            brush = primaryBrush,
                            shape = CircleShape
                        )
                )
            }

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(brush = primaryBrush)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = Color.White),
                        onClickLabel = micContentDescription,
                        onClick = onMicClick
                    )
                    .testTag("central_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = micIcon,
                    contentDescription = micContentDescription,
                    tint = NavyVoid,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        // Stop Live Mode button (56.dp accessible target)
        Surface(
            modifier = Modifier
                .size(56.dp)
                .testTag("stop_live_button"),
            shape = CircleShape,
            color = if (isLiveModeActive || voiceState != VoiceState.IDLE) {
                NeonRose.copy(alpha = 0.22f)
            } else {
                GlassPanel
            },
            border = BorderStroke(
                1.dp,
                if (isLiveModeActive || voiceState != VoiceState.IDLE) NeonRose.copy(alpha = 0.8f) else GlassBorder
            ),
            onClick = onStopClick
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = stringResource(R.string.action_stop_live),
                    tint = if (isLiveModeActive || voiceState != VoiceState.IDLE) NeonRose else TextPrimary.copy(alpha = 0.6f),
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
fun ConfirmationPill(
    pendingAction: PendingAction?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = pendingAction != null,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        val labelRes = when (pendingAction) {
            PendingAction.ClearMemory -> R.string.confirm_clear_memory
            is PendingAction.OpenYouTube -> R.string.confirm_open_youtube
            is PendingAction.WebSearch -> R.string.confirm_web_search
            null -> R.string.status_confirm
        }
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = GlassPanel,
            border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonAmber
                )
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_yes_button"),
                    shape = CircleShape,
                    color = NeonEmerald.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, NeonEmerald),
                    onClick = onConfirm
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.action_confirm_yes),
                            tint = NeonEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_no_button"),
                    shape = CircleShape,
                    color = NeonRose.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, NeonRose),
                    onClick = onCancel
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_confirm_no),
                            tint = NeonRose,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
