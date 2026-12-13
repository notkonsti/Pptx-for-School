package com.tvgrtvradio.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.tvgrtvradio.BuildConfig
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.data.PlaylistRepository
import com.tvgrtvradio.epg.Programme
import com.tvgrtvradio.ui.components.ChannelCard
import com.tvgrtvradio.ui.components.ChannelLogo
import com.tvgrtvradio.ui.components.Chip
import com.tvgrtvradio.ui.components.bytesText
import com.tvgrtvradio.ui.components.dayLabel
import com.tvgrtvradio.ui.components.searchKey
import com.tvgrtvradio.ui.components.timeRange
import com.tvgrtvradio.ui.home.HomeViewModel
import com.tvgrtvradio.ui.theme.Palette

@Composable
fun SettingsScreen(vm: HomeViewModel) {
    val s by vm.settings.collectAsState()
    var editing by remember { mutableStateOf<MediaKind?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 12.dp)) }
        item {
            ListItem(
                selected = false, onClick = { vm.setResumeLast(!s.resumeLastChannel) },
                headlineContent = { Text("Start with the last channel") },
                supportingContent = { Text("Open straight into what you watched last, like a cable box") },
                trailingContent = { Switch(checked = s.resumeLastChannel, onCheckedChange = null) },
            )
        }
        item {
            ListItem(
                selected = false, onClick = { editing = MediaKind.TV },
                headlineContent = { Text("TV playlist") },
                supportingContent = { Text(s.tvPlaylistUrl, maxLines = 1) },
            )
        }
        item {
            ListItem(
                selected = false, onClick = { editing = MediaKind.RADIO },
                headlineContent = { Text("Radio playlist") },
                supportingContent = { Text(s.radioPlaylistUrl, maxLines = 1) },
            )
        }
        item {
            ListItem(
                selected = false, onClick = { vm.refresh(force = true) },
                headlineContent = { Text("Refresh channels and guide") },
                supportingContent = { Text("Lists refresh automatically on start; the guide every 6 hours") },
            )
        }
        item {
            ListItem(
                selected = false, onClick = { vm.clearRecents() },
                headlineContent = { Text("Clear watch history") },
                supportingContent = { Text("${s.recents.size} channels in \"Continue watching\"") },
            )
        }
        item {
            ListItem(
                selected = false, onClick = {},
                headlineContent = { Text("Recording storage") },
                supportingContent = { Text("${vm.dvrManager.freeBytes().bytesText()} free · ${vm.dvrManager.recordingsDir.path}", maxLines = 1) },
            )
        }
        item {
            ListItem(
                selected = false, onClick = {},
                headlineContent = { Text("Remote shortcuts") },
                supportingContent = {
                    Text("▲▼ / CH± change channel · OK channel list · hold OK choose stream · 0-9 jump to number · ⏯ pause live TV · ⏪⏩ rewind/skip · ● or red: record · yellow: favourite")
                },
            )
        }
        item {
            ListItem(
                selected = false, onClick = {},
                headlineContent = { Text("About") },
                supportingContent = { Text("Greece TV & Radio ${BuildConfig.VERSION_NAME} · no ads, no tracking") },
            )
        }
    }

    editing?.let { kind ->
        UrlDialog(
            title = if (kind == MediaKind.TV) "TV playlist (M3U)" else "Radio playlist (M3U)",
            initial = if (kind == MediaKind.TV) s.tvPlaylistUrl else s.radioPlaylistUrl,
            default = if (kind == MediaKind.TV) PlaylistRepository.DEFAULT_TV_URL else PlaylistRepository.DEFAULT_RADIO_URL,
            onSave = { vm.setPlaylistUrl(kind, it); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun UrlDialog(title: String, initial: String, default: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.width(720.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Surface).padding(28.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            TvTextField(text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), KeyboardType.Uri)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onSave(text) }) { Text("Save") }
                OutlinedButton(onClick = { onSave(default) }) { Text("Restore default") }
                OutlinedButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
fun TvTextField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, type: KeyboardType = KeyboardType.Text, placeholder: String = "") {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Palette.TextPrimary, fontSize = 18.sp),
        cursorBrush = SolidColor(Palette.Accent),
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Done),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(Palette.SurfaceHigh)
            .border(BorderStroke(2.dp, if (focused) Color.White else Color.Transparent), RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(placeholder, color = Palette.TextFaint, fontSize = 18.sp)
            inner()
        },
    )
}

/** Searches channels, stations and the programme guide. */
@Composable
fun SearchScreen(vm: HomeViewModel, onPlay: (Channel) -> Unit, onProgramme: (Channel, Programme) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val settings by vm.settings.collectAsState()
    val epg by vm.epg.collectAsState()
    val clock by vm.clock.collectAsState()
    val tv by vm.tv.collectAsState()
    val radio by vm.radio.collectAsState()
    val key = query.trim().searchKey()

    val tvHits = remember(key, tv) { if (key.length < 2) emptyList() else vm.channels(MediaKind.TV).filter { key in it.name.searchKey() } }
    val radioHits = remember(key, radio) { if (key.length < 2) emptyList() else vm.channels(MediaKind.RADIO).filter { key in it.name.searchKey() || key in (it.genre ?: "").searchKey() } }
    val progHits = remember(key, epg, tv) {
        if (key.length < 3) emptyList() else {
            val channels = vm.channels(MediaKind.TV).filter { it.tvgId != null }
            channels.flatMap { ch -> epg.programmes(ch.tvgId).filter { it.stop > clock && key in it.title.searchKey() }.map { ch to it } }
                .sortedBy { it.second.start }.take(40)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            TvTextField(query, { query = it }, Modifier.padding(horizontal = 48.dp).width(640.dp),
                placeholder = "Search channels, stations and programmes")
        }
        if (tvHits.isNotEmpty()) item { HitRow("TV channels", tvHits, settings.favorites, vm, onPlay) }
        if (radioHits.isNotEmpty()) item { HitRow("Radio stations", radioHits, settings.favorites, vm, onPlay) }
        if (progHits.isNotEmpty()) {
            item { Text("On the guide", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 48.dp)) }
            items(progHits, key = { it.second.id }) { (ch, p) ->
                ListItem(
                    selected = false,
                    onClick = { onProgramme(ch, p) },
                    modifier = Modifier.padding(horizontal = 48.dp),
                    leadingContent = { ChannelLogo(ch.logo, ch.name, Modifier.width(80.dp).height(45.dp), padding = 5.dp) },
                    headlineContent = { Text(p.title, maxLines = 1) },
                    supportingContent = { Text("${ch.name} · ${p.start.dayLabel()} ${timeRange(p.start, p.stop)}") },
                    trailingContent = { if (p.isLive(clock)) Chip("LIVE", color = Palette.Live) },
                )
            }
        }
        if (key.length >= 2 && tvHits.isEmpty() && radioHits.isEmpty() && progHits.isEmpty()) {
            item { Text("No results for \"$query\"", color = Palette.TextDim, modifier = Modifier.padding(start = 48.dp)) }
        }
    }
}

@Composable
private fun HitRow(title: String, list: List<Channel>, favorites: Set<String>, vm: HomeViewModel, onPlay: (Channel) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 48.dp, bottom = 12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            items(list, key = { it.id }) { ch ->
                ChannelCard(ch, ch.id in favorites, false, null, null, { onPlay(ch) }, { vm.toggleFavorite(ch.id) }, {})
            }
        }
    }
}
