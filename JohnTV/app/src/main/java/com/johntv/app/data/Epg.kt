package com.johntv.app.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * EPG mit doppelter Absicherung:
 *  1. Kurz-EPG über die Xtream-API (schnell, pro Sender)
 *  2. Fallback: komplettes XMLTV des Anbieters (xmltv.php), gestreamt geparst
 *     und nur für die Sender der aktivierten Kategorien gehalten.
 */
object Epg {
    private const val TTL = 10 * 60 * 1000L
    private const val XMLTV_TTL = 6 * 60 * 60 * 1000L

    private data class Cached(val at: Long, val list: List<EpgEntry>)

    private val short = ConcurrentHashMap<Int, Cached>()
    private val xmltv = ConcurrentHashMap<String, List<EpgEntry>>()
    private var xmltvLoadedAt = 0L
    private var xmltvFailedAt = 0L
    private val xmltvMutex = Mutex()

    @Volatile
    var wantedEpgIds: Set<String> = emptySet()

    /** Aktuelle + kommende Sendungen. Liefert nie eine Exception. */
    suspend fun forChannel(ch: LiveChannel): List<EpgEntry> {
        val now = System.currentTimeMillis()
        short[ch.id]?.takeIf { now - it.at < TTL && it.list.any { e -> e.end > now } }?.let { return it.list.upcoming(now) }

        val fromApi = runCatching { Xtream.shortEpg(ch.id) }.getOrDefault(emptyList())
        if (fromApi.any { it.end > now }) {
            short[ch.id] = Cached(now, fromApi)
            return fromApi.upcoming(now)
        }
        // Fallback XMLTV
        val key = ch.epgId?.lowercase()
        if (key != null) {
            ensureXmltv()
            xmltv[key]?.let { list ->
                val up = list.upcoming(now)
                if (up.isNotEmpty()) {
                    short[ch.id] = Cached(now, list)
                    return up
                }
            }
        }
        return emptyList()
    }

    fun cachedNow(ch: LiveChannel): EpgEntry? {
        val now = System.currentTimeMillis()
        return short[ch.id]?.list?.firstOrNull { it.start <= now && it.end > now }
    }

    private fun List<EpgEntry>.upcoming(now: Long) = filter { it.end > now }.sortedBy { it.start }.take(8)

    private suspend fun ensureXmltv() = xmltvMutex.withLock {
        val now = System.currentTimeMillis()
        if (now - xmltvLoadedAt < XMLTV_TTL) return@withLock
        if (now - xmltvFailedAt < 15 * 60 * 1000L) return@withLock
        val wanted = wantedEpgIds.map { it.lowercase() }.toSet()
        if (wanted.isEmpty()) return@withLock
        runCatching { loadXmltv(wanted) }
            .onSuccess { xmltvLoadedAt = now }
            .onFailure { xmltvFailedAt = now }
    }

    private suspend fun loadXmltv(wanted: Set<String>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val from = now - 3 * 3600_000L
        val to = now + 36 * 3600_000L
        val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val result = HashMap<String, MutableList<EpgEntry>>()
        Http.client.newCall(Request.Builder().url(Xtream.xmltvUrl()).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            val p = Xml.newPullParser()
            // Encoding wird aus dem XML-Prolog gelesen (UTF-8 → korrekte griechische Zeichen)
            p.setInput(resp.body.byteStream(), null)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && p.name == "programme") {
                    val chan = p.getAttributeValue(null, "channel")?.lowercase()
                    if (chan != null && chan in wanted) {
                        val start = parseXmltvTime(fmt, p.getAttributeValue(null, "start"))
                        val stop = parseXmltvTime(fmt, p.getAttributeValue(null, "stop"))
                        var title = ""
                        var desc = ""
                        val depth = p.depth
                        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
                            if (p.eventType == XmlPullParser.START_TAG) {
                                when (p.name) {
                                    "title" -> if (title.isEmpty()) title = p.nextText().trim()
                                    "desc" -> if (desc.isEmpty()) desc = p.nextText().trim()
                                }
                            }
                            if (p.eventType == XmlPullParser.END_DOCUMENT) break
                        }
                        if (start != null && stop != null && stop > from && start < to) {
                            result.getOrPut(chan) { mutableListOf() }.add(EpgEntry(title, desc, start, stop))
                        }
                    }
                }
                ev = p.next()
            }
        }
        xmltv.clear()
        result.forEach { (k, v) -> xmltv[k] = v.sortedBy { it.start } }
    }

    private fun parseXmltvTime(fmt: SimpleDateFormat, s: String?): Long? {
        if (s.isNullOrBlank()) return null
        val t = s.trim()
        return runCatching {
            if (t.length > 14 && t.contains(' ')) fmt.parse(t)?.time
            else SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(t.take(14))?.time
        }.getOrNull()
    }

    fun clear() {
        short.clear(); xmltv.clear(); xmltvLoadedAt = 0; xmltvFailedAt = 0
    }
}
