package com.johntv.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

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

/** Gesamte Oberfläche kompakter darstellen (1.0 = Standardgröße). */
const val UI_SCALE = 0.82f

@Composable
fun JohnTheme(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * UI_SCALE, d.fontScale)) {
        JohnMaterial(content)
    }
}

@Composable
private fun JohnMaterial(content: @Composable () -> Unit) {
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
