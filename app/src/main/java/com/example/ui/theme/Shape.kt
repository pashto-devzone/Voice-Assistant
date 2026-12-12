package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object RadiusTokens {
    val xs = 6.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val pill = 999.dp
}

val VoiceAgentShapes = Shapes(
    extraSmall = RoundedCornerShape(RadiusTokens.xs),
    small = RoundedCornerShape(RadiusTokens.sm),
    medium = RoundedCornerShape(RadiusTokens.md),
    large = RoundedCornerShape(RadiusTokens.lg),
    extraLarge = RoundedCornerShape(RadiusTokens.xl)
)
