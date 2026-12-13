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
 * Left out on purpose: relays on bare IP addresses / dynamic-DNS hosts and streams that need a
 * spoofed device ID (x-roku-reserved-dev-id) – those are unofficial re-streams or access workarounds.
 */
class AliveGrSource(private val context: Context, private val client: OkHttpClient) {

    private val cache get() = File(context.filesDir, "alivegr_channels.json")

    /** Normalised channel name → streams. Network first, cached copy as fallback. */
    suspend fun load(): Map<String, List<StreamSpec>> = withContext(Dispatchers.IO) {
        val text = runCatching {
            client.newCall(Request.Builder().url(URL).header("User-Agent", "GreeceTV/4 (Android TV)").build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body.string().also { cache.writeText(it) }
            }
        }.getOrElse { if (cache.exists()) cache.readText() else return@withContext emptyMap() }
        runCatching { parse(text) }.getOrDefault(emptyMap())
    }

    private fun parse(text: String): Map<String, List<StreamSpec>> {
        val channels = JSONObject(text).getJSONArray("channels")
        val out = HashMap<String, MutableList<StreamSpec>>()
        for (i in 0 until channels.length()) {
            val ch = channels.getJSONObject(i)
            val keys = keys(ch.optString("name"))
            if (keys.isEmpty()) continue
            val streams = ch.optJSONArray("streams") ?: continue
            for (j in 0 until streams.length()) {
                val s = streams.optJSONObject(j) ?: continue
                val url = s.optString("url").trim()
                if (!url.startsWith("http")) continue
                val host = url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
                if (host.matches(Regex("""\d+\.\d+\.\d+\.\d+""")) || host.endsWith("ddns.net")) continue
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
                val spec = StreamSpec(url, headers, keys2, web = web, source = SOURCE)
                keys.forEach { k -> out.getOrPut(k) { ArrayList() } += spec }
            }
        }
        return out
    }

    /** Adds the AliveGR streams of the same channel (by normalised name) after the playlist's own. */
    fun merge(channels: List<Channel>, extra: Map<String, List<StreamSpec>>): List<Channel> {
        if (extra.isEmpty()) return channels
        return channels.map { ch ->
            val add = (keys(ch.name) + ch.tvgName?.let(::keys).orEmpty())
                .flatMap { extra[it].orEmpty() }.distinctBy { it.url }
            if (add.isEmpty()) ch
            else {
                val known = ch.streams.map { it.url }.toHashSet()
                val fresh = add.filter { it.url !in known }
                if (fresh.isEmpty()) ch else ch.copy(streams = (ch.streams + fresh).filterNot { it.isBlank }.ifEmpty { ch.streams })
            }
        }
    }

    companion object {
        const val URL = "https://api.alivegr.app/v1/channels"
        const val SOURCE = "alivegr"

        private val greek: Map<Char, List<String>> = mapOf(
            'Α' to listOf("A"), 'Β' to listOf("V", "B"), 'Γ' to listOf("G"), 'Δ' to listOf("D"), 'Ε' to listOf("E"),
            'Ζ' to listOf("Z"), 'Η' to listOf("I", "E", "H"), 'Θ' to listOf("TH"), 'Ι' to listOf("I"), 'Κ' to listOf("K"),
            'Λ' to listOf("L"), 'Μ' to listOf("M"), 'Ν' to listOf("N"), 'Ξ' to listOf("X"), 'Ο' to listOf("O"),
            'Π' to listOf("P"), 'Ρ' to listOf("R"), 'Σ' to listOf("S"), 'Τ' to listOf("T"), 'Υ' to listOf("Y", "I"),
            'Φ' to listOf("F"), 'Χ' to listOf("CH", "H"), 'Ψ' to listOf("PS"), 'Ω' to listOf("O"),
        )
        private val stop = Regex("""\b(HD|FHD|UHD|TV|CHANNEL|LIVE|GR|GREECE|TILEORASI|TILEORASH|TELEVISION)\b""")
        private val alias = mapOf("STARKENTRIKISELLADAS" to "STARKELLADOS", "NEAKRITIS" to "NEATILEORASIKRITIS", "SAT" to "SAMIAKI")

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
