package com.johntv.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

/** Hintergrund-Ebene, die von allen Liquid-Glass-Elementen gebrochen wird. */
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Liquid-Glass-Button (Kyant0/AndroidLiquidGlass „backdrop“), für die Fernbedienung optimiert:
 * Fokus = Akzent-Tönung, leichte Vergrößerung und heller Rand.
 */
@Composable
fun GlassButton(
    text: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    selected: Boolean = false,
    height: Dp = 46.dp,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "s")
    val tint by animateColorAsState(
        when {
            focused -> JC.Accent
            primary || selected -> JC.Accent.copy(alpha = 0.55f)
            else -> Color.Transparent
        }, label = "t"
    )
    val textColor = if (focused) Color(0xFF04121A) else JC.Text
    val backdrop = LocalBackdrop.current

    Row(
        modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .glass(backdrop, tint, Capsule(), surface = Color.White.copy(alpha = if (focused) 0.10f else 0.06f))
            .border(1.dp, if (focused) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .height(height)
            .padding(horizontal = if (text == null) 12.dp else 22.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = textColor, modifier = Modifier.size(20.dp))
        if (text != null) Text(text, color = textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Liquid-Glass-Fläche (Panel, Overlay, Dialog). */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    tint: Color = Color(0xFF0E1A2C).copy(alpha = 0.82f),
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = LocalBackdrop.current
    Box(
        modifier
            .glass(backdrop, Color.Transparent, RoundedRectangle(radius), surface = tint, lens = false)
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(radius)),
        content = content,
    )
}

/** Kleiner Glas-Schalter (an/aus) für Listen. */
@Composable
fun GlassToggle(checked: Boolean, modifier: Modifier = Modifier) {
    val backdrop = LocalBackdrop.current
    val knobX by animateFloatAsState(if (checked) 1f else 0f, label = "k")
    Box(
        modifier
            .width(58.dp).height(32.dp)
            .glass(backdrop, if (checked) JC.Accent.copy(alpha = 0.85f) else Color.Transparent, Capsule(), surface = Color.White.copy(alpha = 0.10f), lens = false)
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .padding(start = (26 * knobX).dp)
                .size(24.dp)
                .glass(backdrop, Color.White.copy(alpha = 0.9f), Capsule(), surface = Color.White.copy(alpha = 0.6f), lens = false)
        )
    }
}

/**
 * Leichte Variante: Nur Buttons (lens = true) nutzen das echte Liquid-Glass-Rendering –
 * ohne Blur und ohne Farbfilter (das sind die teuren Effekte). Panels & Schalter werden
 * als einfache halbtransparente Fläche gezeichnet, damit die Oberfläche flüssig bleibt.
 */
private fun Modifier.glass(
    backdrop: Backdrop?,
    tint: Color,
    shape: androidx.compose.ui.graphics.Shape,
    surface: Color = Color.Unspecified,
    @Suppress("UNUSED_PARAMETER") blurRadius: Dp = 0.dp,
    lens: Boolean = true,
): Modifier {
    if (backdrop == null || !lens) {
        val base = if (surface != Color.Unspecified) surface else Color.Transparent
        return this
            .background(base, shape)
            .then(if (tint.alpha > 0f) Modifier.background(tint, shape) else Modifier)
    }
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = { lens(10.dp.toPx(), 18.dp.toPx()) },
        highlight = { Highlight.Default },
        shadow = null,
        onDrawSurface = {
            if (tint.alpha > 0f) drawRect(tint.copy(alpha = tint.alpha * 0.8f))
            if (surface != Color.Unspecified) drawRect(surface)
        },
    )
}
