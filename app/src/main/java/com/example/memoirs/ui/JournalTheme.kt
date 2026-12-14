package com.example.memoirs.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF233E3B)
val Teal = Color(0xFF27756A)
val Coral = Color(0xFFCB665C)
val Surface = Color(0xFFF6F8F5)

@Composable
fun JournalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Teal,
            onPrimary = Color.White,
            secondary = Coral,
            secondaryContainer = Color(0xFFF8DED7),
            onSecondaryContainer = Ink,
            background = Surface,
            surface = Color.White,
            onSurface = Ink,
            surfaceVariant = Color(0xFFE8EFEC),
            onSurfaceVariant = Color(0xFF526863),
            outline = Color(0xFFADBFB8),
        ),
        content = content,
    )
}
