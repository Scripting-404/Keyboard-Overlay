package com.scripting404.keyboardoverlay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.scripting404.keyboardoverlay.model.ThemeColors

@Composable
fun KeyboardOverlayTheme(colors: ThemeColors, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Color(colors.primaryHex),
        secondary = Color(colors.secondaryHex),
        tertiary = Color(colors.accentHex),
        background = Color(colors.bgHex),
        surface = Color(colors.surfaceHex),
        surfaceVariant = Color(colors.surfaceHex),
        onPrimary = Color(0xFF060910),
        onBackground = Color(0xFFF4F7FF),
        onSurface = Color(0xFFF4F7FF)
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
