package com.johntv.app.data

import android.content.Context
import org.json.JSONObject
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Ordnet Sendernamen dem aktuellen, offiziellen Logo des jeweiligen LANDES zu.
 * Quelle: github.com/tv-logo/tv-logos (wird laufend aktualisiert, pro Land getrennt).
 * Dadurch bekommt "ANT1 HD" in der Griechenland-Kategorie garantiert das griechische ANT1-Logo
 * und "Mega FHD" das griechische MEGA-Logo – nie ein gleichnamiges Logo aus einem anderen Land.
 * Wird kein sicherer Treffer gefunden, bleibt das Logo des Anbieters.
 */
object Logos {
    private const val BASE = "https://raw.githubusercontent.com/tv-logo/tv-logos/main/countries"
    private val folder = mapOf("gr" to "greece", "de" to "germany", "tr" to "turkey")

    /** cc -> (slug ohne Länderkürzel -> Dateiname ohne .png) */
    private val index = HashMap<String, Map<String, String>>()
    private val cache = ConcurrentHashMap<String, String>()
    private const val NONE = "-"

    private val aliases: Map<String, Map<String, String>> = mapOf(
        "gr" to mapOf(
            "mega" to "mega-channel", "mega-tv" to "mega-channel", "mega-gr" to "mega-channel", "mega-news" to "mega-channel",
            "ant-1" to "ant1", "antenna" to "ant1", "ant1-tv" to "ant1", "ant1-europe" to "ant1", "antenna-1" to "ant1",
            "skai" to "skai-tv", "star" to "star-channel", "star-tv" to "star-channel",
            "alpha" to "alpha-tv", "alpha-channel" to "alpha-tv", "open" to "open-tv", "open-beyond" to "open-tv",
            "ert-1" to "ert1", "ert" to "ert1", "ert-2" to "ert2-spor", "ert2" to "ert2-spor", "ert-2-sport" to "ert2-spor",
            "ert-3" to "ert3", "ert-world" to "ert1", "ert-news" to "ert-news", "ertnews" to "ert-news",
            "action24" to "action-24", "action-24-tv" to "action-24",
            "vouli" to "vouli-tv", "hellenic-parliament" to "vouli-tv", "kontra" to "kontra-channel", "kontra-tv" to "kontra-channel",
            "epsilon" to "epsilon-tv", "e-tv" to "epsilon-tv", "makedonia" to "makedonia-tv", "mak-tv" to "makedonia-tv",
            "4e" to "4e-tv", "blue-sky-tv" to "blue-sky", "creta-tv" to "creta", "art-tv" to "art",
            "nova-sports-1" to "nova-sports-1", "novasports-1" to "nova-sports-1", "novasports-2" to "nova-sports-2",
            "novasports-3" to "nova-sports-3", "novasports-4" to "nova-sports-4", "novasports-5" to "nova-sports-5",
            "novasports-6" to "nova-sports-6", "novasports-start" to "nova-sports-start", "novasports-prime" to "nova-sports-prime",
            "novasports-news" to "nova-sports-news", "novacinema-1" to "nova-cinema-1", "novacinema-2" to "nova-cinema-2",
            "novacinema-3" to "nova-cinema-3", "novacinema-4" to "nova-cinema-4",
        ),
        "de" to mapOf(
            "ard" to "das-erste", "ard-das-erste" to "das-erste", "erste" to "das-erste", "daserste" to "das-erste",
            "pro7" to "pro-sieben", "prosieben" to "pro-sieben", "pro-7" to "pro-sieben", "pro7-maxx" to "pro-sieben-maxx",
            "prosieben-maxx" to "pro-sieben-maxx", "pro7-fun" to "pro-sieben-fun",
            "sat1" to "sat-1", "sat-1-gold" to "sat-1-gold", "sat1-gold" to "sat-1-gold", "sat1-emotions" to "sat-1-emotions",
            "rtl2" to "rtl-zwei", "rtl-2" to "rtl-zwei", "rtlzwei" to "rtl-zwei", "rtl-ii" to "rtl-zwei",
            "rtlup" to "rtl-up", "rtl-nitro" to "nitro", "nitro" to "nitro",
            "kabel-1" to "kabel-eins", "kabel1" to "kabel-eins", "kabel-1-doku" to "kabel-eins-doku", "kabel1-doku" to "kabel-eins-doku",
            "n-tv" to "ntv", "zdfneo" to "zdf-neo", "zdfinfo" to "zdf-info", "tele5" to "tele-5", "sport-1" to "sport1",
            "tagesschau-24" to "tagesschau24", "br" to "br-fernsehen", "br-fernsehen" to "br-fernsehen",
            "welt-n24" to "welt", "n24" to "welt", "super-rtl" to "rtl-super", "rtl-super" to "rtl-super",
        ),
        "tr" to mapOf(
            "trt1" to "trt-1", "trt-1" to "trt-1", "trt-haber" to "trt-haber", "trthaber" to "trt-haber",
            "trt-spor" to "trt-spor", "trtspor" to "trt-spor", "trt-cocuk" to "trt-cocuk", "trtcocuk" to "trt-cocuk",
            "trt-turk" to "trt-turk", "trt-belgesel" to "trt-belgesel", "trt-muzik" to "trt-muzik",
            "star" to "star-tv", "startv" to "star-tv", "showtv" to "show", "kanald" to "kanal-d",
            "kanal-d" to "kanal-d", "tv-8" to "tv8", "tv-8-5" to "tv85", "tv8-5" to "tv85", "tv8-int" to "tv8-int",
            "a-tv" to "atv", "fox-tv" to "now", "fox" to "now", "now-tv" to "now", "teve-2" to "teve2", "tv2" to "teve2",
            "cnnturk" to "cnn-turk", "cnn-turk" to "cnn-turk", "ntv" to "ntv", "haber-turk" to "haberturk",
            "beyaz" to "beyaz-tv", "360-tv" to "360", "tv360" to "360", "a-spor" to "a-spor", "aspor" to "a-spor",
            "a-haber" to "a-haber", "ahaber" to "a-haber", "kanal-7" to "kanal-7", "kanal7" to "kanal-7",
            "tgrt" to "tgrt-haber", "halk" to "halk-tv", "sozcu" to "sozcu-tv", "dmax" to "dmax", "tlc" to "tlc",
        ),
    )

    fun init(ctx: Context) {
        runCatching { load(ctx.assets.open("logo_index.json").bufferedReader(Charsets.UTF_8).readText()) }
    }

    internal fun load(text: String) {
        run {
            val json = JSONObject(text)
            for (cc in folder.keys) {
                val arr = json.getJSONArray(cc)
                val m = HashMap<String, String>()
                for (i in 0 until arr.length()) {
                    val file = arr.getString(i)
                    val slug = file.removeSuffix("-$cc")
                    // Hauptlogo bevorzugen (nicht "-alt", "-hz" o. ä.)
                    val existing = m[slug]
                    if (existing == null || file.length < existing.length) m[slug] = file
                }
                index[cc] = m
            }
        }
    }

    fun resolve(name: String, country: Country?): String? {
        val cc = country?.code ?: return null
        val key = "$cc|$name"
        cache[key]?.let { return it.takeIf { v -> v != NONE } }
        val file = find(name, cc)
        val url = file?.let { "$BASE/${folder[cc]}/$it.png" }
        cache[key] = url ?: NONE
        return url
    }

    private fun find(name: String, cc: String): String? {
        val idx = index[cc] ?: return null
        var slug = slugify(clean(name))
        // "ΕΡΤ" in griechischen bzw. lateinisch nachgebildeten Buchstaben ("EPT") -> "ert"
        if (cc == "gr") slug = slug.replace(Regex("^ept(?=-|\\d|$)"), "ert")
        if (slug.isBlank()) return null
        val al = aliases[cc].orEmpty()

        val tries = buildList {
            add(slug)
            al[slug]?.let { add(it) }
            add(slug.replace(Regex("-(\\d+)$"), "$1"))       // "ert-1" -> "ert1"
            add(slug.replace(Regex("([a-z])(\\d+)$"), "$1-$2")) // "trt1" -> "trt-1"
            add("$slug-tv"); add("$slug-channel")
            add(slug.removeSuffix("-tv")); add(slug.removeSuffix("-channel"))
            add(slug.replace("-", ""))
        }
        for (t in tries) {
            al[t]?.let { a -> idx[a]?.let { return it } }
            idx[t]?.let { return it }
        }
        // vorsichtiger Token-Vergleich: erstes Wort muss gleich sein, Rest überwiegend identisch
        val tokens = slug.split('-').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        var best: String? = null
        var bestScore = 0.0
        for ((s, file) in idx) {
            val ct = s.split('-').filter { it.isNotEmpty() }
            if (ct.first() != tokens.first()) continue
            val inter = tokens.intersect(ct.toSet()).size.toDouble()
            val score = inter / (tokens.toSet() + ct.toSet()).size
            if (score > bestScore || (score == bestScore && best != null && file.length < best.length)) { bestScore = score; best = file }
        }
        return best.takeIf { bestScore >= 0.67 }
    }

    private val qualityTokens = Regex(
        "\\b(FHD|UHD|HD|SD|HQ|LQ|4K|8K|HEVC|H265|H\\.265|H264|1080P?|720P?|2160P?|50FPS|60FPS|RAW|BACKUP|BK|VIP|PLUS\\+|MULTI|AUDIO|ᴴᴰ|ᶠᴴᴰ|ᵁᴴᴰ|\\(.*?\\)|\\[.*?])\\b",
        RegexOption.IGNORE_CASE,
    )

    /** Entfernt Länderpräfixe ("GR:", "|DE|", "TR -"), Qualitätskennzeichen und Klammern. */
    fun clean(name: String): String {
        var n = name.trim()
        n = n.replace(Regex("^[\\[(|]?\\s*[A-Za-z]{2,3}\\s*[\\])|:\\-]+\\s*"), "")
        n = n.replace(Regex("[\\[(].*?[\\])]"), " ")
        n = n.replace(Regex("[ᴴᴰᶠᵁ]+"), " ")
        repeat(2) { n = qualityTokens.replace(n, " ") }
        return n.replace(Regex("\\s+"), " ").trim()
    }

    private val greekMap = mapOf(
        'α' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "i", 'θ' to "th",
        'ι' to "i", 'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'π' to "p",
        'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "y", 'φ' to "f", 'χ' to "ch", 'ψ' to "ps", 'ω' to "o",
    )

    fun slugify(s: String): String {
        val lower = s.lowercase()
            .replace("ß", "ss").replace("ı", "i")
            .replace("&", " and ").replace("+", " plus ")
        val noAccents = Normalizer.normalize(lower, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        val latin = buildString { noAccents.forEach { c -> append(greekMap[c] ?: c.toString()) } }
        return latin.replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }
}
