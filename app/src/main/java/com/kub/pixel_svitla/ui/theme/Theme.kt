package com.kub.pixel_svitla.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kub.pixel_svitla.R

object PixelColors {
    val Base = Color(0xFF0B0D17)
    val TopGlow = Color(0xFF161333)
    val Card = Color(0xEB101028)
    val CardSolid = Color(0xFF12132B)
    val GlassSurface = Color(0xCC11152B)
    val PillDark = Color(0xFF0E1122)
    val SheetBg = Color(0xFF111629)
    val SheetHandle = Color(0xFF47507A)
    val CardHover = Color(0xFF1A1B3D)
    val Border = Color(0x3D7462F5)
    val GlassBorder = Color(0x4D8C7DFF)
    val BorderStrong = Color(0x80A799FF)
    val AccentPrimary = Color(0xFF6852F0)
    val AccentLight = Color(0xFFA799FF)
    val TextMain = Color(0xFFF4F4F8)
    val TextMuted = Color(0xFF9496B8)
    val PowerOn = Color(0xFF58B478)
    val PowerOnGlow = Color(0xFF4ED486)
    val PowerOff = Color(0xFFE06354)
    val PowerOffGlow = Color(0xFFFF6E5C)
    val PowerPossible = AccentPrimary
    val TrackBg = Color(0xFF17172C)
}

@OptIn(ExperimentalTextApi::class)
val DotoFontFamily = FontFamily(
    Font(R.font.doto_600, FontWeight.Normal),
    Font(R.font.doto_600, FontWeight.Medium),
    Font(R.font.doto_600, FontWeight.SemiBold),
    Font(R.font.doto_700, FontWeight.Bold),
    Font(R.font.doto_800, FontWeight.ExtraBold),
    // Cyrillic pixel fallbacks for mixed numeric+text labels (e.g. "6 год 30 хв")
    Font(
        resId = R.font.handjet,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(560))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(640))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(720))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800))
    ),
    Font(R.font.press_start_2p, FontWeight.Normal),
    Font(R.font.press_start_2p, FontWeight.Bold)
)

@OptIn(ExperimentalTextApi::class)
val Jersey10FontFamily = FontFamily(
    Font(R.font.jersey10_400, FontWeight.Normal),
    Font(R.font.jersey10_400, FontWeight.Medium),
    Font(R.font.jersey10_400, FontWeight.SemiBold),
    Font(R.font.jersey10_400, FontWeight.Bold),
    Font(R.font.jersey10_400, FontWeight.ExtraBold),
    // Full Ukrainian Cyrillic pixel fallback (matches Jersey 10 tall pixel proportions)
    Font(
        resId = R.font.handjet,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(460))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(540))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(620))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    ),
    Font(
        resId = R.font.handjet,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(780))
    ),
    Font(R.font.press_start_2p, FontWeight.Normal),
    Font(R.font.press_start_2p, FontWeight.Bold)
)

private val PixelDarkColorScheme = darkColorScheme(
    primary = PixelColors.AccentPrimary,
    onPrimary = PixelColors.TextMain,
    secondary = PixelColors.AccentLight,
    onSecondary = PixelColors.Base,
    background = PixelColors.Base,
    onBackground = PixelColors.TextMain,
    surface = PixelColors.CardSolid,
    onSurface = PixelColors.TextMain,
    surfaceVariant = PixelColors.CardHover,
    onSurfaceVariant = PixelColors.TextMuted,
    outline = PixelColors.Border,
    error = PixelColors.PowerOff,
    onError = Color.White
)

private val PixelTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DotoFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 46.sp,
        letterSpacing = 0.8.sp,
        color = PixelColors.TextMain
    ),
    displayMedium = TextStyle(
        fontFamily = DotoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        letterSpacing = 0.6.sp,
        color = PixelColors.TextMain
    ),
    headlineMedium = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = 0.7.sp,
        color = PixelColors.TextMain
    ),
    titleLarge = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = 0.6.sp,
        color = PixelColors.TextMain
    ),
    titleMedium = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        letterSpacing = 0.6.sp,
        color = PixelColors.TextMain
    ),
    titleSmall = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.5.sp,
        color = PixelColors.TextMain
    ),
    bodyLarge = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        letterSpacing = 0.5.sp,
        color = PixelColors.TextMain
    ),
    bodyMedium = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        letterSpacing = 0.5.sp,
        color = PixelColors.TextMain
    ),
    bodySmall = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        letterSpacing = 0.6.sp,
        color = PixelColors.TextMuted
    ),
    labelLarge = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        letterSpacing = 0.7.sp,
        color = PixelColors.TextMain
    ),
    labelMedium = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.7.sp,
        color = PixelColors.TextMuted
    ),
    labelSmall = TextStyle(
        fontFamily = Jersey10FontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 0.9.sp,
        color = PixelColors.TextMuted
    )
)

private val PixelShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

@Composable
fun PixelSvitlaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PixelDarkColorScheme,
        typography = PixelTypography,
        shapes = PixelShapes,
        content = content
    )
}
