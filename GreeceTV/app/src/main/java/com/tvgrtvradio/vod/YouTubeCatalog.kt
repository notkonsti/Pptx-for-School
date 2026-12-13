package com.tvgrtvradio.vod

import com.tvgrtvradio.player.YouTubeLive
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads the public pages of official YouTube channels: their playlists (= shows) and the videos
 * in a playlist. Playback always goes through YouTube's own embed player.
 */
class YouTubeCatalog(private val client: OkHttpClient) {

    data class Item(val id: String, val title: String, val thumb: String?, val badge: String?, val isPlaylist: Boolean)

    /** The channel's playlists, plus its uploads as the first entry ("Neueste Videos"). */
    fun playlists(channel: String): Pair<String?, List<Item>> {
        val html = get("https://www.youtube.com/$channel/playlists") ?: return null to emptyList()
        val channelId = Regex(""""externalId":"(UC[\w-]{22})"""").find(html)?.groupValues?.get(1)
        val items = withContinuations(html, MAX_PLAYLIST_PAGES).filter { it.isPlaylist }
        val uploads = channelId?.let { "UU" + it.removePrefix("UC") }
        return uploads to items
    }

    fun videos(playlistId: String): List<Item> {
        val html = get("https://www.youtube.com/playlist?list=$playlistId") ?: return emptyList()
        return withContinuations(html, MAX_VIDEO_PAGES).filter { !it.isPlaylist }
    }

    private fun get(url: String): String? {
        val req = Request.Builder().url(url)
            .header("User-Agent", YouTubeLive.DESKTOP_UA)
            .header("Accept-Language", "el-GR,el;q=0.9,en;q=0.5")
            .header("Cookie", "SOCS=CAI; CONSENT=YES+1")
            .build()
        return runCatching { client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null } }.getOrNull()
    }

    /** The page's items plus the next pages YouTube loads when you scroll down (long series, big channels). */
    private fun withContinuations(html: String, maxPages: Int): List<Item> {
        val marker = "var ytInitialData = "
        val start = html.indexOf(marker).takeIf { it >= 0 } ?: return emptyList()
        val from = start + marker.length
        val end = html.indexOf(";</script>", from).takeIf { it > from } ?: return emptyList()
        val root = runCatching { JSONObject(html.substring(from, end)) }.getOrNull() ?: return emptyList()
        val version = Regex(""""INNERTUBE_CONTEXT_CLIENT_VERSION":"([^"]+)"""").find(html)?.groupValues?.get(1)
        val found = ArrayList<JSONObject>()
        var tokens = ArrayList<String>()
        walk(root, found, tokens)
        val used = HashSet<String>()
        var page = 0
        while (version != null && page++ < maxPages) {
            val token = tokens.firstOrNull { it !in used } ?: break
            used += token
            val next = browse(version, token) ?: break
            val more = ArrayList<JSONObject>()
            tokens = ArrayList()
            walk(next, more, tokens)
            if (more.isEmpty()) break
            found += more
        }
        return items(found)
    }

    private fun browse(version: String, token: String): JSONObject? {
        val body = JSONObject()
            .put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", version).put("hl", "el")))
            .put("continuation", token)
            .toString()
        val req = Request.Builder().url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
            .header("User-Agent", YouTubeLive.DESKTOP_UA)
            .header("Cookie", "SOCS=CAI; CONSENT=YES+1")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        return runCatching {
            client.newCall(req).execute().use { if (it.isSuccessful) JSONObject(it.body.string()) else null }
        }.getOrNull()
    }

    private fun items(found: List<JSONObject>): List<Item> {
        val seen = HashSet<String>()
        return found.mapNotNull { v ->
            val id = v.optString("contentId").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            if (!seen.add(id)) return@mapNotNull null
            val type = v.optString("contentType")
            val title = v.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
                ?.optJSONObject("title")?.optString("content").orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val image = v.optJSONObject("contentImage")
            Item(
                id = id,
                title = title,
                thumb = image?.let(::lastSource),
                badge = image?.let(::badge),
                isPlaylist = "PLAYLIST" in type,
            )
        }
    }

    private fun walk(o: Any?, out: MutableList<JSONObject>, tokens: MutableList<String>) {
        when (o) {
            is JSONObject -> {
                o.optJSONObject("lockupViewModel")?.let { out.add(it); return }
                o.optJSONObject("continuationCommand")?.optString("token")?.takeIf { it.isNotEmpty() }?.let { tokens.add(it) }
                val keys = o.keys()
                while (keys.hasNext()) walk(o.opt(keys.next()), out, tokens)
            }
            is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i), out, tokens)
        }
    }

    private companion object {
        const val MAX_PLAYLIST_PAGES = 4
        const val MAX_VIDEO_PAGES = 12
    }

    /** Biggest thumbnail in the first "sources" array. */
    private fun lastSource(o: Any?): String? {
        when (o) {
            is JSONObject -> {
                o.optJSONArray("sources")?.let { s -> if (s.length() > 0) return s.optJSONObject(s.length() - 1)?.optString("url") }
                val keys = o.keys()
                while (keys.hasNext()) lastSource(o.opt(keys.next()))?.let { return it }
            }
            is JSONArray -> for (i in 0 until o.length()) lastSource(o.opt(i))?.let { return it }
        }
        return null
    }

    private fun badge(o: Any?): String? {
        when (o) {
            is JSONObject -> {
                o.optJSONObject("thumbnailBadgeViewModel")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { return it }
                val keys = o.keys()
                while (keys.hasNext()) badge(o.opt(keys.next()))?.let { return it }
            }
            is JSONArray -> for (i in 0 until o.length()) badge(o.opt(i))?.let { return it }
        }
        return null
    }
}
