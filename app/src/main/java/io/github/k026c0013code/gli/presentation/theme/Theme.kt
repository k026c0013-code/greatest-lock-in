package io.github.k026c0013code.gli.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Calm, low-saturation palette (spec K-1). Status is never conveyed by colour alone.
private val Slate = Color(0xFF1B2430)
private val SlateLight = Color(0xFF3A4A5E)
private val Mist = Color(0xFFE8EDF3)
private val Sage = Color(0xFF5E7D6B)
private val SageLight = Color(0xFFA9C6B4)

private val LightColors = lightColorScheme(
    primary = SlateLight,
    onPrimary = Color.White,
    secondary = Sage,
    onSecondary = Color.White,
    background = Color(0xFFF7F8FA),
    surface = Color(0xFFF7F8FA),
    surfaceVariant = Color(0xFFE3E7EC),
)

private val DarkColors = darkColorScheme(
    primary = Mist,
    onPrimary = Slate,
    secondary = SageLight,
    onSecondary = Slate,
    background = Color(0xFF101418),
    surface = Color(0xFF101418),
    surfaceVariant = Color(0xFF242B33),
)

@Composable
fun GliTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
