package eu.kanade.presentation.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Torii: fundo quase preto, destaque âmbar (o visual "Noturno" do app antigo).
 */
internal object ToriiColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFFF2A65A),
        onPrimary = Color(0xFF1A1206),
        primaryContainer = Color(0xFF5A3D1E),
        onPrimaryContainer = Color(0xFFFFDDB8),
        inversePrimary = Color(0xFF8A5A24),
        secondary = Color(0xFFF2C38F),
        onSecondary = Color(0xFF1A1206),
        secondaryContainer = Color(0xFF3A2C1C),
        onSecondaryContainer = Color(0xFFF6D9B8),
        tertiary = Color(0xFF7FD1A8),
        onTertiary = Color(0xFF0F2A1E),
        tertiaryContainer = Color(0xFF1F3A2E),
        onTertiaryContainer = Color(0xFFA6E8C6),
        error = Color(0xFFF08A8A),
        onError = Color(0xFF2A0C0C),
        errorContainer = Color(0xFF5C2626),
        onErrorContainer = Color(0xFFFFD6D6),
        background = Color(0xFF0F1014),
        onBackground = Color(0xFFF2F1EE),
        surface = Color(0xFF0F1014),
        onSurface = Color(0xFFF2F1EE),
        surfaceVariant = Color(0xFF2A2D36),
        onSurfaceVariant = Color(0xFFA3A5AE),
        outline = Color(0xFF5A5D68),
        outlineVariant = Color(0xFF2E313A),
        scrim = Color(0xFF000000),
        inverseSurface = Color(0xFFF2F1EE),
        inverseOnSurface = Color(0xFF191B21),
        surfaceTint = Color(0xFFF2A65A),
        surfaceContainerLowest = Color(0xFF0B0C0F),
        surfaceDim = Color(0xFF0F1014),
        surfaceContainerLow = Color(0xFF14161B),
        surfaceContainer = Color(0xFF191B21),
        surfaceContainerHigh = Color(0xFF21232A),
        surfaceContainerHighest = Color(0xFF2A2D36),
        surfaceBright = Color(0xFF30333C),
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFF9A5A12),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDDB8),
        onPrimaryContainer = Color(0xFF2F1800),
        inversePrimary = Color(0xFFF2A65A),
        secondary = Color(0xFF7A5A36),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF6D9B8),
        onSecondaryContainer = Color(0xFF2B1806),
        tertiary = Color(0xFF2E6B50),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFB2F0D1),
        onTertiaryContainer = Color(0xFF002114),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        background = Color(0xFFFAF8F4),
        onBackground = Color(0xFF1B1A17),
        surface = Color(0xFFFAF8F4),
        onSurface = Color(0xFF1B1A17),
        surfaceVariant = Color(0xFFEDE7DF),
        onSurfaceVariant = Color(0xFF4F4A43),
        outline = Color(0xFF817A71),
        outlineVariant = Color(0xFFD3CBC1),
        scrim = Color(0xFF000000),
        inverseSurface = Color(0xFF31302C),
        inverseOnSurface = Color(0xFFF4F0EA),
        surfaceTint = Color(0xFF9A5A12),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFDDD9D2),
        surfaceContainerLow = Color(0xFFF5F2EC),
        surfaceContainer = Color(0xFFF0ECE5),
        surfaceContainerHigh = Color(0xFFEAE6DF),
        surfaceContainerHighest = Color(0xFFE4E0D9),
        surfaceBright = Color(0xFFFAF8F4),
    )
}
