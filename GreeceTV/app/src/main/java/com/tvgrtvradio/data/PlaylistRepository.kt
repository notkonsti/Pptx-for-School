package com.tvgrtvradio.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed interface LoadState {
    data object Loading : LoadState
    data class Ready(val channels: List<Channel>, val fromCache: Boolean) : LoadState
    data class Failed(val message: String) : LoadState
}

/**
 * Downloads the playlists, keeps the last good copy on disk so the app
 * still opens instantly (and offline-tolerant) on the next launch.
 */
class PlaylistRepository(
    private val context: Context,
    private val client: OkHttpClient,
    private val settings: SettingsStore,
) {
    private val aliveGr = AliveGrSource(context, client)
    @Volatile private var aliveGrStreams: List<AliveGrSource.Entry> = emptyList()
    private val states = MediaKind.entries.associateWith { MutableStateFlow<LoadState>(LoadState.Loading) }
    private val locks = MediaKind.entries.associateWith { Mutex() }

    fun state(kind: MediaKind): StateFlow<LoadState> = states.getValue(kind).asStateFlow()

    fun channels(kind: MediaKind): List<Channel> =
        (states.getValue(kind).value as? LoadState.Ready)?.channels.orEmpty()

    fun find(id: String): Channel? =
        MediaKind.entries.firstNotNullOfOrNull { k -> channels(k).firstOrNull { it.id == id } }

    /** Shows the disk cache immediately (if any) then refreshes from the network. */
    suspend fun load(kind: MediaKind, force: Boolean = false) = locks.getValue(kind).withLock {
        val flow = states.getValue(kind)
        if (!force && flow.value is LoadState.Ready && !(flow.value as LoadState.Ready).fromCache) return@withLock

        val cache = cacheFile(kind)
        if (flow.value !is LoadState.Ready && cache.exists()) {
            val cached = withContext(Dispatchers.Default) { withLogos(M3uParser.parse(withExtras(cache.readText(), kind), kind)) }
            if (cached.isNotEmpty()) flow.value = LoadState.Ready(cached, fromCache = true)
        }

        val url = settings.current().let { if (kind == MediaKind.TV) it.tvPlaylistUrl else it.radioPlaylistUrl }
        try {
            val text = download(url)
            if (kind == MediaKind.TV) aliveGrStreams = aliveGr.load()
            val parsed = withContext(Dispatchers.Default) {
                // Logos last, so channels added from AliveGR get their tiles too.
                withLogos(M3uParser.parse(withExtras(text, kind), kind).let { if (kind == MediaKind.TV) aliveGr.merge(it, aliveGrStreams) else it })
            }
            if (parsed.isEmpty()) throw IOException(context.getString(com.tvgrtvradio.R.string.playlist_empty))
            withContext(Dispatchers.IO) { cache.writeText(text) }
            flow.value = LoadState.Ready(parsed, fromCache = false)
        } catch (e: IOException) {
            flow.update { current ->
                if (current is LoadState.Ready) current
                else LoadState.Failed(e.message ?: context.getString(com.tvgrtvradio.R.string.network_error))
            }
        }
    }

    suspend fun ensureLoaded(kind: MediaKind) {
        if (states.getValue(kind).value !is LoadState.Ready) load(kind)
    }

    private suspend fun download(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException(context.getString(com.tvgrtvradio.R.string.playlist_http, response.code))
            response.body.string()
        }
    }

    /**
     * Current, transparent logos shipped with the app (assets/logos, taken from each channel's
     * official website) replace the playlist logos. Dark logos are marked with "#dark".
     */
    private val logoIndex: Map<String, String> by lazy {
        runCatching {
            val o = org.json.JSONObject(context.assets.open("logos/index.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith { k ->
                val v = o.getJSONObject(k)
                // Style travels with the URL: #bg=RRGGBB (brand tile), ;w (white logo), ;dark (light tile)
                val style = buildList {
                    if (!v.isNull("bg")) add("bg=" + v.getString("bg").removePrefix("#"))
                    if (!v.isNull("tint")) add("w")
                    if (v.optBoolean("dark")) add("dark")
                }
                "file:///android_asset/logos/${v.getString("f")}" + if (style.isEmpty()) "" else "#" + style.joinToString(";")
            }
        }.getOrDefault(emptyMap())
    }

    /** Finished 16:9 tiles designed by the user (assets/tiles): shown as they are, edge to edge. */
    private val tileIndex: Map<String, String> by lazy {
        runCatching {
            val o = org.json.JSONObject(context.assets.open("tiles/index.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith { k -> "file:///android_asset/tiles/${o.getString(k)}#tile" }
        }.getOrDefault(emptyMap())
    }

    private fun withLogos(channels: List<Channel>): List<Channel> = channels.map { ch ->
        val key = (ch.group.trim() + "|" + ch.name.trim()).lowercase()
        val hit = tileIndex[key] ?: logoIndex[key] ?: return@map ch
        ch.copy(logo = hit)
    }

    /** Channels shipped with the app (assets/extra_tv.m3u) are added to the downloaded playlist. */
    private fun withExtras(text: String, kind: MediaKind): String {
        if (kind != MediaKind.TV) return text
        val extra = runCatching { context.assets.open("extra_tv.m3u").bufferedReader().use { it.readText() } }.getOrDefault("")
        return text + "\n" + extra
    }

    private fun cacheFile(kind: MediaKind) = File(context.filesDir, "playlist_${kind.name.lowercase()}.m3u")

    companion object {
        const val DEFAULT_TV_URL = "https://raw.githubusercontent.com/possiblelife/gtrvlst/refs/heads/main/tst/gv2"
        const val DEFAULT_RADIO_URL = "https://raw.githubusercontent.com/possiblelife/gtrvlst/refs/heads/main/grra.txt"
    }
}
