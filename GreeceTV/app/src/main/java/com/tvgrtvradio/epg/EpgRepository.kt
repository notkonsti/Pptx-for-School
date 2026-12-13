package com.tvgrtvradio.epg

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Loads the XMLTV programme guide and keeps a disk copy for instant start-up. */
class EpgRepository(
    private val context: Context,
    private val client: OkHttpClient,
    private val settings: com.tvgrtvradio.data.SettingsStore,
) {

    private val _data = MutableStateFlow(EpgData())
    val data: StateFlow<EpgData> = _data.asStateFlow()

    private val mutex = Mutex()
    private val cache get() = File(context.filesDir, "guide.xml")

    suspend fun load(force: Boolean = false) = mutex.withLock {
        val age = System.currentTimeMillis() - cache.lastModified()
        if (_data.value.isEmpty && cache.exists()) {
            runCatching { _data.value = parseFile() }
        }
        if (!force && cache.exists() && age < MAX_AGE_MS && !_data.value.isEmpty) return@withLock
        try {
            download()
            _data.value = parseFile()
        } catch (_: IOException) {
            // Keep whatever we already have; the guide is optional.
        }
    }

    private suspend fun download() = withContext(Dispatchers.IO) {
        val tmp = File(context.filesDir, "guide.xml.part")
        val url = settings.current().guideUrl
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            tmp.outputStream().use { r.body.byteStream().copyTo(it) }
        }
        if (!tmp.renameTo(cache)) throw IOException("Could not store the guide")
    }

    private suspend fun parseFile(): EpgData = withContext(Dispatchers.Default) {
        cache.inputStream().buffered().use { parse(it, System.currentTimeMillis()) }
    }

    companion object {
        private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L
        private const val KEEP_PAST_MS = 6 * 60 * 60 * 1000L

        private val withOffset = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")
        private val noOffset = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
        private val ratingRegex = Regex("""^\[([KΚ]\s?\d{0,2})]\s*""")

        internal fun parseTime(raw: String?): Long? {
            val s = raw?.trim() ?: return null
            return runCatching { OffsetDateTime.parse(s, withOffset).toInstant().toEpochMilli() }
                .recoverCatching { LocalDateTime.parse(s.take(14), noOffset).toInstant(ZoneOffset.UTC).toEpochMilli() }
                .getOrNull()
        }

        fun parse(input: InputStream, now: Long): EpgData {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, null)

            val out = HashMap<String, MutableList<Programme>>()
            var channel: String? = null
            var start: Long? = null
            var stop: Long? = null
            var title: String? = null
            var sub: String? = null
            var desc: String? = null
            var cat: String? = null
            var icon: String? = null

            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "programme" -> {
                            channel = parser.getAttributeValue(null, "channel")?.lowercase()
                            start = parseTime(parser.getAttributeValue(null, "start"))
                            stop = parseTime(parser.getAttributeValue(null, "stop"))
                            title = null; sub = null; desc = null; cat = null; icon = null
                        }
                        "title" -> if (channel != null && title == null) title = parser.nextText().trim()
                        "sub-title" -> if (channel != null) sub = parser.nextText().trim()
                        "desc" -> if (channel != null && desc == null) desc = parser.nextText().trim()
                        "category" -> if (channel != null && cat == null) cat = parser.nextText().trim()
                        "icon" -> if (channel != null) icon = parser.getAttributeValue(null, "src")
                    }
                } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "programme") {
                    val c = channel; val s = start; val e = stop; val t = title
                    if (c != null && s != null && e != null && e > s && !t.isNullOrBlank() && e > now - KEEP_PAST_MS) {
                        val rating = ratingRegex.find(t)?.groupValues?.get(1)?.replace(" ", "")?.replace('Κ', 'K')
                        out.getOrPut(c) { ArrayList() } += Programme(
                            channelKey = c, start = s, stop = e,
                            title = t.replace(ratingRegex, "").trim(),
                            subtitle = sub?.takeIf { it.isNotEmpty() },
                            description = desc?.takeIf { it.isNotEmpty() },
                            category = cat?.trim('[', ']', '"', ' ')?.replace("\",\"", ", ")?.takeIf { it.isNotEmpty() },
                            rating = rating, icon = icon,
                        )
                    }
                    channel = null
                }
            }
            // Sort and drop overlaps so the grid never draws two cells on top of each other.
            val cleaned = out.mapValues { (_, list) ->
                val sorted = list.sortedBy { it.start }
                val result = ArrayList<Programme>(sorted.size)
                for (p in sorted) {
                    val last = result.lastOrNull()
                    if (last == null || p.start >= last.stop) result += p
                    else if (p.stop > last.stop) result += p.copy(start = last.stop)
                }
                result
            }
            return EpgData(cleaned, now)
        }
    }
}
