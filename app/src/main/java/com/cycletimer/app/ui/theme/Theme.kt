package com.cycletimer.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightBlueGrayScheme = lightColorScheme(
    primary = Color(0xFF3B5F8F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3F7),
    onPrimaryContainer = Color(0xFF0E2949),
    secondary = Color(0xFF536175),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E2F0),
    onSecondaryContainer = Color(0xFF162233),
    tertiary = Color(0xFF28735A),
    background = Color(0xFFF5F7FA),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE7ECF3),
    onSurfaceVariant = Color(0xFF4F5D73)
)

private val DarkBlueGrayScheme = darkColorScheme(
    primary = Color(0xFF9BBBF0),
    onPrimary = Color(0xFF112F52),
    primaryContainer = Color(0xFF24436A),
    onPrimaryContainer = Color(0xFFD6E3F7),
    secondary = Color(0xFFB7C5DA),
    onSecondary = Color(0xFF243145),
    secondaryContainer = Color(0xFF38465C),
    onSecondaryContainer = Color(0xFFD8E2F0),
    tertiary = Color(0xFF7FD5B4),
    background = Color(0xFF10151E),
    surface = Color(0xFF171E2A),
    surfaceVariant = Color(0xFF242E3F),
    onSurfaceVariant = Color(0xFFA7B4C9)
)

@Composable
fun CycleTimerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkBlueGrayScheme
        else -> LightBlueGrayScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
