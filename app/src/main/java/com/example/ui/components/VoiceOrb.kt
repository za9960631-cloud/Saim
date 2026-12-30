package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.OrbPhase
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun VoiceOrb(
    phase: OrbPhase,
    audioRmsLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 172.dp
) {
    val transition = rememberInfiniteTransition(label = "orb_transition")

    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_wave"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = when (phase) {
            OrbPhase.LISTENING -> audioRmsLevel.coerceIn(0.18f, 1f)
            OrbPhase.SPEAKING -> 0.62f
            OrbPhase.THINKING -> 0.35f
            OrbPhase.CONFIRMING -> 0.25f
            OrbPhase.IDLE -> 0.08f
        },
        animationSpec = spring(stiffness = 220f, dampingRatio = 0.72f),
        label = "smoothed_rms"
    )

    val primaryColor by animateColorAsState(
        targetValue = when (phase) {
            OrbPhase.LISTENING -> MaterialTheme.colorScheme.secondary
            OrbPhase.CONFIRMING -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(280),
        label = "orb_primary"
    )

    val secondaryColor by animateColorAsState(
        targetValue = when (phase) {
            OrbPhase.LISTENING -> MaterialTheme.colorScheme.primary
            OrbPhase.CONFIRMING -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.secondary
        },
        animationSpec = tween(280),
        label = "orb_secondary"
    )

    val coreSurface = MaterialTheme.colorScheme.surfaceContainerLow

    val description = when (phase) {
        OrbPhase.IDLE -> "Vox voice orb ready"
        OrbPhase.LISTENING -> "Vox is listening"
        OrbPhase.THINKING -> "Vox is thinking"
        OrbPhase.SPEAKING -> "Vox is speaking"
        OrbPhase.CONFIRMING -> "Vox is waiting for your SMS confirmation"
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val maxRadius = this.size.minDimension / 2f

        // Outer ambient halo
        val haloScale = 0.78f + (breath * 0.10f) + (smoothedRms * 0.12f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.28f),
                    secondaryColor.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = center,
                radius = maxRadius * haloScale
            ),
            radius = maxRadius * haloScale,
            center = center
        )

        // Concentric pulse ring
        val ringRadius = maxRadius * (0.56f + breath * 0.08f + smoothedRms * 0.08f)
        drawCircle(
            color = primaryColor.copy(alpha = 0.22f + smoothedRms * 0.25f),
            radius = ringRadius,
            center = center,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
        )

        // Tactile core disc
        val discRadius = maxRadius * (0.45f + smoothedRms * 0.03f)
        drawCircle(
            color = coreSurface,
            radius = discRadius,
            center = center
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(primaryColor.copy(alpha = 0.55f), secondaryColor.copy(alpha = 0.55f)),
                start = Offset(center.x - discRadius, center.y - discRadius),
                end = Offset(center.x + discRadius, center.y + discRadius)
            ),
            radius = discRadius,
            center = center,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx())
        )

        // Five geometric soundwave bars mirroring the Vox brand emblem
        val barCount = 5
        val baseWeights = floatArrayOf(0.32f, 0.62f, 0.92f, 0.62f, 0.32f)
        val barWidth = discRadius * 0.15f
        val gap = discRadius * 0.13f
        val totalWidth = (barCount * barWidth) + ((barCount - 1) * gap)
        val startX = center.x - totalWidth / 2f
        val maxBarHeight = discRadius * 1.15f

        val barBrush = Brush.verticalGradient(
            colors = listOf(primaryColor, secondaryColor),
            startY = center.y - maxBarHeight / 2f,
            endY = center.y + maxBarHeight / 2f
        )

        for (i in 0 until barCount) {
            val oscillator = when (phase) {
                OrbPhase.IDLE -> 0.85f + 0.15f * sin(wavePhase * 0.5f + i * 0.7f)
                OrbPhase.LISTENING -> 0.55f + 0.65f * smoothedRms * (0.5f + 0.5f * sin(wavePhase * 2f + i * 1.1f))
                OrbPhase.SPEAKING -> 0.55f + 0.55f * (0.5f + 0.5f * sin(wavePhase * 2.2f + i * 0.95f))
                OrbPhase.THINKING -> 0.50f + 0.40f * (0.5f + 0.5f * sin(wavePhase * 1.5f + i * 1.4f))
                OrbPhase.CONFIRMING -> 0.72f + 0.16f * sin(wavePhase + i * 0.6f)
            }
            val height = (maxBarHeight * baseWeights[i] * oscillator)
                .coerceIn(barWidth * 1.3f, maxBarHeight)
            val left = startX + i * (barWidth + gap)
            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(left, center.y - height / 2f),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
