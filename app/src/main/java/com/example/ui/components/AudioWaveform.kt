package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.example.data.model.VoiceState
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonRose
import com.example.ui.theme.NeonViolet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun AudioWaveform(
    voiceState: VoiceState,
    audioLevel: Float,
    lipSyncPulse: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "waveform_phase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val (leftColor, rightColor) = when (voiceState) {
        VoiceState.LISTENING -> NeonCyan to NeonViolet
        VoiceState.SPEAKING -> NeonPink to NeonCyan
        VoiceState.PROCESSING -> NeonViolet to NeonCyan
        VoiceState.AWAITING_CONFIRMATION -> NeonAmber to NeonPink
        VoiceState.ERROR -> NeonRose to NeonViolet
        VoiceState.MUTED -> MutedSlate to MutedSlate
        VoiceState.IDLE -> NeonCyan.copy(alpha = 0.55f) to NeonViolet.copy(alpha = 0.55f)
    }

    val intensity = when (voiceState) {
        VoiceState.LISTENING -> (0.28f + audioLevel * 0.72f).coerceIn(0.2f, 1f)
        VoiceState.SPEAKING -> (0.30f + lipSyncPulse * 0.70f).coerceIn(0.25f, 1f)
        VoiceState.PROCESSING -> 0.48f
        VoiceState.AWAITING_CONFIRMATION -> 0.30f
        VoiceState.ERROR -> 0.18f
        VoiceState.MUTED -> 0.08f
        VoiceState.IDLE -> 0.16f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        val barCount = 29
        val spacing = size.width / (barCount + 1)
        val barWidth = (spacing * 0.52f).coerceAtLeast(3.dp.toPx())
        val midY = size.height / 2f
        val maxHeight = size.height * 0.86f
        val brush = Brush.horizontalGradient(listOf(leftColor, rightColor))

        for (i in 0 until barCount) {
            val normalized = (i.toFloat() / (barCount - 1)) * 2f - 1f
            val envelope = (1f - normalized * normalized).coerceIn(0.18f, 1f)
            val wave = if (voiceState == VoiceState.MUTED) {
                0.2f
            } else {
                0.35f + 0.65f * abs(sin(phase * 1.4f + i * 0.48f))
            }
            val h = (4.dp.toPx() + maxHeight * intensity * envelope * wave).coerceAtMost(maxHeight)
            val x = spacing * (i + 1) - barWidth / 2f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, midY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
