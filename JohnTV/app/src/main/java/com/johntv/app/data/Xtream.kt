package com.johntv.app.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class Category(val id: String, val name: String, val country: Country?)

data class LiveChannel(
    val id: Int,
    val providerNum: Int,
    val name: String,
    val providerIcon: String?,
    val epgId: String?,
    val categoryId: String,
    val hasArchive: Boolean,
) {
    /** Laufende Nummer innerhalb des Landes (1, 2, 3 …) – wird von der Repository-Schicht gesetzt. */
    var number: Int = 0
    var country: Country? = null
    val displayName: String get() = Country.stripPrefix(name)
    val logo: String? get() = Logos.resolve(name, country) ?: providerIcon?.takeIf { it.startsWith("http") }
}

data class VodItem(
    val id: Int,
    val name: String,
    val poster: String?,
    val rating: String?,
    val categoryId: String,
    val ext: String,
    val added: Long,
)

data class SeriesItem(
    val id: Int,
    val name: String,
    val cover: String?,
    val plot: String?,
    val rating: String?,
    val year: String?,
    val categoryId: String,
)

data class VodInfo(val plot: String?, val genre: String?, val year: String?, val duration: String?, val backdrop: String?, val cast: String?, val director: String?)

data class Episode(val id: String, val season: Int, val episode: Int, val title: String, val ext: String, val plot: String?, val image: String?, val duration: String?)

data class SeriesInfo(val plot: String?, val backdrop: String?, val genre: String?, val seasons: Map<Int, List<Episode>>)

data class EpgEntry(val title: String, val description: String, val start: Long, val end: Long) {
    fun progress(now: Long = System.currentTimeMillis()): Float =
        if (end <= start) 0f else ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f)
}

/** Xtream-Codes API Client. */
object Xtream {
    private val server get() = normalizeServer(Prefs.server)
    private val user get() = Prefs.user
    private val pass get() = Prefs.pass

    fun normalizeServer(s: String): String {
        var u = s.trim().trimEnd('/')
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://$u"
        return u
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun api(action: String? = null, extra: String = ""): String =
        "$server/player_api.php?username=${enc(user)}&password=${enc(pass)}" +
            (action?.let { "&action=$it" } ?: "") + extra

    fun liveUrl(id: Int, format: String = Prefs.liveFormat) = "$server/live/${enc(user)}/${enc(pass)}/$id.$format"
    fun movieUrl(id: Int, ext: String) = "$server/movie/${enc(user)}/${enc(pass)}/$id.$ext"
    fun episodeUrl(id: String, ext: String) = "$server/series/${enc(user)}/${enc(pass)}/$id.$ext"
    fun xmltvUrl() = "$server/xmltv.php?username=${enc(user)}&password=${enc(pass)}"

    suspend fun login(): JSONObject = JSONObject(Http.text(api()))

    // ---------- Kategorien ----------
    private val catCache = mutableMapOf<Section, List<Category>>()

    suspend fun categories(section: Section, force: Boolean = false): List<Category> {
        if (!force) catCache[section]?.let { return it }
        val action = when (section) {
            Section.LIVE -> "get_live_categories"
            Section.MOVIES -> "get_vod_categories"
            Section.SERIES -> "get_series_categories"
        }
        val list = parseCategories(Http.text(api(action)))
        catCache[section] = list
        return list
    }

    private fun parseCategories(text: String): List<Category> {
        val a = JSONArray(text.ifBlank { "[]" })
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val name = o.optString("category_name").trim()
            Category(o.optString("category_id"), name, Country.of(name))
        }
    }

    /** Aktivierte Kategorien in gespeicherter Reihenfolge (oder Standard: Länder-Reihenfolge des Bereichs). */
    suspend fun enabledCategories(section: Section): List<Category> {
        val all = categories(section)
        val saved = Prefs.categoryOrder(section)
        if (saved != null) {
            val byId = all.associateBy { it.id }
            return saved.mapNotNull { byId[it] }
        }
        return defaultCategories(section, all)
    }

    fun defaultCategories(section: Section, all: List<Category>): List<Category> =
        section.countryOrder.flatMap { c -> all.filter { it.country == c && !Country.isAdult(it.name) } }

    // ---------- Live ----------
    private var liveCache: List<LiveChannel>? = null
    private val liveMutex = Mutex()

    suspend fun allLive(force: Boolean = false): List<LiveChannel> = liveMutex.withLock {
        if (!force) liveCache?.let { return it }
        val a = JSONArray(Http.text(api("get_live_streams")).ifBlank { "[]" })
        val list = withContext(Dispatchers.Default) {
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                LiveChannel(
                    id = o.optAny("stream_id")?.toIntOrNull() ?: 0,
                    providerNum = o.optAny("num")?.toIntOrNull() ?: Int.MAX_VALUE,
                    name = o.optString("name").trim(),
                    providerIcon = o.optAny("stream_icon"),
                    epgId = o.optAny("epg_channel_id"),
                    categoryId = o.optAny("category_id") ?: "",
                    hasArchive = o.optAny("tv_archive") == "1",
                )
            }
        }
        liveCache = list
        list
    }

    /**
     * Sender der aktivierten Kategorien, nummeriert: jedes Land beginnt wieder bei 1
     * (Griechenland 1, 2, 3 …, Deutschland 1, 2, 3 …, Türkei 1, 2, 3 …).
     */
    suspend fun numberedLive(): Map<Category, List<LiveChannel>> {
        val cats = enabledCategories(Section.LIVE)
        val byCat = allLive().groupBy { it.categoryId }
        val counters = mutableMapOf<String, Int>()
        val out = LinkedHashMap<Category, List<LiveChannel>>()
        for (c in cats) {
            val key = c.country?.code ?: "cat:${c.id}"
            val chans = (byCat[c.id] ?: emptyList()).filterNot { Country.isSeparator(it.name) }.sortedBy { it.providerNum }
            out[c] = chans.map { ch ->
                ch.copy().also {
                    it.country = c.country
                    val n = (counters[key] ?: 0) + 1
                    counters[key] = n
                    it.number = n
                }
            }
        }
        return out
    }

    // ---------- Filme ----------
    private val vodCache = mutableMapOf<String, List<VodItem>>()

    suspend fun vod(categoryId: String): List<VodItem> {
        vodCache[categoryId]?.let { return it }
        val a = JSONArray(Http.text(api("get_vod_streams", "&category_id=${enc(categoryId)}")).ifBlank { "[]" })
        val list = (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            VodItem(
                id = o.optAny("stream_id")?.toIntOrNull() ?: 0,
                name = Country.stripPrefix(o.optString("name")),
                poster = o.optAny("stream_icon"),
                rating = o.optAny("rating")?.takeIf { it != "0" && it.isNotBlank() },
                categoryId = categoryId,
                ext = o.optAny("container_extension") ?: "mp4",
                added = o.optAny("added")?.toLongOrNull() ?: 0L,
            )
        }.sortedByDescending { it.added }
        vodCache[categoryId] = list
        return list
    }

    suspend fun vodInfo(id: Int): VodInfo {
        val o = JSONObject(Http.text(api("get_vod_info", "&vod_id=$id"))).optJSONObject("info") ?: JSONObject()
        return VodInfo(
            plot = o.optAny("plot") ?: o.optAny("description"),
            genre = o.optAny("genre"),
            year = o.optAny("releasedate") ?: o.optAny("year"),
            duration = o.optAny("duration"),
            backdrop = o.optJSONArray("backdrop_path")?.optString(0)?.takeIf { it.startsWith("http") },
            cast = o.optAny("cast"),
            director = o.optAny("director"),
        )
    }

    // ---------- Serien ----------
    private val seriesCache = mutableMapOf<String, List<SeriesItem>>()

    suspend fun series(categoryId: String): List<SeriesItem> {
        seriesCache[categoryId]?.let { return it }
        val a = JSONArray(Http.text(api("get_series", "&category_id=${enc(categoryId)}")).ifBlank { "[]" })
        val list = (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            SeriesItem(
                id = o.optAny("series_id")?.toIntOrNull() ?: 0,
                name = Country.stripPrefix(o.optString("name")),
                cover = o.optAny("cover"),
                plot = o.optAny("plot"),
                rating = o.optAny("rating")?.takeIf { it != "0" && it.isNotBlank() },
                year = o.optAny("releaseDate") ?: o.optAny("year"),
                categoryId = categoryId,
            )
        }.sortedByDescending { it.id }
        seriesCache[categoryId] = list
        return list
    }

    suspend fun seriesInfo(id: Int): SeriesInfo {
        val root = JSONObject(Http.text(api("get_series_info", "&series_id=$id")))
        val info = root.optJSONObject("info") ?: JSONObject()
        val seasons = sortedMapOf<Int, List<Episode>>()
        val eps = root.opt("episodes")
        fun parseList(season: Int, arr: JSONArray) {
            seasons[season] = (0 until arr.length()).map { i ->
                val e = arr.getJSONObject(i)
                val ei = e.optJSONObject("info")
                Episode(
                    id = e.optAny("id") ?: "",
                    season = e.optAny("season")?.toIntOrNull() ?: season,
                    episode = e.optAny("episode_num")?.toIntOrNull() ?: (i + 1),
                    title = e.optString("title").trim(),
                    ext = e.optAny("container_extension") ?: "mp4",
                    plot = ei?.optAny("plot"),
                    image = ei?.optAny("movie_image"),
                    duration = ei?.optAny("duration"),
                )
            }.sortedBy { it.episode }
        }
        when (eps) {
            is JSONObject -> eps.keys().forEach { k -> eps.optJSONArray(k)?.let { parseList(k.toIntOrNull() ?: 0, it) } }
            is JSONArray -> (0 until eps.length()).forEach { i -> eps.optJSONArray(i)?.let { parseList(i + 1, it) } }
        }
        return SeriesInfo(
            plot = info.optAny("plot"),
            backdrop = info.optJSONArray("backdrop_path")?.optString(0)?.takeIf { it.startsWith("http") },
            genre = info.optAny("genre"),
            seasons = seasons,
        )
    }

    // ---------- EPG (Kurz-EPG über API) ----------
    suspend fun shortEpg(streamId: Int, limit: Int = 6): List<EpgEntry> = withContext(Dispatchers.IO) {
        val json = Http.text(api("get_short_epg", "&stream_id=$streamId&limit=$limit"))
        val arr = runCatching { JSONObject(json).optJSONArray("epg_listings") }.getOrNull() ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val start = o.optAny("start_timestamp")?.toLongOrNull()?.times(1000) ?: parseDate(o.optAny("start"))
            val end = o.optAny("stop_timestamp")?.toLongOrNull()?.times(1000) ?: parseDate(o.optAny("end") ?: o.optAny("stop"))
            if (start == null || end == null) return@mapNotNull null
            EpgEntry(b64(o.optString("title")), b64(o.optString("description")), start, end)
        }.sortedBy { it.start }
    }

    private fun parseDate(s: String?): Long? = s?.let {
        runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(it)?.time
        }.getOrNull()
    }

    /** Xtream liefert EPG-Texte Base64-kodiert (UTF-8). */
    private fun b64(s: String): String {
        if (s.isBlank()) return ""
        return runCatching { String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(s).trim()
    }

    fun clearCaches() {
        catCache.clear(); liveCache = null; vodCache.clear(); seriesCache.clear()
    }
}

/** Xtream liefert Zahlen mal als String, mal als Number, mal null. */
internal fun JSONObject.optAny(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val v = opt(key)?.toString()?.trim() ?: return null
    return v.takeIf { it.isNotEmpty() && it != "null" }
}
