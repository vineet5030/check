package com.workpaylog.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

// Green for worked days, amber for overtime. The same two colours mean the same thing everywhere.
private val Light = lightColorScheme(
    primary = Color(0xFF1D5B4F), onPrimary = Color.White,
    primaryContainer = Color(0xFFCBE7DE), onPrimaryContainer = Color(0xFF06201A),
    secondary = Color(0xFF4B635B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E6DF), onSecondaryContainer = Color(0xFF082019),
    tertiary = Color(0xFF855300), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB5), onTertiaryContainer = Color(0xFF2A1800),
    background = Color(0xFFF7FAF7), onBackground = Color(0xFF181D1A),
    surface = Color(0xFFF7FAF7), onSurface = Color(0xFF181D1A),
    surfaceVariant = Color(0xFFDBE5DF), onSurfaceVariant = Color(0xFF404945),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F5F1),
    surfaceContainer = Color(0xFFEBEFEC), surfaceContainerHigh = Color(0xFFE5EAE6),
    surfaceContainerHighest = Color(0xFFE0E4E0),
    outline = Color(0xFF707974), outlineVariant = Color(0xFFBFC9C3),
    surfaceTint = Color(0xFF1D5B4F),
    inverseSurface = Color(0xFF2D322F), inverseOnSurface = Color(0xFFEEF2EE), inversePrimary = Color(0xFF9AD2C2),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF9AD2C2), onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF114F43), onPrimaryContainer = Color(0xFFB6EEDE),
    secondary = Color(0xFFB2CCC2), onSecondary = Color(0xFF1D352D),
    secondaryContainer = Color(0xFF344C43), onSecondaryContainer = Color(0xFFCEE8DD),
    tertiary = Color(0xFFF6BC6F), onTertiary = Color(0xFF462A00),
    tertiaryContainer = Color(0xFF653E00), onTertiaryContainer = Color(0xFFFFDDB5),
    background = Color(0xFF101512), onBackground = Color(0xFFE0E4E0),
    surface = Color(0xFF101512), onSurface = Color(0xFFE0E4E0),
    surfaceVariant = Color(0xFF404945), onSurfaceVariant = Color(0xFFBFC9C3),
    surfaceContainerLowest = Color(0xFF0B0F0D), surfaceContainerLow = Color(0xFF181D1A),
    surfaceContainer = Color(0xFF1C211E), surfaceContainerHigh = Color(0xFF272B28),
    surfaceContainerHighest = Color(0xFF313633),
    outline = Color(0xFF89938E), outlineVariant = Color(0xFF404945),
    surfaceTint = Color(0xFF9AD2C2),
    inverseSurface = Color(0xFFE0E4E0), inverseOnSurface = Color(0xFF2D322F), inversePrimary = Color(0xFF1D5B4F),
)

/** Equal-width digits, so amounts line up in lists and do not jump while typing. */
private fun TextStyle.ledger(weight: FontWeight? = null) =
    copy(fontFeatureSettings = "tnum", fontWeight = weight ?: fontWeight)

private val Type = Typography().run {
    copy(
        displaySmall = displaySmall.ledger(FontWeight.SemiBold),
        headlineSmall = headlineSmall.ledger(FontWeight.SemiBold),
        titleLarge = titleLarge.ledger(FontWeight.SemiBold),
        titleMedium = titleMedium.ledger(),
        bodyLarge = bodyLarge.ledger(),
        bodyMedium = bodyMedium.ledger(),
        bodySmall = bodySmall.ledger(),
        labelLarge = labelLarge.ledger(),
    )
}

@Composable
fun WorkLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        content = content,
    )
}
