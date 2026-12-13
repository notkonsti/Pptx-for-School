package com.tvgrtvradio.player

import android.app.Application
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.tvgrtvradio.app
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.R
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.data.Settings
import com.tvgrtvradio.data.canRecord
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerUiState(
    val channel: Channel? = null,
    val channels: List<Channel> = emptyList(),
    val buffering: Boolean = true,
    val error: String? = null,
    val showInfo: Boolean = true,
    val showList: Boolean = false,
    val digits: String = "",
    val nowPlaying: String? = null,
    val quality: String? = null,
    val paused: Boolean = false,
    /** How far behind the live edge we are (time-shift), in ms. */
    val behindLiveMs: Long = 0,
    val message: String? = null,
    /** Which of the channel's sources is playing, and which ones already failed. */
    val streamIndex: Int = 0,
    val failedStreams: Set<Int> = emptySet(),
    val showStreams: Boolean = false,
    /** Web source being opened (invisible while digging, on screen in page mode). */
    val web: WebSession? = null,
    /** The broadcaster shows a "no internet rights" slate (static picture for a long time). */
    val slate: Boolean = false,
)

@OptIn(UnstableApi::class)
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application.app
    private val streams = StreamFactory(app.httpClient, app.vip::clientFor)
    private var resolveJob: Job? = null

    val player: ExoPlayer = ExoPlayer.Builder(
        application,
        DefaultRenderersFactory(application)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON),
    )
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        // Start at the top variant; ABR steps down only if the connection can't keep up.
        .setBandwidthMeter(
            androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(application)
                .setInitialBitrateEstimate(40_000_000L)
                .build(),
        )
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 15_000,
                    /* maxBufferMs = */ 50_000,
                    /* bufferForPlaybackMs = */ 1_000,
                    /* bufferForPlaybackAfterRebufferMs = */ 2_000,
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build(),
        )
        // Lets the Google TV Streamer switch the HDMI output to the stream's frame rate (25/50 Hz for Greek TV).
        .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
        .build()

    /** Exposes playback to Google TV (system media controls, Assistant, HDMI-CEC play/pause). */
    private val session = MediaSession.Builder(application, player).build()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    val epg = app.epg.data
    val dvr = app.dvr.store.state

    val prefs: StateFlow<Settings> = app.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val favorites: StateFlow<Set<String>> = app.settings.settings.map { it.favorites }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private fun str(id: Int, vararg args: Any): String = app.getString(id, *args)

    private var infoJob: Job? = null
    private var digitJob: Job? = null
    private var retryJob: Job? = null
    private var messageJob: Job? = null
    private var retries = 0
    private var watchdog: Job? = null
    private var previousChannel: Channel? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update { it.copy(buffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE && it.error == null) }
                if (playbackState == Player.STATE_READY) {
                    retries = 0
                    watchdog?.cancel()
                    learnQuality()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition(); player.prepare(); return
                }
                // A page source whose caught stream is refused: show the page instead.
                if (pageFallback()) return
                // Geo-blocked, offline or broken source: move on to the channel's next stream.
                if (tryNextStream()) return
                if (retries < MAX_AUTO_RETRIES) {
                    retries++
                    retryJob?.cancel()
                    retryJob = viewModelScope.launch { delay(1500L * retries); player.prepare() }
                    return
                }
                _state.update { it.copy(buffering = false, error = describe(error)) }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                // ICY "StreamTitle" from radio stations arrives here.
                val title = mediaMetadata.title?.toString()?.trim()
                val channel = _state.value.channel
                _state.update { it.copy(nowPlaying = title?.takeIf { t -> t.isNotEmpty() && t != channel?.name }) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(paused = !player.playWhenReady) }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) { updateQuality(); learnQuality() }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) = updateQuality()
        })
    }

    init {
        // Time-shift indicator.
        viewModelScope.launch {
            while (true) {
                delay(1_000)
                val behind = if (player.isCurrentMediaItemLive && player.duration != C.TIME_UNSET) {
                    val edge = (player.duration - player.currentPosition).coerceAtLeast(0)
                    // The stream's own live offset (e.g. 3 segments) is "live", not time-shift.
                    if (liveBase < 0 && player.playbackState == Player.STATE_READY && player.playWhenReady) liveBase = edge
                    if (liveBase < 0) 0L else (edge - liveBase).coerceAtLeast(0)
                } else 0L
                if (behind != _state.value.behindLiveMs) _state.update { it.copy(behindLiveMs = behind) }
            }
        }
        viewModelScope.launch { app.epg.load() }
    }

    fun open(channelId: String) {
        viewModelScope.launch {
            val kind = if (channelId.startsWith(MediaKind.RADIO.name)) MediaKind.RADIO else MediaKind.TV
            app.playlists.ensureLoaded(kind)
            val list = app.playlists.channels(kind)
            val channel = list.firstOrNull { it.id == channelId } ?: list.firstOrNull() ?: return@launch
            _state.update { it.copy(channels = list) }
            play(channel)
        }
    }

    private var playJob: Job? = null

    /** Starts a channel with its best stream: highest resolution, then frame rate, then bitrate. */
    private fun play(channel: Channel) {
        _state.value.channel?.takeIf { it.id != channel.id }?.let { previousChannel = it }
        playJob?.cancel()
        resolveJob?.cancel()
        watchdog?.cancel()
        player.stop()
        _state.update {
            it.copy(channel = channel, failedStreams = emptySet(), showStreams = false, streamIndex = 0, slate = false,
                buffering = true, error = null, web = null, nowPlaying = null, quality = null)
        }
        flashInfo()
        playJob = viewModelScope.launch {
            if (channel.streams.size > 1) app.quality.probe(channel)
            val ranked = app.quality.rank(channel)
            if (_state.value.channel?.id != channel.id) return@launch
            _state.update { it.copy(channel = ranked) }
            playStream(0)
        }
        viewModelScope.launch { app.settings.markWatched(channel.id) }
    }

    /** Remembers what the current stream really delivers, so the ranking improves over time. */
    private fun learnQuality() {
        val s = _state.value
        val spec = s.channel?.streams?.getOrNull(s.streamIndex) ?: return
        val f = player.videoFormat ?: return
        if (f.height <= 0) return
        app.quality.learn(spec, f.height, f.frameRate, f.bitrate.toLong().coerceAtLeast(0))
    }

    fun setSlate(on: Boolean) {
        if (_state.value.slate != on) _state.update { it.copy(slate = on) }
    }

    fun qualityLabel(spec: com.tvgrtvradio.data.StreamSpec): String? = app.quality.get(spec)?.label

    /** Plays one specific source of the current channel. */
    private fun playStream(index: Int) {
        val channel = _state.value.channel ?: return
        retries = 0
        retryJob?.cancel()
        watchdog?.cancel()
        resolveJob?.cancel()
        sniffedFrom = null
        _state.update { it.copy(streamIndex = index, error = null, buffering = true, nowPlaying = null, quality = null, web = null) }
        flashInfo()
        val spec = channel.streams[index]
        if (spec.isBlank) {
            player.stop()
            player.clearMediaItems() // don't leave the previous channel's last frame on screen
            if (!tryNextStream()) _state.update { it.copy(buffering = false, error = str(R.string.err_no_stream)) }
            return
        }
        val key = spec.vipKey
        val web = spec.web
        if (web != null) {
            player.stop()
            openWeb(channel, index, spec, web)
        } else if (key == null) {
            start(channel, spec)
        } else {
            // VIP: ask the stream server for the current URL first.
            player.stop()
            resolveJob = viewModelScope.launch {
                val resolved = runCatching { app.vip.resolve(key) }.getOrNull()
                if (_state.value.channel?.id != channel.id || _state.value.streamIndex != index) return@launch
                if (resolved != null) start(channel, resolved)
                else if (!tryNextStream()) _state.update { it.copy(buffering = false, error = str(R.string.err_http)) }
            }
        }
    }

    private fun start(channel: Channel, spec: com.tvgrtvradio.data.StreamSpec) {
        _state.update { it.copy(web = null) }
        if (spec.web == null && sniffedFrom?.url != _state.value.channel?.streams?.getOrNull(_state.value.streamIndex)?.url) sniffedFrom = null
        liveBase = -1L
        player.setMediaSource(streams.create(channel, spec))
        player.prepare()
        player.playWhenReady = true
        armWatchdog()
    }

    /** A source that never starts (stalled CDN, silent geo-block) counts as failed too. */
    private fun armWatchdog(timeoutMs: Long = prefs.value.stallTimeoutSec * 1000L, ready: () -> Boolean = { player.playbackState == Player.STATE_READY }) {
        watchdog?.cancel()
        val channel = _state.value.channel ?: return
        if (channel.streams.size < 2 || !prefs.value.autoSwitchStreams) return
        watchdog = viewModelScope.launch {
            delay(timeoutMs)
            if (!ready() && !tryNextStream()) {
                _state.update { it.copy(buffering = false, web = null, error = str(R.string.err_all_streams)) }
            }
        }
    }

    // ------------------------------------------------------------------ web sources

    private var webSeq = 0

    /** Distance to the live edge right after the stream started (or after "go live"). */
    private var liveBase = -1L

    private fun openWeb(channel: Channel, index: Int, spec: com.tvgrtvradio.data.StreamSpec, web: com.tvgrtvradio.data.WebSource) {
        val id = ++webSeq
        if (web.mode == com.tvgrtvradio.data.WebMode.YOUTUBE) {
            resolveJob = viewModelScope.launch {
                val embed = runCatching { YouTubeLive.embedUrl(app.httpClient, spec.url) }.getOrNull()
                if (_state.value.channel?.id != channel.id || _state.value.streamIndex != index) return@launch
                if (embed == null) {
                    if (!tryNextStream()) _state.update { it.copy(buffering = false, error = str(R.string.err_no_live)) }
                    return@launch
                }
                showPage(WebSession(id, embed, desktop = true, sniff = false, embed = true))
            }
            return
        }
        _state.update { it.copy(web = WebSession(id, spec.url, web.desktop, sniff = true)) }
        // Give the page time to start its player, then fall back: page mode or next stream.
        watchdog?.cancel()
        watchdog = viewModelScope.launch {
            delay(SNIFF_TIMEOUT_MS + web.delayMs)
            val s = _state.value
            if (s.web?.id != id || !s.web.sniff) return@launch
            if (web.mode == com.tvgrtvradio.data.WebMode.PAGE) showPage(s.web.copy(sniff = false))
            else if (!tryNextStream()) _state.update { it.copy(buffering = false, web = null, error = str(R.string.err_web)) }
        }
    }

    private fun showPage(session: WebSession) {
        watchdog?.cancel()
        _state.update { it.copy(web = session, buffering = false) }
        flashInfo()
    }

    /** The web layer caught the page's own stream address: play it natively, without the page. */
    fun onWebStreamFound(id: Int, url: String, headers: Map<String, String>) {
        val s = _state.value
        val channel = s.channel ?: return
        if (s.web?.id != id || !s.web.sniff) return
        val keep = headers.filterKeys { k -> k.lowercase() in setOf("user-agent", "referer", "origin", "cookie", "authorization") }
        if (com.tvgrtvradio.BuildConfig.DEBUG) android.util.Log.d("WebLayer", "found ${url.take(120)} headers=${keep.keys}")
        sniffedFrom = s.web
        start(channel, com.tvgrtvradio.data.StreamSpec(url, headers = keep))
    }

    /** The page whose stream address is playing now; used to fall back to the page itself. */
    private var sniffedFrom: WebSession? = null

    /** Native playback of a caught stream failed: let the page's own player try (page sources only). */
    private fun pageFallback(): Boolean {
        val from = sniffedFrom ?: return false
        val s = _state.value
        val spec = s.channel?.streams?.getOrNull(s.streamIndex) ?: return false
        if (spec.web?.mode != com.tvgrtvradio.data.WebMode.PAGE) return false
        sniffedFrom = null
        player.stop()
        showPage(from.copy(id = ++webSeq, sniff = false))
        return true
    }

    private fun tryNextStream(): Boolean {
        if (!prefs.value.autoSwitchStreams) return false
        val s = _state.value
        val channel = s.channel ?: return false
        val failed = s.failedStreams + s.streamIndex
        val next = (1 until channel.streams.size)
            .map { (s.streamIndex + it) % channel.streams.size }
            .firstOrNull { it !in failed } ?: return false
        _state.update { it.copy(failedStreams = failed) }
        channel.streams.getOrNull(s.streamIndex)?.let(app.quality::markFailed)
        toast(str(R.string.toast_stream_switch, s.streamIndex + 1, next + 1))
        playStream(next)
        return true
    }

    /** Manual choice from the hold-OK stream picker. */
    fun chooseStream(index: Int) {
        val channel = _state.value.channel ?: return
        _state.update { it.copy(showStreams = false, failedStreams = it.failedStreams - index) }
        if (index != _state.value.streamIndex || _state.value.error != null) {
            playStream(index)
        }
    }

    fun setStreamsVisible(visible: Boolean) {
        val channel = _state.value.channel ?: return
        if (visible && channel.streams.size < 2) {
            toast(str(R.string.toast_single_stream, channel.name)); return
        }
        _state.update { it.copy(showStreams = visible, showList = false) }
    }

    /** Short press of OK. */
    fun onOk() {
        if (_state.value.error != null) retry() else setListVisible(true)
    }

    fun select(channel: Channel) {
        _state.update { it.copy(showList = false) }
        if (channel.id != _state.value.channel?.id) play(channel) else flashInfo()
    }

    fun zap(step: Int) {
        val s = _state.value
        val list = s.channels.ifEmpty { return }
        val idx = list.indexOfFirst { it.id == s.channel?.id }.coerceAtLeast(0)
        play(list[Math.floorMod(idx + step, list.size)])
    }

    fun retry() {
        val channel = _state.value.channel ?: return
        _state.update { it.copy(failedStreams = emptySet()) }
        playStream(_state.value.streamIndex.coerceIn(0, channel.streams.lastIndex))
    }

    fun toggleFavorite() {
        val id = _state.value.channel?.id ?: return
        val adding = id !in favorites.value
        viewModelScope.launch { app.settings.toggleFavorite(id) }
        toast(str(if (adding) R.string.toast_fav_added else R.string.toast_fav_removed))
        flashInfo()
    }

    /** One-touch record: the programme on now, or the next hour without guide data. */
    fun record() {
        val ch = _state.value.channel ?: return
        if (ch.kind != MediaKind.TV) return
        if (!ch.canRecord) { toast(str(R.string.toast_not_recordable)); return }
        val active = app.dvr.activeOn(ch.id)
        viewModelScope.launch {
            if (active != null) {
                app.dvr.cancel(active.id); toast(str(R.string.toast_recording_stopped))
            } else {
                val rec = app.dvr.recordNow(ch, epg.value.at(ch.tvgId, System.currentTimeMillis()))
                toast(
                    rec?.let { str(R.string.toast_recording_until, it.title, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(it.endMs)) }
                        ?: str(R.string.toast_cannot_record),
                )
            }
        }
        flashInfo()
    }

    fun togglePause() {
        player.playWhenReady = !player.playWhenReady
        _state.update { it.copy(paused = !player.playWhenReady) }
        flashInfo()
    }

    fun seekBy(ms: Long) {
        if (_state.value.channel?.kind != MediaKind.TV) return
        val target = (player.currentPosition + ms).coerceIn(0, (player.duration.takeIf { it != C.TIME_UNSET } ?: 0L))
        player.seekTo(target)
        flashInfo()
    }

    fun goLive() {
        liveBase = -1L
        player.seekToDefaultPosition()
        player.playWhenReady = true
        flashInfo()
    }

    private fun toast(text: String) {
        messageJob?.cancel()
        _state.update { it.copy(message = text) }
        messageJob = viewModelScope.launch { delay(3_000); _state.update { it.copy(message = null) } }
    }

    fun setListVisible(visible: Boolean) = _state.update { it.copy(showList = visible, showInfo = if (visible) false else it.showInfo) }

    fun flashInfo() {
        infoJob?.cancel()
        _state.update { it.copy(showInfo = true) }
        infoJob = viewModelScope.launch {
            delay(prefs.value.infoTimeoutSec * 1000L)
            // Radio keeps its now-playing card on screen.
            if (_state.value.channel?.kind == MediaKind.TV) _state.update { it.copy(showInfo = false) }
        }
    }

    /** Handles remote keys while the channel list is closed. Returns true when consumed. */
    fun handleGlobalKey(keyCode: Int): Boolean {
        val s = _state.value
        val up = if (prefs.value.invertZap) -1 else 1
        when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> { zap(up); return true }
            KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(-up); return true }
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_GUIDE -> { setListVisible(!s.showList); return true }
            KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_BOOKMARK -> { toggleFavorite(); return true }
            KeyEvent.KEYCODE_MEDIA_RECORD, KeyEvent.KEYCODE_PROG_RED -> { record(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { togglePause(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (player.playWhenReady) togglePause(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { if (!player.playWhenReady) togglePause(); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-10_000); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(30_000); return true }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_PROG_GREEN -> { goLive(); return true }
            KeyEvent.KEYCODE_LAST_CHANNEL, KeyEvent.KEYCODE_PROG_BLUE -> { previousChannel?.let(::play); return true }
        }
        if (s.showList || s.showStreams) return false
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> zap(up)
            KeyEvent.KEYCODE_DPAD_DOWN -> zap(-up)
            KeyEvent.KEYCODE_DPAD_LEFT -> if (s.paused) seekBy(-10_000) else flashInfo()
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (s.paused) seekBy(10_000) else flashInfo()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> typeDigit(keyCode - KeyEvent.KEYCODE_0)
            else -> return false
        }
        return true
    }

    private fun typeDigit(d: Int) {
        val digits = (_state.value.digits + d).takeLast(4)
        _state.update { it.copy(digits = digits) }
        digitJob?.cancel()
        digitJob = viewModelScope.launch {
            delay(DIGIT_TIMEOUT_MS)
            val n = digits.toIntOrNull()
            _state.update { it.copy(digits = "") }
            _state.value.channels.firstOrNull { it.number == n }?.let(::play)
        }
    }

    fun onForeground() {
        val s = _state.value
        val channel = s.channel ?: return
        if (channel.streams.getOrNull(s.streamIndex)?.isWeb == true && s.web == null && player.playbackState == Player.STATE_IDLE) {
            playStream(s.streamIndex); return
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.playWhenReady = true
    }

    fun onBackground() {
        viewModelScope.launch { app.quality.saveIfDirty() }
        // Live streams: stop rather than pause so we rejoin the live edge on return.
        player.stop()
        if (_state.value.web != null) { watchdog?.cancel(); _state.update { it.copy(web = null) } }
    }

    private fun updateQuality() {
        val format = player.videoFormat
        val q = if (format == null || format.height <= 0) null else buildString {
            append(
                when {
                    format.height >= 2000 -> "4K"
                    format.height >= 1000 -> "Full HD"
                    format.height >= 700 -> "HD"
                    else -> "SD"
                },
            )
            when (format.colorInfo?.colorTransfer) {
                C.COLOR_TRANSFER_ST2084 -> append(" · HDR10")
                C.COLOR_TRANSFER_HLG -> append(" · HLG")
            }
            if (format.frameRate > 0) append(" · ${format.frameRate.toInt()} fps")
        }
        _state.update { it.copy(quality = q) }
    }

    private fun describe(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> str(R.string.err_network)
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> str(R.string.err_http)
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> str(R.string.err_format)
        in 6000..6999 -> str(R.string.err_drm)
        else -> str(R.string.err_generic, e.errorCodeName)
    }

    override fun onCleared() {
        session.release()
        player.release()
    }

    private companion object {
        const val DIGIT_TIMEOUT_MS = 1_500L
        const val MAX_AUTO_RETRIES = 2
        const val SNIFF_TIMEOUT_MS = 15_000L


    }
}
