package com.johntv.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object JC {
    val Bg = Color(0xFF080E18)
    val Sidebar = Color(0xFF0C1422)
    val Card = Color(0xFF121C2C)
    val CardFocus = Color(0xFF1B2A40)
    val Accent = Color(0xFF38C8EB)
    val AccentDark = Color(0xFF1E8FB0)
    val Text = Color(0xFFF2F5FA)
    val TextDim = Color(0xFF9AA7BA)
    val TextFaint = Color(0xFF5F6C80)
    val Live = Color(0xFFE5484D)
}

@Composable
fun JohnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = JC.Accent,
            background = JC.Bg,
            surface = JC.Card,
            onSurface = JC.Text,
            onBackground = JC.Text,
        ),
        content = content,
    )
}
