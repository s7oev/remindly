package dev.remindly

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) darkColorScheme(primary = Color(0xff81d5c4), secondary = Color(0xffa4ccc2), secondaryContainer = Color(0xff294b43))
        else lightColorScheme(primary = Color(0xff006b60), secondary = Color(0xff42645c), primaryContainer = Color(0xffa3efdd), secondaryContainer = Color(0xffc5e8dc), background = Color(0xfff8faf8), surface = Color(0xfff8faf8))
    MaterialTheme(colorScheme = colors, content = content)
}

