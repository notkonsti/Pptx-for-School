package com.johntv.app.ui

import android.content.Intent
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.johntv.app.data.Category
import com.johntv.app.data.Section
import com.johntv.app.data.SeriesInfo
import com.johntv.app.data.SeriesItem
import com.johntv.app.data.VodInfo
import com.johntv.app.data.VodItem
import com.johntv.app.data.Xtream
import com.johntv.app.player.PlayerActivity
import com.johntv.app.player.PlayerQueue

private data class Poster(val id: Int, val title: String, val image: String?, val rating: String?)

@Composable
fun MoviesScreen() = Catalog(Section.MOVIES)

@Composable
fun SeriesScreen() = Catalog(Section.SERIES)

/** Gemeinsames Layout für Filme und Serien: Kategorien links, Poster-Raster rechts. */
@Composable
private fun Catalog(section: Section) {
    val bg = LocalBackground.current
    var cats by remember(section) { mutableStateOf<List<Category>?>(null) }
    var selected by remember(section) { mutableStateOf<Category?>(null) }
    var error by remember(section) { mutableStateOf<String?>(null) }
    var manage by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var movies by remember(section) { mutableStateOf<List<VodItem>>(emptyList()) }
    var series by remember(section) { mutableStateOf<List<SeriesItem>>(emptyList()) }
    var loadingItems by remember { mutableStateOf(false) }
    var openMovie by remember { mutableStateOf<VodItem?>(null) }
    var openSeries by remember { mutableStateOf<SeriesItem?>(null) }
    val scope = rememberCoroutineScope()
    var inside by remember(section) { mutableStateOf(false) }
    val catFocus = remember { FocusRequester() }
    val gridFocus = remember { FocusRequester() }
    var focusedIndex by remember { mutableIntStateOf(0) }
    fun leave() {
        inside = false
        scope.launch { delay(60); runCatching { catFocus.requestFocus() } }
    }
    BackHandler(enabled = inside) { leave() }

    LaunchedEffect(section, reload) {
        error = null
        bg.image = null
        runCatching { Xtream.enabledCategories(section) }
            .onSuccess { c -> cats = c; if (selected == null || c.none { it.id == selected?.id }) selected = c.firstOrNull() }
            .onFailure { error = it.message ?: "Verbindung fehlgeschlagen" }
    }
    LaunchedEffect(selected) {
        val c = selected ?: return@LaunchedEffect
        loadingItems = true
        runCatching {
            if (section == Section.MOVIES) movies = Xtream.vod(c.id) else series = Xtream.series(c.id)
        }.onFailure { error = it.message }
        loadingItems = false
    }

    Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 34.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title(if (inside) selected?.name ?: section.title else section.title, if (inside) "◀ Kategorien" else selected?.name)
            Spacer(Modifier.width(28.dp))
            GlassButton("Kategorien", { manage = true }, icon = Icons.Outlined.Tune, primary = true)
        }
        Spacer(Modifier.height(20.dp))
        val c = cats
        when {
            error != null && c == null -> ErrorBox(error!!, { reload++ })
            c == null -> Loading()
            c.isEmpty() -> ErrorBox("Keine Kategorie aktiviert. Über „Kategorien“ auswählen.", { manage = true })
            else -> Row(Modifier.fillMaxSize()) {
                if (!inside) {
                    CategoryColumn(
                        c, selected, { selected = it }, width = 360.dp, selectedFocus = catFocus,
                        onEnter = { runCatching { gridFocus.requestFocus() } },
                    )
                    Spacer(Modifier.width(22.dp))
                }
                val posters = if (section == Section.MOVIES) movies.map { Poster(it.id, it.name, it.poster, it.rating) }
                else series.map { Poster(it.id, it.name, it.cover, it.rating) }
                if (loadingItems && posters.isEmpty()) Loading(Modifier.weight(1f))
                else {
                    val grid = rememberLazyGridState()
                    LaunchedEffect(selected) { grid.scrollToItem(0) }
                    val cols = if (inside) 7 else 4
                    LazyVerticalGrid(
                        GridCells.Fixed(cols), state = grid,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                            .onFocusChanged { if (it.hasFocus) inside = true }
                            .onPreviewKeyEvent { e ->
                                if (inside && e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft && focusedIndex % cols == 0) { leave(); true } else false
                            },
                        horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(10.dp),
                    ) {
                        itemsIndexed(posters, key = { _, it -> it.id }) { idx, p ->
                            PosterCard(p, onFocus = { focusedIndex = idx },
                                modifier = if (idx == 0) Modifier.focusRequester(gridFocus) else Modifier) {
                                if (section == Section.MOVIES) openMovie = movies.firstOrNull { it.id == p.id }
                                else openSeries = series.firstOrNull { it.id == p.id }
                            }
                        }
                    }
                }
            }
        }
    }
    if (manage) CategoryManagerDialog(section) { manage = false; reload++ }
    openMovie?.let { MovieDialog(it) { openMovie = null } }
    openSeries?.let { SeriesDialog(it) { openSeries = null } }
}

@Composable
private fun PosterCard(p: Poster, onFocus: () -> Unit, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    Column(modifier.focusCard(onClick, zoom = 1.07f, onFocus = onFocus, focusedState = { f = it })) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(JC.Card)) {
            if (p.image != null) AsyncImage(p.image, p.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(p.title, color = JC.TextDim, modifier = Modifier.align(Alignment.Center).padding(10.dp))
            p.rating?.let {
                Text("★ ${it.take(3)}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        Text(p.title, color = if (f) JC.Text else JC.TextDim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.background(if (f) JC.CardFocus else Color.Transparent).fillMaxWidth().padding(8.dp))
    }
}

@Composable
private fun DetailFrame(image: String?, onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalBackdrop provides null) {
            Box(Modifier.fillMaxSize().background(JC.Bg)) {
                if (image != null) AsyncImage(image, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth(0.7f).fillMaxHeight(0.8f).align(Alignment.TopEnd))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.3f to JC.Bg, 0.7f to JC.Bg.copy(alpha = 0.6f), 1f to Color.Transparent)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to JC.Bg)))
                content()
            }
        }
    }
}

@Composable
private fun MovieDialog(m: VodItem, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<VodInfo?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(m.id) { info = runCatching { Xtream.vodInfo(m.id) }.getOrNull() }
    DetailFrame(info?.backdrop ?: m.poster, onClose) {
        Row(Modifier.fillMaxSize().padding(60.dp)) {
            AsyncImage(m.poster, null, contentScale = ContentScale.Crop,
                modifier = Modifier.width(260.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)).background(JC.Card))
            Spacer(Modifier.width(40.dp))
            Column(Modifier.fillMaxWidth(0.6f)) {
                Text(m.name, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold, lineHeight = 50.sp)
                Spacer(Modifier.height(10.dp))
                val meta = listOfNotNull(info?.year, info?.genre, info?.duration, m.rating?.let { "★ $it" }).joinToString("  ·  ")
                Text(meta, color = JC.TextDim, fontSize = 17.sp)
                Spacer(Modifier.height(18.dp))
                Text(info?.plot ?: "", color = JC.Text, fontSize = 18.sp, lineHeight = 27.sp, maxLines = 7, overflow = TextOverflow.Ellipsis)
                info?.director?.let { Text("Regie: $it", color = JC.TextDim, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp)) }
                info?.cast?.let { Text("Besetzung: $it", color = JC.TextDim, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlassButton("Abspielen", {
                        PlayerQueue.vodTitle = m.name
                        PlayerQueue.vodSubtitle = info?.year ?: ""
                        PlayerQueue.vodUrl = Xtream.movieUrl(m.id, m.ext)
                        PlayerQueue.vodNext = emptyList()
                        ctx.startActivity(Intent(ctx, PlayerActivity::class.java).putExtra("mode", "vod"))
                    }, icon = Icons.Filled.PlayArrow, primary = true, modifier = Modifier.focusRequester(focus))
                    GlassButton("Zurück", onClose)
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
}

@Composable
private fun SeriesDialog(s: SeriesItem, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<SeriesInfo?>(null) }
    var err by remember { mutableStateOf(false) }
    var season by remember { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(s.id) {
        runCatching { Xtream.seriesInfo(s.id) }
            .onSuccess { info = it; season = it.seasons.keys.firstOrNull() }
            .onFailure { err = true }
    }
    DetailFrame(info?.backdrop ?: s.cover, onClose) {
        Column(Modifier.fillMaxSize().padding(horizontal = 60.dp, vertical = 44.dp)) {
            Text(s.name, color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Bold)
            val meta = listOfNotNull(s.year, info?.genre, s.rating?.let { "★ $it" }).joinToString("  ·  ")
            Text(meta, color = JC.TextDim, fontSize = 16.sp)
            Spacer(Modifier.height(10.dp))
            Text(info?.plot ?: s.plot ?: "", color = JC.Text, fontSize = 17.sp, lineHeight = 25.sp, maxLines = 3,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.6f))
            Spacer(Modifier.height(18.dp))
            val inf = info
            when {
                err -> Text("Serie konnte nicht geladen werden.", color = JC.Live)
                inf == null -> Loading(Modifier.height(200.dp))
                else -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(inf.seasons.keys.toList()) { k ->
                            GlassButton("Staffel $k", { season = k }, selected = season == k, height = 42.dp,
                                modifier = if (k == inf.seasons.keys.first()) Modifier.focusRequester(focus) else Modifier)
                        }
                    }
                    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    Spacer(Modifier.height(16.dp))
                    val eps = inf.seasons[season].orEmpty()
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth(0.75f)) {
                        items(eps, key = { it.id }) { e ->
                            var f by remember { mutableStateOf(false) }
                            Row(
                                Modifier.fillMaxWidth().height(96.dp)
                                    .focusCard({
                                        val idx = eps.indexOf(e)
                                        PlayerQueue.vodTitle = s.name
                                        PlayerQueue.vodSubtitle = "S${e.season} E${e.episode} · ${e.title}"
                                        PlayerQueue.vodUrl = Xtream.episodeUrl(e.id, e.ext)
                                        PlayerQueue.vodNext = eps.drop(idx + 1).map { n ->
                                            "S${n.season} E${n.episode} · ${n.title}" to Xtream.episodeUrl(n.id, n.ext)
                                        }
                                        ctx.startActivity(Intent(ctx, PlayerActivity::class.java).putExtra("mode", "vod"))
                                    }, zoom = 1.02f, focusedState = { f = it })
                                    .background(if (f) JC.CardFocus else JC.Card.copy(alpha = 0.8f))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
                                    AsyncImage(e.image ?: s.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Folge ${e.episode}" + (e.duration?.let { " · $it" } ?: ""), color = JC.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(e.title, color = JC.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    e.plot?.let { Text(it, color = JC.TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
