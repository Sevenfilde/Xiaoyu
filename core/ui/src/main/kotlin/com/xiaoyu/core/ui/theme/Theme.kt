package com.xiaoyu.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B9B5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F4E4),
    onPrimaryContainer = Color(0xFF063D24),
    secondary = Color(0xFF56756A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3ECE7),
    onSecondaryContainer = Color(0xFF1B2C25),
    tertiary = Color(0xFF4A6B8A),
    onTertiary = Color.White,
    background = Color(0xFFF4F5F2),
    onBackground = Color(0xFF18201B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18201B),
    surfaceVariant = Color(0xFFECEFEA),
    onSurfaceVariant = Color(0xFF6A756E),
    outline = Color(0xFFC9D0CA),
    outlineVariant = Color(0xFFE3E8E3),
    error = Color(0xFFD94A3D),
    onError = Color.White,
    errorContainer = Color(0xFFFCE8E5),
    onErrorContainer = Color(0xFF7A1F16),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F8F6),
    surfaceContainer = Color(0xFFEDF0EC),
    surfaceContainerHigh = Color(0xFFE6EAE5),
    surfaceContainerHighest = Color(0xFFDFE4DE),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5ED39B),
    onPrimary = Color(0xFF063D24),
    primaryContainer = Color(0xFF174D35),
    onPrimaryContainer = Color(0xFFC9F5DE),
    secondary = Color(0xFFA8C4B7),
    onSecondary = Color(0xFF17332A),
    secondaryContainer = Color(0xFF2A3B33),
    onSecondaryContainer = Color(0xFFD3E8DC),
    tertiary = Color(0xFFA6C8E8),
    onTertiary = Color(0xFF17324A),
    background = Color(0xFF0F1411),
    onBackground = Color(0xFFE6ECE7),
    surface = Color(0xFF171D19),
    onSurface = Color(0xFFE6ECE7),
    surfaceVariant = Color(0xFF222A25),
    onSurfaceVariant = Color(0xFF9AA8A0),
    outline = Color(0xFF3E4A43),
    outlineVariant = Color(0xFF2A342E),
    error = Color(0xFFFF8A7D),
    onError = Color(0xFF5B120B),
    errorContainer = Color(0xFF4A1B15),
    onErrorContainer = Color(0xFFFFDAD5),
    surfaceContainerLowest = Color(0xFF0C100D),
    surfaceContainerLow = Color(0xFF131915),
    surfaceContainer = Color(0xFF1C231E),
    surfaceContainerHigh = Color(0xFF232B25),
    surfaceContainerHighest = Color(0xFF2B342D),
)

@Immutable
data class XiaoyuExtraColors(
    val bubbleSelf: Color,
    val onBubbleSelf: Color,
    val bubbleOther: Color,
    val onBubbleOther: Color,
    val chatBackground: Color,
    val inputBackground: Color,
    val online: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val divider: Color,
    val avatarPalette: List<Color>,
)

private val LightExtraColors = XiaoyuExtraColors(
    bubbleSelf = Color(0xFF95EC69),
    onBubbleSelf = Color(0xFF102015),
    bubbleOther = Color(0xFFFFFFFF),
    onBubbleOther = Color(0xFF18201B),
    chatBackground = Color(0xFFF1F3EF),
    inputBackground = Color(0xFFFFFFFF),
    online = Color(0xFF0B9B5B),
    warning = Color(0xFFB26A00),
    warningContainer = Color(0xFFFFF3DC),
    onWarningContainer = Color(0xFF6B4300),
    divider = Color(0xFFE8ECE7),
    avatarPalette = listOf(
        Color(0xFF4F8A8B),
        Color(0xFF5B7DB1),
        Color(0xFFD08A4E),
        Color(0xFFC96B6B),
        Color(0xFF8A73B5),
        Color(0xFF6E9C6A),
        Color(0xFFB07AA4),
        Color(0xFF7C8B99),
    ),
)

private val DarkExtraColors = XiaoyuExtraColors(
    bubbleSelf = Color(0xFF2F6F4A),
    onBubbleSelf = Color(0xFFEAF7EF),
    bubbleOther = Color(0xFF232B25),
    onBubbleOther = Color(0xFFE6ECE7),
    chatBackground = Color(0xFF0F1411),
    inputBackground = Color(0xFF232B25),
    online = Color(0xFF5ED39B),
    warning = Color(0xFFF0B45A),
    warningContainer = Color(0xFF3B2C12),
    onWarningContainer = Color(0xFFFFDDA6),
    divider = Color(0xFF252E28),
    avatarPalette = listOf(
        Color(0xFF3F7273),
        Color(0xFF4C6B9B),
        Color(0xFFB3743D),
        Color(0xFFAE5A5A),
        Color(0xFF7763A0),
        Color(0xFF5D8759),
        Color(0xFF98658D),
        Color(0xFF687684),
    ),
)

private val LocalXiaoyuExtraColors = staticCompositionLocalOf { LightExtraColors }

private val JianTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

private val JianShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun XiaoyuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val extra = if (darkTheme) DarkExtraColors else LightExtraColors
    CompositionLocalProvider(LocalXiaoyuExtraColors provides extra) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = JianTypography,
            shapes = JianShapes,
            content = content,
        )
    }
}

object XiaoyuTokens {
    val extraColors: XiaoyuExtraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalXiaoyuExtraColors.current
}
