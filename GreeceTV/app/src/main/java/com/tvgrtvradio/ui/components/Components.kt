package com.tvgrtvradio.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.tvgrtvradio.R
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.epg.Programme
import com.tvgrtvradio.ui.theme.Palette

@Composable
fun ChannelLogo(logo: String?, name: String, modifier: Modifier = Modifier, padding: Dp = 14.dp, overlay: Boolean = false) {
    // Logo style from the URL fragment: brand colour tile, white logo, or light tile for dark logos.
    val url = logo?.substringBefore('#')
    val style = logo?.substringAfter('#', "")?.split(';').orEmpty()
    val brand = style.firstOrNull { it.startsWith("bg=") }?.removePrefix("bg=")?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
    val white = "w" in style
    val dark = "dark" in style
    var failed by remember(url) { mutableStateOf(url == null) }
    val shape = RoundedCornerShape(10.dp)
    if ("tile" in style && !failed) {
        // A finished tile (background and logo in one picture): fill the card, no padding.
        AsyncImage(
            model = url,
            contentDescription = name,
            contentScale = ContentScale.FillBounds,
            onError = { failed = true },
            modifier = modifier.clip(shape),
        )
        return
    }
    Box(
        modifier
            .clip(shape)
            .then(
                if (brand != null) {
                    Modifier.background(brand.copy(alpha = if (overlay) 0.9f else 1f))
                } else if (dark) {
                    Modifier.background(Color(0xFFEFF3FA).copy(alpha = if (overlay) 0.88f else 1f))
                } else if (overlay) {
                    // Over video: see-through backing plus a hairline so the logo never melts into the picture.
                    Modifier
                        .background(Color.Black.copy(alpha = 0.38f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), shape)
                } else {
                    Modifier.background(Brush.linearGradient(listOf(Color(0xFF1E2A48), Color(0xFF131B30))))
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!failed) {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                colorFilter = if (white) androidx.compose.ui.graphics.ColorFilter.tint(Color.White) else null,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        } else {
            Text(
                name.split(' ', '-', '(').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase(),
                style = MaterialTheme.typography.headlineSmall,
                color = Palette.TextDim,
            )
        }
    }
}

@Composable
fun ChannelCard(
    channel: Channel,
    favorite: Boolean,
    recording: Boolean,
    nowTitle: String?,
    progress: Float?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val width = if (channel.kind == MediaKind.RADIO) 168.dp else 216.dp
    Column(modifier.width(width)) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (channel.kind == MediaKind.RADIO) 1f else 16f / 9f)
                .onFocusChanged { if (it.isFocused) onFocused() },
            shape = CardDefaults.shape(RoundedCornerShape(12.dp)),
            colors = CardDefaults.colors(containerColor = Palette.Surface, focusedContainerColor = Palette.SurfaceHigh),
            scale = CardDefaults.scale(focusedScale = 1.08f),
            border = CardDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = RoundedCornerShape(12.dp)),
            ),
        ) {
            Box(Modifier.fillMaxSize()) {
                ChannelLogo(channel.logo, channel.name, Modifier.fillMaxSize(), padding = 18.dp)
                Text(
                    channel.number.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.TextDim,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                )
                Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (recording) RecDot()
                    if (favorite) Icon(painterResource(R.drawable.ic_star), null, tint = Palette.Gold, modifier = Modifier.size(16.dp))
                }
                if (progress != null) {
                    ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            nowTitle ?: channel.genre ?: channel.group,
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier, color: Color = Palette.Accent) {
    Box(modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(color))
    }
}

@Composable
fun RecDot(modifier: Modifier = Modifier, size: Dp = 10.dp) =
    Box(modifier.size(size).clip(CircleShape).background(Palette.Record))

@Composable
fun Chip(text: String, modifier: Modifier = Modifier, color: Color = Palette.SurfaceHigh, textColor: Color = Palette.TextPrimary) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = textColor,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** "Now / Next" block shared by the browse hero and the player banner. */
@Composable
fun NowNext(now: Programme?, next: Programme?, clock: Long, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (now != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.chip_now), color = Palette.Live)
                Text(now.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                now.rating?.let { Chip(it) }
                Text(timeRange(now.start, now.stop), style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
            }
            ProgressBar(now.progress(clock), Modifier.width(420.dp))
        }
        if (next != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.chip_next))
                Text(next.title, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(next.start.hhmm(), style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint)
            }
        }
    }
}
