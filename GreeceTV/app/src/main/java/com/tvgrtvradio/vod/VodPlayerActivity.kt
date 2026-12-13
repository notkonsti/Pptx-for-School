package com.tvgrtvradio.vod

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.tvgrtvradio.R
import com.tvgrtvradio.app
import com.tvgrtvradio.player.YouTubeLive
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Plays "Ταινίες & Σειρές" videos: the broadcasters' own HLS / MP4 files in ExoPlayer, YouTube
 * videos in YouTube's official IFrame player. Both are driven with the remote:
 * OK / ⏯ pause, ◀ ▶ seek, ⏭ / CH+ next episode, ⏮ / CH− previous episode.
 */
@OptIn(UnstableApi::class)
class VodPlayerActivity : ComponentActivity() {

    private lateinit var root: FrameLayout
    private lateinit var playerView: PlayerView
    private lateinit var web: WebView
    private lateinit var title: TextView
    private lateinit var status: TextView
    private var player: ExoPlayer? = null
    private val main = Handler(Looper.getMainLooper())

    private var queue: List<VodEpisode> = emptyList()
    private var index = 0
    private var mode = Mode.NONE
    private var loadJob: Job? = null
    private val prefs by lazy { getSharedPreferences("vod_positions", MODE_PRIVATE) }

    private enum class Mode { NONE, EXO, YOUTUBE }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.tvgrtvradio.data.AppLanguage.wrap(newBase))
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        queue = pending ?: emptyList()
        index = savedInstanceState?.getInt("index") ?: intent.getIntExtra(EXTRA_INDEX, 0)
        if (queue.isEmpty()) return finish()

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        playerView = PlayerView(this).apply {
            setShowNextButton(true)
            setShowPreviousButton(true)
            setShowFastForwardButton(true)
            setShowRewindButton(true)
            controllerShowTimeoutMs = 3_000
            keepScreenOn = true
            visibility = View.GONE
        }
        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusable = false
            isFocusableInTouchMode = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = YouTubeLive.DESKTOP_UA
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                // The player page never navigates anywhere else (no browsing, no pop-ups).
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            }
            addJavascriptInterface(Bridge(), "GTV")
            visibility = View.GONE
        }
        status = label(22f).apply { gravity = Gravity.CENTER; visibility = View.GONE }
        title = label(18f).apply {
            background = GradientDrawable().apply { setColor(0xB3000000.toInt()); cornerRadius = dp(12).toFloat() }
            setPadding(dp(20), dp(12), dp(20), dp(12))
            visibility = View.GONE
        }
        root.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        root.addView(web, FrameLayout.LayoutParams(-1, -1))
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { setMargins(dp(80), 0, dp(80), 0) })
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(dp(48), dp(36), dp(48), 0) })
        setContentView(root)
        play(index)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("index", index)
    }

    private fun play(i: Int) {
        savePosition()
        index = i.coerceIn(0, queue.lastIndex)
        val episode = queue[index]
        stopAll()
        showTitle(episode.title + if (queue.size > 1) "   ·   ${index + 1}/${queue.size}" else "")
        showStatus(getString(R.string.vod_loading))
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            when (val p = app.vod.resolve(episode)) {
                is Playable.Stream -> playStream(p, episode)
                is Playable.YouTube -> playYouTube(p.id, episode)
                is Playable.Failed -> showStatus(
                    getString(if (p.reason == Playable.Reason.GEO_BLOCKED) R.string.vod_geo_blocked else R.string.vod_not_found),
                )
            }
        }
    }

    private fun playStream(p: Playable.Stream, episode: VodEpisode) {
        mode = Mode.EXO
        val headers = buildMap {
            put("User-Agent", YouTubeLive.DESKTOP_UA)
            p.referer?.let { put("Referer", it) }
        }
        val dataSource = OkHttpDataSource.Factory(app.httpClient).setDefaultRequestProperties(headers)
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        val item = MediaItem.Builder().setUri(p.url)
            .apply { if (p.url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        exo.setMediaItem(item, prefs.getLong(episode.key, 0L))
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_READY -> hideStatus()
                    Player.STATE_ENDED -> {
                        prefs.edit().remove(episode.key).apply()
                        if (index < queue.lastIndex) play(index + 1)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val geo = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                showStatus(getString(if (geo) R.string.vod_geo_blocked else R.string.vod_play_failed))
            }
        })
        exo.prepare()
        exo.playWhenReady = true
        player = exo
        playerView.player = exo
        playerView.visibility = View.VISIBLE
        playerView.requestFocus()
    }

    private fun playYouTube(id: String, episode: VodEpisode) {
        mode = Mode.YOUTUBE
        val start = (prefs.getLong(episode.key, 0L) / 1000).toInt()
        val html = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            |<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:fixed;inset:0;width:100%;height:100%}</style></head>
            |<body><div id="p"></div><script src="https://www.youtube.com/iframe_api"></script><script>
            |var player;
            |function onYouTubeIframeAPIReady(){player=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',
            | playerVars:{autoplay:1,controls:0,rel:0,modestbranding:1,playsinline:1,iv_load_policy:3,fs:0,disablekb:1,start:$start},
            | events:{onReady:function(e){e.target.playVideo()},
            |  onStateChange:function(e){GTV.state(e.data)},
            |  onError:function(e){GTV.error(e.data)}}});}
            |function toggle(){if(!player)return;if(player.getPlayerState()==1)player.pauseVideo();else player.playVideo();}
            |function seek(d){if(!player)return;player.seekTo(Math.max(0,player.getCurrentTime()+d),true);}
            |function pos(){return player&&player.getDuration?Math.floor(player.getCurrentTime())+'/'+Math.floor(player.getDuration())+'/'+player.getPlayerState():'';}
            |</script></body></html>""".trimMargin()
        web.visibility = View.VISIBLE
        web.loadDataWithBaseURL("https://tvgrtvradio.app/", html, "text/html", "utf-8", null)
        ytKey = episode.key
        main.removeCallbacks(ytSaver)
        main.postDelayed(ytSaver, 10_000)
    }

    private var ytKey: String? = null

    /** Remembers where a YouTube video was, for "continue watching". */
    private val ytSaver = object : Runnable {
        override fun run() {
            if (mode != Mode.YOUTUBE) return
            web.evaluateJavascript("pos()") { v ->
                val parts = v.trim('"').split('/')
                val t = parts.getOrNull(0)?.toLongOrNull()
                val d = parts.getOrNull(1)?.toLongOrNull()
                val key = ytKey
                if (key != null && t != null && d != null && d > 0) {
                    if (t > 30 && d - t > 60) prefs.edit().putLong(key, t * 1000).apply() else if (d - t <= 60) prefs.edit().remove(key).apply()
                }
            }
            main.postDelayed(this, 10_000)
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun state(s: Int) = main.post {
            when (s) {
                1 -> hideStatus() // playing
                0 -> { ytKey?.let { prefs.edit().remove(it).apply() }; if (index < queue.lastIndex) play(index + 1) } // ended
            }
        }.let { }

        @JavascriptInterface
        fun error(code: Int) = main.post {
            showStatus(getString(if (code == 101 || code == 150 || code == 153) R.string.vod_yt_blocked else R.string.vod_play_failed))
        }.let { }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        when (code) {
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> {
                if (event.action == KeyEvent.ACTION_DOWN && index < queue.lastIndex) play(index + 1); return true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (event.action == KeyEvent.ACTION_DOWN && index > 0) play(index - 1); return true
            }
        }
        if (mode == Mode.YOUTUBE) {
            val js = when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> "toggle()"
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> "seek(-10)"
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "seek(30)"
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_INFO -> ""
                else -> null
            }
            if (js != null) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    if (js.isNotEmpty()) web.evaluateJavascript(js, null)
                    main.postDelayed({ showYouTubePosition() }, 250)
                }
                return true
            }
        } else if (mode == Mode.EXO && event.action == KeyEvent.ACTION_DOWN && !playerView.isControllerFullyVisible) {
            val exo = player
            if (exo != null) when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { exo.seekBack(); playerView.showController(); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { exo.seekForward(); playerView.showController(); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun showYouTubePosition() {
        web.evaluateJavascript("pos()") { v ->
            val parts = v.trim('"').split('/')
            val t = parts.getOrNull(0)?.toLongOrNull() ?: return@evaluateJavascript
            val d = parts.getOrNull(1)?.toLongOrNull() ?: return@evaluateJavascript
            val paused = parts.getOrNull(2) == "2"
            showTitle("${if (paused) "⏸" else "▶"}  ${clock(t)} / ${clock(d)}   ·   ${queue[index].title}")
        }
    }

    private fun clock(s: Long) = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

    private fun savePosition() {
        val exo = player ?: return
        val key = queue.getOrNull(index)?.key ?: return
        val pos = exo.currentPosition
        val dur = exo.duration
        if (pos > 30_000 && dur > 0 && dur - pos > 60_000) prefs.edit().putLong(key, pos).apply()
    }

    private fun stopAll() {
        main.removeCallbacks(ytSaver)
        playerView.player = null
        player?.release()
        player = null
        playerView.visibility = View.GONE
        web.loadUrl("about:blank")
        web.visibility = View.GONE
        mode = Mode.NONE
    }

    private val hideTitle = Runnable { title.visibility = View.GONE }

    private fun showTitle(text: String) {
        title.text = text
        title.visibility = View.VISIBLE
        main.removeCallbacks(hideTitle)
        main.postDelayed(hideTitle, 4_000)
    }

    private fun showStatus(text: String) {
        status.text = text
        status.visibility = View.VISIBLE
    }

    private fun hideStatus() {
        status.visibility = View.GONE
    }

    private fun label(sp: Float) = TextView(this).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setShadowLayer(6f, 0f, 2f, Color.BLACK)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onPause() {
        super.onPause()
        savePosition()
        player?.pause()
        if (mode == Mode.YOUTUBE) web.evaluateJavascript("player&&player.pauseVideo()", null)
    }

    override fun onResume() {
        super.onResume()
        player?.play()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::web.isInitialized) {
            stopAll()
            web.destroy()
        }
        main.removeCallbacksAndMessages(null)
    }

    companion object {
        private const val EXTRA_INDEX = "index"

        /** The episode list being played (kept in memory: it can be too big for an Intent). */
        @Volatile private var pending: List<VodEpisode>? = null

        fun intent(context: Context, episodes: List<VodEpisode>, index: Int): Intent {
            pending = episodes
            return Intent(context, VodPlayerActivity::class.java).putExtra(EXTRA_INDEX, index)
        }
    }
}
