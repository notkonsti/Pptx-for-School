package com.tvgrtvradio.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tvgrtvradio.ui.theme.GreeceTvTheme

class PlayerActivity : ComponentActivity() {

    private val viewModel: PlayerViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.tvgrtvradio.data.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        if (savedInstanceState == null) handle(intent)
        setContent { GreeceTvTheme { PlayerScreen(viewModel, onExit = ::finish) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        intent.getStringExtra(EXTRA_CHANNEL_ID)?.let(viewModel::open)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onBackground()
    }

    private var okLongPressed = false

    /** Keys that should work even when no composable holds focus. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val s = viewModel.state.value
        // After a long press opened the stream picker, swallow the rest of that press (key repeats
        // and the final release). Otherwise the release "clicks" the focused stream and closes the menu.
        if (event.keyCode in OK_KEYS && okLongPressed && (event.repeatCount > 0 || event.action == KeyEvent.ACTION_UP)) {
            if (event.action == KeyEvent.ACTION_UP) okLongPressed = false
            return true
        }
        // OK: short press = channel list, hold = stream picker.
        if (event.keyCode in OK_KEYS && !s.showList && !s.showStreams) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) okLongPressed = false
                    else if (!okLongPressed) { okLongPressed = true; viewModel.setStreamsVisible(true) }
                }
                KeyEvent.ACTION_UP -> { if (!okLongPressed) viewModel.onOk(); okLongPressed = false }
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && viewModel.handleGlobalKey(event.keyCode)) return true
        return super.dispatchKeyEvent(event)
    }

    companion object {
        private const val EXTRA_CHANNEL_ID = "channel_id"
        private val OK_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

        fun intent(context: Context, channelId: String) =
            Intent(context, PlayerActivity::class.java).putExtra(EXTRA_CHANNEL_ID, channelId)
    }
}
