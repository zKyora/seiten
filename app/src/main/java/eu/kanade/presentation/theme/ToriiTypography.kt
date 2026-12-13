package eu.kanade.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.R

/** Torii: a fonte Manrope (a mesma do app antigo) em todos os textos. */
val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

private fun TextStyle.manrope() = copy(fontFamily = Manrope)

val ToriiTypography: Typography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.manrope(),
        displayMedium = t.displayMedium.manrope(),
        displaySmall = t.displaySmall.manrope(),
        headlineLarge = t.headlineLarge.manrope(),
        headlineMedium = t.headlineMedium.manrope(),
        headlineSmall = t.headlineSmall.manrope(),
        titleLarge = t.titleLarge.manrope().copy(fontWeight = FontWeight.ExtraBold, fontSize = 24.sp),
        titleMedium = t.titleMedium.manrope().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.manrope().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.manrope(),
        bodyMedium = t.bodyMedium.manrope(),
        bodySmall = t.bodySmall.manrope(),
        labelLarge = t.labelLarge.manrope().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.manrope().copy(fontWeight = FontWeight.SemiBold),
        labelSmall = t.labelSmall.manrope().copy(fontWeight = FontWeight.SemiBold),
    )
}
