package com.tvgrtvradio.data

enum class MediaKind { TV, RADIO }

/** How a web source of the playlist is opened. */
enum class WebMode {
    /** Load the page invisibly and catch the video address (old app: webdig, weballdig …). */
    DIG,
    /** Catch the video address if possible, otherwise show the page (old app: webview, webepg). */
    PAGE,
    /** A YouTube channel: play its current live video in the YouTube embed player. */
    YOUTUBE,
}

data class WebSource(val mode: WebMode, val desktop: Boolean = false, val delayMs: Long = 0)

/** Everything ExoPlayer needs to open a stream. */
data class StreamSpec(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    /** ClearKey pairs, hex KID -> hex key. Empty when the stream is not encrypted. */
    val clearKeys: Map<String, String> = emptyMap(),
    /** `sec:` entry: resolved at play time through the VIP server (e.g. "ch1"). */
    val vipKey: String? = null,
    /** Web page / YouTube source; resolved in the player. */
    val web: WebSource? = null,
    /** Where the stream comes from when it is not the user's playlist (e.g. "alivegr"). */
    val source: String? = null,
) {
    val isWeb: Boolean get() = web != null

    /** Placeholder for a channel that has no stream yet ("blank:" in the playlist). */
    val isBlank: Boolean get() = url == BLANK
    val isVip: Boolean get() = vipKey != null
    val isDash: Boolean get() = url.substringBefore('?').endsWith(".mpd", ignoreCase = true)

    /** The built-in DVR can capture HLS and plain HTTP streams, not encrypted DASH. */
    val recordable: Boolean get() = clearKeys.isEmpty() && !isDash && !isWeb && !isBlank

    val kindLabel: String
        get() = when {
            isBlank -> "–"
            isVip -> "VIP"
            web?.mode == WebMode.YOUTUBE -> "YouTube"
            isWeb -> "Web"
            isDash && clearKeys.isNotEmpty() -> "DASH · encrypted"
            isDash -> "DASH"
            url.contains(".m3u8", ignoreCase = true) -> "HLS"
            else -> "Direct"
        }

    val host: String get() = if (isVip) "VIP-Server" else url.substringAfter("://").substringBefore('/').substringBefore(':')
}

const val BLANK = "blank:"

data class Channel(
    /** Stable across playlist updates (stream URLs change often, names rarely do). */
    val id: String,
    val number: Int,
    val name: String,
    val group: String,
    val logo: String?,
    val genre: String?,
    /** XMLTV id used to look up the programme guide. */
    val tvgId: String?,
    /** tvg-name: the old app grouped alternative sources by it. */
    val tvgName: String? = null,
    val kind: MediaKind,
    /** Every source for this channel in playlist order; the player falls back through them. */
    val streams: List<StreamSpec>,
) {
    val stream: StreamSpec get() = streams.first()
}

/** DASH (incl. ClearKey) streams can be watched but not recorded by the built-in DVR. */
val Channel.canRecord: Boolean
    get() = kind == MediaKind.TV && streams.any { it.recordable }

data class ChannelGroup(val title: String, val channels: List<Channel>)

fun List<Channel>.grouped(): List<ChannelGroup> =
    groupBy { it.group }.map { (title, list) -> ChannelGroup(title, list) }
