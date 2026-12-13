package com.tvgrtvradio.player

import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.data.StreamSpec
import okhttp3.OkHttpClient
import java.util.Locale

/** Builds a MediaSource per channel so every stream gets its own headers / keys. */
@OptIn(UnstableApi::class)
class StreamFactory(private val client: OkHttpClient, private val clientFor: (String) -> OkHttpClient = { client }) {

    fun create(channel: Channel, spec: StreamSpec = channel.stream): MediaSource {
        val headers = spec.headers.filterKeys { !it.equals("User-Agent", true) }
        val dataSource = OkHttpDataSource.Factory(clientFor(spec.url))
            .setUserAgent(spec.headers["User-Agent"] ?: DEFAULT_UA)
            .setDefaultRequestProperties(headers)

        val factory = DefaultMediaSourceFactory(dataSource)
        if (spec.clearKeys.isNotEmpty()) {
            val drm = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(false)
                .build(LocalMediaDrmCallback(clearKeyJson(spec.clearKeys)))
            factory.setDrmSessionManagerProvider { drm }
        }
        return factory.createMediaSource(mediaItem(channel, spec))
    }

    private fun mediaItem(channel: Channel, spec: StreamSpec): MediaItem {
        val url = spec.url
        val path = url.substringBefore('?').lowercase(Locale.ROOT)
        val mime = when {
            path.endsWith(".m3u8") || path.contains(".m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(channel.name)
            .setStation(channel.name)
            .setGenre(channel.genre ?: channel.group)
            .setArtworkUri(channel.logo?.let(android.net.Uri::parse))
            .setMediaType(if (channel.kind == MediaKind.RADIO) MediaMetadata.MEDIA_TYPE_RADIO_STATION else MediaMetadata.MEDIA_TYPE_TV_CHANNEL)
            .build()
        return MediaItem.Builder()
            .setUri(url)
            .setMediaId(channel.id)
            .setMimeType(mime)
            .setMediaMetadata(metadata)
            .apply {
                if (spec.clearKeys.isNotEmpty()) {
                    setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).build())
                }
            }
            .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setMaxPlaybackSpeed(1.02f).build())
            .build()
    }

    private fun clearKeyJson(keys: Map<String, String>): ByteArray {
        val entries = keys.entries.joinToString(",") { (kid, key) ->
            """{"kty":"oct","kid":"${b64(kid)}","k":"${b64(key)}"}"""
        }
        return """{"keys":[$entries],"type":"temporary"}""".toByteArray()
    }

    private fun b64(hex: String): String {
        val bytes = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    companion object {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14; Google TV Streamer) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
    }
}
