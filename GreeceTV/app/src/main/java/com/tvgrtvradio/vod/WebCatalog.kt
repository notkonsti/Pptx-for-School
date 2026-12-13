package com.tvgrtvradio.vod

import android.text.Html
import com.tvgrtvradio.player.YouTubeLive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** How a broadcaster's own website lists its shows and episodes. */
data class WebSite(
    val base: String,
    /** Pages that list the shows. */
    val showLists: List<String>,
    val showPattern: Regex,
    /** Episode links on a show page. */
    val episodePattern: Regex,
    /** Pages whose episode links make up "Neueste Folgen". */
    val latest: List<String> = emptyList(),
)

/**
 * Reads the broadcasters' free on-demand pages (the same pages a browser shows) and finds the
 * plain HLS / MP4 address their own web player uses. Nothing is decrypted or bypassed: a video
 * the site only offers in Greece stays unavailable elsewhere.
 */
class WebCatalog(private val client: OkHttpClient) {

    data class Card(val url: String, val title: String, val thumb: String?, val guessed: Boolean = false)

    fun shows(site: WebSite): List<Card> {
        val list = site.showLists.flatMap { page ->
            get(page)?.let { cards(page, it, site.showPattern) }.orEmpty()
        }.distinctBy { it.url }
        // Links without a usable name or picture (menu tiles): take both from the show page itself.
        val missing = list.filter { it.guessed || it.thumb == null }.take(80)
        if (missing.isEmpty()) return list
        val pool = Executors.newFixedThreadPool(8)
        val meta = try {
            missing.map { c -> pool.submit<Pair<String, Pair<String?, String?>>> { c.url to pageMeta(c.url) } }
                .mapNotNull { runCatching { it.get(20, TimeUnit.SECONDS) }.getOrNull() }.toMap()
        } finally {
            pool.shutdownNow()
        }
        return list.map { c ->
            val (title, image) = meta[c.url] ?: return@map c
            c.copy(
                title = if (c.guessed && title != null) title else c.title,
                thumb = c.thumb ?: image,
                guessed = c.guessed && title == null,
            )
        }
    }

    /** og:title (without " | MEGA TV" and the like) and og:image of a page. */
    private fun pageMeta(url: String): Pair<String?, String?> {
        val html = get(url) ?: return null to null
        fun og(name: String) = Regex("""<meta[^>]+property=["']og:$name["'][^>]+content=["']([^"']+)["']""").find(html)?.groupValues?.get(1)
            ?: Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:$name["']""").find(html)?.groupValues?.get(1)
        val title = og("title")?.let(::clean)?.substringBefore(" | ")?.substringBefore(" - MEGA")?.trim()?.takeIf { it.length > 1 }
        return title to og("image")
    }

    fun episodes(site: WebSite, showUrl: String): List<VodEpisode> {
        val html = get(showUrl) ?: return emptyList()
        val fromJson = skaiEpisodes(showUrl, html)
        if (fromJson.isNotEmpty()) return fromJson
        val first = cards(showUrl, html, site.episodePattern).filter { it.url != showUrl }
        // MEGA lists only the newest episodes on the show page; "Περισσότερα" leads to all of them, page by page.
        val more = Regex("""href="(https://www\.megatv\.com/episodes\?id=([^"&]+)&(?:amp;)?type=([^"&]+))"""").find(html)
        val all = if (more == null) first else {
            val (id, type) = more.destructured
            val out = LinkedHashMap<String, Card>()
            for (page in 1..40) {
                val url = if (page == 1) "https://www.megatv.com/episodes?id=$id&type=$type"
                else "https://www.megatv.com/episodes/page/$page/?id=$id&type=$type"
                val found = get(url)?.let { cards(url, it, site.episodePattern) }.orEmpty().filter { it.url !in out }
                if (found.isEmpty()) break
                found.forEach { out[it.url] = it }
            }
            out.values.toList().ifEmpty { first }
        }
        return all.map { VodEpisode(it.title.trimEnd(' ', '-', '|', '–'), it.thumb, page = it.url) }
    }

    fun latest(site: WebSite): List<VodEpisode> = site.latest.flatMap { page ->
        get(page)?.let { html ->
            skaiEpisodes(page, html).ifEmpty {
                cards(page, html, site.episodePattern).map { VodEpisode(it.title, it.thumb, page = it.url) }
            }
        }.orEmpty()
    }.distinctBy { it.key }

    /** Finds the video behind an episode page. */
    fun resolve(episode: VodEpisode): Playable {
        episode.youtubeId?.let { return Playable.YouTube(it) }
        episode.stream?.let { return Playable.Stream(it, episode.page) }
        val page = episode.page ?: return Playable.Failed(Playable.Reason.NOT_FOUND)

        // ANT1: the page's player asks this endpoint for the file; outside Greece it answers "noGR".
        Regex("""antenna\.gr/watch/([a-z0-9]+)""").find(page)?.let { m ->
            val json = get("https://www.antenna.gr/templates/data/PlayerDataGraphQL_v2?cid=${m.groupValues[1]}", referer = page)
            val url = json?.let { runCatching { JSONObject(it).optString("url") }.getOrNull() }.orEmpty()
            return when {
                url.contains("noGR", true) -> Playable.Failed(Playable.Reason.GEO_BLOCKED)
                url.startsWith("http") -> Playable.Stream(url, page)
                else -> Playable.Failed(Playable.Reason.NOT_FOUND)
            }
        }

        val raw = get(page) ?: return Playable.Failed(Playable.Reason.NOT_FOUND)
        val html = raw.replace("\\/", "/").replace("&quot;", "\"").replace("&amp;", "&")

        // SKAI
        Regex(""""media_item_file":"([^"]+\.mp4)"""").find(html)?.let { return Playable.Stream(skaiStream(it.groupValues[1]), page) }
        // STAR (kwik player config)
        Regex(""""ConfigUrl":"(https://[^"]+\.m3u8[^"]*)"""").find(html)?.let { return Playable.Stream(it.groupValues[1], page) }
        // Any other plain HLS / MP4 the page's player uses (MEGA, Alpha …).
        val streams = Regex("""https?://[^"'\s<>()]+?\.(m3u8|mp4)(\?[^"'\s<>()]*)?""").findAll(html)
            .map { it.value }
            .filterNot { u -> listOf("noGR", "preroll", "/ads/", "vidads", "advert", "promo").any { u.contains(it, true) } }
            .toList()
        (streams.firstOrNull { it.contains(".m3u8") } ?: streams.firstOrNull())?.let {
            if (it.contains("noGR", true)) return Playable.Failed(Playable.Reason.GEO_BLOCKED)
            return Playable.Stream(it, page)
        }
        Regex("""youtube(?:-nocookie)?\.com/embed/([\w-]{11})""").find(html)?.let { return Playable.YouTube(it.groupValues[1]) }
        if (raw.contains("noGR", true)) return Playable.Failed(Playable.Reason.GEO_BLOCKED)
        return Playable.Failed(Playable.Reason.NOT_FOUND)
    }

    // ---- SKAI keeps its episode list as JSON in the page ----

    private fun skaiEpisodes(pageUrl: String, html: String): List<VodEpisode> {
        if (!pageUrl.contains("skai.gr")) return emptyList()
        val out = ArrayList<VodEpisode>()
        Regex("""var data = (\{.*?\});\s*\n""", RegexOption.DOT_MATCHES_ALL).findAll(html).forEach { m ->
            val root = runCatching { JSONObject(m.groupValues[1]) }.getOrNull() ?: return@forEach
            collectSkai(root, out)
        }
        return out.distinctBy { it.key }
    }

    private fun collectSkai(o: Any?, out: MutableList<VodEpisode>) {
        when (o) {
            is JSONObject -> {
                val file = o.optString("media_item_file")
                val link = o.optString("link")
                if (file.endsWith(".mp4") && link.startsWith("/episode/")) {
                    val title = o.optString("media_item_title").ifEmpty { o.optString("title") }
                    out.add(
                        VodEpisode(
                            title = clean(title),
                            thumb = o.optString("img").ifEmpty { null },
                            page = "https://www.skai.gr/tv$link",
                            stream = skaiStream(file),
                            info = o.optString("start").take(10).ifEmpty { null },
                        ),
                    )
                }
                val keys = o.keys()
                while (keys.hasNext()) collectSkai(o.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until o.length()) collectSkai(o.opt(i), out)
        }
    }

    private fun skaiStream(file: String) = "https://videostream.skai.gr/skaivod/_definst_/mp4:skai/$file/playlist.m3u8"

    // ---- generic link cards ----

    private val anchor = Regex("""<a\b([^>]*)>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val heading = Regex("""<h\d[^>]*>(.*?)</h\d>""", RegexOption.DOT_MATCHES_ALL)
    private val img = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val bgUrl = Regex("""url\(["']?([^"')]+)""")

    fun cards(base: String, html: String, pattern: Regex): List<Card> {
        val baseUrl = base.toHttpUrlOrNull() ?: return emptyList()
        val found = LinkedHashMap<String, Array<String?>>()
        for (m in anchor.findAll(html)) {
            val attrs = m.groupValues[1]
            val href = attr(attrs, "href")?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("javascript") } ?: continue
            val url = baseUrl.resolve(href)?.toString()?.substringBefore('#') ?: continue
            if (!pattern.containsMatchIn(url)) continue
            val inner = m.groupValues[2]
            val image = img.find(inner)?.value
            val title = listOfNotNull(
                heading.find(inner)?.groupValues?.get(1)?.let(::clean),
                attr(attrs, "title")?.let(::clean),
                image?.let { attr(it, "alt") }?.let(::clean),
                clean(inner),
            ).firstOrNull { it.length > 2 && !isGeneric(it) }
            val thumb = image?.let { tag ->
                listOf("data-src", "data-lazy-src", "data-original", "src").firstNotNullOfOrNull { n ->
                    attr(tag, n)?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
                }
            } ?: bgUrl.find(inner)?.groupValues?.get(1)
            val abs = thumb?.let { baseUrl.resolve(it.trim())?.toString() }
            val slot = found.getOrPut(url) { arrayOf(null, null) }
            if (slot[0] == null && title != null) slot[0] = title
            if (slot[1] == null && abs != null) slot[1] = abs
        }
        return found.map { (url, v) -> Card(url, v[0] ?: titleFromSlug(url), v[1], guessed = v[0] == null) }
    }

    private fun attr(tag: String, name: String): String? =
        Regex("""\b$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)

    private fun clean(s: String): String =
        Html.fromHtml(s.replace(Regex("<[^>]+>"), " "), Html.FROM_HTML_MODE_LEGACY).toString()
            .replace(Regex("\\s+"), " ").trim()

    private fun isGeneric(s: String): Boolean {
        val l = s.lowercase()
        return listOf("δες το video", "δες τα όλα", "περισσότερα", "δείτε", "read more", "video", "play").any { l == it || l.startsWith("$it ") && l.length < 18 }
    }

    private fun titleFromSlug(url: String): String {
        val slug = url.trimEnd('/').substringAfterLast('/')
        val date = Regex("""^(\d{2})(\d{2})(\d{4})-?(.*)$""").find(slug)
        val text = (date?.groupValues?.get(4) ?: slug).replace(Regex("^\\d+-"), "").replace('-', ' ').replace('_', ' ').trim()
        val head = date?.let { "${it.groupValues[1]}.${it.groupValues[2]}.${it.groupValues[3]} " }.orEmpty()
        return (head + text.replaceFirstChar { it.uppercase() }).trim()
    }

    private fun get(url: String, referer: String? = null): String? {
        val req = Request.Builder().url(url)
            .header("User-Agent", YouTubeLive.DESKTOP_UA)
            .header("Accept-Language", "el-GR,el;q=0.9")
            .apply { referer?.let { header("Referer", it) } }
            .build()
        return runCatching { client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null } }.getOrNull()
    }
}
