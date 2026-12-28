package com.dormcard.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IndigoPrimary = Color(0xFF1D4ED8)
val IndigoDark = Color(0xFF1E3A8A)
val SlateBg = Color(0xFFF8FAFC)
val SlateText = Color(0xFF0F172A)
val EmeraldOk = Color(0xFF15803D)
val AmberWarn = Color(0xFFB45309)
val RedDanger = Color(0xFFB91C1C)

private val DormColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color.White,
    background = SlateBg,
    onBackground = SlateText,
    surface = Color.White,
    onSurface = SlateText,
    error = RedDanger,
    onError = Color.White
)

@Composable
fun DormCardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DormColorScheme,
        content = content
    )
}
