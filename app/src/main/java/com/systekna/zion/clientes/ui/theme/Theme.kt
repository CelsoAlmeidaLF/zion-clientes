package com.systekna.zion.clientes.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/** Tema claro único (o ZION é claro). */
private val ZionColors = lightColorScheme(
    primary = Action,
    onPrimary = TextOnColor,
    secondary = Brand,
    onSecondary = TextOnColor,
    tertiary = Brand,
    onTertiary = TextOnColor,
    background = Surface1,
    onBackground = TextPrimary,
    surface = Surface0,
    onSurface = TextPrimary,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Surface0,
    surfaceContainerHigh = Surface0,
    surfaceContainerHighest = Surface2,
    outline = BorderCard,
    outlineVariant = BorderDefault,
    error = DangerText,
    onError = TextOnColor,
    scrim = Overlay,
)

@Composable
fun ZionTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ZionColors, typography = ZionTypography, shapes = ZionShapes, content = content)
}
