package com.tvgrtvradio.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.Locale

/**
 * Extra live streams from the AliveGR project's public channel list (api.alivegr.app, the list the
 * open-source Kodi add-on plugin.video.alivegr uses). They are added to matching channels as
 * alternative sources labelled "alivegr" in the stream picker.
 *
 * Channels the playlist does not have are added as channels of their own in the matching group.
 *
 * Left out on purpose: relays on bare IP addresses / dynamic-DNS hosts, restream relays and streams
 * that need a spoofed device ID (x-roku-reserved-dev-id) – unofficial re-streams or access workarounds.
 */
class AliveGrSource(private val context: Context, private val client: OkHttpClient) {

    private val cache get() = File(context.filesDir, "alivegr_channels.json")

    /** One channel of the AliveGR list with the streams that may be used. */
    class Entry(val name: String, val group: String, val logo: String?, val keys: Set<String>, val streams: List<StreamSpec>)

    /** Network first, cached copy as fallback. */
    suspend fun load(): List<Entry> = withContext(Dispatchers.IO) {
        val text = runCatching {
            client.newCall(Request.Builder().url(URL).header("User-Agent", "GreeceTV/4 (Android TV)").build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body.string().also { cache.writeText(it) }
            }
        }.getOrElse { if (cache.exists()) cache.readText() else return@withContext emptyList() }
        runCatching { parse(text) }.getOrDefault(emptyList())
    }

    private fun parse(text: String): List<Entry> {
        val channels = JSONObject(text).getJSONArray("channels")
        val out = ArrayList<Entry>()
        for (i in 0 until channels.length()) {
            val ch = channels.getJSONObject(i)
            val name = ch.optString("name").trim()
            val keys = keys(name)
            if (keys.isEmpty()) continue
            val streams = ch.optJSONArray("streams") ?: continue
            val specs = ArrayList<StreamSpec>()
            for (j in 0 until streams.length()) {
                val s = streams.optJSONObject(j) ?: continue
                val url = s.optString("url").trim()
                if (!url.startsWith("http")) continue
                val host = url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
                if (host.matches(Regex("""\d+\.\d+\.\d+\.\d+""")) || blockedHosts.any { host == it || host.endsWith(".$it") }) continue
                val headers = LinkedHashMap<String, String>()
                s.optJSONObject("headers")?.let { h -> h.keys().forEach { k -> headers[k] = h.optString(k) } }
                if (headers.keys.any { it.startsWith("x-roku", ignoreCase = true) }) continue
                val keys2 = LinkedHashMap<String, String>()
                s.optJSONArray("drm")?.let { d ->
                    if (d.optString(0) != "org.w3.clearkey") return@let null
                    d.optJSONObject(1)?.let { k -> k.keys().forEach { kid -> keys2[kid.lowercase()] = k.optString(kid).lowercase() } }
                } ?: if (s.optJSONArray("drm") != null) continue else Unit
                val web = when {
                    host.endsWith("youtube.com") || host == "youtu.be" -> WebSource(WebMode.YOUTUBE)
                    host.endsWith("twitch.tv") || host.endsWith("kick.com") -> WebSource(WebMode.DIG)
                    else -> null
                }
                specs += StreamSpec(url, headers, keys2, web = web, source = SOURCE)
            }
            if (specs.isNotEmpty()) {
                out += Entry(name, ch.optString("group"), ch.optString("logo").takeIf { it.startsWith("http") }, keys, specs)
            }
        }
        return out
    }

    /**
     * Adds the AliveGR streams of the same channel (by normalised name) after the playlist's own,
     * and adds the AliveGR channels the playlist does not have as channels of their own.
     */
    fun merge(channels: List<Channel>, entries: List<Entry>): List<Channel> {
        if (entries.isEmpty()) return channels
        val byKey = HashMap<String, MutableList<StreamSpec>>()
        entries.forEach { e -> e.keys.forEach { k -> byKey.getOrPut(k) { ArrayList() } += e.streams } }
        val known = HashSet<String>()
        val merged = channels.map { ch ->
            val chKeys = keys(ch.name) + ch.tvgName?.let(::keys).orEmpty()
            known += chKeys
            val add = chKeys.flatMap { byKey[it].orEmpty() }.distinctBy { it.url }
            if (add.isEmpty()) ch
            else {
                val urls = ch.streams.map { it.url }.toHashSet()
                val fresh = add.filter { it.url !in urls }
                if (fresh.isEmpty()) ch else ch.copy(streams = (ch.streams + fresh).filterNot { it.isBlank }.ifEmpty { ch.streams })
            }
        }
        // Channels only AliveGR has; entries sharing a name key ("NS TV" / "NSTV") become one channel.
        val added = LinkedHashMap<String, Channel>()
        for (e in entries) {
            if (e.keys.any { it in known }) continue
            val group = groups[e.group] ?: continue
            val id = "${MediaKind.TV.name}:$SOURCE:${e.keys.min()}"
            val existing = e.keys.firstNotNullOfOrNull { k -> added.values.firstOrNull { c -> k in keys(c.name) } }
            if (existing != null) {
                added[existing.id] = existing.copy(streams = (existing.streams + e.streams).distinctBy { it.url })
            } else {
                added[id] = Channel(
                    id = id, number = 0, name = e.name, group = group, logo = e.logo, genre = null,
                    tvgId = null, tvgName = e.name, kind = MediaKind.TV, streams = e.streams,
                )
            }
        }
        if (added.isEmpty()) return merged
        // Each new channel goes to the end of its group; then numbers are given again.
        val result = merged.toMutableList()
        for (ch in added.values) {
            val last = result.indexOfLast { it.group == ch.group }
            if (last >= 0) result.add(last + 1, ch) else result.add(ch)
        }
        return result.sortedBy { M3uParser.groupRank(it.group) }.mapIndexed { i, c -> c.copy(number = i + 1) }
    }

    companion object {
        const val URL = "https://api.alivegr.app/v1/channels"
        const val SOURCE = "alivegr"

        /** AliveGR groups → the playlist's own group names. */
        private val groups = mapOf(
            "Panhellenic" to "ΠΑΝΕΛΛΑΔΙΚΑ", "Regional" to "ΠΕΡΙΦΕΡΕΙΑΚΑ", "Web TV" to "ΔΙΑΔΙΚΤΥΑΚΑ",
            "Cinema" to "ΤΑΙΝΙΕΣ", "Kids" to "ΠΑΙΔΙΚΑ", "Music" to "ΜΟΥΣΙΚΗ", "Sports" to "ΑΘΛΗΤΙΚΑ",
            "International" to "ΔΙΕΘΝΗ ΔΙΚΤΥΑ", "Pancypriot" to "ΠΑΓΚΥΠΡΙΑ",
        )

        /**
         * Dynamic-DNS hosts and restream relays that carry other broadcasters' films / cartoons or
         * re-send pay channels: left out (only the channels' own or licensed free streams are used).
         */
        private val blockedHosts = listOf(
            "ddns.net", "gotdns.com", "ath.cx", "dyndns.org", "no-ip.org",
            "bozztv.com", "smart-tv-data.com", "aftermind.xyz",
            // Ad pages behind a Cloudflare bot check, not streams.
            "anacon.org",
        )

        private val greek: Map<Char, List<String>> = mapOf(
            'Α' to listOf("A"), 'Β' to listOf("V", "B"), 'Γ' to listOf("G"), 'Δ' to listOf("D"), 'Ε' to listOf("E"),
            'Ζ' to listOf("Z"), 'Η' to listOf("I", "E", "H"), 'Θ' to listOf("TH"), 'Ι' to listOf("I"), 'Κ' to listOf("K"),
            'Λ' to listOf("L"), 'Μ' to listOf("M"), 'Ν' to listOf("N"), 'Ξ' to listOf("X"), 'Ο' to listOf("O"),
            'Π' to listOf("P"), 'Ρ' to listOf("R"), 'Σ' to listOf("S"), 'Τ' to listOf("T"), 'Υ' to listOf("Y", "I"),
            'Φ' to listOf("F"), 'Χ' to listOf("CH", "H"), 'Ψ' to listOf("PS"), 'Ω' to listOf("O"),
        )
        private val stop = Regex("""\b(HD|FHD|UHD|TV|CHANNEL|LIVE|GR|GREECE|TILEORASI|TILEORASH|TELEVISION)\b""")
        private val alias = mapOf(
            "STARKENTRIKISELLADAS" to "STARKELLADOS", "NEAKRITIS" to "NEATILEORASIKRITIS", "SAT" to "SAMIAKI",
            // AliveGR's "MAKEDONIA TV" is the playlist's "M.TV HD" (key "M"): its streams go there, no second channel.
            "MAKEDONIA" to "M",
        )

        /**
         * Name keys for matching across Greek/Latin spellings: "ΕΡΤ1 HD" ~ "ERT 1", "ΕΡΤ2 ΣΠΟΡ" ~ "ERT 2 SPORTS",
         * "Ηλέκτρα" ~ "HLEKTRA TV", "CretaTV" ~ "CRETA TV". Ambiguous letters give several variants.
         */
        fun keys(name: String): Set<String> {
            val base = name.replace(Regex("""\(.*?\)|\[.*?]"""), " ")
            val plain = Normalizer.normalize(base, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").uppercase(Locale.ROOT)
            var variants = listOf("")
            for (c in plain) {
                val opts = greek[c] ?: listOf(c.toString())
                variants = variants.flatMap { v -> opts.map { v + it } }.take(24)
            }
            return variants.mapNotNull { v ->
                val cleaned = v.replace(Regex("""SPOR\b"""), "SPORTS").replace(stop, " ").trim()
                    .replace(Regex("""^TV|TV$"""), " ")
                val k = cleaned.replace(Regex("[^A-Z0-9]"), "").replace(Regex("C$"), "S")
                k.ifEmpty { null }?.let { alias[it] ?: it }
            }.toSet()
        }
    }
}
