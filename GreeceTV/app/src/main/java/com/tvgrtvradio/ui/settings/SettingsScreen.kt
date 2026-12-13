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
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.tvgrtvradio.R
import com.tvgrtvradio.data.AppLanguage
import com.tvgrtvradio.data.Settings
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
    val context = LocalContext.current
    var editing by remember { mutableStateOf<UrlTarget?>(null) }
    var pickLanguage by remember { mutableStateOf(false) }
    val language = remember { AppLanguage.current(context) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 4.dp)) }

        header(R.string.section_general)
        item {
            Row(stringResource(R.string.language), languageName(language), onClick = { pickLanguage = true })
        }
        item {
            Toggle(stringResource(R.string.resume_last), stringResource(R.string.resume_last_desc), s.resumeLastChannel) {
                vm.updateSettings { it.copy(resumeLastChannel = !it.resumeLastChannel) }
            }
        }

        header(R.string.section_playback)
        item {
            Toggle(stringResource(R.string.auto_switch), stringResource(R.string.auto_switch_desc), s.autoSwitchStreams) {
                vm.updateSettings { it.copy(autoSwitchStreams = !it.autoSwitchStreams) }
            }
        }
        item {
            Row(stringResource(R.string.stall_timeout), stringResource(R.string.seconds_n, s.stallTimeoutSec), enabled = s.autoSwitchStreams) {
                vm.updateSettings { it.copy(stallTimeoutSec = Settings.STALL_OPTIONS.after(it.stallTimeoutSec)) }
            }
        }
        item {
            Row(stringResource(R.string.info_timeout), stringResource(R.string.seconds_n, s.infoTimeoutSec)) {
                vm.updateSettings { it.copy(infoTimeoutSec = Settings.INFO_OPTIONS.after(it.infoTimeoutSec)) }
            }
        }
        item {
            Toggle(
                stringResource(R.string.invert_zap),
                stringResource(if (s.invertZap) R.string.invert_zap_on else R.string.invert_zap_off),
                s.invertZap,
            ) { vm.updateSettings { it.copy(invertZap = !it.invertZap) } }
        }
        item {
            val labels = listOf(R.string.aspect_169, R.string.aspect_fit, R.string.aspect_zoom, R.string.aspect_fill)
            Row(stringResource(R.string.aspect), stringResource(labels[s.aspectMode.coerceIn(0, 3)])) {
                vm.updateSettings { it.copy(aspectMode = (it.aspectMode + 1) % 4) }
            }
        }

        header(R.string.section_recording)
        item {
            Row(stringResource(R.string.pre_padding), stringResource(R.string.minutes_n, s.prePaddingMin), stringResource(R.string.padding_desc)) {
                vm.updateSettings { it.copy(prePaddingMin = Settings.PRE_OPTIONS.after(it.prePaddingMin)) }
            }
        }
        item {
            Row(stringResource(R.string.post_padding), stringResource(R.string.minutes_n, s.postPaddingMin), stringResource(R.string.padding_desc)) {
                vm.updateSettings { it.copy(postPaddingMin = Settings.POST_OPTIONS.after(it.postPaddingMin)) }
            }
        }
        item {
            val exact = remember { vm.dvrManager.canScheduleExact() }
            Row(stringResource(R.string.exact_alarms), stringResource(if (exact) R.string.exact_on else R.string.exact_off)) {
                if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching {
                    context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
            }
        }
        item {
            val free = remember { vm.dvrManager.freeBytes().bytesText() }
            val dir = remember { vm.dvrManager.recordingsDir.path }
            Row(stringResource(R.string.storage), stringResource(R.string.free_space, free), dir) {}
        }

        header(R.string.section_sources)
        item { Row(stringResource(R.string.tv_playlist), s.tvPlaylistUrl) { editing = UrlTarget.TV } }
        item { Row(stringResource(R.string.radio_playlist), s.radioPlaylistUrl) { editing = UrlTarget.RADIO } }
        item { Row(stringResource(R.string.guide_source), s.guideUrl) { editing = UrlTarget.GUIDE } }
        item { Row(stringResource(R.string.refresh), stringResource(R.string.refresh_desc)) { vm.refresh(force = true) } }

        header(R.string.section_data)
        item { Row(stringResource(R.string.clear_history), stringResource(R.string.clear_history_desc, s.recents.size)) { vm.clearRecents() } }
        item { Row(stringResource(R.string.clear_favorites), stringResource(R.string.clear_favorites_desc, s.favorites.size)) { vm.clearFavorites() } }

        header(R.string.section_about)
        item { Row(stringResource(R.string.shortcuts), stringResource(R.string.shortcuts_desc)) {} }
        item { Row(stringResource(R.string.app_name), stringResource(R.string.about_desc, BuildConfig.VERSION_NAME)) {} }
    }

    editing?.let { target ->
        val (title, value, default) = when (target) {
            UrlTarget.TV -> Triple(R.string.tv_playlist, s.tvPlaylistUrl, PlaylistRepository.DEFAULT_TV_URL)
            UrlTarget.RADIO -> Triple(R.string.radio_playlist, s.radioPlaylistUrl, PlaylistRepository.DEFAULT_RADIO_URL)
            UrlTarget.GUIDE -> Triple(R.string.guide_source, s.guideUrl, Settings.DEFAULT_GUIDE_URL)
        }
        UrlDialog(
            title = stringResource(title), initial = value, default = default,
            onSave = { url ->
                when (target) {
                    UrlTarget.TV -> vm.setPlaylistUrl(MediaKind.TV, url)
                    UrlTarget.RADIO -> vm.setPlaylistUrl(MediaKind.RADIO, url)
                    UrlTarget.GUIDE -> vm.setGuideUrl(url)
                }
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    if (pickLanguage) {
        LanguageDialog(language, onPick = { tag ->
            pickLanguage = false
            (context.findActivity())?.let { AppLanguage.set(it, tag) }
        }, onDismiss = { pickLanguage = false })
    }
}

private enum class UrlTarget { TV, RADIO, GUIDE }

private fun <T> List<T>.after(value: T): T = this[(indexOf(value) + 1).mod(size)]

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

@Composable
private fun languageName(tag: String): String = when (tag) {
    "de" -> stringResource(R.string.language_de)
    "el" -> stringResource(R.string.language_el)
    else -> stringResource(R.string.language_system)
}

private fun androidx.compose.foundation.lazy.LazyListScope.header(title: Int) = item {
    Text(
        stringResource(title).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Accent,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp, start = 16.dp),
    )
}

@Composable
private fun Row(title: String, value: String, description: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    ListItem(
        selected = false, enabled = enabled, onClick = onClick,
        headlineContent = { Text(title) },
        supportingContent = { Text(description ?: value, maxLines = 2) },
        trailingContent = if (description != null) ({ Text(value, style = MaterialTheme.typography.labelLarge) }) else null,
    )
}

@Composable
private fun Toggle(title: String, description: String, checked: Boolean, onToggle: () -> Unit) {
    ListItem(
        selected = false, onClick = onToggle,
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

@Composable
private fun LanguageDialog(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.width(480.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Surface).padding(24.dp)) {
            Text(stringResource(R.string.language), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 12.dp))
            AppLanguage.supported.forEach { tag ->
                ListItem(
                    selected = tag == current,
                    onClick = { onPick(tag) },
                    modifier = if (tag == current) Modifier.focusRequester(focus) else Modifier,
                    headlineContent = { Text(languageName(tag)) },
                    trailingContent = { if (tag == current) Chip("✓", color = Palette.Accent) },
                )
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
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
                Button(onClick = { onSave(text) }) { Text(stringResource(R.string.save)) }
                OutlinedButton(onClick = { onSave(default) }) { Text(stringResource(R.string.restore_default)) }
                OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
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

    // Normalised search keys are built once per list, not on every key press.
    val tvIndex = remember(tv) { vm.channels(MediaKind.TV).map { it to it.name.searchKey() } }
    val radioIndex = remember(radio) { vm.channels(MediaKind.RADIO).map { it to (it.name + " " + (it.genre ?: "")).searchKey() } }
    val progIndex by produceState(emptyList<Triple<Channel, Programme, String>>(), epg, tv) {
        value = withContext(Dispatchers.Default) {
            vm.channels(MediaKind.TV).filter { it.tvgId != null }.flatMap { ch ->
                epg.programmes(ch.tvgId).map { Triple(ch, it, it.title.searchKey()) }
            }
        }
    }
    val tvHits = remember(key, tvIndex) { if (key.length < 2) emptyList() else tvIndex.filter { com.tvgrtvradio.data.Greeklish.matches(it.second, key) }.map { it.first } }
    val radioHits = remember(key, radioIndex) { if (key.length < 2) emptyList() else radioIndex.filter { com.tvgrtvradio.data.Greeklish.matches(it.second, key) }.map { it.first } }
    val progHits = remember(key, progIndex) {
        if (key.length < 3) emptyList() else {
            val now = System.currentTimeMillis()
            progIndex.asSequence().filter { it.second.stop > now && com.tvgrtvradio.data.Greeklish.matches(it.third, key) }
                .map { it.first to it.second }.sortedBy { it.second.start }.take(40).toList()
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            TvTextField(query, { query = it }, Modifier.padding(horizontal = 48.dp).width(640.dp),
                placeholder = stringResource(R.string.search_hint))
        }
        if (tvHits.isNotEmpty()) item { HitRow(stringResource(R.string.search_tv), tvHits, settings.favorites, vm, onPlay) }
        if (radioHits.isNotEmpty()) item { HitRow(stringResource(R.string.search_radio), radioHits, settings.favorites, vm, onPlay) }
        if (progHits.isNotEmpty()) {
            item { Text(stringResource(R.string.search_guide), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 48.dp)) }
            items(progHits, key = { it.second.id }) { (ch, p) ->
                ListItem(
                    selected = false,
                    onClick = { onProgramme(ch, p) },
                    modifier = Modifier.padding(horizontal = 48.dp),
                    leadingContent = { ChannelLogo(ch.logo, ch.name, Modifier.width(80.dp).height(45.dp), padding = 5.dp) },
                    headlineContent = { Text(p.title, maxLines = 1) },
                    supportingContent = { Text("${ch.name} · ${p.start.dayLabel()} ${timeRange(p.start, p.stop)}") },
                    trailingContent = { if (p.isLive(clock)) Chip(stringResource(R.string.chip_live), color = Palette.Live) },
                )
            }
        }
        if (key.length >= 2 && tvHits.isEmpty() && radioHits.isEmpty() && progHits.isEmpty()) {
            item { Text(stringResource(R.string.no_results, query), color = Palette.TextDim, modifier = Modifier.padding(start = 48.dp)) }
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
