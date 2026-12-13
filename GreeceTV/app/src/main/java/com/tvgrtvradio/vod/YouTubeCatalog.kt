package com.tvgrtvradio.vod

import com.tvgrtvradio.player.YouTubeLive
import okhttp3.OkHttpClient
import okhttp3.Request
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
        val items = lockups(html).filter { it.isPlaylist }
        val uploads = channelId?.let { "UU" + it.removePrefix("UC") }
        return uploads to items
    }

    fun videos(playlistId: String): List<Item> {
        val html = get("https://www.youtube.com/playlist?list=$playlistId") ?: return emptyList()
        return lockups(html).filter { !it.isPlaylist }
    }

    private fun get(url: String): String? {
        val req = Request.Builder().url(url)
            .header("User-Agent", YouTubeLive.DESKTOP_UA)
            .header("Accept-Language", "el-GR,el;q=0.9,en;q=0.5")
            .header("Cookie", "SOCS=CAI; CONSENT=YES+1")
            .build()
        return runCatching { client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null } }.getOrNull()
    }

    private fun lockups(html: String): List<Item> {
        val marker = "var ytInitialData = "
        val start = html.indexOf(marker).takeIf { it >= 0 } ?: return emptyList()
        val from = start + marker.length
        val end = html.indexOf(";</script>", from).takeIf { it > from } ?: return emptyList()
        val root = runCatching { JSONObject(html.substring(from, end)) }.getOrNull() ?: return emptyList()
        val found = ArrayList<JSONObject>()
        walk(root, found)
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

    private fun walk(o: Any?, out: MutableList<JSONObject>) {
        when (o) {
            is JSONObject -> {
                o.optJSONObject("lockupViewModel")?.let { out.add(it); return }
                val keys = o.keys()
                while (keys.hasNext()) walk(o.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i), out)
        }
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
