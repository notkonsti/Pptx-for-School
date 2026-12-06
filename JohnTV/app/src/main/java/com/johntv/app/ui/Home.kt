package com.johntv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.johntv.app.data.News
import com.johntv.app.data.NewsItem
import kotlinx.coroutines.launch

/** Startseite: tägliche Nachrichten der griechischen Seiten, Vorschaubild jeweils links. */
@Composable
fun HomeScreen() {
    val bg = LocalBackground.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<NewsItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf<String?>(null) }
    var hero by remember { mutableStateOf<NewsItem?>(null) }
    var open by remember { mutableStateOf<NewsItem?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        error = null
        runCatching { News.load(force = reload > 0) }
            .onSuccess { items = it; hero = it.firstOrNull { n -> n.image != null } ?: it.firstOrNull(); bg.image = hero?.image }
            .onFailure { error = it.message ?: "Nachrichten konnten nicht geladen werden" }
    }

    val list = items
    when {
        error != null && list == null -> ErrorBox(error!!, { reload++ })
        list == null -> Loading(text = "Nachrichten werden geladen …")
        list.isEmpty() -> ErrorBox("Keine Nachrichten gefunden", { reload++ })
        else -> {
            val sources = list.map { it.source }.distinct()
            val shown = list.filter { filter == null || it.source == filter }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 44.dp, end = 44.dp, top = 96.dp, bottom = 60.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    hero?.let { h ->
                        Column(Modifier.fillMaxWidth(0.62f).padding(bottom = 18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("TOP-NACHRICHT", color = JC.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                Spacer(Modifier.width(12.dp))
                                Text(h.source + (if (h.published > 0) " · ${h.published.hm()}" else ""), color = JC.TextDim, fontSize = 14.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            // Griechischer Text: keine Großschreibung erzwingen (sonst gehen Tonos verloren)
                            Text(h.title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(10.dp))
                            Text(h.summary, color = JC.TextDim, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                GlassButton("Lesen", { open = h }, icon = Icons.AutoMirrored.Outlined.Article, primary = true)
                                GlassButton("Aktualisieren", { reload++ }, icon = Icons.Outlined.Refresh)
                            }
                        }
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        item { GlassButton("Alle", { filter = null }, selected = filter == null, height = 40.dp) }
                        items(sources) { s -> GlassButton(s, { filter = s }, selected = filter == s, height = 40.dp) }
                    }
                }
                item {
                    Text("Neueste Nachrichten", color = JC.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 4.dp))
                }
                items(shown, key = { it.link + it.title }) { n ->
                    NewsRow(n, onFocus = { hero = n; if (n.image != null) bg.image = n.image }, onClick = { open = n })
                }
            }
        }
    }
    open?.let { NewsDialog(it) { open = null } }
}

@Composable
private fun NewsRow(n: NewsItem, onFocus: () -> Unit, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth(0.94f)
            .height(132.dp)
            .focusCard(onClick, zoom = 1.02f, onFocus = onFocus, focusedState = { f = it })
            .background(if (f) JC.CardFocus.copy(alpha = 0.92f) else JC.Card.copy(alpha = 0.78f))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Vorschaubild links
        Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
            if (n.image != null) AsyncImage(n.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(n.source, color = JC.TextFaint, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.source.uppercase(java.util.Locale.ROOT), color = JC.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                if (n.published > 0) {
                    Spacer(Modifier.width(10.dp))
                    Text(n.published.hm(), color = JC.TextFaint, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(n.title, color = JC.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                overflow = TextOverflow.Ellipsis, lineHeight = 25.sp)
            Spacer(Modifier.height(4.dp))
            Text(n.summary, color = JC.TextDim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NewsDialog(n: NewsItem, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(JC.Bg.copy(alpha = 0.96f))) {
            if (n.image != null) {
                AsyncImage(n.image, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth(0.5f).fillMaxHeight().align(Alignment.CenterStart))
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0.2f to Color.Transparent, 0.5f to JC.Bg)))
            }
            Column(
                Modifier.fillMaxWidth(0.5f).fillMaxHeight().align(Alignment.CenterEnd)
                    .verticalScroll(rememberScrollState()).padding(48.dp),
            ) {
                Text(n.source + (if (n.published > 0) " · ${n.published.hm()}" else ""), color = JC.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text(n.title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp)
                Spacer(Modifier.height(20.dp))
                Text(n.summary.ifBlank { "Keine Zusammenfassung verfügbar." }, color = JC.Text, fontSize = 20.sp, lineHeight = 30.sp)
                Spacer(Modifier.height(28.dp))
                Text(n.link, color = JC.TextFaint, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
                androidx.compose.runtime.CompositionLocalProvider(LocalBackdrop provides null) {
                    GlassButton("Schließen", onClose, primary = true, modifier = Modifier.focusRequester(focus))
                }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            }
        }
    }
}
