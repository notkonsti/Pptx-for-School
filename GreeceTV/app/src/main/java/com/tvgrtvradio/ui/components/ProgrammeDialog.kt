package com.tvgrtvradio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.tvgrtvradio.R
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.canRecord
import com.tvgrtvradio.dvr.RecStatus
import com.tvgrtvradio.dvr.Recording
import com.tvgrtvradio.dvr.SeriesRule
import com.tvgrtvradio.epg.Programme
import com.tvgrtvradio.ui.theme.Palette

/** Cable-box style "programme info" sheet: watch, record, record series. */
@Composable
fun ProgrammeDialog(
    channel: Channel,
    programme: Programme,
    clock: Long,
    recording: Recording?,
    seriesRule: SeriesRule?,
    onWatch: () -> Unit,
    onRecord: () -> Unit,
    onCancelRecording: () -> Unit,
    onRecordSeries: () -> Unit,
    onCancelSeries: () -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val live = programme.isLive(clock)
    val past = programme.isPast(clock)
    val booked = recording != null && recording.status in setOf(RecStatus.SCHEDULED, RecStatus.RECORDING)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(720.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Palette.Surface)
                .padding(32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ChannelLogo(channel.logo, channel.name, Modifier.size(width = 112.dp, height = 64.dp), padding = 8.dp)
                Column(Modifier.weight(1f)) {
                    Text(programme.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
                    Text(
                        "${channel.name} · ${programme.start.dayLabel()} ${timeRange(programme.start, programme.stop)} · ${programme.durationMs.minutesText()}",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (live) Chip("LIVE", color = Palette.Live)
                programme.rating?.let { Chip(it) }
                programme.category?.let { Chip(it) }
                if (recording?.status == RecStatus.RECORDING) Chip("● RECORDING", color = Palette.Record)
                else if (recording?.status == RecStatus.SCHEDULED) Chip("● SCHEDULED", color = Palette.Record.copy(alpha = 0.6f))
                if (seriesRule != null) Chip("SERIES", color = Palette.AccentSoft)
            }
            if (live) {
                Spacer(Modifier.height(12.dp))
                ProgressBar(programme.progress(clock))
            }
            programme.subtitle?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.titleSmall)
            }
            programme.description?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim,
                    modifier = Modifier.heightIn(max = 120.dp).verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (live) {
                    Button(onClick = onWatch, modifier = Modifier.focusRequester(first)) { Text("Watch live") }
                }
                if (!past && channel.canRecord) {
                    if (booked) {
                        OutlinedButton(onClick = onCancelRecording, modifier = if (!live) Modifier.focusRequester(first) else Modifier) {
                            Text(if (recording?.status == RecStatus.RECORDING) "Stop recording" else "Cancel recording")
                        }
                    } else {
                        Button(
                            onClick = onRecord,
                            colors = ButtonDefaults.colors(containerColor = Palette.Record.copy(alpha = 0.85f), focusedContainerColor = Palette.Record),
                            modifier = if (!live) Modifier.focusRequester(first) else Modifier,
                        ) {
                            Icon(painterResource(R.drawable.ic_record), null, Modifier.size(14.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Record")
                        }
                    }
                    if (seriesRule == null) {
                        OutlinedButton(onClick = onRecordSeries) { Text("Record series") }
                    } else {
                        OutlinedButton(onClick = onCancelSeries) { Text("Stop series") }
                    }
                }
                if (past || !channel.canRecord && !live) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.focusRequester(first)) { Text("Close") }
                }
            }
            if (!channel.canRecord && !past) {
                Spacer(Modifier.height(12.dp))
                Text("This channel uses an encrypted DASH stream, so it can be watched but not recorded.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
