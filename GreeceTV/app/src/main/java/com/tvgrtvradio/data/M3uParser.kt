package com.tvgrtvradio.data

import java.util.Locale

/**
 * Parses the Greece TV M3U playlists.
 *
 * Supported extras after the URL (`url|options`):
 *  - `User-Agent=..&Referer=..`            plain request headers
 *  - `license_type=clearkey&license_key=KID:KEY&stream_headers={User-Agent=..}`
 *  - `#EXTVLCOPT:http-referrer=` / `http-user-agent=` and
 *    `#KODIPROP:inputstream.adaptive.license_key=` for third-party lists.
 *
 * Entries that only worked by scraping a website in a WebView (`|web...`), the
 * old `sec:` resolver entries and `==== SECTION ====` separators are dropped.
 */
object M3uParser {

    const val LOGO_HUB = "https://raw.githubusercontent.com/possiblelife/gtrvlst/refs/heads/main/"

    private val attrRegex = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")

    /** "ΕΡΤ1 HD (2)", "ΕΡΤ SPORTS 1 (ΕΝΑΛΛΑΚΤΙΚΟ)", "SKAI HD (1)" are alternative sources of one channel. */
    private val altSuffix = Regex(
        """\s*(?:\((?:\d+|vip|εναλλακτικο|εναλλακτικό|alt|backup|b)\)|[-–]\s*(?:εναλλακτικο|εναλλακτικό))\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /** Set by the app: `sec:` (VIP) entries are kept only when the VIP resolver is configured. */
    @Volatile var vipEnabled: Boolean = false

    /** Parses the playlist and folds duplicate entries into one channel with several streams. */
    fun parse(text: String, kind: MediaKind): List<Channel> {
        val merged = LinkedHashMap<String, MutableList<Channel>>()
        for (ch in parseEntries(text, kind)) {
            val key = ch.group.lowercase(Locale.ROOT) + "|" + mergeName(ch)
            merged.getOrPut(key) { ArrayList() } += ch
        }
        val seenIds = HashSet<String>()
        return merged.values.mapNotNull { list ->
            val first = list.first()
            if (!seenIds.add(first.id)) return@mapNotNull null
            first.copy(
                logo = list.firstNotNullOfOrNull { it.logo },
                streams = list.flatMap { it.streams }.distinctBy { it.url },
            )
        }.let { list -> if (kind == MediaKind.TV) list.sortedBy { groupRank(it.group) } else list }
            .mapIndexed { i, ch -> ch.copy(number = i + 1) }
    }

    /** TV group order requested by the user; every other group keeps its playlist order after these. */
    private val groupOrder = listOf("ΠΑΝΕΛΛΑΔΙΚΑ", "ΠΕΡΙΦΕΡΕΙΑΚΑ", "ΔΙΑΔΙΚΤΥΑΚΑ", "ΤΑΙΝΙΕΣ")

    /** Programme-guide websites, not channels. */
    private val hiddenGroups = setOf("ΤΗΛΕΟΠΤΙΚΑ ΠΡΟΓΡΑΜΜΑΤΑ")

    fun groupRank(group: String): Int {
        val g = group.trim().uppercase(Locale.ROOT)
        val i = groupOrder.indexOf(g)
        return if (i >= 0) i else groupOrder.size
    }

    /**
     * Same rule as the old app: entries of one group with the same tvg-name are one channel
     * (MEGA HD, MEGA HD (2), MEGA (vip), …). A digit right after the tvg-name means a different
     * channel (ΒΟΥΛΗ2 is not ΒΟΥΛΗ).
     */
    private fun mergeName(ch: Channel): String {
        val base = ch.name.lowercase(Locale.ROOT)
        val tvg = ch.tvgName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (tvg.isEmpty()) return base
        val next = if (base.startsWith(tvg)) base.getOrNull(tvg.length) else null
        return if (next != null && next.isDigit()) base else tvg
    }

    private fun parseEntries(text: String, kind: MediaKind): List<Channel> {
        val out = ArrayList<Channel>()
        var info: String? = null
        val pendingHeaders = LinkedHashMap<String, String>()
        val pendingKeys = LinkedHashMap<String, String>()

        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("﻿")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    info = line; pendingHeaders.clear(); pendingKeys.clear()
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val (k, v) = line.substringAfter(':').splitKv() ?: continue
                    when (k.lowercase(Locale.ROOT)) {
                        "http-referrer", "http-referer" -> pendingHeaders["Referer"] = v
                        "http-user-agent" -> pendingHeaders["User-Agent"] = v
                        "http-origin" -> pendingHeaders["Origin"] = v
                    }
                }
                line.startsWith("#KODIPROP:", ignoreCase = true) -> {
                    val (k, v) = line.substringAfter(':').splitKv() ?: continue
                    if (k.equals("inputstream.adaptive.license_key", true)) pendingKeys.putAll(parseKeys(v))
                }
                line.startsWith("#") -> Unit
                else -> {
                    val extinf = info ?: continue
                    info = null
                    val ch = buildChannel(extinf, line, kind, out.size + 1, pendingHeaders, pendingKeys)
                    if (ch != null) out += ch
                }
            }
        }
        return out
    }

    private fun buildChannel(
        extinf: String,
        urlLine: String,
        kind: MediaKind,
        number: Int,
        extraHeaders: Map<String, String>,
        extraKeys: Map<String, String>,
    ): Channel? {
        val attrs = attrRegex.findAll(extinf).associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2].trim() }
        val name = attrRegex.replace(extinf, "").substringAfter(',', "").trim()
            .ifEmpty { attrs["tvg-name"].orEmpty() }
            .replace(altSuffix, "").trim()
        if (name.isEmpty() || name.startsWith("====")) return null

        val stream = parseStream(urlLine) ?: return null
        val group = attrs["group-title"].orEmpty().ifBlank { "ΑΛΛΑ" }
        if (group.trim().uppercase(Locale.ROOT) in hiddenGroups) return null
        val logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }?.replace("hub://", LOGO_HUB)

        return Channel(
            id = "${kind.name}:${name.lowercase(Locale.ROOT)}:${group.lowercase(Locale.ROOT)}",
            number = number,
            name = name,
            group = group,
            logo = logo,
            genre = attrs["tvg-genre"]?.takeIf { it.isNotBlank() },
            tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
            tvgName = attrs["tvg-name"]?.takeIf { it.isNotBlank() },
            kind = kind,
            streams = listOf(
                stream.copy(
                    headers = extraHeaders + stream.headers,
                    clearKeys = extraKeys + stream.clearKeys,
                ),
            ),
        )
    }

    internal fun parseStream(line: String): StreamSpec? {
        if (line.trim().equals(BLANK, ignoreCase = true)) return StreamSpec(BLANK)
        if (line.startsWith("sec:", ignoreCase = true)) {
            val key = line.substringAfter(':').trim()
            return if (vipEnabled && key.isNotEmpty()) StreamSpec(url = "sec:$key", vipKey = key) else null
        }
        val url = line.substringBefore('|').trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return null
        val options = line.substringAfter('|', "").trim()
        val host = url.substringAfter("://").substringBefore('/').lowercase(Locale.ROOT)
        if (host.endsWith("youtube.com") || host == "youtu.be") {
            return StreamSpec(url, web = WebSource(WebMode.YOUTUBE))
        }
        if (options.startsWith("web", ignoreCase = true)) {
            // webdig / weballdig / webdeskdig / webdelayalldig / webview / webepg / webdeskepg
            val token = options.substringBefore(' ').lowercase(Locale.ROOT)
            return StreamSpec(
                url,
                web = WebSource(
                    mode = if ("dig" in token) WebMode.DIG else WebMode.PAGE,
                    desktop = "desk" in token,
                    delayMs = if ("delay" in token) 4_000 else 0,
                ),
            )
        }

        val headers = LinkedHashMap<String, String>()
        val keys = LinkedHashMap<String, String>()
        for ((k, v) in splitOptions(options)) {
            when (k.lowercase(Locale.ROOT)) {
                "license_type" -> Unit
                "license_key" -> keys.putAll(parseKeys(v))
                "stream_headers" -> splitOptions(v.removePrefix("{").removeSuffix("}"))
                    .forEach { (hk, hv) -> headers[normalizeHeader(hk)] = hv }
                else -> headers[normalizeHeader(k)] = v
            }
        }
        return StreamSpec(url, headers, keys)
    }

    /** Splits `a=1&b={x=1&y=2}` on top-level `&` only. */
    private fun splitOptions(s: String): List<Pair<String, String>> {
        if (s.isBlank()) return emptyList()
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        var depth = 0
        for (c in s) {
            when {
                c == '{' -> { depth++; sb.append(c) }
                c == '}' -> { depth--; sb.append(c) }
                c == '&' && depth == 0 -> { parts += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
        }
        parts += sb.toString()
        return parts.mapNotNull { it.splitKv() }
    }

    private fun String.splitKv(): Pair<String, String>? {
        val i = indexOf('=')
        if (i <= 0) return null
        return substring(0, i).trim() to substring(i + 1).trim()
    }

    private fun parseKeys(v: String): Map<String, String> =
        v.split(',').mapNotNull { pair ->
            val kid = pair.substringBefore(':').trim()
            val key = pair.substringAfter(':', "").trim()
            if (kid.isHex() && key.isHex()) kid.lowercase(Locale.ROOT) to key.lowercase(Locale.ROOT) else null
        }.toMap()

    private fun String.isHex() = length == 32 && all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }

    private fun normalizeHeader(k: String): String = when (k.lowercase(Locale.ROOT)) {
        "user-agent", "useragent" -> "User-Agent"
        "referer", "referrer" -> "Referer"
        "origin" -> "Origin"
        else -> k
    }
}
