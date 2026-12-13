package com.tvgrtvradio.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.tvgrtvradio.app
import com.tvgrtvradio.dvr.RecordingPlayerActivity
import com.tvgrtvradio.player.PlayerActivity
import com.tvgrtvradio.ui.home.AppRoot
import com.tvgrtvradio.ui.home.HomeViewModel
import com.tvgrtvradio.ui.theme.GreeceTvTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.tvgrtvradio.data.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GreeceTvTheme {
                AppRoot(
                    vm = viewModel,
                    onPlay = { startActivity(PlayerActivity.intent(this, it.id)) },
                    onPlayFile = { startActivity(RecordingPlayerActivity.intent(this, it)) },
                    onPlayVod = { list, i -> startActivity(com.tvgrtvradio.vod.VodPlayerActivity.intent(this, list, i)) },
                )
            }
        }
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                val s = app.settings.current()
                val last = s.lastChannelId
                if (s.resumeLastChannel && last != null) startActivity(PlayerActivity.intent(this@MainActivity, last))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { app.dvr.reconcile() }
    }
}
