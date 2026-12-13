package com.tvgrtvradio.ui.home

import androidx.compose.foundation.background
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
    // Read only by the hero, so moving between cards doesn't recompose every row.
    val focused = remember { mutableStateOf<Channel?>(null) }

    val byId = remember(channels) { channels.associateBy { it.id } }
    val continueTitle = stringResource(R.string.row_continue)
    val favoritesTitle = stringResource(R.string.row_favorites)
    val rows: List<ChannelGroup> = remember(channels, settings.recents, settings.favorites, continueTitle) {
        val groups = channels.grouped()
        // ΠΑΝΕΛΛΑΔΙΚΑ (the national channels) always comes first, before history and favourites.
        val (national, others) = groups.partition { it.title.trim().equals(FIRST_GROUP, ignoreCase = true) }
        buildList {
            addAll(national)
            settings.recents.mapNotNull(byId::get).takeIf { it.isNotEmpty() }?.let { add(ChannelGroup(continueTitle, it)) }
            channels.filter { it.id in settings.favorites }.takeIf { it.isNotEmpty() }?.let { add(ChannelGroup(favoritesTitle, it)) }
            addAll(others)
        }
    }
    val recordingIds = remember(dvr) { dvr.recordings.filter { it.status == RecStatus.RECORDING }.map { it.channelId }.toSet() }

    Column(Modifier.fillMaxSize()) {
        Hero(focused, rows.firstOrNull()?.channels?.firstOrNull(), epg, clock)
        LazyColumn(
            contentPadding = PaddingValues(bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            items(rows, key = { it.title }) { row ->
                Column {
                    Text(
                        row.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 48.dp, bottom = 12.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        items(row.channels, key = { row.title + it.id }) { ch ->
                            val now = epg.at(ch.tvgId, clock)
                            ChannelCard(
                                channel = ch,
                                favorite = ch.id in settings.favorites,
                                recording = ch.id in recordingIds,
                                nowTitle = now?.title,
                                progress = now?.progress(clock),
                                onClick = { onPlay(ch) },
                                onLongClick = { vm.toggleFavorite(ch.id) },
                                onFocused = { focused.value = ch },
                            )
                        }
                    }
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
