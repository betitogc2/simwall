package com.simguard.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0F17)
val CardDark = Color(0xFF131A26)
val CardVariant = Color(0xFF1D2738)
val SkyAccent = Color(0xFF38BDF8)
val EmeraldOk = Color(0xFF22C55E)
val AmberWarn = Color(0xFFF59E0B)
val CoralBlock = Color(0xFFEF4444)
val TextHigh = Color(0xFFF8FAFC)
val TextMuted = Color(0xFF94A3B8)

private val SimGuardColorScheme = darkColorScheme(
    primary = SkyAccent,
    onPrimary = Color(0xFF031926),
    primaryContainer = Color(0xFF0E3A54),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = EmeraldOk,
    onSecondary = Color(0xFF032210),
    background = BgDark,
    onBackground = TextHigh,
    surface = CardDark,
    onSurface = TextHigh,
    surfaceVariant = CardVariant,
    onSurfaceVariant = TextMuted,
    error = CoralBlock,
    onError = Color.White
)

@Composable
fun SimGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SimGuardColorScheme,
        content = content
    )
}
