package com.johntv.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.johntv.app.data.Category
import com.johntv.app.data.Prefs
import com.johntv.app.data.Section
import com.johntv.app.data.Xtream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val hhmm get() = SimpleDateFormat("HH:mm", Locale.GERMANY)
fun Long.hm(): String = hhmm.format(Date(this))

/** Fokussierbare Kachel mit Akzent-Rand und Zoom (Fernbedienung). */
@Composable
fun Modifier.focusCard(
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(14.dp),
    zoom: Float = 1.05f,
    onFocus: (() -> Unit)? = null,
    focusedState: ((Boolean) -> Unit)? = null,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (focused) zoom else 1f, label = "z")
    return this
        .onFocusChanged {
            focused = it.isFocused
            focusedState?.invoke(it.isFocused)
            if (it.isFocused) onFocus?.invoke()
        }
        .scale(s)
        .clip(shape)
        .border(if (focused) 3.dp else 0.dp, if (focused) JC.Accent else Color.Transparent, shape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}

@Composable
fun Loading(modifier: Modifier = Modifier, text: String = "Wird geladen …") {
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = JC.Accent)
        Spacer(Modifier.height(14.dp))
        Text(text, color = JC.TextDim, fontSize = 16.sp)
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Fehler", color = JC.Live, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(message, color = JC.TextDim, fontSize = 16.sp)
        Spacer(Modifier.height(18.dp))
        GlassButton("Erneut versuchen", onRetry, primary = true)
    }
}

@Composable
fun Title(text: String, sub: String? = null) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(text, color = JC.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        if (sub != null) {
            Spacer(Modifier.width(14.dp))
            Text(sub, color = JC.TextDim, fontSize = 16.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

/** Vertikale Kategorieliste (linke Spalte in Live-TV, Filme, Serien). */
@Composable
fun CategoryColumn(
    categories: List<Category>,
    selected: Category?,
    onSelect: (Category) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 270.dp,
    counts: Map<String, Int> = emptyMap(),
    selectedFocus: FocusRequester? = null,
    onEnter: ((Category) -> Unit)? = null,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = categories.indexOfFirst { it.id == selected?.id }.coerceAtLeast(0))
    LazyColumn(modifier.width(width), state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(categories, key = { _, c -> c.id }) { _, c ->
            var f by remember { mutableStateOf(false) }
            val isSel = c.id == selected?.id
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (isSel && selectedFocus != null) Modifier.focusRequester(selectedFocus) else Modifier)
                    .onPreviewKeyEvent { e ->
                        if (onEnter != null && e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) { onSelect(c); onEnter(c); true } else false
                    }
                    .focusCard(onClick = { onSelect(c); onEnter?.invoke(c) }, zoom = 1.02f, onFocus = { onSelect(c) }, focusedState = { f = it })
                    .background(if (f) JC.Accent.copy(alpha = 0.25f) else if (isSel) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.03f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (c.country != null) {
                    Text(c.country.code.uppercase(), color = JC.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(JC.Accent.copy(alpha = 0.12f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(c.name, color = if (isSel || f) JC.Text else JC.TextDim, fontSize = 16.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                counts[c.id]?.let { Text("$it", color = JC.TextFaint, fontSize = 13.sp) }
            }
        }
    }
}

/**
 * Liste aller Anbieter-Kategorien: an/aus schalten und Reihenfolge ändern.
 * Gespeichert pro Bereich (Live-TV / Filme / Serien).
 */
@Composable
fun CategoryManagerDialog(section: Section, onDismiss: (changed: Boolean) -> Unit) {
    var all by remember { mutableStateOf<List<Category>?>(null) }
    val enabled = remember { mutableStateListOf<String>() }
    var error by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(section) {
        runCatching {
            val cats = Xtream.categories(section)
            enabled.clear()
            enabled.addAll(Xtream.enabledCategories(section).map { it.id })
            all = cats
        }.onFailure { error = it.message ?: "Verbindung fehlgeschlagen" }
    }

    fun save() = Prefs.setCategoryOrder(section, enabled.toList())

    Dialog(onDismissRequest = { save(); onDismiss(true) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
      androidx.compose.runtime.CompositionLocalProvider(LocalBackdrop provides null) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(900.dp).height(620.dp), tint = Color(0xFF0B1424).copy(alpha = 0.92f)) {
                Column(Modifier.padding(28.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${section.title}: Kategorien", color = JC.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text("OK = an/aus · ▲▼ = Reihenfolge · Aktivierte Kategorien stehen oben",
                                color = JC.TextDim, fontSize = 14.sp)
                        }
                        GlassButton("Standard", {
                            all?.let { a ->
                                enabled.clear(); enabled.addAll(Xtream.defaultCategories(section, a).map { it.id })
                            }
                        })
                        Spacer(Modifier.width(12.dp))
                        GlassButton("Fertig", { save(); onDismiss(true) }, primary = true)
                    }
                    Spacer(Modifier.height(18.dp))
                    val list = all
                    when {
                        error != null -> Text(error!!, color = JC.Live)
                        list == null -> Loading()
                        else -> {
                            val byId = list.associateBy { it.id }
                            val ordered = enabled.mapNotNull { byId[it] } + list.filter { it.id !in enabled }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(ordered, key = { _, c -> c.id }) { idx, c ->
                                    val on = c.id in enabled
                                    var f by remember { mutableStateOf(false) }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Row(
                                            Modifier
                                                .weight(1f)
                                                .then(if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                                .focusCard(onClick = {
                                                    if (on) enabled.remove(c.id) else enabled.add(c.id)
                                                }, zoom = 1.01f, focusedState = { f = it })
                                                .background(if (f) JC.Accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.04f))
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(if (on) "${enabled.indexOf(c.id) + 1}" else "–", color = JC.Accent, fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                                            Text(c.name, color = if (on) JC.Text else JC.TextFaint, fontSize = 17.sp, modifier = Modifier.weight(1f),
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            c.country?.let {
                                                Text(it.label, color = JC.TextDim, fontSize = 13.sp)
                                                Spacer(Modifier.width(14.dp))
                                            }
                                            GlassToggle(on)
                                        }
                                        if (on) {
                                            Spacer(Modifier.width(8.dp))
                                            GlassButton(null, {
                                                val i = enabled.indexOf(c.id); if (i > 0) { enabled.removeAt(i); enabled.add(i - 1, c.id) }
                                            }, icon = Icons.Filled.KeyboardArrowUp, height = 40.dp)
                                            Spacer(Modifier.width(6.dp))
                                            GlassButton(null, {
                                                val i = enabled.indexOf(c.id); if (i >= 0 && i < enabled.size - 1) { enabled.removeAt(i); enabled.add(i + 1, c.id) }
                                            }, icon = Icons.Filled.KeyboardArrowDown, height = 40.dp)
                                        } else {
                                            Spacer(Modifier.width(110.dp))
                                        }
                                    }
                                }
                            }
                            LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
                        }
                    }
                }
            }
        }
      }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).background(color, CircleShape))
