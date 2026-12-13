package com.tvgrtvradio.ui.vod

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.tvgrtvradio.R
import com.tvgrtvradio.app
import com.tvgrtvradio.ui.theme.Palette
import com.tvgrtvradio.vod.VodEpisode
import com.tvgrtvradio.vod.VodProvider
import com.tvgrtvradio.vod.VodRepository
import com.tvgrtvradio.vod.VodShow

private sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

@Composable
fun VodScreen(onPlay: (List<VodEpisode>, Int) -> Unit) {
    val repo = LocalContext.current.app.vod
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var show by remember { mutableStateOf<VodShow?>(null) }
    val provider = repo.all[selected.coerceIn(0, repo.all.lastIndex)]

    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.width(240.dp).fillMaxHeight().focusRestorer(),
            contentPadding = PaddingValues(start = 40.dp, end = 12.dp, top = 12.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(repo.all, key = { _, p -> p.id }) { i, p ->
                ProviderItem(p, active = i == selected, onFocus = { if (selected != i) { selected = i; show = null } })
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val current = show
            if (current == null) {
                ProviderCatalog(repo, provider, onShow = { show = it }, onPlay = onPlay)
            } else {
                BackHandler { show = null }
                Episodes(repo, current, onPlay)
            }
        }
    }
}

@Composable
private fun ProviderItem(p: VodProvider, active: Boolean, onFocus: () -> Unit) {
    val brand = Color(p.color)
    Surface(
        onClick = onFocus,
        modifier = Modifier.fillMaxWidth().height(56.dp).onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (active) Color.White.copy(alpha = 0.10f) else Color.Transparent,
            contentColor = Palette.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color(0xFF0A0F1E),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp, 28.dp).clip(RoundedCornerShape(3.dp)).background(if (brand == Color(0xFF1D1D1B)) Color(0xFFB0B0B0) else brand))
            Spacer(Modifier.width(12.dp))
            Text(p.name, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ProviderCatalog(repo: VodRepository, provider: VodProvider, onShow: (VodShow) -> Unit, onPlay: (List<VodEpisode>, Int) -> Unit) {
    var state by remember(provider.id) { mutableStateOf<Load<VodRepository.Catalog>>(Load.Loading) }
    LaunchedEffect(provider.id) { state = Load.Ready(repo.catalog(provider)) }
    when (val s = state) {
        Load.Loading -> Centered(stringResource(R.string.vod_loading))
        is Load.Ready -> {
            val c = s.value
            if (c.latest.isEmpty() && c.sections.isEmpty()) return Centered(stringResource(R.string.vod_empty))
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 48.dp, top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (c.latest.isNotEmpty()) {
                    item(key = "latest-h") { Header(stringResource(R.string.vod_latest)) }
                    item(key = "latest") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                            itemsIndexed(c.latest, key = { _, e -> e.key }) { i, e ->
                                Card(e.title, e.thumb, e.info, Modifier.width(260.dp)) { onPlay(c.latest, i) }
                            }
                        }
                    }
                }
                c.sections.forEach { section ->
                    val header = when (section.title) {
                        VodRepository.WEB_SECTION -> R.string.vod_section_web
                        VodRepository.SERIES_SECTION -> R.string.vod_section_series
                        else -> R.string.vod_section_youtube
                    }
                    item(key = "h-${section.title}") { Header(stringResource(header, provider.name)) }
                    section.shows.chunked(4).forEachIndexed { r, row ->
                        item(key = "${section.title}-$r") {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                row.forEach { sh ->
                                    val name = if (sh.title == VodRepository.NEWEST_VIDEOS) stringResource(R.string.vod_newest) else sh.title
                                    Card(name, sh.thumb, sh.info, Modifier.weight(1f)) { onShow(sh) }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Episodes(repo: VodRepository, show: VodShow, onPlay: (List<VodEpisode>, Int) -> Unit) {
    var state by remember(show) { mutableStateOf<Load<List<VodEpisode>>>(Load.Loading) }
    LaunchedEffect(show) { state = Load.Ready(repo.episodes(show)) }
    val title = if (show.title == VodRepository.NEWEST_VIDEOS) stringResource(R.string.vod_newest) else show.title
    Column(Modifier.fillMaxSize()) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = Palette.TextPrimary,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
        )
        Text(stringResource(R.string.vod_back_hint), style = MaterialTheme.typography.labelMedium, color = Palette.TextDim, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))
        when (val s = state) {
            Load.Loading -> Centered(stringResource(R.string.vod_loading))
            is Load.Ready -> {
                if (s.value.isEmpty()) return@Column Centered(stringResource(R.string.vod_no_episodes))
                val first = remember { FocusRequester() }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 48.dp, top = 6.dp, bottom = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(s.value, key = { i, e -> "$i-${e.key}" }) { i, e ->
                        Card(e.title, e.thumb, e.info, if (i == 0) Modifier.focusRequester(first) else Modifier) { onPlay(s.value, i) }
                    }
                }
                LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            }
        }
    }
}

@Composable
private fun Card(title: String, thumb: String?, info: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Palette.Surface,
            contentColor = Palette.TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color(0xFF0A0F1E),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Palette.SurfaceHigh)) {
                if (thumb != null) {
                    AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Text(title.take(1), style = MaterialTheme.typography.displaySmall, color = Palette.TextFaint, modifier = Modifier.align(Alignment.Center))
                }
                if (info != null) {
                    Text(
                        info,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = LocalContentColor.current,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = Palette.TextDim, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = Palette.TextDim) }
}
