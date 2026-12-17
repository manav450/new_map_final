package com.roboexpo.navigator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun RoboExpoTheme(content: @Composable () -> Unit) {
    val colorScheme = lightColorScheme(
        primary = RoyalBlue,
        onPrimary = Color.White,
        primaryContainer = BlueSoft,
        onPrimaryContainer = Navy,
        secondary = SlateBlue,
        onSecondary = Color.White,
        background = IceBackground,
        onBackground = Ink,
        surface = Color.White,
        onSurface = Ink,
        surfaceVariant = IceBackground,
        outline = Line,
    )
    MaterialTheme(
        colorScheme = colorScheme,
        typography = MaterialTheme.typography,
        content = content,
    )
}

val Navy = Color(0xFF0F2942)
val NavyElevated = Color(0xFF132F4C)
val RoyalBlue = Color(0xFF1D63DC)
val SlateBlue = Color(0xFF64748B)
val IceBackground = Color(0xFFF3F6FB)
val Ink = Color(0xFF132238)
val BlueSoft = Color(0xFFE8F1FF)
val Line = Color(0xFFDFE6F0)
