package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ClassicEmuColorScheme = lightColorScheme(
    primary = Emu8086Colors.TitleBarStart,
    onPrimary = Emu8086Colors.TitleBarText,
    primaryContainer = Emu8086Colors.ActiveDisasmBlue,
    onPrimaryContainer = Emu8086Colors.ActiveDisasmText,
    secondary = Emu8086Colors.ActiveDisasmBlue,
    onSecondary = Emu8086Colors.TitleBarText,
    secondaryContainer = Emu8086Colors.RegisterChangedLightBlue,
    onSecondaryContainer = Emu8086Colors.TextPrimary,
    background = Emu8086Colors.WindowBg,
    onBackground = Emu8086Colors.TextPrimary,
    surface = Emu8086Colors.PanelBg,
    onSurface = Emu8086Colors.TextPrimary,
    surfaceVariant = Emu8086Colors.ButtonFace,
    onSurfaceVariant = Emu8086Colors.TextSecondary,
    outline = Emu8086Colors.BevelShadow,
    error = Emu8086Colors.ErrorRed,
    onError = Emu8086Colors.SurfaceWhite
)

private val ClassicSharpShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

@Composable
fun Emu8086Theme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ClassicEmuColorScheme,
        typography = Emu8086Typography,
        shapes = ClassicSharpShapes,
        content = content
    )
}
