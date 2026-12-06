package com.johntv.app.data

import android.text.Html
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Locale

data class NewsItem(
    val source: String,
    val title: String,
    val summary: String,
    val link: String,
    val image: String?,
    val published: Long,
)

/**
 * RSS-Reader für die griechischen Nachrichtenseiten.
 * Die Feeds werden als Bytes geladen und der XML-Parser liest die Kodierung aus dem
 * XML-Prolog (UTF-8) – so werden griechische Buchstaben inkl. Tonos (ά, έ, ή …) korrekt dargestellt.
 * HTML-Entities (&#8230; &laquo; …) werden dekodiert und Unicode normalisiert (NFC).
 */
object News {
    private var cache: List<NewsItem> = emptyList()
    private var loadedAt = 0L

    suspend fun load(force: Boolean = false): List<NewsItem> {
        if (!force && cache.isNotEmpty() && System.currentTimeMillis() - loadedAt < 10 * 60_000) return cache
        val feeds = Prefs.feeds.mapNotNull { line ->
            val parts = line.split("|", limit = 2)
            when {
                parts.size == 2 && parts[1].startsWith("http") -> parts[0].trim() to parts[1].trim()
                line.startsWith("http") -> hostName(line) to line.trim()
                else -> null
            }
        }
        val items = coroutineScope {
            feeds.map { (name, url) -> async(Dispatchers.IO) { runCatching { parseFeed(name, url) }.getOrDefault(emptyList()) } }
                .awaitAll().flatten()
        }
        // Fehlende Vorschaubilder über og:image der Artikelseite nachladen
        val sem = Semaphore(6)
        val withImages = coroutineScope {
            items.sortedByDescending { it.published }.take(80).map { item ->
                async(Dispatchers.IO) {
                    if (item.image != null) item
                    else sem.withPermit { item.copy(image = runCatching { ogImage(item.link) }.getOrNull()) }
                }
            }.awaitAll()
        }
        if (withImages.isNotEmpty()) {
            cache = withImages
            loadedAt = System.currentTimeMillis()
        }
        return withImages
    }

    private fun hostName(url: String) = runCatching { java.net.URI(url).host.removePrefix("www.") }.getOrDefault(url)

    private suspend fun parseFeed(source: String, url: String): List<NewsItem> = withContext(Dispatchers.IO) {
        val bytes = Http.bytes(url)
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(ByteArrayInputStream(bytes), null)
        val out = mutableListOf<NewsItem>()
        var inItem = false
        var title = ""; var link = ""; var desc = ""; var content = ""; var date = ""; var image: String? = null
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val n = p.name
                    if (n == "item" || n == "entry") {
                        inItem = true; title = ""; link = ""; desc = ""; content = ""; date = ""; image = null
                    } else if (inItem) {
                        when (n) {
                            "title" -> title = p.nextText()
                            "link" -> {
                                val href = p.getAttributeValue(null, "href")
                                link = href ?: p.nextText()
                            }
                            "description", "summary" -> desc = p.nextText()
                            "content:encoded", "content" -> content = runCatching { p.nextText() }.getOrDefault("")
                            "pubDate", "dc:date", "published", "updated" -> if (date.isEmpty()) date = p.nextText()
                            "enclosure" -> {
                                val type = p.getAttributeValue(null, "type") ?: ""
                                val u = p.getAttributeValue(null, "url")
                                if (image == null && u != null && (type.startsWith("image") || u.isImageUrl())) image = u
                            }
                            "media:content", "media:thumbnail" -> {
                                val u = p.getAttributeValue(null, "url")
                                val medium = p.getAttributeValue(null, "medium") ?: p.getAttributeValue(null, "type") ?: "image"
                                if (u != null && (medium.startsWith("image") || u.isImageUrl())) {
                                    if (image == null || n == "media:content") image = u
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> if ((p.name == "item" || p.name == "entry") && inItem) {
                    inItem = false
                    val img = image ?: firstImg(content) ?: firstImg(desc)
                    if (title.isNotBlank()) {
                        out += NewsItem(
                            source = source,
                            title = clean(title),
                            summary = clean(desc.ifBlank { content }).removeSuffix(source).trim(),
                            link = link.trim(),
                            image = img?.replace("&amp;", "&"),
                            published = parseDate(date),
                        )
                    }
                }
            }
            ev = p.next()
        }
        out
    }

    private fun String.isImageUrl() = Regex("\\.(jpe?g|png|webp)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(this)

    private fun firstImg(html: String): String? =
        Regex("<img[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)

    private suspend fun ogImage(url: String): String? {
        if (url.isBlank()) return null
        val html = Http.text(url).take(200_000)
        return Regex("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
            ?: Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
    }

    /** HTML entfernen, Entities dekodieren, Unicode in NFC bringen (korrekte Tonos-Zeichen). */
    fun clean(s: String): String {
        val text = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace(' ', ' ')
            .replace(Regex("[\\uFFFC\\s]+"), " ")
            .trim()
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)
    }

    private val dateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, d MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )

    private fun parseDate(s: String): Long {
        val t = s.trim()
        for (f in dateFormats) {
            runCatching { SimpleDateFormat(f, Locale.US).parse(t)?.time }.getOrNull()?.let { return it }
        }
        return 0L
    }
}
