package com.llmandroid.chat.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val scheme = lightColorScheme(
    primary = DriveBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9FF),
    onPrimaryContainer = Color(0xFF0B2A5C),
    secondary = DriveGreen,
    secondaryContainer = Color(0xFFD5F3E2),
    onSecondaryContainer = Color(0xFF053B1E),
    tertiary = DriveYellow,
    background = PageBg,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceContainer = Color(0xFFF3F5FA),
    surfaceContainerLow = Color(0xFFF7F8FC),
    surfaceContainerHigh = Color(0xFFEEF1F7),
    surfaceContainerHighest = Color(0xFFE8ECF3),
    surfaceVariant = Color(0xFFE8ECF3),
    onSurfaceVariant = Muted,
    outline = Color(0xFFB8BECB),
    outlineVariant = Color(0xFFDDE2EA),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)
