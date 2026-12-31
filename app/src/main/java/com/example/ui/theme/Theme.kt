package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TacticalColorScheme =
    darkColorScheme(
        primary = TacticalGreen,
        onPrimary = TacticalBackground,
        primaryContainer = TacticalGreenDim,
        onPrimaryContainer = TacticalGreen,
        secondary = TacticalAmber,
        onSecondary = TacticalBackground,
        background = TacticalBackground,
        onBackground = TacticalText,
        surface = TacticalSurface,
        onSurface = TacticalText,
        surfaceVariant = TacticalCard,
        onSurfaceVariant = TacticalText,
        error = TacticalRed,
        onError = TacticalBackground,
        outline = TacticalBorder
    )

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
  MaterialTheme(
      colorScheme = TacticalColorScheme,
      typography = Typography,
      content = content
  )
}
