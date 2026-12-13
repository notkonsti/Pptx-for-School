package com.tvgrtvradio.ui.recordings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.tvgrtvradio.R
import com.tvgrtvradio.dvr.RecStatus
import com.tvgrtvradio.dvr.Recording
import com.tvgrtvradio.ui.components.ChannelLogo
import com.tvgrtvradio.ui.components.Chip
import com.tvgrtvradio.ui.components.bytesText
import com.tvgrtvradio.ui.components.dayLabel
import com.tvgrtvradio.ui.components.timeRange
import com.tvgrtvradio.ui.home.HomeViewModel
import com.tvgrtvradio.ui.theme.Palette

@Composable
fun RecordingsScreen(vm: HomeViewModel, onPlayFile: (String) -> Unit) {
    val dvr by vm.dvr.collectAsState()
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Recording?>(null) }

    val now = dvr.recordings.filter { it.status == RecStatus.RECORDING }
    val scheduled = dvr.recordings.filter { it.status == RecStatus.SCHEDULED }.sortedBy { it.startMs }
    val done = dvr.recordings.filter { it.status == RecStatus.COMPLETED || it.status == RecStatus.FAILED }.sortedByDescending { it.startMs }
    val exact = remember { vm.dvrManager.canScheduleExact() }
    val free = remember(dvr) { vm.dvrManager.freeBytes().bytesText() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.tab_recordings), style = MaterialTheme.typography.headlineSmall)
                Chip(stringResource(R.string.free_space, free))
                Chip(stringResource(R.string.n_recorded, done.count { it.status == RecStatus.COMPLETED }))
                Chip(stringResource(R.string.n_scheduled, scheduled.size))
            }
            if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Spacer(Modifier.height(12.dp))
                ListItem(
                    selected = false,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                        }
                    },
                    headlineContent = { Text(stringResource(R.string.allow_exact_title)) },
                    supportingContent = { Text(stringResource(R.string.allow_exact_body)) },
                    leadingContent = { Chip("!", color = Palette.Record) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.recordings_tip),
                style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint)
        }
        section(R.string.section_recording_now, now) { selected = it }
        section(R.string.section_scheduled, scheduled) { selected = it }
        section(R.string.section_recorded, done) { selected = it }
        if (dvr.rules.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.section_series)) }
            items(dvr.rules, key = { it.id }) { rule ->
                ListItem(
                    selected = false,
                    onClick = { vm.removeSeries(rule.id) },
                    headlineContent = { Text(rule.title) },
                    supportingContent = { Text(stringResource(R.string.series_every, rule.channelName)) },
                    trailingContent = { Chip(stringResource(R.string.chip_series), color = Palette.AccentSoft) },
                )
            }
        }
        if (dvr.recordings.isEmpty() && dvr.rules.isEmpty()) {
            item {
                Spacer(Modifier.height(48.dp))
                Text(stringResource(R.string.nothing_recorded), style = MaterialTheme.typography.titleLarge, color = Palette.TextDim)
                Text(stringResource(R.string.nothing_recorded_hint),
                    color = Palette.TextFaint)
            }
        }
    }

    selected?.let { rec ->
        RecordingActions(
            rec,
            onPlay = { selected = null; rec.filePath?.let(onPlayFile) },
            onStop = { selected = null; vm.cancelRecording(rec.id) },
            onDelete = { selected = null; vm.deleteRecording(rec.id) },
            onDismiss = { selected = null },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(title: Int, list: List<Recording>, onClick: (Recording) -> Unit) {
    if (list.isEmpty()) return
    item { SectionTitle(stringResource(title)) }
    items(list, key = { it.id }) { rec -> RecordingRow(rec) { onClick(rec) } }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))

@Composable
private fun RecordingRow(rec: Recording, onClick: () -> Unit) {
    ListItem(
        selected = false,
        onClick = onClick,
        leadingContent = { ChannelLogo(rec.channelLogo, rec.channelName, Modifier.size(width = 96.dp, height = 54.dp), padding = 6.dp) },
        headlineContent = { Text(rec.title, maxLines = 1) },
        supportingContent = {
            Text(
                "${rec.channelName} · ${rec.startMs.dayLabel()} ${timeRange(rec.startMs, rec.endMs)}" +
                    (rec.error?.let { " · $it" } ?: ""),
                maxLines = 1,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (rec.sizeBytes > 0) Text(rec.sizeBytes.bytesText(), style = MaterialTheme.typography.bodySmall)
                when (rec.status) {
                    RecStatus.RECORDING -> Chip("● " + stringResource(R.string.chip_rec), color = Palette.Record)
                    RecStatus.SCHEDULED -> Chip(stringResource(R.string.chip_planned), color = Palette.AccentSoft)
                    RecStatus.FAILED -> Chip(stringResource(if (rec.sizeBytes > 0) R.string.chip_partial else R.string.chip_failed), color = Palette.SurfaceHigh, textColor = Palette.Record)
                    else -> Unit
                }
            }
        },
    )
}

@Composable
private fun RecordingActions(rec: Recording, onPlay: () -> Unit, onStop: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.width(560.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Surface).padding(28.dp)) {
            Text(rec.title, style = MaterialTheme.typography.headlineSmall)
            Text("${rec.channelName} · ${rec.startMs.dayLabel()} ${timeRange(rec.startMs, rec.endMs)}", color = Palette.TextDim)
            rec.description?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint, maxLines = 4)
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val playable = rec.filePath != null && rec.status != RecStatus.SCHEDULED
                if (playable) Button(onClick = onPlay, modifier = Modifier.focusRequester(first)) { Text(stringResource(R.string.play)) }
                when (rec.status) {
                    RecStatus.RECORDING -> OutlinedButton(onClick = onStop, modifier = if (!playable) Modifier.focusRequester(first) else Modifier) { Text(stringResource(R.string.stop_recording)) }
                    RecStatus.SCHEDULED -> OutlinedButton(onClick = onStop, modifier = Modifier.focusRequester(first)) { Text(stringResource(R.string.cancel)) }
                    else -> Unit
                }
                OutlinedButton(onClick = onDelete, modifier = if (!playable && rec.status != RecStatus.RECORDING && rec.status != RecStatus.SCHEDULED) Modifier.focusRequester(first) else Modifier) {
                    Text(stringResource(R.string.delete))
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
