package com.johntv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.johntv.app.R
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Startseite", Icons.Outlined.Home),
    LIVE("Live-TV", Icons.Outlined.LiveTv),
    MOVIES("Filme", Icons.Outlined.Movie),
    SERIES("Serien", Icons.Outlined.VideoLibrary),
    SETTINGS("Einstellungen", Icons.Outlined.Settings),
}

/** Hintergrundbild (wie im Vorlagen-Design: großes Bild rechts oben mit Verlauf). */
class BackgroundState {
    var image by mutableStateOf<String?>(null)
}

val LocalBackground = compositionLocalOf { BackgroundState() }

@Composable
fun JohnRoot() {
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(2600); splash = false }
    Crossfade(splash, animationSpec = tween(600), label = "splash") { s ->
        if (s) SplashScreen() else MainScreen()
    }
}

@Composable
fun SplashScreen() {
    var start by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { start = true }
    val a by animateFloatAsState(if (start) 1f else 0f, tween(900), label = "a")
    val sc by animateFloatAsState(if (start) 1f else 1.08f, tween(1400), label = "s")
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Image(
            painterResource(R.drawable.john), null,
            modifier = Modifier.fillMaxHeight().align(Alignment.CenterEnd).padding(end = 40.dp).scale(sc).alpha(a),
            contentScale = ContentScale.Fit,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Color.Black, 0.45f to Color.Black.copy(alpha = 0.85f), 0.7f to Color.Transparent)
            )
        )
        Column(Modifier.align(Alignment.CenterStart).padding(start = 90.dp).alpha(a)) {
            Text(
                buildAnnotatedString {
                    append("John")
                    withStyle(SpanStyle(color = JC.Accent)) { append("TV") }
                },
                color = Color.White, fontSize = 150.sp, fontWeight = FontWeight.Black, letterSpacing = (-4).sp,
            )
            Text("Live-TV · Filme · Serien · Nachrichten", color = JC.TextDim, fontSize = 24.sp)
        }
    }
}

@Composable
fun MainScreen() {
    val backdrop = rememberLayerBackdrop()
    val bg = remember { BackgroundState() }
    var tab by remember { mutableStateOf(Tab.HOME) }
    val firstFocus = remember { FocusRequester() }

    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalBackground provides bg) {
        Box(Modifier.fillMaxSize().background(JC.Bg)) {
            // ---- Hintergrund-Ebene (wird von den Glas-Elementen gebrochen) ----
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                AnimatedContent(bg.image, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(500)) }, label = "bg") { img ->
                    Box(Modifier.fillMaxSize()) {
                        if (img != null) {
                            AsyncImage(
                                img, null, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth(0.72f).fillMaxHeight(0.78f).align(Alignment.TopEnd),
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.18f to JC.Bg, 0.55f to JC.Bg.copy(alpha = 0.55f), 1f to Color.Transparent)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.78f to JC.Bg.copy(alpha = 0.95f), 1f to JC.Bg)))
                // dezente Farbakzente für den Glas-Effekt
                Box(Modifier.size(420.dp).padding(40.dp).background(Brush.radialGradient(listOf(JC.Accent.copy(alpha = 0.18f), Color.Transparent)), CircleShape))
            }

            Row(Modifier.fillMaxSize()) {
                Sidebar(tab, onSelect = { tab = it }, firstFocus)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (tab) {
                        Tab.HOME -> HomeScreen()
                        Tab.LIVE -> LiveScreen()
                        Tab.MOVIES -> MoviesScreen()
                        Tab.SERIES -> SeriesScreen()
                        Tab.SETTINGS -> SettingsScreen()
                    }
                    if (tab == Tab.HOME || tab == Tab.SETTINGS) TopRight(Modifier.align(Alignment.TopEnd).padding(top = 26.dp, end = 40.dp))
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME; runCatching { firstFocus.requestFocus() } }
}

@Composable
private fun Sidebar(current: Tab, onSelect: (Tab) -> Unit, firstFocus: FocusRequester) {
    var expanded by remember { mutableStateOf(true) }
    val w by androidx.compose.animation.core.animateDpAsState(if (expanded) 240.dp else 84.dp, label = "w")
    Column(
        Modifier
            .onFocusChanged { expanded = it.hasFocus }
            .width(w)
            .fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(JC.Sidebar.copy(alpha = 0.96f), JC.Sidebar.copy(alpha = 0.80f))))
            .padding(horizontal = 14.dp, vertical = 26.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, bottom = 34.dp)) {
            Image(
                painterResource(R.drawable.john), null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black),
            )
            if (expanded) {
                Spacer(Modifier.width(12.dp))
                Logo(26)
            }
        }
        Tab.entries.forEachIndexed { i, t ->
            if (t == Tab.SETTINGS) Spacer(Modifier.weight(1f))
            SideItem(
                t, selected = t == current, expanded = expanded, onClick = { onSelect(t) },
                modifier = if (i == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, top = 18.dp)) {
            Image(
                painterResource(R.drawable.john), null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(34.dp).clip(CircleShape).background(Color.Black),
            )
            if (expanded) Spacer(Modifier.width(10.dp))
            if (expanded) Column {
                Text("John", color = JC.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Angemeldet", color = JC.TextFaint, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun Logo(size: Int) {
    Text(
        buildAnnotatedString {
            append("John")
            withStyle(SpanStyle(color = JC.Accent)) { append("TV") }
        },
        color = Color.White, fontSize = size.sp, fontWeight = FontWeight.ExtraBold,
    )
}

@Composable
private fun SideItem(tab: Tab, selected: Boolean, expanded: Boolean, onClick: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    val bgColor = when {
        focused -> JC.Accent.copy(alpha = 0.22f)
        selected -> Color.White.copy(alpha = 0.06f)
        else -> Color.Transparent
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onClick()
            }
            .clip(shape)
            .background(bgColor)
            .border(if (focused) 2.dp else 0.dp, if (focused) JC.Accent else Color.Transparent, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(tab.icon, null, tint = if (focused || selected) JC.Accent else JC.TextDim, modifier = Modifier.size(22.dp))
        if (!expanded) {
            if (selected) { Spacer(Modifier.width(6.dp)); Box(Modifier.size(6.dp).background(JC.Accent, CircleShape)) }
            return@Row
        }
        Spacer(Modifier.width(14.dp))
        Text(
            tab.label, color = if (focused || selected) JC.Text else JC.TextDim, fontSize = 18.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f),
        )
        if (selected) Box(Modifier.size(6.dp).background(JC.Accent, CircleShape))
    }
}

@Composable
private fun TopRight(modifier: Modifier) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Logo(22)
        Text(SimpleDateFormat("HH:mm", Locale.GERMANY).format(now), color = JC.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Image(
            painterResource(R.drawable.john), null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(36.dp).clip(CircleShape).border(2.dp, JC.Accent, CircleShape),
        )
    }
}
