package com.tvgrtvradio.vod

import java.io.Serializable

/** A broadcaster in "Ταινίες & Σειρές": its free web catalogue and its official YouTube channels. */
data class VodProvider(
    val id: String,
    val name: String,
    /** Brand colour for the provider tile. */
    val color: Long,
    val site: WebSite?,
    /** Official YouTube channels as paths, e.g. "@ert" or "channel/UC…". */
    val youtube: List<String>,
)

enum class ShowKind { WEB, YOUTUBE_PLAYLIST }

data class VodShow(
    val providerId: String,
    val kind: ShowKind,
    /** Page URL (web) or playlist id (YouTube). */
    val ref: String,
    val title: String,
    val thumb: String?,
    val section: String,
    val info: String? = null,
)

/** One playable video. Either [youtubeId] or [page]/[stream] is set. */
data class VodEpisode(
    val title: String,
    val thumb: String?,
    val page: String? = null,
    val stream: String? = null,
    val youtubeId: String? = null,
    val info: String? = null,
) : Serializable {
    val key: String get() = youtubeId ?: stream ?: page ?: title
}

/** What a web episode resolved to. */
sealed interface Playable {
    data class Stream(val url: String, val referer: String?) : Playable
    data class YouTube(val id: String) : Playable
    data class Failed(val reason: Reason) : Playable
    enum class Reason { GEO_BLOCKED, NOT_FOUND }
}
