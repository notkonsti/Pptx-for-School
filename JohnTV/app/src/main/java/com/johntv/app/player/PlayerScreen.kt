package com.johntv.app.player

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.johntv.app.data.Epg
import com.johntv.app.data.EpgEntry
import com.johntv.app.data.LiveChannel
import com.johntv.app.ui.ChannelLogo
import com.johntv.app.ui.JC
import com.johntv.app.ui.Logo
import com.johntv.app.ui.focusCard
import com.johntv.app.ui.hm
import kotlinx.coroutines.delay

private val Panel = Color(0xFF08101C).copy(alpha = 0.86f)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(a: PlayerActivity) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = a.player
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (a.buffering) {
            CircularProgressIndicator(color = JC.Accent, modifier = Modifier.align(Alignment.Center).size(56.dp))
        }
        a.message?.let { m ->
            Text(m, color = Color.White, fontSize = 22.sp, modifier = Modifier.align(Alignment.Center).padding(top = 120.dp)
                .background(Panel, RoundedCornerShape(12.dp)).padding(horizontal = 22.dp, vertical = 12.dp))
        }

        if (a.isLive) LiveOverlays(a) else VodOverlay(a)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun LiveOverlays(a: PlayerActivity) {
    Box(Modifier.fillMaxSize()) {
        // Nummern-Eingabe (wie beim Receiver oben rechts)
        AnimatedVisibility(a.numberInput.isNotEmpty(), Modifier.align(Alignment.TopEnd).padding(40.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(a.numberInput.padEnd(1, '-'), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.background(Panel, RoundedCornerShape(16.dp)).border(2.dp, JC.Accent, RoundedCornerShape(16.dp))
                    .padding(horizontal = 28.dp, vertical = 6.dp))
        }

        AnimatedVisibility(
            a.showInfo && !a.showList, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            a.current?.let { InfoBar(a, it, a.epg) }
        }

        AnimatedVisibility(
            a.showList, Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally { -it } + fadeIn(), exit = slideOutHorizontally { -it } + fadeOut(),
        ) {
            ChannelListOverlay(a)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InfoBar(a: PlayerActivity, ch: LiveChannel, epg: List<EpgEntry>) {
    var clock by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { clock = System.currentTimeMillis(); delay(1000) } }
    val now = epg.firstOrNull { it.start <= clock && it.end > clock }
    val next = epg.firstOrNull { it.start >= (now?.end ?: clock) }
    val res = a.videoSize?.height?.let { h ->
        when { h >= 2000 -> "UHD"; h >= 1000 -> "FHD"; h >= 700 -> "HD"; h > 0 -> "SD"; else -> null }
    }
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
            .padding(start = 60.dp, end = 60.dp, bottom = 40.dp, top = 80.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp)).padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(110.dp)) {
                Text("${ch.number}", color = JC.Accent, fontSize = 52.sp, fontWeight = FontWeight.Black)
                Text(ch.country?.code?.uppercase() ?: "", color = JC.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            ChannelLogo(ch, Modifier.width(150.dp).height(84.dp))
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.displayName, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    res?.let { Badge(it) }
                    if (ch.hasArchive) Badge("Archiv")
                }
                Text(a.groupName(), color = JC.TextDim, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                if (now != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("JETZT", color = JC.Live, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(70.dp))
                        Text("${now.start.hm()} – ${now.end.hm()}", color = JC.TextDim, fontSize = 15.sp, modifier = Modifier.width(130.dp))
                        Text(now.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    LinearProgressIndicator(progress = { now.progress(clock) }, color = JC.Accent, trackColor = Color.White.copy(alpha = 0.15f),
                        modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)), drawStopIndicator = {})
                    if (now.description.isNotBlank()) {
                        Text(now.description, color = JC.TextDim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Text("Keine Programminformation", color = JC.TextDim, fontSize = 16.sp)
                }
                next?.let {
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Text("DANACH", color = JC.TextFaint, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(70.dp))
                        Text(it.start.hm(), color = JC.TextDim, fontSize = 15.sp, modifier = Modifier.width(130.dp))
                        Text(it.title, color = JC.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.width(24.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMANY).format(java.util.Date(clock)),
                    color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Logo(18)
            }
        }
    }
}

@Composable
private fun Badge(t: String) {
    Spacer(Modifier.width(10.dp))
    Text(t, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
}

@OptIn(UnstableApi::class)
@Composable
private fun ChannelListOverlay(a: PlayerActivity) {
    val (cat, list) = a.groups.getOrNull(a.listGroup) ?: return
    val offset = a.groups.take(a.listGroup).sumOf { it.second.size }
    val state = rememberLazyListState()
    val currentInGroup = (a.index - offset).takeIf { it in list.indices } ?: 0
    val focus = remember(a.listGroup) { FocusRequester() }
    LaunchedEffect(a.listGroup) {
        state.scrollToItem((currentInGroup - 3).coerceAtLeast(0))
        delay(50)
        runCatching { focus.requestFocus() }
    }
    Column(
        Modifier.width(560.dp).fillMaxHeight().background(
            Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.75f)))
        ).padding(24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("◀", color = JC.TextDim, fontSize = 18.sp)
            Text(cat.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            Text("▶", color = JC.TextDim, fontSize = 18.sp)
        }
        Text("${list.size} Sender · ◀ ▶ Kategorie wechseln", color = JC.TextFaint, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(4.dp)) {
            itemsIndexed(list, key = { _, c -> c.id }) { i, ch ->
                var f by remember { mutableStateOf(false) }
                var now by remember(ch.id) { mutableStateOf(Epg.cachedNow(ch)) }
                LaunchedEffect(ch.id) { delay(200); now = Epg.forChannel(ch).firstOrNull { it.start <= System.currentTimeMillis() } }
                val playing = offset + i == a.index
                Row(
                    Modifier.fillMaxWidth().height(64.dp)
                        .then(if (i == currentInGroup) Modifier.focusRequester(focus) else Modifier)
                        .focusCard({ a.select(offset + i) }, zoom = 1.02f, focusedState = { f = it })
                        .background(if (f) JC.Accent.copy(alpha = 0.28f) else if (playing) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${ch.number}", color = if (playing) JC.Accent else JC.TextDim, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(46.dp))
                    ChannelLogo(ch, Modifier.width(72.dp).height(42.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ch.displayName, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        now?.let { Text(it.title, color = JC.TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (playing) Text("▶", color = JC.Live, fontSize = 14.sp)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VodOverlay(a: PlayerActivity) {
    AnimatedVisibility(a.showControls, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
                    .padding(start = 60.dp, end = 60.dp, bottom = 44.dp, top = 120.dp)
            ) {
                Text(a.vodTitle, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                if (a.vodSubtitle.isNotBlank()) Text(a.vodSubtitle, color = JC.TextDim, fontSize = 18.sp)
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (a.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(fmt(a.position), color = Color.White, fontSize = 16.sp)
                    Box(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        LinearProgressIndicator(progress = { a.bufferedFraction.coerceIn(0f, 1f) }, color = Color.White.copy(alpha = 0.3f),
                            trackColor = Color.White.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), drawStopIndicator = {})
                        LinearProgressIndicator(progress = { if (a.duration > 0) a.position.toFloat() / a.duration else 0f }, color = JC.Accent,
                            trackColor = Color.Transparent, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), drawStopIndicator = {})
                    }
                    Text(fmt(a.duration), color = JC.TextDim, fontSize = 16.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text("OK Pause/Weiter · ◀ −10 s · ▶ +30 s (halten = 1 min) · Zurück = Beenden", color = JC.TextFaint, fontSize = 13.sp)
            }
        }
    }
}

private fun fmt(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}
