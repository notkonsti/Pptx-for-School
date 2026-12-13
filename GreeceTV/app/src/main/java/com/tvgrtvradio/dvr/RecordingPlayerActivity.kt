package com.tvgrtvradio.dvr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

/** Plays back a finished (or still growing) recording with the standard seek bar. */
@OptIn(UnstableApi::class)
class RecordingPlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.tvgrtvradio.data.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view = PlayerView(this).apply {
            setShowNextButton(false)
            setShowPreviousButton(false)
            setShowFastForwardButton(true)
            setShowRewindButton(true)
            controllerShowTimeoutMs = 3_000
            keepScreenOn = true
        }
        setContentView(view)
    }

    override fun onStart() {
        super.onStart()
        val path = intent.getStringExtra(EXTRA_PATH) ?: return finish()
        val p = ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        p.seekTo(intent.getLongExtra(EXTRA_POSITION, 0))
        p.prepare()
        p.playWhenReady = true
        view.player = p
        view.requestFocus()
        player = p
    }

    override fun onStop() {
        super.onStop()
        view.player = null
        player?.release()
        player = null
    }

    companion object {
        private const val EXTRA_PATH = "path"
        private const val EXTRA_POSITION = "position"

        fun intent(context: Context, path: String) =
            Intent(context, RecordingPlayerActivity::class.java).putExtra(EXTRA_PATH, path)
    }
}
