package com.tvgrtvradio.dvr

import com.tvgrtvradio.data.StreamSpec
import com.tvgrtvradio.player.StreamFactory
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Captures a live stream to disk until [until].
 *  - HLS: follows the live playlist and appends every new segment (TS, AAC or fMP4,
 *    with AES-128 decryption). The result is a single seekable .ts / .mp4 file.
 *  - Anything else (MPEG-TS over HTTP, Icecast…): the byte stream is written as-is.
 */
class StreamRecorder(private val baseClient: OkHttpClient, private val clientFor: (String) -> OkHttpClient = { baseClient }) {

    class Result(val file: File, val bytes: Long)

    suspend fun record(spec: StreamSpec, dir: File, baseName: String, until: Long, onProgress: (Long) -> Unit): Result {
        val first = fetchText(spec, spec.url)
        return if (first != null && first.trimStart().startsWith("#EXTM3U")) {
            recordHls(spec, spec.url, first, dir, baseName, until, onProgress)
        } else {
            recordProgressive(spec, File(dir, "$baseName.ts"), until, onProgress)
        }
    }

    // ---------------------------------------------------------------- HLS

    private class Segment(val seq: Long, val url: String, val key: Key?)
    private class Key(val uri: String, val iv: ByteArray?)
    private class MediaPlaylist(val segments: List<Segment>, val target: Int, val ended: Boolean, val initUrl: String?)

    private suspend fun recordHls(
        spec: StreamSpec, url: String, firstText: String, dir: File, baseName: String, until: Long, onProgress: (Long) -> Unit,
    ): Result {
        var mediaUrl = url
        var text = firstText
        if (text.contains("#EXT-X-STREAM-INF")) {
            mediaUrl = bestVariant(text, url) ?: throw IOException("No playable variant in the stream")
            text = fetchText(spec, mediaUrl) ?: throw IOException("Could not load the stream")
        }
        var playlist = parseMedia(text, mediaUrl)
        val ext = when {
            playlist.initUrl != null -> "mp4"
            playlist.segments.firstOrNull()?.url?.substringBefore('?')?.endsWith(".aac", true) == true -> "aac"
            else -> "ts"
        }
        val file = File(dir, "$baseName.$ext")
        var written = 0L
        var lastSeq = (playlist.segments.lastOrNull()?.seq ?: 0L) - 3 // start a few segments back = closer to the true start
        val keys = HashMap<String, ByteArray>()

        file.outputStream().buffered(256 * 1024).use { out ->
            playlist.initUrl?.let { written += download(spec, it, out, null, keys) }
            while (currentCoroutineContext().isActive && System.currentTimeMillis() < until) {
                for (seg in playlist.segments) {
                    if (seg.seq <= lastSeq) continue
                    currentCoroutineContext().ensureActive()
                    written += runCatching { download(spec, seg.url, out, seg, keys) }.getOrDefault(0L)
                    lastSeq = seg.seq
                    onProgress(written)
                }
                out.flush()
                if (playlist.ended) break
                delay((playlist.target * 500L).coerceIn(1_000L, 6_000L))
                val refreshed = runCatching { fetchText(spec, mediaUrl) }.getOrNull() ?: continue
                playlist = parseMedia(refreshed, mediaUrl)
            }
        }
        return Result(file, written)
    }

    private fun bestVariant(master: String, base: String): String? {
        val lines = master.lines()
        var best: Pair<Long, String>? = null
        lines.forEachIndexed { i, l ->
            if (l.startsWith("#EXT-X-STREAM-INF")) {
                val bw = Regex("""BANDWIDTH=(\d+)""").find(l)?.groupValues?.get(1)?.toLongOrNull() ?: 0
                val uri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: return@forEachIndexed
                if (best == null || bw > best!!.first) best = bw to resolve(base, uri.trim())
            }
        }
        return best?.second
    }

    private fun parseMedia(text: String, base: String): MediaPlaylist {
        var seq = Regex("""#EXT-X-MEDIA-SEQUENCE:(\d+)""").find(text)?.groupValues?.get(1)?.toLong() ?: 0L
        val target = Regex("""#EXT-X-TARGETDURATION:(\d+)""").find(text)?.groupValues?.get(1)?.toInt() ?: 6
        var key: Key? = null
        var init: String? = null
        val segments = ArrayList<Segment>()
        for (raw in text.lines()) {
            val l = raw.trim()
            when {
                l.startsWith("#EXT-X-KEY") -> {
                    val method = Regex("""METHOD=([A-Z0-9-]+)""").find(l)?.groupValues?.get(1)
                    key = when (method) {
                        "AES-128" -> Key(
                            resolve(base, Regex("""URI="([^"]+)"""").find(l)!!.groupValues[1]),
                            Regex("""IV=0[xX]([0-9a-fA-F]+)""").find(l)?.groupValues?.get(1)?.let(::hexBytes),
                        )
                        "NONE", null -> null
                        else -> throw IOException("This channel uses DRM and cannot be recorded")
                    }
                }
                l.startsWith("#EXT-X-MAP") ->
                    init = Regex("""URI="([^"]+)"""").find(l)?.groupValues?.get(1)?.let { resolve(base, it) }
                l.isNotEmpty() && !l.startsWith("#") -> segments += Segment(seq++, resolve(base, l), key)
            }
        }
        return MediaPlaylist(segments, target, text.contains("#EXT-X-ENDLIST"), init)
    }

    private fun download(spec: StreamSpec, url: String, out: OutputStream, seg: Segment?, keys: MutableMap<String, ByteArray>): Long {
        val body = request(spec, url).use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body.bytes()
        }
        val data = seg?.key?.let { k ->
            val keyBytes = keys.getOrPut(k.uri) { request(spec, k.uri).use { it.body.bytes() } }
            val iv = k.iv ?: ByteBuffer.allocate(16).putLong(8, seg.seq).array()
            Cipher.getInstance("AES/CBC/PKCS5Padding").run {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                doFinal(body)
            }
        } ?: body
        out.write(data)
        return data.size.toLong()
    }

    // --------------------------------------------------------- progressive

    private suspend fun recordProgressive(spec: StreamSpec, file: File, until: Long, onProgress: (Long) -> Unit): Result {
        var written = 0L
        file.outputStream().buffered(256 * 1024).use { out ->
            while (currentCoroutineContext().isActive && System.currentTimeMillis() < until) {
                runCatching {
                    request(spec, spec.url).use { r ->
                        if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                        val input = r.body.byteStream()
                        val buf = ByteArray(64 * 1024)
                        while (System.currentTimeMillis() < until) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                            if (written % (1 shl 20) < n) onProgress(written)
                        }
                    }
                }
                if (System.currentTimeMillis() < until) delay(2_000) // reconnect after a drop
            }
        }
        return Result(file, written)
    }

    // ------------------------------------------------------------- helpers

    private fun request(spec: StreamSpec, url: String) = clientFor(url).newCall(
        Request.Builder().url(url).apply {
            header("User-Agent", spec.headers["User-Agent"] ?: StreamFactory.DEFAULT_UA)
            spec.headers.filterKeys { !it.equals("User-Agent", true) }.forEach { (k, v) -> header(k, v) }
        }.build(),
    ).execute()

    /** Returns the body when it looks like a playlist, otherwise null (binary stream). */
    private fun fetchText(spec: StreamSpec, url: String): String? = request(spec, url).use { r ->
        if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
        val peek = r.peekBody(16).string()
        if (peek.trimStart().startsWith("#EXTM3U")) r.body.string() else null
    }

    private fun resolve(base: String, ref: String): String =
        base.toHttpUrl().resolve(ref)?.toString() ?: ref

    private fun hexBytes(hex: String): ByteArray {
        val h = hex.padStart(32, '0')
        return ByteArray(16) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
}
