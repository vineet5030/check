package com.workpaylog.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.workpaylog.app.R

/** SevaPay has one look, deep green with gold, whatever the phone's own theme is. */
object Seva {
    val green = Color(0xFF35D07F)
    val onGreen = Color(0xFF03200F)
    val gold = Color(0xFFFFC93C)
    val onGold = Color(0xFF2B1C00)
    val ink = Color(0xFFF2FBF5)
    val muted = Color(0xFFA5CDB6)
    val line = Color(0xFF2C7650)
    val field = Color(0xFF0A2A1C)
    val bar = Color(0xFF08251A)

    val screen = Brush.linearGradient(0f to Color(0xFF17563A), 0.45f to Color(0xFF0C3021), 1f to Color(0xFF081F15))
    val panel = Brush.linearGradient(listOf(Color(0xFF184C35), Color(0xFF123C2A)))
    val greenFill = Brush.verticalGradient(listOf(Color(0xFF4BE394), Color(0xFF22A862)))
    val goldFill = Brush.verticalGradient(listOf(Color(0xFFFFDC72), Color(0xFFF2B01E)))

    /** Dark enough on white for any camera to read. */
    val qrColors = listOf(Color.Black to "काला", Color(0xFF0B5132) to "हरा", Color(0xFF6A3300) to "भूरा")
    val avatars = listOf(0xFFFFD27A, 0xFF8CE8B4, 0xFFFFB199, 0xFFA8D8FF, 0xFFE3C1FF, 0xFFF7EE8A).map { Color(it) }
}

private val Colors = darkColorScheme(
    primary = Seva.green, onPrimary = Seva.onGreen,
    primaryContainer = Color(0xFF1E8F55), onPrimaryContainer = Seva.ink,
    secondary = Seva.muted, onSecondary = Seva.onGreen,
    secondaryContainer = Seva.green, onSecondaryContainer = Seva.onGreen,
    tertiary = Seva.gold, onTertiary = Seva.onGold,
    tertiaryContainer = Color(0xFF5E4600), onTertiaryContainer = Color(0xFFFFE7A8),
    background = Color(0xFF0C3021), onBackground = Seva.ink,
    surface = Color(0xFF0C3021), onSurface = Seva.ink,
    surfaceVariant = Color(0xFF184C35), onSurfaceVariant = Seva.muted,
    surfaceContainerLowest = Color(0xFF081F15), surfaceContainerLow = Color(0xFF103826),
    surfaceContainer = Color(0xFF12402C), surfaceContainerHigh = Color(0xFF164A33),
    surfaceContainerHighest = Color(0xFF1B563C),
    outline = Color(0xFF4E9470), outlineVariant = Seva.line,
    error = Color(0xFFFFB4A6), onError = Color(0xFF5C1206),
    surfaceTint = Seva.green,
    inverseSurface = Color(0xFFE9FFF2), inverseOnSurface = Color(0xFF06301D), inversePrimary = Color(0xFF0B6B3C),
)

private val Baloo = FontFamily(
    Font(R.font.baloo_semibold, FontWeight.SemiBold),
    Font(R.font.baloo_bold, FontWeight.Bold),
)

private fun TextStyle.heading(weight: FontWeight) =
    copy(fontFamily = Baloo, fontWeight = weight, fontFeatureSettings = "tnum")

private fun TextStyle.ledger() = copy(fontFeatureSettings = "tnum")

private val Type = Typography().run {
    copy(
        displaySmall = displaySmall.heading(FontWeight.Bold),
        headlineMedium = headlineMedium.heading(FontWeight.Bold),
        headlineSmall = headlineSmall.heading(FontWeight.Bold),
        titleLarge = titleLarge.heading(FontWeight.Bold),
        titleMedium = titleMedium.heading(FontWeight.SemiBold),
        bodyLarge = bodyLarge.ledger(),
        bodyMedium = bodyMedium.ledger(),
        bodySmall = bodySmall.ledger(),
        labelLarge = labelLarge.ledger(),
    )
}

@Composable
fun SevaPayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, content = content)
}
