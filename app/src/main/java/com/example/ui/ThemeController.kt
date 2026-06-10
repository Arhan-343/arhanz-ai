package com.example.ui

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class VisualMode(
    val displayName: String,
    val description: String,
    val coreColor: Color,
    val glowColor: Color,
    val gradientColors: List<Color>,
    val darkBackground: Color
) {
    CYBERPUNK(
        "Neon Cyberpunk",
        "High-contrast fluorescent purple & hot magenta.",
        Color(0xFFFF007F), // Neon Magenta
        Color(0xFF7F00FF), // Neon Purple
        listOf(Color(0xFF0F001F), Color(0xFF4C006A), Color(0xFFFF007F)),
        Color(0xFF080112)
    ),
    HOLOGRAPHIC(
        "Aqua Hologram",
        "Siri-like crystal blue & glowing turquoise.",
        Color(0xFF00F3FF), // Aqua Blue
        Color(0xFF00FF90), // Greenish Blue
        listOf(Color(0xFF001015), Color(0xFF00343F), Color(0xFF00FF90)),
        Color(0xFF000508)
    ),
    MATRIX(
        "Terminal Matrix",
        "Legacy system deep greens and core grid.",
        Color(0xFF33FF33), // Matrix Green
        Color(0xFF005500), // Mid Green
        listOf(Color(0xFF000803), Color(0xFF00220A), Color(0xFF33FF33)),
        Color(0xFF000201)
    ),
    NEBULA(
        "Interstellar Nebula",
        "Cosmic dusty violet coupled with stellar orange.",
        Color(0xFF8B5CF6), // Cosmic Violet
        Color(0xFFF59E0B), // Warm Gold
        listOf(Color(0xFF0A0518), Color(0xFF3B1E78), Color(0xFF8B5CF6)),
        Color(0xFF040209)
    ),
    SOLAR(
        "Lava Solar",
        "Intense solar eruptions of hot lava and active gold.",
        Color(0xFFEF4444), // Crimson
        Color(0xFFFBBF24), // Gold
        listOf(Color(0xFF1C0303), Color(0xFF7F1D1D), Color(0xFFFBBF24)),
        Color(0xFF060101)
    ),
    QUANTUM_ICE(
        "Deep Frost",
        "Ethereal sub-zero arctic blues and white glow.",
        Color(0xFF93C5FD), // Light icy blue
        Color(0xFFE2E8F0), // Slate white
        listOf(Color(0xFF070B14), Color(0xFF1E293B), Color(0xFF93C5FD)),
        Color(0xFF030509)
    )
}

object ThemeController {
    @Composable
    fun animatedGradientBrush(
        colors: List<Color>,
        durationMillis: Int = 8000
    ): Brush {
        val infiniteTransition = rememberInfiniteTransition(label = "gradient")
        
        // Animate progression of gradient coordinates to create a slow shifting backdrop
        val progress by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 2000f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "offset"
        )

        return Brush.linearGradient(
            colors = colors,
            start = Offset(progress - 1000f, 0f),
            end = Offset(progress, 2000f)
        )
    }

    @Composable
    fun animatedBackgroundGlow(
        glowColor: Color,
        intensity: Float = 0.15f
    ): Brush {
        val infiniteTransition = rememberInfiniteTransition(label = "glow")
        val radiusScale by infiniteTransition.animateFloat(
            initialValue = 0.8f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(5000, easing = EasyInOutEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scale"
        )

        val alphaColor = glowColor.copy(alpha = intensity * (1f / radiusScale))
        return Brush.radialGradient(
            colors = listOf(alphaColor, Color.Transparent),
            radius = 1000f * radiusScale
        )
    }

    private val EasyInOutEasing = Easing { fraction ->
        if (fraction < 0.5f) {
            4f * fraction * fraction * fraction
        } else {
            1f - (-2f * fraction + 2f).let { it * it * it } / 2f
        }
    }
}
