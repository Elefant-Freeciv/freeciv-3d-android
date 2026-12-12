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

private val ClassicalLightColorScheme = lightColorScheme(
    primary = TyrianCrimson,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerLight,
    onPrimaryContainer = OnCrimsonContainerLight,
    secondary = BurnishedGold,
    onSecondary = ObsidianInk,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = OnGoldContainerLight,
    tertiary = AntiqueBronze,
    onTertiary = Color.White,
    background = TravertineLight,
    onBackground = ObsidianInk,
    surface = AlabasterSurface,
    onSurface = ObsidianInk,
    surfaceVariant = MarbleVariant,
    onSurfaceVariant = BasaltMuted,
    outline = CarvedStoneOutline,
    outlineVariant = CarvedStoneSubtle,
    error = AlertCrimson,
    onError = Color.White
)

private val ClassicalDarkColorScheme = darkColorScheme(
    primary = CrimsonDarkPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonDarkContainer,
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = GoldDarkSecondary,
    onSecondary = ObsidianInk,
    secondaryContainer = GoldDarkContainer,
    onSecondaryContainer = Color(0xFFFFE7A3),
    tertiary = LaurelGold,
    onTertiary = ObsidianInk,
    background = PorphyryDarkBg,
    onBackground = Color(0xFFF3ECE1),
    surface = PorphyryDarkSurface,
    onSurface = Color(0xFFF3ECE1),
    surfaceVariant = PorphyryDarkElevated,
    onSurfaceVariant = Color(0xFFCBBCA6),
    outline = PorphyryOutline,
    outlineVariant = Color(0xFF3E332C),
    error = Color(0xFFEF5350),
    onError = ObsidianInk
)

val ClassicalShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun Freeciv3DTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ClassicalDarkColorScheme else ClassicalLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = ClassicalShapes,
        content = content
    )
}

@Composable
fun classicalAccentColor(): Color = if (isSystemInDarkTheme()) LaurelGold else TyrianCrimson

