package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.ui.SpeechState
import kotlin.math.sin

@Composable
fun GlowOrb(
    state: SpeechState,
    coreColor: Color,
    glowColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_effects")

    // Slow breathing for IDLE state
    val breatheScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    // Rapid pulsing for LISTENING state
    val listenPulse by infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val listenPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    // Rotation angle for THINKING state
    val thinkRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    // Wave animations for SPEAKING state
    val waveOffset1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * java.lang.Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave1"
    )

    val waveOffset2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * java.lang.Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave2"
    )

    Box(
        modifier = modifier
            .size(160.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = this.size.minDimension * 0.28f

            when (state) {
                SpeechState.IDLE -> {
                    // Gentle glowing aura
                    drawCircle(
                        color = glowColor.copy(alpha = 0.25f),
                        radius = baseRadius * breatheScale * 1.5f
                    )
                    // Core orb
                    drawCircle(
                        color = coreColor,
                        radius = baseRadius * breatheScale
                    )
                    // Ambient outline
                    drawCircle(
                        color = glowColor.copy(alpha = 0.7f),
                        radius = baseRadius * breatheScale,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }

                SpeechState.LISTENING -> {
                    // Expanding dynamic signal ripples
                    drawCircle(
                        color = glowColor.copy(alpha = listenPulseAlpha * 0.4f),
                        radius = baseRadius * listenPulse * 2.0f,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = coreColor.copy(alpha = listenPulseAlpha),
                        radius = baseRadius * listenPulse * 1.4f,
                        style = Stroke(width = 4.dp.toPx())
                    )
                    // Solid center feedback
                    drawCircle(
                        color = coreColor,
                        radius = baseRadius * 0.9f
                    )
                }

                SpeechState.THINKING -> {
                    // Interstellar spinning portal rings
                    rotate(thinkRotation, center) {
                        // Drawing futuristic orbital dashes
                        drawArc(
                            color = glowColor,
                            startAngle = 0f,
                            sweepAngle = 100f,
                            useCenter = false,
                            topLeft = androidx.compose.ui.geometry.Offset(center.x - baseRadius * 1.2f, center.y - baseRadius * 1.2f),
                            size = androidx.compose.ui.geometry.Size(baseRadius * 2.4f, baseRadius * 2.4f),
                            style = Stroke(width = 4.dp.toPx())
                        )
                        drawArc(
                            color = coreColor,
                            startAngle = 180f,
                            sweepAngle = 100f,
                            useCenter = false,
                            topLeft = androidx.compose.ui.geometry.Offset(center.x - baseRadius * 1.2f, center.y - baseRadius * 1.2f),
                            size = androidx.compose.ui.geometry.Size(baseRadius * 2.4f, baseRadius * 2.4f),
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }

                    // Pulsing thinking star
                    drawCircle(
                        color = coreColor,
                        radius = baseRadius * breatheScale * 0.7f
                    )
                }

                SpeechState.SPEAKING -> {
                    // Vertical frequency equalizing wave bands
                    val barWidth = 6.dp.toPx()
                    val gap = 4.dp.toPx()
                    val totalBars = 9
                    val startX = center.x - (totalBars / 2f) * (barWidth + gap)

                    for (i in 0 until totalBars) {
                        // Calculate wave heights based on indices and animated floats
                        val progressPhase = if (i % 2 == 0) waveOffset1 else waveOffset2
                        val amplitudeMultiplier = sin(progressPhase + i * 0.8f)
                        val height = (baseRadius * 0.6f) + (baseRadius * 0.8f * kotlin.math.abs(amplitudeMultiplier))

                        val x = startX + i * (barWidth + gap)
                        val y1 = center.y - height / 2f
                        val y2 = center.y + height / 2f

                        // Draw frequency line
                        drawLine(
                            color = if (i % 2 == 0) coreColor else glowColor,
                            start = androidx.compose.ui.geometry.Offset(x, y1),
                            end = androidx.compose.ui.geometry.Offset(x, y2),
                            strokeWidth = barWidth,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    }

                    // External faint resonance boundary
                    drawCircle(
                        color = glowColor.copy(alpha = 0.15f),
                        radius = baseRadius * 1.8f,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }
    }
}
