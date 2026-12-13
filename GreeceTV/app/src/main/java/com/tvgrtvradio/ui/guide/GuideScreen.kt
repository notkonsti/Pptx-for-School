package com.tvgrtvradio.ui.guide

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.tvgrtvradio.R
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.LoadState
import com.tvgrtvradio.dvr.RecStatus
import com.tvgrtvradio.epg.EpgData
import com.tvgrtvradio.epg.Programme
import com.tvgrtvradio.ui.components.ChannelLogo
import com.tvgrtvradio.ui.components.Chip
import com.tvgrtvradio.ui.components.RecDot
import com.tvgrtvradio.ui.components.dayLabel
import com.tvgrtvradio.ui.components.hhmm
import com.tvgrtvradio.ui.components.minutesText
import com.tvgrtvradio.ui.components.timeRange
import com.tvgrtvradio.ui.home.Centered
import com.tvgrtvradio.ui.home.HomeViewModel
import com.tvgrtvradio.ui.theme.Palette

private val DP_PER_MIN: Dp = 6.dp
private val ROW_HEIGHT = 56.dp
private val CHANNEL_COL = 236.dp
private const val SLOT_MS = 30 * 60_000L
private const val GAP_CHUNK_MS = 60 * 60_000L
private const val MAX_AHEAD_MS = 5 * 24 * 60 * 60_000L
private const val HOUR_MS = 60 * 60_000L
private const val RENDER_BEHIND_H = 3
private const val RENDER_AHEAD_H = 8

private enum class Filter(val label: Int) { GUIDE(R.string.filter_listings), FAVOURITES(R.string.filter_favorites), ALL(R.string.filter_all) }

/** A guide cell: a real programme or filler for times without listings. */
private data class Cell(val start: Long, val stop: Long, val programme: Programme?)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun GuideScreen(vm: HomeViewModel, onPlay: (Channel) -> Unit, onProgramme: (Channel, Programme) -> Unit) {
    val load by vm.tv.collectAsState()
    val epg by vm.epg.collectAsState()
    val clock by vm.clock.collectAsState()
    val settings by vm.settings.collectAsState()
    val dvr by vm.dvr.collectAsState()
    var filter by rememberSaveable { mutableStateOf(Filter.GUIDE) }
    // Read only inside InfoPanel, so moving the focus doesn't recompose the whole grid.
    val focus = remember { mutableStateOf<Pair<Channel, Cell>?>(null) }

    val all = (load as? LoadState.Ready)?.channels
    if (all == null) { Centered { Text(stringResource(R.string.loading_channels), color = Palette.TextDim) }; return }
    if (epg.isEmpty) { Centered { Text(stringResource(R.string.loading_guide), color = Palette.TextDim) }; return }

    val channels = remember(all, epg, filter, settings.favorites) {
        when (filter) {
            Filter.GUIDE -> all.filter { epg.programmes(it.tvgId).isNotEmpty() }
            Filter.FAVOURITES -> all.filter { it.id in settings.favorites }
            Filter.ALL -> all
        }
    }

    // Window: from the half hour before now to the end of the available listings.
    val windowStart = remember(epg.loadedAt) { (System.currentTimeMillis() / SLOT_MS) * SLOT_MS - SLOT_MS }
    val windowEnd = remember(epg.loadedAt) {
        val last = epg.byChannel.values.maxOfOrNull { l -> l.lastOrNull()?.stop ?: 0L } ?: 0L
        last.coerceIn(windowStart + 6 * 60 * 60_000L, windowStart + MAX_AHEAD_MS)
    }
    val totalWidth = DP_PER_MIN * ((windowEnd - windowStart) / 60_000f)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(windowStart) {
        val px = with(density) { (DP_PER_MIN * ((System.currentTimeMillis() - windowStart - 15 * 60_000L).coerceAtLeast(0) / 60_000f)).toPx() }
        scroll.scrollTo(px.toInt())
    }
    val booked = remember(dvr) {
        dvr.recordings.filter { it.status == RecStatus.SCHEDULED || it.status == RecStatus.RECORDING }
            .mapNotNull { it.programmeId }.toSet()
    }

    // Horizontal virtualisation: only cells near the visible hours are composed.
    // The bucket changes once per scrolled hour, not on every pixel.
    val pxPerHour = with(density) { (DP_PER_MIN * 60f).toPx() }
    val hourBucket by remember(pxPerHour) { derivedStateOf { (scroll.value / pxPerHour).toInt() } }
    val renderFrom = windowStart + (hourBucket - RENDER_BEHIND_H).coerceAtLeast(0) * HOUR_MS
    val renderTo = minOf(windowEnd, windowStart + (hourBucket + RENDER_AHEAD_H) * HOUR_MS)

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth()) {
            InfoPanel(focus, clock)
            Row(
                Modifier.align(Alignment.TopEnd).padding(end = 48.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Filter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }) {
                        Text(stringResource(f.label), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        TimeRuler(windowStart, renderFrom, renderTo, totalWidth, scroll, clock)
        if (channels.isEmpty()) {
            Centered { Text(stringResource(R.string.no_channels_filter), color = Palette.TextDim) }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            items(channels, key = { it.id }) { ch ->
                GuideRow(
                    channel = ch, epg = epg, windowStart = windowStart, windowEnd = windowEnd,
                    renderFrom = renderFrom, renderTo = renderTo,
                    totalWidth = totalWidth, scroll = scroll, clock = clock, booked = booked,
                    onPlay = { onPlay(ch) },
                    onCell = { cell ->
                        val p = cell.programme
                        if (p != null) onProgramme(ch, p) else if (clock in cell.start until cell.stop) onPlay(ch)
                    },
                    onFocusCell = { focus.value = ch to it },
                )
            }
        }
    }
}

@Composable
private fun InfoPanel(focusState: State<Pair<Channel, Cell>?>, clock: Long) {
    Column(Modifier.fillMaxWidth().height(96.dp).padding(start = 48.dp, end = 440.dp, top = 4.dp, bottom = 4.dp)) {
        val (channel, cell) = focusState.value ?: run {
            Text(stringResource(R.string.guide_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.guide_hint),
                color = Palette.TextDim, style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        val p = cell.programme
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(p?.title ?: channel.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (p?.isLive(clock) == true) Chip(stringResource(R.string.chip_live), color = Palette.Live)
            p?.rating?.let { Chip(it) }
            p?.category?.let { Chip(it) }
        }
        Text(
            "${channel.number} ${channel.name} · ${cell.start.dayLabel()} ${timeRange(cell.start, cell.stop)}" +
                (p?.let { " · ${it.durationMs.minutesText()}" } ?: ""),
            color = Palette.TextDim, style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            p?.description ?: stringResource(R.string.no_listings_slot),
            color = Palette.TextFaint, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TimeRuler(start: Long, from: Long, end: Long, totalWidth: Dp, scroll: ScrollState, clock: Long) {
    Row(Modifier.fillMaxWidth().height(28.dp)) {
        Box(Modifier.width(CHANNEL_COL + 48.dp).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            Text(clock.dayLabel() + "  " + clock.hhmm(), style = MaterialTheme.typography.labelLarge,
                color = Palette.Accent, modifier = Modifier.padding(start = 48.dp))
        }
        Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll, enabled = false)) {
            Box(Modifier.width(totalWidth).fillMaxHeight()) {
                var t = start + ((from - start) / SLOT_MS) * SLOT_MS
                while (t < end) {
                    val x = DP_PER_MIN * ((t - start) / 60_000f)
                    val midnight = t.hhmm() == "00:00"
                    Text(
                        if (midnight) "${t.dayLabel()} 00:00" else t.hhmm(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (midnight) Palette.Gold else Palette.TextDim,
                        modifier = Modifier.offset(x = x + 6.dp).align(Alignment.CenterStart),
                    )
                    t += SLOT_MS
                }
            }
        }
    }
}

@Composable
private fun GuideRow(
    channel: Channel,
    epg: EpgData,
    windowStart: Long,
    windowEnd: Long,
    renderFrom: Long,
    renderTo: Long,
    totalWidth: Dp,
    scroll: ScrollState,
    clock: Long,
    booked: Set<String>,
    onPlay: () -> Unit,
    onCell: (Cell) -> Unit,
    onFocusCell: (Cell) -> Unit,
) {
    val cells = remember(channel.id, epg.loadedAt, windowStart) { buildCells(epg.programmes(channel.tvgId), windowStart, windowEnd) }
    Row(Modifier.fillMaxWidth().height(ROW_HEIGHT).padding(start = 48.dp)) {
        Surface(
            onClick = onPlay,
            modifier = Modifier.width(CHANNEL_COL).fillMaxHeight().padding(2.dp)
                .onFocusChanged { if (it.isFocused) onFocusCell(Cell(clock, clock + SLOT_MS, epg.at(channel.tvgId, clock))) },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            colors = ClickableSurfaceDefaults.colors(containerColor = Palette.Surface, focusedContainerColor = Palette.Accent),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(channel.number.toString(), style = MaterialTheme.typography.labelMedium, color = Palette.TextDim,
                    modifier = Modifier.width(30.dp))
                ChannelLogo(channel.logo, channel.name, Modifier.size(width = 72.dp, height = 44.dp), padding = 5.dp)
                Spacer(Modifier.width(10.dp))
                Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll)) {
            Row(Modifier.width(totalWidth).fillMaxHeight()) {
                val visible = cells.filter { it.stop > renderFrom && it.start < renderTo }
                val lead = visible.firstOrNull()?.start ?: renderFrom
                if (lead > windowStart) Spacer(Modifier.width(DP_PER_MIN * ((lead - windowStart) / 60_000f)))
                visible.forEach { cell ->
                    key(cell.start) {
                        ProgrammeCell(cell, clock, booked, Modifier.width(DP_PER_MIN * ((cell.stop - cell.start) / 60_000f)), onCell, onFocusCell)
                    }
                }
            }
            if (clock in windowStart until windowEnd) {
                Box(
                    Modifier.offset(x = DP_PER_MIN * ((clock - windowStart) / 60_000f)).width(2.dp).fillMaxHeight()
                        .background(Palette.Record),
                )
            }
        }
    }
}

@Composable
private fun ProgrammeCell(cell: Cell, clock: Long, booked: Set<String>, modifier: Modifier, onCell: (Cell) -> Unit, onFocusCell: (Cell) -> Unit) {
    val p = cell.programme
    val live = clock in cell.start until cell.stop
    val past = cell.stop <= clock
    val container = when {
        p == null -> Palette.Surface.copy(alpha = 0.5f)
        live -> Palette.AccentSoft
        past -> Palette.Surface.copy(alpha = 0.6f)
        else -> Palette.Surface
    }
    Surface(
        onClick = { onCell(cell) },
        modifier = modifier.fillMaxHeight().padding(2.dp).onFocusChanged { if (it.isFocused) onFocusCell(cell) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            contentColor = if (past) Palette.TextFaint else Palette.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color(0xFF0A0F1E),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (p != null && p.id in booked) RecDot(size = 8.dp)
                Text(p?.title ?: stringResource(R.string.no_listings), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (p != null) {
                Text(timeRange(p.start, p.stop), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
}

/** Clips programmes to the window and fills gaps with ≤1 h placeholders so the grid stays navigable. */
private fun buildCells(programmes: List<Programme>, start: Long, end: Long): List<Cell> {
    val out = ArrayList<Cell>()
    var t = start
    fun fill(until: Long) {
        while (t < until) {
            val next = minOf(until, (t / GAP_CHUNK_MS + 1) * GAP_CHUNK_MS)
            out += Cell(t, next, null); t = next
        }
    }
    for (p in programmes) {
        if (p.stop <= t || p.start >= end) continue
        fill(p.start)
        val s = maxOf(p.start, t)
        val e = minOf(p.stop, end)
        if (e > s) { out += Cell(s, e, p); t = e }
    }
    fill(end)
    return out
}
