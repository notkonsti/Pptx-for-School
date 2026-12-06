package com.johntv.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.johntv.app.data.Category
import com.johntv.app.data.Epg
import com.johntv.app.data.EpgEntry
import com.johntv.app.data.LiveChannel
import com.johntv.app.data.Section
import com.johntv.app.data.Xtream
import com.johntv.app.player.PlayerActivity
import com.johntv.app.player.PlayerQueue
import kotlinx.coroutines.delay

@Composable
fun LiveScreen() {
    val ctx = LocalContext.current
    val bg = LocalBackground.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<Map<Category, List<LiveChannel>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Category?>(null) }
    var focusedChannel by remember { mutableStateOf<LiveChannel?>(null) }
    var manage by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    // true = in einer Kategorie: Kategorien ausblenden, nur Sender zeigen
    var inside by remember { mutableStateOf(false) }
    val catFocus = remember { FocusRequester() }
    val listFocus = remember { FocusRequester() }
    fun leave() {
        inside = false
        scope.launch { delay(60); runCatching { catFocus.requestFocus() } }
    }
    BackHandler(enabled = inside) { leave() }

    LaunchedEffect(reload) {
        error = null
        if (reload > 0) Xtream.clearCaches()
        runCatching { Xtream.numberedLive() }
            .onSuccess { g ->
                groups = g
                if (selected == null || g.keys.none { it.id == selected?.id }) selected = g.keys.firstOrNull()
                Epg.wantedEpgIds = g.values.flatten().mapNotNull { it.epgId }.toSet()
            }
            .onFailure { error = it.message ?: "Verbindung zum Server fehlgeschlagen" }
    }
    LaunchedEffect(Unit) { bg.image = null }

    Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 34.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (inside) Title(selected?.name ?: "Live-TV", "${selected?.let { groups?.get(it)?.size } ?: 0} Sender · ◀ Kategorien")
            else Title("Live-TV", groups?.let { "${it.values.sumOf { l -> l.size }} Sender" })
            Spacer(Modifier.width(28.dp))
            GlassButton("Kategorien", { manage = true }, icon = Icons.Outlined.Tune, primary = true)
            Spacer(Modifier.width(12.dp))
            GlassButton(null, { reload++ }, icon = Icons.Outlined.Refresh)
        }
        Spacer(Modifier.height(20.dp))
        val g = groups
        when {
            error != null && g == null -> ErrorBox(error!!, { reload++ })
            g == null -> Loading(text = "Senderliste wird geladen …")
            g.isEmpty() -> ErrorBox("Keine Kategorie aktiviert. Über „Kategorien“ auswählen.", { manage = true })
            else -> Row(Modifier.fillMaxSize()) {
                if (!inside) {
                    CategoryColumn(
                        g.keys.toList(), selected, { selected = it }, width = 360.dp,
                        counts = g.mapKeys { it.key.id }.mapValues { it.value.size },
                        selectedFocus = catFocus,
                        onEnter = { runCatching { listFocus.requestFocus() } }, // Fokus zuerst in die Liste → dann blenden die Kategorien aus
                    )
                    Spacer(Modifier.width(18.dp))
                }
                val channels = selected?.let { g[it] }.orEmpty()
                val listState = rememberLazyListState()
                LaunchedEffect(selected) { listState.scrollToItem(0) }
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight()
                        .onFocusChanged { if (it.hasFocus) inside = true }
                        .onPreviewKeyEvent { e ->
                            if (inside && e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) { leave(); true } else false
                        },
                    state = listState, verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 6.dp)) {
                    itemsIndexed(channels, key = { _, it -> it.id }) { idx, ch ->
                        ChannelRow(ch, onFocus = { focusedChannel = ch },
                            modifier = if (idx == 0) Modifier.focusRequester(listFocus) else Modifier) {
                            PlayerQueue.groups = g
                            PlayerQueue.startChannelId = ch.id
                            ctx.startActivity(Intent(ctx, PlayerActivity::class.java).putExtra("mode", "live"))
                        }
                    }
                }
                if (inside) {
                    Spacer(Modifier.width(18.dp))
                    ChannelInfoPanel(focusedChannel, Modifier.width(400.dp).fillMaxHeight())
                }
            }
        }
    }
    if (manage) CategoryManagerDialog(Section.LIVE) { manage = false; reload++ }
}

@Composable
private fun ChannelRow(ch: LiveChannel, onFocus: () -> Unit, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    var now by remember(ch.id) { mutableStateOf(Epg.cachedNow(ch)) }
    LaunchedEffect(ch.id) {
        delay(150) // erst laden, wenn die Zeile wirklich sichtbar bleibt
        now = Epg.forChannel(ch).firstOrNull { it.start <= System.currentTimeMillis() }
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(74.dp)
            .focusCard(onClick, zoom = 1.02f, onFocus = onFocus, focusedState = { f = it })
            .background(if (f) JC.CardFocus.copy(alpha = 0.95f) else JC.Card.copy(alpha = 0.75f))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${ch.number}", color = if (f) JC.Accent else JC.TextDim, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.width(52.dp))
        ChannelLogo(ch, Modifier.width(88.dp).height(50.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.displayName, color = JC.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val n = now
            if (n != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${n.start.hm()}  ${n.title}", color = JC.TextDim, fontSize = 14.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(progress = { n.progress() }, color = JC.Accent, trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(0.6f).height(3.dp).clip(RoundedCornerShape(2.dp)), drawStopIndicator = {})
            } else {
                Text("Keine Programminfo", color = JC.TextFaint, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun ChannelLogo(ch: LiveChannel, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
        val logo = ch.logo
        if (logo != null) {
            AsyncImage(logo, ch.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
        } else {
            Text(ch.displayName.take(3).uppercase(), color = JC.TextDim, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun ChannelInfoPanel(ch: LiveChannel?, modifier: Modifier) {
    GlassPanel(modifier) {
        if (ch == null) {
            Text("Sender auswählen", color = JC.TextFaint, modifier = Modifier.align(Alignment.Center))
            return@GlassPanel
        }
        var epg by remember(ch.id) { mutableStateOf<List<EpgEntry>?>(null) }
        LaunchedEffect(ch.id) { epg = Epg.forChannel(ch) }
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(ch, Modifier.width(110.dp).height(62.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("${ch.number}", color = JC.Accent, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text(ch.displayName, color = JC.Text, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("PROGRAMM", color = JC.TextFaint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(10.dp))
            val list = epg
            when {
                list == null -> Text("EPG wird geladen …", color = JC.TextDim)
                list.isEmpty() -> Text("Für diesen Sender liefert der Anbieter derzeit keine EPG-Daten.", color = JC.TextDim, fontSize = 14.sp)
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list) { e ->
                        val live = e.start <= System.currentTimeMillis() && e.end > System.currentTimeMillis()
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${e.start.hm()} – ${e.end.hm()}", color = if (live) JC.Accent else JC.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                if (live) {
                                    Spacer(Modifier.width(8.dp))
                                    Text("JETZT", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.background(JC.Live, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
                                }
                            }
                            Text(e.title, color = JC.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (live && e.description.isNotBlank()) {
                                Text(e.description, color = JC.TextDim, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            }
                            if (live) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(progress = { e.progress() }, color = JC.Accent, trackColor = Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth().height(3.dp), drawStopIndicator = {})
                            }
                        }
                    }
                }
            }
        }
    }
}

