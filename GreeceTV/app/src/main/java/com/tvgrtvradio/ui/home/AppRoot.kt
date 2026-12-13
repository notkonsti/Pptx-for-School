package com.tvgrtvradio.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Tab
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import com.tvgrtvradio.R
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.dvr.RecStatus
import com.tvgrtvradio.epg.Programme
import com.tvgrtvradio.ui.components.ProgrammeDialog
import com.tvgrtvradio.ui.guide.GuideScreen
import com.tvgrtvradio.ui.recordings.RecordingsScreen
import com.tvgrtvradio.ui.settings.SearchScreen
import com.tvgrtvradio.ui.settings.SettingsScreen
import com.tvgrtvradio.ui.theme.Palette

private enum class Tab(val title: Int, val icon: Int) {
    LIVE(R.string.tab_live, R.drawable.ic_tv),
    VOD(R.string.tab_vod, R.drawable.ic_movie),
    GUIDE(R.string.tab_guide, R.drawable.ic_guide),
    RADIO(R.string.tab_radio, R.drawable.ic_radio),
    RECORDINGS(R.string.tab_recordings, R.drawable.ic_record),
    SEARCH(R.string.tab_search, R.drawable.ic_search),
    SETTINGS(R.string.tab_settings, R.drawable.ic_settings),
}

@Composable
fun AppRoot(
    vm: HomeViewModel,
    onPlay: (Channel) -> Unit,
    onPlayFile: (String) -> Unit,
    onPlayVod: (List<com.tvgrtvradio.vod.VodEpisode>, Int) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf<Pair<Channel, Programme>?>(null) }
    val openProgramme: (Channel, Programme) -> Unit = { c, p -> sheet = c to p }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color0, Palette.Background))),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 24.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Greece", style = MaterialTheme.typography.titleLarge, color = Palette.TextPrimary)
            Text(" TV", style = MaterialTheme.typography.titleLarge, color = Palette.Accent)
            Spacer(Modifier.width(32.dp))
            TabRow(selectedTabIndex = tab) {
                Tab.entries.forEachIndexed { i, t ->
                    Tab(selected = tab == i, onFocus = { tab = i }) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(painterResource(t.icon), null, Modifier.size(16.dp))
                            Text(stringResource(t.title), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            when (Tab.entries[tab]) {
                Tab.LIVE -> BrowseScreen(MediaKind.TV, vm, onPlay, openProgramme)
                Tab.VOD -> com.tvgrtvradio.ui.vod.VodScreen(onPlayVod)
                Tab.GUIDE -> GuideScreen(vm, onPlay, openProgramme)
                Tab.RADIO -> BrowseScreen(MediaKind.RADIO, vm, onPlay, openProgramme)
                Tab.RECORDINGS -> RecordingsScreen(vm, onPlayFile)
                Tab.SEARCH -> SearchScreen(vm, onPlay, openProgramme)
                Tab.SETTINGS -> SettingsScreen(vm)
            }
        }
    }

    sheet?.let { (channel, programme) ->
        val clock by vm.clock.collectAsState()
        val dvr by vm.dvr.collectAsState()
        val recording = dvr.recordings.firstOrNull { it.programmeId == programme.id && it.status != RecStatus.CANCELLED }
        val rule = dvr.rules.firstOrNull { it.channelId == channel.id && it.title.equals(programme.title, true) }
        ProgrammeDialog(
            channel = channel, programme = programme, clock = clock, recording = recording, seriesRule = rule,
            onWatch = { sheet = null; onPlay(channel) },
            onRecord = { vm.record(channel, programme) },
            onCancelRecording = { recording?.let { vm.cancelRecording(it.id) } },
            onRecordSeries = { vm.recordSeries(channel, programme) },
            onCancelSeries = { rule?.let { vm.removeSeries(it.id) } },
            onDismiss = { sheet = null },
        )
    }
}

private val Color0 = androidx.compose.ui.graphics.Color(0xFF0E1830)
