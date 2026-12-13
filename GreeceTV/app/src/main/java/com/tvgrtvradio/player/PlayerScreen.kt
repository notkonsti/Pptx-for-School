package com.tvgrtvradio.player

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.tvgrtvradio.ui.components.hhmm
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.tvgrtvradio.R
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.dvr.RecStatus
import com.tvgrtvradio.epg.EpgData
import com.tvgrtvradio.ui.components.ChannelLogo
import com.tvgrtvradio.ui.components.Chip
import com.tvgrtvradio.ui.components.NowNext
import com.tvgrtvradio.ui.components.RecDot
import com.tvgrtvradio.ui.theme.Palette
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(vm: PlayerViewModel, onExit: () -> Unit) {
    val s by vm.state.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val epg by vm.epg.collectAsState()
    val dvr by vm.dvr.collectAsState()
    val channel = s.channel
    val clock = System.currentTimeMillis() + 0 * s.behindLiveMs // recomposes with the 1 s ticker
    val recording = channel != null && dvr.recordings.any { it.channelId == channel.id && it.status == RecStatus.RECORDING }

    // Watch for "no internet rights" slates: static, non-black picture for 45 s.
    val playerViewRef = remember { arrayOfNulls<PlayerView>(1) }
    val detector = remember { SlateDetector() }
    LaunchedEffect(channel?.id, s.streamIndex, s.web) {
        detector.reset()
        vm.setSlate(false)
        if (channel?.kind != MediaKind.TV || s.web != null) return@LaunchedEffect
        while (true) {
            delay(5_000)
            val surface = playerViewRef[0]?.videoSurfaceView as? android.view.SurfaceView ?: continue
            val playing = vm.player.isPlaying
            vm.setSlate(playing && detector.check(surface, System.currentTimeMillis()))
        }
    }

    BackHandler {
        when {
            s.showStreams -> vm.setStreamsVisible(false)
            s.showList -> vm.setListVisible(false)
            else -> onExit()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(false)
                    isFocusable = false
                    player = vm.player
                    playerViewRef[0] = this
                }
            },
            update = {
                // Page mode: hide the native video surface so it can't cover the web player.
                it.visibility = if (s.web?.sniff == false) android.view.View.INVISIBLE else android.view.View.VISIBLE
                it.resizeMode = when (prefs.aspectMode) {
                    1 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    // 0 = 16:9 (the view itself is 16:9, the picture fills it), 3 = stretch to screen
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
            },
            onRelease = { it.player = null },
            modifier = if (prefs.aspectMode == 0) {
                Modifier.align(Alignment.Center).aspectRatio(16f / 9f)
            } else Modifier.fillMaxSize(),
        )

        // Web sources: invisible behind the black video surface while digging, on top in page mode.
        val web = s.web
        if (web != null) {
            WebLayer(
                session = web,
                onFound = vm::onWebStreamFound,
                modifier = Modifier.fillMaxSize().then(if (web.sniff) Modifier.alpha(0.01f) else Modifier),
            )
        }

        if (channel?.kind == MediaKind.RADIO) RadioArt(channel, s.nowPlaying)

        if (s.buffering && s.error == null && channel != null && s.web?.sniff != false) {
            Column(Modifier.align(Alignment.Center).padding(bottom = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (channel.kind == MediaKind.TV && !s.showInfo) {
                    ChannelLogo(channel.logo, channel.name, Modifier.size(width = 220.dp, height = 124.dp), padding = 18.dp, overlay = true)
                    Spacer(Modifier.height(16.dp))
                }
                Text(stringResource(R.string.tuning), color = Palette.TextDim)
            }
        }

        s.error?.let { err ->
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(16.dp)).background(Palette.Surface.copy(alpha = 0.92f)).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(channel?.name.orEmpty(), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(err, color = Palette.TextDim)
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(if ((channel?.streams?.size ?: 0) > 1) R.string.error_hint_streams else R.string.error_hint),
                    style = MaterialTheme.typography.labelMedium, color = Palette.TextFaint,
                )
            }
        }

        AnimatedVisibility(
            visible = (s.showInfo || s.paused) && channel != null && !s.showList && !s.showStreams,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (channel != null) InfoBanner(channel, s, channel.id in favorites, recording, epg, clock)
        }

        if (s.digits.isNotEmpty()) {
            Text(
                s.digits,
                fontSize = 64.sp,
                color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(40.dp)
                    .clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }

        if (s.slate && channel != null && !s.showList && !s.showStreams) {
            val next = epg.next(channel.tvgId, clock)
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 40.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 28.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.slate_title), style = MaterialTheme.typography.titleMedium)
                next?.let {
                    Text(stringResource(R.string.slate_next, it.title, it.start.hhmm()), style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
                }
                Text(stringResource(R.string.slate_hint), style = MaterialTheme.typography.labelMedium, color = Palette.TextFaint)
            }
        }

        s.message?.let {
            Text(
                it,
                color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp)
                    .clip(RoundedCornerShape(24.dp)).background(Palette.SurfaceHigh.copy(alpha = 0.95f)).padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }

        AnimatedVisibility(
            visible = s.showList,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
        ) {
            ChannelList(s.channels, channel, favorites, epg, clock, vm::select)
        }

        AnimatedVisibility(
            visible = s.showStreams && channel != null,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            if (channel != null) StreamPicker(channel, s.streamIndex, s.failedStreams, vm::qualityLabel, vm::chooseStream)
        }
    }
}

@Composable
private fun InfoBanner(channel: Channel, s: PlayerUiState, favorite: Boolean, recording: Boolean, epg: EpgData, clock: Long) {
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.95f))))
            .padding(start = 56.dp, end = 56.dp, top = 72.dp, bottom = 40.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel.logo, channel.name, Modifier.size(width = 160.dp, height = 90.dp), padding = 10.dp, overlay = true)
            Spacer(Modifier.width(28.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(channel.number.toString(), style = MaterialTheme.typography.headlineSmall, color = Palette.Accent)
                    Text(channel.name, style = MaterialTheme.typography.headlineSmall)
                    if (favorite) Icon(painterResource(R.drawable.ic_star), null, tint = Palette.Gold, modifier = Modifier.size(20.dp))
                    if (recording) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecDot(); Text(stringResource(R.string.chip_rec), style = MaterialTheme.typography.labelLarge, color = Palette.Record)
                    }
                    when {
                        s.paused -> Chip(stringResource(R.string.chip_paused), color = Palette.SurfaceHigh)
                        s.behindLiveMs > 30_000 -> Chip("−${s.behindLiveMs / 60_000}:${((s.behindLiveMs / 1000) % 60).toString().padStart(2, '0')}", color = Palette.SurfaceHigh)
                        s.error != null -> Unit
                        else -> Chip(stringResource(R.string.chip_live), color = Palette.Live)
                    }
                    s.quality?.let { Chip(it) }
                    if (channel.streams.size > 1) Chip(stringResource(R.string.stream_of, s.streamIndex + 1, channel.streams.size))
                }
                if (channel.kind == MediaKind.TV) {
                    val now = epg.at(channel.tvgId, clock)
                    val next = epg.next(channel.tvgId, clock)
                    if (now != null || next != null) NowNext(now, next, clock)
                    else Text(channel.group, color = Palette.TextDim)
                } else {
                    Text(s.nowPlaying ?: channel.genre ?: channel.group, color = Palette.TextDim, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StreamPicker(
    channel: Channel,
    current: Int,
    failed: Set<Int>,
    qualityOf: (com.tvgrtvradio.data.StreamSpec) -> String?,
    onChoose: (Int) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { focus.requestFocus() } }
    Column(
        Modifier.width(480.dp).fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.95f))))
            .padding(top = 32.dp, start = 20.dp, end = 20.dp),
    ) {
        Text(stringResource(R.string.streams), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 12.dp))
        Text(channel.name, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim, modifier = Modifier.padding(start = 12.dp, bottom = 16.dp))
        channel.streams.forEachIndexed { i, spec ->
            Surface(
                onClick = { onChoose(i) },
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(vertical = 2.dp)
                    .then(if (i == current) Modifier.focusRequester(focus) else Modifier),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (i == current) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                    focusedContainerColor = Color.White.copy(alpha = 0.92f), focusedContentColor = Color(0xFF0A0F1E),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
            ) {
                if (i == current) {
                    Box(Modifier.align(Alignment.CenterStart).width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Accent))
                }
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.stream_n, i + 1), style = MaterialTheme.typography.titleSmall)
                        Text(listOfNotNull(spec.source, qualityOf(spec), spec.kindLabel, spec.host).joinToString(" · "), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    when {
                        i == current -> Chip(stringResource(R.string.chip_playing), color = Palette.Live)
                        i in failed -> Chip(stringResource(R.string.chip_unavailable), color = Palette.SurfaceHigh, textColor = Palette.Record)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.streams_footer),
            style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint, modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun RadioArt(channel: Channel, nowPlaying: String?) {
    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF1B2C55), Palette.Background), radius = 1400f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ChannelLogo(channel.logo, channel.name, Modifier.size(280.dp), padding = 28.dp)
            Spacer(Modifier.height(28.dp))
            Text(channel.name, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(8.dp))
            Text(nowPlaying ?: listOfNotNull(channel.genre, channel.group).joinToString(" · "),
                style = MaterialTheme.typography.titleLarge, color = Palette.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChannelList(
    channels: List<Channel>,
    current: Channel?,
    favorites: Set<String>,
    epg: EpgData,
    clock: Long,
    onSelect: (Channel) -> Unit,
) {
    val listState = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val index = channels.indexOfFirst { it.id == current?.id }.coerceAtLeast(0)
    LaunchedEffect(Unit) {
        listState.scrollToItem((index - 3).coerceAtLeast(0))
        delay(50)
        runCatching { focus.requestFocus() }
    }
    Column(
        Modifier.width(520.dp).fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.75f))))
            .padding(top = 32.dp),
    ) {
        Text(stringResource(R.string.channels), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 32.dp, bottom = 12.dp))
        LazyColumn(state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            itemsIndexed(channels, key = { _, c -> c.id }) { i, ch ->
                val now = epg.at(ch.tvgId, clock)
                Surface(
                    onClick = { onSelect(ch) },
                    modifier = Modifier.fillMaxWidth().height(64.dp).padding(vertical = 2.dp)
                        .then(if (i == index) Modifier.focusRequester(focus) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (ch.id == current?.id) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                        focusedContainerColor = Color.White.copy(alpha = 0.92f), focusedContentColor = Color(0xFF0A0F1E),
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                ) {
                    if (ch.id == current?.id) {
                        Box(Modifier.align(Alignment.CenterStart).width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Accent))
                    }
                    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(ch.number.toString(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(40.dp))
                        ChannelLogo(ch.logo, ch.name, Modifier.size(width = 64.dp, height = 40.dp), padding = 4.dp, overlay = true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(now?.title ?: ch.group, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (ch.id in favorites) Icon(painterResource(R.drawable.ic_star), null, tint = Palette.Gold, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
