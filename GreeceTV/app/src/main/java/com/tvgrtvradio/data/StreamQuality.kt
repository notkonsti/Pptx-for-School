package com.tvgrtvradio.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** What a stream offers at best. height/fps 0 = reachable but unknown (e.g. single-variant HLS). */
data class Quality(
    val ok: Boolean,
    val height: Int = 0,
    val fps: Float = 0f,
    val bandwidth: Long = 0,
    val checkedAt: Long = System.currentTimeMillis(),
) {
    /** Higher is better: resolution first, then frame rate, then bitrate. Unreachable = -1. */
    val score: Long
        get() = if (!ok) -1 else
            height.coerceAtMost(4320) * 1_000_000L + (fps.coerceAtMost(120f) * 1_000).toLong() + (bandwidth / 10_000).coerceAtMost(999)

    val label: String?
        get() = when {
            !ok || height <= 0 -> null
            fps > 0 -> "${height}p · ${fps.toInt()} fps"
            else -> "${height}p"
        }
}

/**
 * Ranks every channel's streams by quality so playback starts with the best one.
 * Manifests are probed (HLS master playlist / DASH MPD) and the result is cached for 6 hours;
 * what the player actually decodes is learned and wins over the manifest.
 */
class StreamQuality(context: Context, base: OkHttpClient, private val vip: VipResolver) {

    private val client = base.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()
    private val file = File(context.filesDir, "stream_quality.json")
    private val cache = ConcurrentHashMap<String, Quality>().apply { putAll(load()) }
    @Volatile private var dirty = false

    fun get(spec: StreamSpec): Quality? = cache[spec.url]?.takeIf { System.currentTimeMillis() - it.checkedAt < MAX_AGE_MS }

    /** Streams sorted best first; unknown ones keep their playlist order between known good and failed ones. */
    fun rank(channel: Channel): Channel {
        if (channel.streams.size < 2) return channel
        val ranked = channel.streams.withIndex().sortedWith(
            compareByDescending<IndexedValue<StreamSpec>> { sortKey(it.value) }.thenBy { it.index },
        ).map { it.value }
        return if (ranked == channel.streams) channel else channel.copy(streams = ranked)
    }

    private fun sortKey(spec: StreamSpec): Long {
        if (spec.isBlank) return FAILED - 1
        val q = get(spec)
        return when {
            q == null -> if (spec.isWeb) UNKNOWN_WEB else UNKNOWN
            !q.ok -> FAILED
            q.height <= 0 -> REACHABLE
            else -> q.score
        }
    }

    /** Probes the channel's streams that have no fresh result (in parallel, bounded by [timeoutMs]). */
    suspend fun probe(channel: Channel, timeoutMs: Long = 3_500) {
        if (channel.streams.size < 2) return
        val todo = channel.streams.filter { get(it) == null && !it.isWeb && !it.isBlank }
        if (todo.isEmpty()) return
        withTimeoutOrNull(timeoutMs) { coroutineScope { todo.map { async { probeOne(it) } }.awaitAll() } }
        save()
    }

    /** Background pass over all channels (few at a time), so zapping is instant later. */
    suspend fun probeAll(channels: List<Channel>) {
        val gate = Semaphore(6)
        coroutineScope {
            channels.filter { it.streams.size > 1 }.flatMap { ch -> ch.streams.filter { get(it) == null && !it.isWeb && !it.isBlank } }
                .distinctBy { it.url }
                .map { spec -> async { gate.withPermit { withTimeoutOrNull(6_000) { probeOne(spec) } } } }
                .awaitAll()
        }
        save()
    }

    /** The player reports what it really got (resolution, frame rate) or that a stream failed. */
    fun learn(spec: StreamSpec, height: Int, fps: Float, bandwidth: Long) {
        val old = cache[spec.url]
        cache[spec.url] = Quality(true, maxOf(height, 0), if (fps > 0) fps else old?.fps ?: 0f, maxOf(bandwidth, old?.bandwidth ?: 0))
        dirty = true
    }

    fun markFailed(spec: StreamSpec) {
        cache[spec.url] = Quality(ok = false)
        dirty = true
    }

    suspend fun save() = withContext(Dispatchers.IO) {
        val o = JSONObject()
        val now = System.currentTimeMillis()
        cache.forEach { (url, q) ->
            if (now - q.checkedAt < MAX_AGE_MS) {
                o.put(url, JSONObject().put("ok", q.ok).put("h", q.height).put("f", q.fps.toDouble()).put("b", q.bandwidth).put("t", q.checkedAt))
            }
        }
        runCatching { file.writeText(o.toString()) }
        dirty = false
    }

    suspend fun saveIfDirty() { if (dirty) save() }

    private fun load(): Map<String, Quality> = runCatching {
        val o = JSONObject(file.readText())
        o.keys().asSequence().associateWith { k ->
            val q = o.getJSONObject(k)
            Quality(q.getBoolean("ok"), q.getInt("h"), q.getDouble("f").toFloat(), q.getLong("b"), q.getLong("t"))
        }
    }.getOrDefault(emptyMap())

    // ------------------------------------------------------------------ probing

    private suspend fun probeOne(spec: StreamSpec) {
        val q = runCatching { withContext(Dispatchers.IO) { inspect(spec) } }.getOrElse { Quality(ok = false) }
        cache[spec.url] = q
    }

    private suspend fun inspect(spec: StreamSpec): Quality {
        val target = spec.vipKey?.let { vip.resolve(it) } ?: spec
        val url = target.url
        val http = vip.clientFor(url).newBuilder().connectTimeout(4, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).build()
        val request = Request.Builder().url(url).apply {
            header("User-Agent", target.headers["User-Agent"] ?: com.tvgrtvradio.player.StreamFactory.DEFAULT_UA)
            target.headers.filterKeys { !it.equals("User-Agent", true) }.forEach { (k, v) -> header(k, v) }
        }.build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) return Quality(ok = false)
            val type = r.header("Content-Type").orEmpty().lowercase()
            val isText = target.isDash || url.contains(".m3u8", true) || "mpegurl" in type || "dash" in type || "xml" in type
            if (!isText) return Quality(ok = true) // progressive (TS / Icecast): reachable, quality unknown
            val body = r.peekBody(512 * 1024).string()
            return when {
                body.contains("#EXT-X-STREAM-INF") -> hls(body)
                body.contains("<MPD") -> dash(body)
                body.contains("#EXTM3U") -> Quality(ok = true) // single media playlist
                else -> Quality(ok = false)
            }
        }
    }

    private fun hls(master: String): Quality {
        var best = Quality(ok = true)
        for (line in master.lines()) {
            if (!line.startsWith("#EXT-X-STREAM-INF")) continue
            val res = Regex("""RESOLUTION=(\d+)x(\d+)""").find(line)
            val h = res?.groupValues?.get(2)?.toIntOrNull() ?: 0
            val fps = Regex("""FRAME-RATE=([\d.]+)""").find(line)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
            val bw = Regex("""(?:^|[,:])BANDWIDTH=(\d+)""").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0
            val q = Quality(true, h, fps, bw)
            if (q.score > best.score) best = q
        }
        return best
    }

    private fun dash(mpd: String): Quality {
        var best = Quality(ok = true)
        val setFps = Regex("""<AdaptationSet[^>]*?frameRate="([^"]+)"""").find(mpd)?.groupValues?.get(1)
        for (m in Regex("""<Representation\b[^>]*>""").findAll(mpd)) {
            val tag = m.value
            val h = Regex("""\bheight="(\d+)"""").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val fpsRaw = Regex("""\bframeRate="([^"]+)"""").find(tag)?.groupValues?.get(1) ?: setFps
            val fps = fpsRaw?.let { f -> f.split('/').let { p -> (p[0].toFloatOrNull() ?: 0f) / (p.getOrNull(1)?.toFloatOrNull() ?: 1f) } } ?: 0f
            val bw = Regex("""\bbandwidth="(\d+)"""").find(tag)?.groupValues?.get(1)?.toLongOrNull() ?: 0
            val q = Quality(true, h, fps, bw)
            if (q.score > best.score) best = q
        }
        return best
    }

    private companion object {
        const val MAX_AGE_MS = 6 * 60 * 60 * 1000L
        // Known resolution > reachable (resolution unknown) > not checked yet > web source > failed.
        const val REACHABLE = 1L
        const val UNKNOWN = 0L
        const val UNKNOWN_WEB = -5L
        const val FAILED = -10L
    }
}

