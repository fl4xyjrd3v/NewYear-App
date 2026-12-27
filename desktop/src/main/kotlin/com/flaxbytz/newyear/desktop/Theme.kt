package com.flaxbytz.newyear.desktop

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Palet "tengah malam" versi emas; desktop tidak punya Dynamic Colors. */
internal val NewYearColors = darkColorScheme(
    primary = Color(0xFFFFD166),
    onPrimary = Color(0xFF3D2E00),
    primaryContainer = Color(0xFF5A4300),
    onPrimaryContainer = Color(0xFFFFE08A),
    secondary = Color(0xFF7FE6D6),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF00534A),
    onSecondaryContainer = Color(0xFF9CF4E4),
    tertiary = Color(0xFFFFB1C8),
    onTertiary = Color(0xFF5E1131),
    tertiaryContainer = Color(0xFF7B2948),
    onTertiaryContainer = Color(0xFFFFD9E3),
    background = Color(0xFF0F1020),
    onBackground = Color(0xFFE5E1EC),
    surface = Color(0xFF0F1020),
    onSurface = Color(0xFFE5E1EC),
    onSurfaceVariant = Color(0xFFC8C4D4),
    outline = Color(0xFF928F9E),
    outlineVariant = Color(0xFF474553),
    surfaceContainerLow = Color(0xFF161728),
    surfaceContainer = Color(0xFF1A1B2E),
    surfaceContainerHigh = Color(0xFF252639),
    surfaceContainerHighest = Color(0xFF303144),
)

internal fun themeGradient(strength: Float): List<Color> = listOf(
    NewYearColors.surface,
    lerp(NewYearColors.surface, NewYearColors.primaryContainer, 0.55f * strength),
    lerp(NewYearColors.surface, NewYearColors.tertiaryContainer, 0.5f * strength),
)

/** Latar layar: hitam lalu hijau dan emas menjelang tengah malam, berputar warna saat perayaan. */
internal fun backgroundColors(
    remainingMillis: Long,
    celebrating: Boolean,
    celebrationAge: Long,
    disco: Boolean,
): List<Color> = when {
    celebrating -> {
        // Satu putaran warna tiap 6 detik, lebih cepat saat mode disko.
        val phase = celebrationAge / 1_000f * if (disco) 150f else 60f
        listOf(
            Color.hsv(phase % 360f, 0.85f, 0.38f),
            Color.hsv((phase + 70f) % 360f, 0.8f, 0.62f),
            Color.hsv((phase + 170f) % 360f, 0.75f, 0.34f),
        )
    }
    remainingMillis in 1L..250L -> listOf(Color.Black, Color(0xFF0C0C14))
    remainingMillis in 1L..1_000L -> listOf(Color(0xFF10733F), Color(0xFF2BAF5B))
    remainingMillis in 1L..2_000L -> listOf(Color(0xFFA67111), Color(0xFFEBB330))
    remainingMillis in 1L..120_000L -> listOf(Color(0xFF300C1E), Color(0xFF781C34), Color(0xFFC83E46))
    remainingMillis <= 0L -> themeGradient(1f)
    else -> themeGradient(0.7f)
}
