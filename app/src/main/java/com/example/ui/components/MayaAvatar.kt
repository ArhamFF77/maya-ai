package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.MayaExpression
import com.example.data.model.VoiceState
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonIndigo
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonRose
import com.example.ui.theme.NeonViolet
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MayaAvatar(
    expression: MayaExpression,
    voiceState: VoiceState,
    audioLevel: Float,
    lipSyncPulse: Float,
    lipSyncEnabled: Boolean,
    cameraActive: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "maya_avatar_ambient")
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val stateColor = when (voiceState) {
        VoiceState.LISTENING -> NeonCyan
        VoiceState.PROCESSING -> NeonViolet
        VoiceState.SPEAKING -> NeonPink
        VoiceState.AWAITING_CONFIRMATION -> NeonAmber
        VoiceState.ERROR -> NeonRose
        VoiceState.MUTED -> MutedSlate
        VoiceState.IDLE -> NeonIndigo
    }

    val liveEnergy = when (voiceState) {
        VoiceState.LISTENING -> audioLevel
        VoiceState.SPEAKING -> lipSyncPulse
        VoiceState.PROCESSING -> pulse * 0.65f
        else -> 0.1f + breath * 0.08f
    }

    val targetDrawable = when (expression) {
        MayaExpression.HAPPY,
        MayaExpression.LAUGHING -> R.drawable.img_maya_happy
        MayaExpression.SAD,
        MayaExpression.CRYING -> R.drawable.img_maya_sad
        MayaExpression.BLUSHING,
        MayaExpression.SURPRISED -> R.drawable.img_maya_blushing
        MayaExpression.ANGRY,
        MayaExpression.THINKING,
        MayaExpression.SPEAKING,
        MayaExpression.NEUTRAL -> R.drawable.img_maya_neutral
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(targetDrawable)
    } else {
        null
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Reactive ambient halo & floating neon emotion particles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = minDim * 0.43f
            val auraRadius = baseRadius * (1.06f + liveEnergy * 0.12f)

            // Soft radial glow aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        stateColor.copy(alpha = 0.28f + liveEnergy * 0.18f),
                        NeonViolet.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = auraRadius * 1.18f
                ),
                radius = auraRadius * 1.18f,
                center = center
            )

            // Outer thin futuristic rotating orbital arc
            val ringRadius = baseRadius * (1.02f + liveEnergy * 0.04f)
            drawCircle(
                color = stateColor.copy(alpha = 0.26f),
                radius = ringRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        stateColor.copy(alpha = 0.85f),
                        NeonViolet.copy(alpha = 0.65f),
                        Color.Transparent
                    ),
                    center = center
                ),
                startAngle = orbitAngle,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = 3.dp.toPx())
            )

            // Emotion-specific drifting sparkles or droplets
            val particleColor = when (expression) {
                MayaExpression.HAPPY, MayaExpression.LAUGHING -> NeonCyan
                MayaExpression.BLUSHING -> NeonPink
                MayaExpression.SAD, MayaExpression.CRYING -> NeonIndigo
                MayaExpression.ANGRY -> NeonRose
                MayaExpression.THINKING -> NeonViolet
                else -> stateColor
            }
            for (i in 0 until 8) {
                val angleRad = Math.toRadians((orbitAngle * 0.7f + i * 45f).toDouble())
                val dist = ringRadius * (0.98f + 0.12f * sin((orbitAngle + i * 70f) * Math.PI / 180.0).toFloat())
                val px = center.x + (cos(angleRad) * dist).toFloat()
                val py = center.y + (sin(angleRad) * dist).toFloat()
                val dotRadius = (2.dp + 2.5.dp * ((i % 2) * 0.5f + liveEnergy * 0.5f)).toPx()
                drawCircle(
                    color = particleColor.copy(alpha = 0.45f + 0.35f * liveEnergy),
                    radius = dotRadius,
                    center = Offset(px, py)
                )
            }
        }

        // Main circular glass-framed anime portrait with subtle breathing motion
        val scale = 1f + breath * 0.016f + (if (voiceState == VoiceState.SPEAKING) lipSyncPulse * 0.014f else 0f)
        val yOffsetDp = (-breath * 4f).dp

        Box(
            modifier = Modifier
                .fillMaxSize(0.78f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = yOffsetDp.toPx()
                }
                .clip(CircleShape)
                .border(
                    width = 2.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            stateColor.copy(alpha = 0.9f),
                            NeonViolet.copy(alpha = 0.75f),
                            NeonCyan.copy(alpha = 0.65f)
                        )
                    ),
                    shape = CircleShape
                )
                .drawBehind { drawRect(NavyDeep) },
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = targetDrawable,
                animationSpec = tween(durationMillis = 360),
                label = "maya_expression_crossfade"
            ) { drawableRes ->
                AsyncImage(
                    model = drawableRes,
                    contentDescription = stringResource(R.string.avatar_cd),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Subtle bottom radial vignette so glowing lip-sync voice collar reads crisply
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            NavyDeep.copy(alpha = 0.58f)
                        ),
                        startY = 0f,
                        endY = size.height
                    )
                )

                // Soft lip-sync cyber voice bars along her techwear collar
                if (lipSyncEnabled && (voiceState == VoiceState.SPEAKING || voiceState == VoiceState.LISTENING)) {
                    val activeAmp = if (voiceState == VoiceState.SPEAKING) lipSyncPulse else audioLevel * 0.85f
                    val barCount = 7
                    val barWidth = 3.5.dp.toPx()
                    val gap = 4.dp.toPx()
                    val totalWidth = barCount * barWidth + (barCount - 1) * gap
                    val startX = (size.width - totalWidth) / 2f
                    val baselineY = size.height * 0.86f
                    val barColor = if (voiceState == VoiceState.SPEAKING) NeonPink else NeonCyan

                    for (i in 0 until barCount) {
                        val centerWeight = 1f - kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f + 0.5f)
                        val ripple = 0.4f + 0.6f * kotlin.math.abs(sin((orbitAngle * 0.14f + i * 0.9f).toDouble()).toFloat())
                        val h = (4.dp.toPx() + 18.dp.toPx() * activeAmp * centerWeight * ripple)
                        drawRoundRect(
                            color = barColor.copy(alpha = 0.88f),
                            topLeft = Offset(startX + i * (barWidth + gap), baselineY - h / 2f),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
            }
        }

        // Subtle privacy indicator dot when optional camera emotion sensing is ON
        if (cameraActive) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(18.dp)
                    .size(14.dp),
                shape = CircleShape,
                color = NeonCyan,
                shadowElevation = 6.dp
            ) {}
        }
    }
}
