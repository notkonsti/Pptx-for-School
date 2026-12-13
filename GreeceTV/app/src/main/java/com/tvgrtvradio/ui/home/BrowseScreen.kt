package com.tvgrtvradio.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import com.tvgrtvradio.data.M3uParser
import com.tvgrtvradio.ui.components.ProgressBar
import com.tvgrtvradio.ui.components.RecDot
import com.tvgrtvradio.ui.components.hhmm
import com.tvgrtvradio.ui.components.timeRange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.tvgrtvradio.R
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.ChannelGroup
import com.tvgrtvradio.data.LoadState
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.data.grouped
import com.tvgrtvradio.dvr.RecStatus
import com.tvgrtvradio.epg.Programme
import com.tvgrtvradio.ui.components.ChannelCard
import com.tvgrtvradio.ui.components.ChannelLogo
import com.tvgrtvradio.ui.components.Chip
import com.tvgrtvradio.ui.components.NowNext
import com.tvgrtvradio.ui.theme.Palette

@Composable
fun BrowseScreen(kind: MediaKind, vm: HomeViewModel, onPlay: (Channel) -> Unit, onProgramme: (Channel, Programme) -> Unit) {
    val load by (if (kind == MediaKind.TV) vm.tv else vm.radio).collectAsState()
    when (val s = load) {
        LoadState.Loading -> Centered { Text(stringResource(R.string.loading_channels), color = Palette.TextDim) }
        is LoadState.Failed -> Centered {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.load_failed), style = MaterialTheme.typography.titleLarge)
                Text(s.message, color = Palette.TextDim)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { vm.refresh() }) { Text(stringResource(R.string.try_again)) }
            }
        }
        is LoadState.Ready -> BrowseContent(kind, s.channels, vm, onPlay)
    }
}

@Composable
private fun BrowseContent(kind: MediaKind, channels: List<Channel>, vm: HomeViewModel, onPlay: (Channel) -> Unit) {
    val settings by vm.settings.collectAsState()
    val epg by vm.epg.collectAsState()
    val clock by vm.clock.collectAsState()
    val dvr by vm.dvr.collectAsState()

    val byId = remember(channels) { channels.associateBy { it.id } }
    val continueTitle = stringResource(R.string.row_continue)
    val favoritesTitle = stringResource(R.string.row_favorites)
    // Groups in the user's order (ΠΑΝΕΛΛΑΔΙΚΑ, ΠΕΡΙΦΕΡΕΙΑΚΑ, ΔΙΑΔΙΚΤΥΑΚΑ, ΤΑΙΝΙΕΣ, …), then favourites and history.
    val groups: List<ChannelGroup> = remember(channels, settings.recents, settings.favorites, continueTitle) {
        buildList {
            addAll(channels.grouped().sortedBy { M3uParser.groupRank(it.title) })
            channels.filter { it.id in settings.favorites }.takeIf { it.isNotEmpty() }?.let { add(ChannelGroup(favoritesTitle, it)) }
            settings.recents.mapNotNull(byId::get).filter { it.kind == kind }.takeIf { it.isNotEmpty() }
                ?.let { add(ChannelGroup(continueTitle, it)) }
        }
    }
    if (groups.isEmpty()) return
    var selected by rememberSaveable(kind) { mutableIntStateOf(0) }
    val group = groups[selected.coerceIn(0, groups.lastIndex)]
    val recordingIds = remember(dvr) { dvr.recordings.filter { it.status == RecStatus.RECORDING }.map { it.channelId }.toSet() }
    val listState = rememberLazyListState()
    LaunchedEffect(group.title) { listState.scrollToItem(0) }

    Row(Modifier.fillMaxSize()) {
        // Left: groups. Focusing a group shows its channels; ▶ moves into the list.
        LazyColumn(
            // ◀ from the channel list returns to the selected group, not to the group next to the row.
            Modifier.width(280.dp).fillMaxHeight().focusRestorer(),
            contentPadding = PaddingValues(start = 40.dp, end = 12.dp, top = 12.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(groups, key = { _, g -> g.title }) { i, g ->
                Surface(
                    onClick = { selected = i },
                    modifier = Modifier.fillMaxWidth().height(52.dp).onFocusChanged { if (it.isFocused) selected = i },
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (g.title == group.title) Color.White.copy(alpha = 0.10f) else Color.Transparent,
                        contentColor = Palette.TextPrimary,
                        focusedContainerColor = Color.White,
                        focusedContentColor = Color(0xFF0A0F1E),
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(g.channels.size.toString(), style = MaterialTheme.typography.labelMedium, color = LocalContentColor.current.copy(alpha = 0.6f))
                    }
                }
            }
        }
        // Right: the group's channels as a vertical list with now / next.
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(start = 8.dp, end = 48.dp, top = 12.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(group.channels, key = { group.title + it.id }) { ch ->
                ChannelRow(
                    channel = ch,
                    favorite = ch.id in settings.favorites,
                    recording = ch.id in recordingIds,
                    epg = epg,
                    clock = clock,
                    onClick = { onPlay(ch) },
                    onLongClick = { vm.toggleFavorite(ch.id) },
                )
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    favorite: Boolean,
    recording: Boolean,
    epg: com.tvgrtvradio.epg.EpgData,
    clock: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val tv = channel.kind == MediaKind.TV
    val now = if (tv) epg.at(channel.tvgId, clock) else null
    val next = if (tv) epg.next(channel.tvgId, clock) else null
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().height(if (tv) 96.dp else 72.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Palette.Surface.copy(alpha = 0.55f),
            contentColor = Palette.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color(0xFF0A0F1E),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(channel.number.toString(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(44.dp))
            ChannelLogo(channel.logo, channel.name, Modifier.size(width = 112.dp, height = 63.dp), padding = 6.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(channel.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (favorite) Icon(painterResource(R.drawable.ic_star), null, tint = Palette.Gold, modifier = Modifier.size(16.dp))
                    if (recording) RecDot()
                }
                val dim = LocalContentColor.current.copy(alpha = 0.7f)
                if (now != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(now.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(timeRange(now.start, now.stop), style = MaterialTheme.typography.bodySmall, color = dim)
                    }
                    ProgressBar(now.progress(clock), Modifier.fillMaxWidth(0.7f))
                    next?.let {
                        Text("${it.start.hhmm()}  ${it.title}", style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Text(channel.genre ?: channel.group, style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Hero(focused: androidx.compose.runtime.State<Channel?>, fallback: Channel?, epg: com.tvgrtvradio.epg.EpgData, clock: Long) {
    val channel = focused.value ?: fallback
    Row(
        Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 48.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (channel == null) return@Row
        ChannelLogo(channel.logo, channel.name, Modifier.size(width = 252.dp, height = 142.dp), padding = 22.dp)
        Spacer(Modifier.size(32.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(channel.name, style = MaterialTheme.typography.displaySmall)
                Chip(channel.number.toString().padStart(3, '0'))
            }
            Text(listOfNotNull(channel.group, channel.genre).joinToString(" · "), color = Palette.TextDim)
            if (channel.kind == MediaKind.TV) {
                NowNext(epg.at(channel.tvgId, clock), epg.next(channel.tvgId, clock), clock)
            } else {
                Text(stringResource(R.string.radio_hint), style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint)
            }
        }
    }
}

@Composable
fun Centered(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().background(Palette.Background.copy(alpha = 0f)), contentAlignment = Alignment.Center) { content() }

private const val FIRST_GROUP = "ΠΑΝΕΛΛΑΔΙΚΑ"
