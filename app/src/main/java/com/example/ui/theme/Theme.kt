package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightHeritageScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = BanyanSecondary,
    onSecondary = Color.White,
    secondaryContainer = BanyanContainer,
    onSecondaryContainer = OnBanyanContainer,
    tertiary = MarigoldTertiary,
    onTertiary = Color.White,
    tertiaryContainer = MarigoldContainer,
    onTertiaryContainer = OnMarigoldContainer,
    background = WarmParchment,
    onBackground = DeepEspresso,
    surface = IvoryLinen,
    onSurface = DeepEspresso,
    surfaceVariant = SoftSand,
    onSurfaceVariant = MutedUmber,
    outline = SandOutline,
    outlineVariant = Color(0xFFE7DDD0),
    error = HeritageError,
    errorContainer = HeritageErrorContainer
)

private val DarkHeritageScheme = darkColorScheme(
    primary = TerracottaDark,
    onPrimary = Color(0xFF531305),
    primaryContainer = TerracottaDarkContainer,
    onPrimaryContainer = TerracottaContainer,
    secondary = BanyanDark,
    onSecondary = Color(0xFF0A3823),
    secondaryContainer = BanyanDarkContainer,
    onSecondaryContainer = BanyanContainer,
    tertiary = MarigoldDark,
    onTertiary = Color(0xFF422800),
    tertiaryContainer = MarigoldDarkContainer,
    onTertiaryContainer = MarigoldContainer,
    background = DeepWalnut,
    onBackground = WarmCream,
    surface = DarkBark,
    onSurface = WarmCream,
    surfaceVariant = DarkUmberSurface,
    onSurfaceVariant = MutedParchment,
    outline = DarkOutline,
    outlineVariant = Color(0xFF3E312B)
)

val VanshavaliShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VanshavaliTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkHeritageScheme else LightHeritageScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VanshavaliTypography,
        shapes = VanshavaliShapes,
        content = content
    )
}
