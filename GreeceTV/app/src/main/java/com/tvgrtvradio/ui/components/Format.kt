package com.tvgrtvradio.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.tvgrtvradio.R
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val zone: ZoneId get() = ZoneId.systemDefault()
private val hm = DateTimeFormatter.ofPattern("HH:mm")

fun Long.hhmm(): String = hm.format(Instant.ofEpochMilli(this).atZone(zone))

@Composable
fun Long.dayLabel(): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val date = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (date) {
        today -> stringResource(R.string.today)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> DateTimeFormatter.ofPattern("EEE d MMM", locale).format(date)
    }
}

fun timeRange(start: Long, end: Long) = "${start.hhmm()} – ${end.hhmm()}"

@Composable
fun Long.minutesText(): String {
    val m = (this / 60_000).toInt()
    return if (m >= 60) stringResource(R.string.duration_h_min, m / 60, m % 60) else stringResource(R.string.duration_min, m)
}

fun Long.bytesText(): String = when {
    this >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", this / (1L shl 30).toDouble())
    this >= 1L shl 20 -> String.format(Locale.US, "%.0f MB", this / (1L shl 20).toDouble())
    else -> "${this / 1024} KB"
}

/** Accent- and case-insensitive key so "ερτ" matches "ΕΡΤ1" and "Σκάι" matches "ΣΚΑΪ". */
fun String.searchKey(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
        .replace('ς', 'σ')
