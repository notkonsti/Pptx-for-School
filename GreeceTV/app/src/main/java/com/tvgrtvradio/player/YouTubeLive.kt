package com.tvgrtvradio.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Finds the video a YouTube channel is streaming live right now (…/@channel/live redirects to it)
 * and returns the official embed player page for it.
 */
object YouTubeLive {

    suspend fun embedUrl(client: OkHttpClient, channelUrl: String): String? = withContext(Dispatchers.IO) {
        Regex("""(?:v=|youtu\.be/|/embed/|/live/)([\w-]{11})""").find(channelUrl)?.let { return@withContext embed(it.groupValues[1]) }
        val handle = Regex("""youtube\.com/(@[^/?#]+|channel/[^/?#]+|c/[^/?#]+|user/[^/?#]+)""").find(channelUrl)?.groupValues?.get(1)
            ?: return@withContext null
        val request = Request.Builder()
            .url("https://www.youtube.com/$handle/live")
            .header("User-Agent", DESKTOP_UA)
            .header("Accept-Language", "el-GR,el;q=0.9,en;q=0.5")
            // Skips the EU consent page.
            .header("Cookie", "SOCS=CAI; CONSENT=YES+1")
            .build()
        val html = client.newCall(request).execute().use { if (it.isSuccessful) it.body.string() else return@withContext null }
        val canonical = Regex("""<link rel="canonical" href="https://www\.youtube\.com/watch\?v=([\w-]{11})"""").find(html)
        val isLive = html.contains("\"isLiveNow\":true") || html.contains("\"isLive\":true")
        if (canonical != null && isLive && !channelUrl.contains("/videos")) return@withContext embed(canonical.groupValues[1])
        // Not live (or a /videos channel such as the kids' channels): play the channel's uploads.
        val channelId = Regex(""""(?:channelId|externalId)":"(UC[\w-]{22})"""").find(html)?.groupValues?.get(1)
            ?: Regex("""youtube\.com/channel/(UC[\w-]{22})""").find(html)?.groupValues?.get(1)
            ?: return@withContext null
        "https://www.youtube.com/embed/videoseries?list=UU${channelId.removePrefix("UC")}&autoplay=1&controls=0&rel=0&modestbranding=1&playsinline=1"
    }

    private fun embed(id: String) =
        "https://www.youtube.com/embed/$id?autoplay=1&controls=0&rel=0&modestbranding=1&playsinline=1&iv_load_policy=3"

    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
}
