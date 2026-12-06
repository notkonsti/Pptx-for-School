package com.johntv.app.player

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import com.johntv.app.data.Category
import com.johntv.app.data.Epg
import com.johntv.app.data.EpgEntry
import com.johntv.app.data.Http
import com.johntv.app.data.LiveChannel
import com.johntv.app.data.Prefs
import com.johntv.app.data.Xtream
import com.johntv.app.ui.JohnTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Eigener Player, der sich wie ein Sat-/Kabel-Receiver bedienen lässt:
 *  ▲/▼ bzw. CH+/CH-  = Umschalten (mit Infobalken: Nummer, Logo, Jetzt/Danach, Fortschritt)
 *  Zifferntasten      = Direktwahl (Nummer innerhalb des Landes, z. B. 1 = erster griechischer Sender)
 *  OK / ◀             = Senderliste (◀ ▶ wechselt die Kategorie)
 *  ▶ / INFO           = Infobalken mit EPG
 *  LAST / 0 (kurz)    = Zurück zum vorherigen Sender
 *  Zurück             = Overlay schließen / Player verlassen
 * Bei Verbindungsfehlern wird automatisch neu verbunden (TS ↔ HLS).
 */
@UnstableApi
class PlayerActivity : ComponentActivity() {

    lateinit var player: ExoPlayer
    var isLive = true

    // ---- Live-Zustand ----
    var groups: List<Pair<Category, List<LiveChannel>>> = emptyList()
    var channels: List<LiveChannel> = emptyList()
    var index by mutableIntStateOf(0)
    private var previousIndex = -1
    var showInfo by mutableStateOf(false)
    var showList by mutableStateOf(false)
    var listGroup by mutableIntStateOf(0)
    var numberInput by mutableStateOf("")
    var message by mutableStateOf<String?>(null)
    var buffering by mutableStateOf(false)
    var videoSize by mutableStateOf<VideoSize?>(null)
    var epg by mutableStateOf<List<EpgEntry>>(emptyList())

    // ---- VOD-Zustand ----
    var vodTitle by mutableStateOf("")
    var vodSubtitle by mutableStateOf("")
    var showControls by mutableStateOf(false)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var playing by mutableStateOf(true)
    var bufferedFraction by mutableFloatStateOf(0f)
    private var vodUrl = ""
    private var vodNext: List<Pair<String, String>> = emptyList()

    private var zapJob: Job? = null
    private var infoJob: Job? = null
    private var numberJob: Job? = null
    private var controlsJob: Job? = null
    private var retries = 0
    private var formatOverride: String? = null

    private val resumePrefs by lazy { getSharedPreferences("resume", Context.MODE_PRIVATE) }

    val current: LiveChannel? get() = channels.getOrNull(index)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        isLive = intent.getStringExtra("mode") != "vod"
        buildPlayer()

        if (isLive) {
            groups = PlayerQueue.groups.entries.map { it.key to it.value }.filter { it.second.isNotEmpty() }
            channels = groups.flatMap { it.second }
            if (channels.isEmpty()) { finish(); return }
            index = channels.indexOfFirst { it.id == PlayerQueue.startChannelId }.coerceAtLeast(0)
            listGroup = groupOf(index)
            playCurrent(immediate = true)
        } else {
            vodTitle = PlayerQueue.vodTitle
            vodSubtitle = PlayerQueue.vodSubtitle
            vodUrl = PlayerQueue.vodUrl
            vodNext = PlayerQueue.vodNext
            playVod(vodUrl)
        }

        setContent { JohnTheme { PlayerScreen(this) } }

        lifecycleScope.launch {
            while (true) {
                if (!isLive) {
                    position = player.currentPosition.coerceAtLeast(0)
                    duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                    bufferedFraction = if (duration > 0) player.bufferedPosition.toFloat() / duration else 0f
                }
                delay(500)
            }
        }
    }

    private lateinit var progressiveFactory: ProgressiveMediaSource.Factory
    private lateinit var hlsFactory: HlsMediaSource.Factory
    private var firstFrame = false
    private var watchdog: Job? = null

    /**
     * TS-Flags gegen schwarzes Bild:
     *  - ALLOW_NON_IDR_KEYFRAMES: viele IPTV-Streams senden keine IDR-Frames → Bild startet sonst nie
     *  - DETECT_ACCESS_UNITS: robuste Erkennung von H.264-Frames ohne AUD
     *  - HDMV_DTS: DTS-Ton in Transport-Streams
     */
    private val tsFlags = DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
        DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS

    private fun buildPlayer() {
        val dataSource = OkHttpDataSource.Factory(Http.client).setUserAgent(Http.UA)
        val extractors = DefaultExtractorsFactory()
            .setTsExtractorFlags(tsFlags)
            .setTsExtractorMode(TsExtractor.MODE_SINGLE_PMT)
            .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)
            .setConstantBitrateSeekingEnabled(true)
        progressiveFactory = ProgressiveMediaSource.Factory(dataSource, extractors)
        hlsFactory = HlsMediaSource.Factory(dataSource)
            .setExtractorFactory(DefaultHlsExtractorFactory(tsFlags, true))
            .setAllowChunklessPreparation(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 60_000, 1_500, 3_000)
            .build()
        // Ton: Gerätedecoder zuerst (AC3/E-AC3-Passthrough bleibt erhalten),
        // FFmpeg als Software-Fallback für alles, was das Gerät nicht kann (MP2, AC3, DTS, …)
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        player = ExoPlayer.Builder(this, renderers)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguages("de", "el", "tr", "en")
            .build()
        player.playWhenReady = true
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) { message = null }
                if (state == Player.STATE_ENDED) {
                    if (isLive) reconnect("Stream beendet – verbinde neu …")
                    else playNextEpisode()
                }
                if (isLive && state == Player.STATE_BUFFERING) armWatchdog(15_000, "Stream hängt – verbinde neu …")
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
                retries = 0
                watchdog?.cancel()
            }

            override fun onTracksChanged(tracks: Tracks) {
                val hasAudio = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }
                val audioOk = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
                if (hasAudio && !audioOk) message = "Tonformat wird nicht unterstützt"
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition(); player.prepare(); return
                }
                if (isLive) reconnect("Kein Signal – verbinde neu …")
                else if (retries++ < 3) {
                    message = "Verbindungsfehler – neuer Versuch …"
                    val pos = player.currentPosition
                    lifecycleScope.launch { delay(1500); player.prepare(); player.seekTo(pos) }
                } else message = "Wiedergabe nicht möglich (${error.errorCodeName})"
            }
        })
    }

    private fun mediaSource(url: String): MediaSource {
        val item = MediaItem.fromUri(url)
        return if (url.substringBefore('?').endsWith(".m3u8")) hlsFactory.createMediaSource(item)
        else progressiveFactory.createMediaSource(item)
    }

    private fun startStream(url: String) {
        firstFrame = false
        player.setMediaSource(mediaSource(url))
        player.prepare()
        player.play()
        if (isLive) armWatchdog(12_000, "Kein Bild – verbinde neu …")
    }

    /** Kein Bild innerhalb der Frist → neu verbinden (und dabei TS/HLS wechseln). */
    private fun armWatchdog(ms: Long, msg: String) {
        watchdog?.cancel()
        val id = current?.id
        watchdog = lifecycleScope.launch {
            delay(ms)
            if (!isLive || current?.id != id) return@launch
            val videoTrack = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
            val stuck = player.playbackState != Player.STATE_READY || (!firstFrame && videoTrack) ||
                (player.currentTracks.isEmpty)
            if (stuck) reconnect(msg)
        }
    }

    /** Audiospur wechseln (z. B. Deutsch / Original, AC3 / Stereo). */
    fun cycleAudioTrack() {
        val groups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
        val entries = groups.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it } }
        if (entries.size < 2) { flash("Nur eine Audiospur"); return }
        val cur = entries.indexOfFirst { (g, i) -> g.isTrackSelected(i) }
        val (g, i) = entries[(cur + 1) % entries.size]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
            .build()
        val f = g.getTrackFormat(i)
        val codec = f.sampleMimeType?.substringAfter('/')?.uppercase() ?: ""
        flash("Audio: ${f.language ?: f.label ?: "Spur ${(cur + 1) % entries.size + 1}"} $codec")
    }

    private fun flash(m: String) {
        message = m
        lifecycleScope.launch { delay(2500); if (message == m) message = null }
    }

    // ------------------------------------------------------------------ Live
    private fun groupOf(i: Int): Int {
        var acc = 0
        groups.forEachIndexed { g, (_, list) -> if (i < acc + list.size) return g; acc += list.size }
        return 0
    }

    fun groupName(i: Int = index): String = groups.getOrNull(groupOf(i))?.first?.name ?: ""

    private fun liveUrl(ch: LiveChannel): String = Xtream.liveUrl(ch.id, formatOverride ?: Prefs.liveFormat)

    private fun playCurrent(immediate: Boolean = false) {
        val ch = current ?: return
        message = null
        retries = 0
        formatOverride = null
        showInfoBar()
        loadEpg(ch)
        zapJob?.cancel()
        zapJob = lifecycleScope.launch {
            if (!immediate) delay(350) // schnelles Durchzappen ohne jeden Sender zu laden
            startStream(liveUrl(ch))
            Prefs.lastChannelId = ch.id
        }
    }

    private fun reconnect(msg: String) {
        val ch = current ?: return
        retries++
        if (retries > 6) { message = "Sender nicht verfügbar"; return }
        message = msg
        // jeden zweiten Versuch das Format wechseln (TS ↔ HLS)
        if (retries % 2 == 0) formatOverride = if ((formatOverride ?: Prefs.liveFormat) == "ts") "m3u8" else "ts"
        lifecycleScope.launch {
            delay(1000L * retries.coerceAtMost(3))
            if (current?.id != ch.id) return@launch
            startStream(liveUrl(ch))
        }
    }

    private fun loadEpg(ch: LiveChannel) {
        epg = emptyList()
        lifecycleScope.launch {
            val e = Epg.forChannel(ch)
            if (current?.id == ch.id) epg = e
        }
    }

    fun zap(delta: Int) {
        if (channels.isEmpty()) return
        previousIndex = index
        index = (index + delta + channels.size) % channels.size
        playCurrent()
    }

    fun select(i: Int) {
        if (i == index) { showList = false; return }
        previousIndex = index
        index = i
        showList = false
        playCurrent(immediate = true)
    }

    fun showInfoBar(ms: Long = 5000) {
        showInfo = true
        infoJob?.cancel()
        infoJob = lifecycleScope.launch { delay(ms); showInfo = false }
    }

    private fun typeDigit(d: Int) {
        if (numberInput.length >= 4) numberInput = ""
        numberInput += d
        numberJob?.cancel()
        numberJob = lifecycleScope.launch {
            delay(if (numberInput.length >= 4) 300 else 1800)
            jumpToNumber(numberInput.toInt())
            numberInput = ""
        }
    }

    private fun jumpToNumber(n: Int) {
        // zuerst im aktuellen Land suchen, dann in allen Kategorien
        val country = current?.country
        val target = channels.indexOfFirst { it.number == n && it.country == country && country != null }
            .takeIf { it >= 0 }
            ?: channels.indexOfFirst { it.number == n && groupOf(channels.indexOf(it)) == groupOf(index) }.takeIf { it >= 0 }
            ?: channels.indexOfFirst { it.number == n }
        if (target >= 0) select(target)
        else { message = "Kanal $n nicht vorhanden"; lifecycleScope.launch { delay(2000); if (message?.startsWith("Kanal") == true) message = null } }
    }

    // ------------------------------------------------------------------ VOD
    private fun playVod(url: String) {
        vodUrl = url
        retries = 0
        firstFrame = false
        player.setMediaSource(mediaSource(url))
        val resume = resumePrefs.getLong(url.hashCode().toString(), 0L)
        if (resume > 0) player.seekTo(resume)
        player.prepare()
        player.play()
        showVodControls()
    }

    private fun playNextEpisode() {
        resumePrefs.edit().remove(vodUrl.hashCode().toString()).apply()
        val next = vodNext.firstOrNull() ?: run { finish(); return }
        vodNext = vodNext.drop(1)
        vodSubtitle = next.first
        playVod(next.second)
    }

    fun showVodControls(ms: Long = 4000) {
        showControls = true
        controlsJob?.cancel()
        controlsJob = lifecycleScope.launch { delay(ms); if (player.isPlaying) showControls = false }
    }

    private fun seekBy(ms: Long) {
        val d = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + ms).coerceIn(0, d))
        showVodControls()
    }

    private fun saveResume() {
        if (isLive || !::player.isInitialized) return
        val pos = player.currentPosition
        val dur = player.duration
        val key = vodUrl.hashCode().toString()
        if (pos > 60_000 && dur != C.TIME_UNSET && pos < dur - 120_000) resumePrefs.edit().putLong(key, pos).apply()
        else if (dur != C.TIME_UNSET && pos >= dur - 120_000) resumePrefs.edit().remove(key).apply()
    }

    // ------------------------------------------------------------------ Tasten
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action != KeyEvent.ACTION_DOWN) {
            return if (showList && code != KeyEvent.KEYCODE_BACK) super.dispatchKeyEvent(event) else true
        }
        return if (isLive) handleLiveKey(code, event) else handleVodKey(code, event)
    }

    private fun digitOf(code: Int): Int? = when (code) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
        else -> null
    }

    private fun handleLiveKey(code: Int, event: KeyEvent): Boolean {
        digitOf(code)?.let { typeDigit(it); return true }
        if (showList) {
            when (code) {
                KeyEvent.KEYCODE_BACK -> { showList = false; return true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { listGroup = (listGroup - 1 + groups.size) % groups.size; return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { listGroup = (listGroup + 1) % groups.size; return true }
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { listGroup = (listGroup + 1) % groups.size; return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { listGroup = (listGroup - 1 + groups.size) % groups.size; return true }
            }
            return super.dispatchKeyEvent(event)
        }
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> zap(+1)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> zap(-1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_TV_INPUT, KeyEvent.KEYCODE_MENU -> {
                listGroup = groupOf(index); showInfo = false; showList = true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_GUIDE -> {
                if (showInfo) showInfo = false else { current?.let { loadEpg(it) }; showInfoBar(10_000) }
            }
            KeyEvent.KEYCODE_LAST_CHANNEL, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                if (previousIndex in channels.indices) select(previousIndex)
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> zap(+1)
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_PROG_GREEN -> cycleAudioTrack()
            KeyEvent.KEYCODE_BACK -> {
                if (showInfo) showInfo = false else finish()
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (player.isPlaying) player.pause() else { player.seekToDefaultPosition(); player.play() }
            }
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun handleVodKey(code: Int, event: KeyEvent): Boolean {
        when (code) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (player.isPlaying) { player.pause(); showControls = true; controlsJob?.cancel() } else { player.play(); showVodControls() }
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { player.play(); showVodControls() }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { player.pause(); showControls = true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> seekBy(if (event.repeatCount > 3) -60_000 else -10_000)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> seekBy(if (event.repeatCount > 3) 60_000 else 30_000)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_INFO -> showVodControls()
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_PROG_GREEN -> cycleAudioTrack()
            KeyEvent.KEYCODE_MEDIA_NEXT -> if (vodNext.isNotEmpty()) { saveResume(); playNextEpisode() }
            KeyEvent.KEYCODE_BACK -> if (showControls && player.isPlaying) showControls = false else finish()
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    override fun onStop() {
        super.onStop()
        saveResume()
        if (::player.isInitialized) player.pause()
    }

    override fun onStart() {
        super.onStart()
        if (::player.isInitialized && player.mediaItemCount > 0) {
            if (isLive) { player.seekToDefaultPosition(); player.prepare() }
            player.play()
        }
    }

    override fun onDestroy() {
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }
}
