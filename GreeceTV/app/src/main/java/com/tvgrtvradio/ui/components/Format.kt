package com.tvgrtvradio.ui.components

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val zone: ZoneId get() = ZoneId.systemDefault()
private val hm = DateTimeFormatter.ofPattern("HH:mm")
private val day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

fun Long.hhmm(): String = hm.format(Instant.ofEpochMilli(this).atZone(zone))

fun Long.dayLabel(): String {
    val date = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(date)
    }
}

fun timeRange(start: Long, end: Long) = "${start.hhmm()} – ${end.hhmm()}"

fun Long.minutesText(): String {
    val m = this / 60_000
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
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
