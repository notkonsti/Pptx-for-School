package com.tvgrtvradio.vod

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/** "Ταινίες & Σειρές": free on-demand shows of the Greek broadcasters, from their sites and YouTube channels. */
class VodRepository(client: OkHttpClient) {

    private val web = WebCatalog(client)
    private val yt = YouTubeCatalog(client)

    val providers: List<VodProvider> = listOf(
        VodProvider(
            "ert", "ΕΡΤ", 0xFF0B4EA2, site = null,
            youtube = listOf("@ert"),
        ),
        VodProvider(
            "ant1", "ANT1", 0xFFE30613,
            WebSite(
                base = "https://www.antenna.gr/",
                showLists = emptyList(),
                showPattern = Regex("^$"),
                episodePattern = Regex("""antenna\.gr/watch/[a-z0-9]+/"""),
                latest = listOf("https://www.antenna.gr/", "https://www.antenna.gr/tv"),
            ),
            youtube = listOf("channel/UC0smvAbfczoN75dP0Hw4Pzw"),
        ),
        VodProvider(
            "mega", "MEGA", 0xFF1D1D1B,
            WebSite(
                base = "https://www.megatv.com/",
                showLists = listOf("https://www.megatv.com/", "https://www.megatv.com/shows/"),
                showPattern = Regex("""megatv\.com/ekpompes/\d+/[^/]+/$"""),
                episodePattern = Regex("""megatv\.com/[a-z]*shows/\d+/[^/]+/$"""),
                latest = listOf("https://www.megatv.com/"),
            ),
            youtube = listOf("@MegaTVGreeceOfficial"),
        ),
        VodProvider(
            "alpha", "ALPHA", 0xFFD7192D,
            WebSite(
                base = "https://www.alphatv.gr/",
                showLists = listOf("https://www.alphatv.gr/series/"),
                showPattern = Regex("""^https://www\.alphatv\.gr/series/[^/]+/$"""),
                episodePattern = Regex("""alphatv\.gr/(series|show)/[^/]+/episode/"""),
                latest = listOf("https://www.alphatv.gr/"),
            ),
            youtube = listOf("channel/UCYKe1v03QBPyApJID8CPjPA"),
        ),
        VodProvider(
            "star", "STAR", 0xFF00A3E0,
            WebSite(
                base = "https://www.star.gr/tv/",
                showLists = listOf("https://www.star.gr/tv/"),
                showPattern = Regex("""^https://www\.star\.gr/tv/(psychagogia|seires|enimerosi|ntokimanter|paidika|athlitika|lifestyle)/[a-z0-9-]+/?$"""),
                episodePattern = Regex("""star\.gr/tv/[a-z-]+/[a-z0-9-]+/(?!tag_)[a-z0-9-]+$"""),
                latest = emptyList(),
            ),
            youtube = listOf("channel/UCwUNbp_4Y2Ry-asyerw2jew"),
        ),
        VodProvider(
            "skai", "ΣΚΑΪ", 0xFF0070C0,
            WebSite(
                base = "https://www.skai.gr/tv/",
                showLists = listOf(
                    "https://www.skai.gr/tv/shows/seires",
                    "https://www.skai.gr/tv/shows/psuchagogia",
                    "https://www.skai.gr/tv/shows/ntokimanter",
                    "https://www.skai.gr/tv/shows/enimerosi",
                ),
                showPattern = Regex("""skai\.gr/tv/show/[^/]+/[^/]+/[^/]+$"""),
                episodePattern = Regex("""skai\.gr/tv/episode/"""),
                latest = listOf("https://www.skai.gr/tv"),
            ),
            youtube = listOf("channel/UCmHgxU394HiIAsN1fMegqzw"),
        ),
    )

    /**
     * Free Greek series on YouTube channels that upload complete series (playlists = series).
     * Played with YouTube's own embed player; what YouTube shows there is up to YouTube.
     */
    val series = VodProvider(
        "yt-series", "Σειρές (YouTube)", 0xFFFF0033, site = null,
        youtube = listOf("@GreekSeriesHD-i5c", "@GreekTV", "@greektv2", "@MegaTvClassicsYT"),
    )

    val all: List<VodProvider> get() = listOf(series) + providers

    /** One row of shows (a "section") for a provider. */
    data class Section(val title: String, val shows: List<VodShow>)

    data class Catalog(val latest: List<VodEpisode>, val sections: List<Section>)

    private val catalogs = ConcurrentHashMap<String, Pair<Long, Catalog>>()
    private val episodes = ConcurrentHashMap<String, Pair<Long, List<VodEpisode>>>()

    suspend fun catalog(provider: VodProvider, force: Boolean = false): Catalog = withContext(Dispatchers.IO) {
        catalogs[provider.id]?.takeIf { !force && System.currentTimeMillis() - it.first < TTL }?.let { return@withContext it.second }
        coroutineScope {
            val site = provider.site
            val latest = async { site?.let { runCatching { web.latest(it) }.getOrNull() }.orEmpty() }
            val webShows = async {
                site?.let { s ->
                    runCatching { web.shows(s) }.getOrNull().orEmpty().map {
                        VodShow(provider.id, ShowKind.WEB, it.url, it.title, it.thumb, WEB_SECTION)
                    }
                }.orEmpty()
            }
            val ytShows = provider.youtube.map { ch ->
                async {
                    runCatching {
                        val (uploads, lists) = yt.playlists(ch)
                        buildList {
                            if (provider.site != null || provider.youtube.size == 1) {
                                uploads?.let { add(VodShow(provider.id, ShowKind.YOUTUBE_PLAYLIST, it, NEWEST_VIDEOS, null, YT_SECTION)) }
                            }
                            lists.forEach { add(VodShow(provider.id, ShowKind.YOUTUBE_PLAYLIST, it.id, it.title, it.thumb, YT_SECTION, it.badge)) }
                        }
                    }.getOrNull().orEmpty()
                }
            }.awaitAll().flatten()
            val yt = if (provider.id == series.id) {
                // Complete series from several channels: tidy names, one entry per series, A–Z.
                ytShows.map { it.copy(title = seriesTitle(it.title), section = SERIES_SECTION) }
                    .distinctBy { it.title.uppercase() }
                    .sortedBy { it.title.uppercase() }
            } else ytShows
            val sections = listOf(Section(WEB_SECTION, webShows.await()), Section(if (provider.id == series.id) SERIES_SECTION else YT_SECTION, yt))
                .filter { it.shows.isNotEmpty() }
            Catalog(latest.await().take(40), sections)
        }.also { if (it.sections.isNotEmpty() || it.latest.isNotEmpty()) catalogs[provider.id] = System.currentTimeMillis() to it }
    }

    suspend fun episodes(show: VodShow): List<VodEpisode> = withContext(Dispatchers.IO) {
        val cacheKey = show.kind.name + show.ref
        episodes[cacheKey]?.takeIf { System.currentTimeMillis() - it.first < TTL }?.let { return@withContext it.second }
        val list = when (show.kind) {
            ShowKind.YOUTUBE_PLAYLIST -> yt.videos(show.ref).map { VodEpisode(it.title, it.thumb, youtubeId = it.id, info = it.badge) }
            ShowKind.WEB -> {
                val site = all.first { it.id == show.providerId }.site ?: return@withContext emptyList()
                runCatching { web.episodes(site, show.ref) }.getOrNull().orEmpty()
            }
        }
        if (list.isNotEmpty()) episodes[cacheKey] = System.currentTimeMillis() to list
        list
    }

    suspend fun resolve(episode: VodEpisode): Playable = withContext(Dispatchers.IO) {
        runCatching { web.resolve(episode) }.getOrElse { Playable.Failed(Playable.Reason.NOT_FOUND) }
    }

    companion object {
        private const val TTL = 30 * 60_000L
        /** Section keys, translated in the UI. */
        const val WEB_SECTION = "web"
        const val YT_SECTION = "youtube"
        const val SERIES_SECTION = "series"
        const val NEWEST_VIDEOS = "\u0000newest"

        /** "ΓΟΡΓΟΝΕΣ HD (ΟΛΑ ΤΑ ΕΠΕΙΣΟΔΙΑ)" → "ΓΟΡΓΟΝΕΣ". */
        fun seriesTitle(t: String): String =
            t.replace(Regex("""\((ΟΛΑ ΤΑ ΕΠΕΙΣΟΔΙΑ|Όλα Τα Επεισόδια|όλα τα επεισόδια)\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\b(HD|FULL HD)\b"""), "")
                .replace(Regex("\\s+"), " ").trim().trimEnd('-', '|', ':').trim()
    }
}
