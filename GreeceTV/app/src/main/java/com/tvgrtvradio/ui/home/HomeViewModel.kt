package com.tvgrtvradio.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tvgrtvradio.app
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.LoadState
import com.tvgrtvradio.data.MediaKind
import com.tvgrtvradio.data.Settings
import com.tvgrtvradio.epg.Programme
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    val dvrManager = app.dvr

    val tv: StateFlow<LoadState> = app.playlists.state(MediaKind.TV)
    val radio: StateFlow<LoadState> = app.playlists.state(MediaKind.RADIO)
    val epg = app.epg.data
    val dvr = app.dvr.store.state
    val settings: StateFlow<Settings> = app.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    /** Wall clock for progress bars and the guide's "now" line. */
    val clock: StateFlow<Long> = flow {
        while (true) { emit(System.currentTimeMillis()); delay(30_000) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    init {
        refresh(force = false)
    }

    fun refresh(force: Boolean = true) {
        viewModelScope.launch { app.playlists.load(MediaKind.RADIO, force) }
        viewModelScope.launch {
            val tv = async { app.playlists.load(MediaKind.TV, force) }
            val guide = async { app.epg.load(force) }
            tv.await(); guide.await()
            app.dvr.applySeriesRules(app.playlists.channels(MediaKind.TV), app.epg.data.value)
            app.dvr.reconcile()
            // Rank every channel's streams in the background so each channel starts on its best one.
            app.quality.probeAll(app.playlists.channels(MediaKind.TV))
        }
    }

    fun channels(kind: MediaKind): List<Channel> = app.playlists.channels(kind)

    fun toggleFavorite(id: String) = viewModelScope.launch { app.settings.toggleFavorite(id) }
    fun setResumeLast(enabled: Boolean) = viewModelScope.launch { app.settings.setResumeLast(enabled) }
    fun clearRecents() = viewModelScope.launch { app.settings.clearRecents() }
    fun clearFavorites() = viewModelScope.launch { app.settings.clearFavorites() }
    fun updateSettings(transform: (Settings) -> Settings) = viewModelScope.launch { app.settings.update(transform) }

    fun setGuideUrl(url: String) = viewModelScope.launch {
        app.settings.update { it.copy(guideUrl = url.trim().ifEmpty { Settings.DEFAULT_GUIDE_URL }) }
        app.epg.load(force = true)
    }

    fun setPlaylistUrl(kind: MediaKind, url: String) = viewModelScope.launch {
        app.settings.setPlaylistUrl(kind, url)
        app.playlists.load(kind, force = true)
    }

    fun record(channel: Channel, programme: Programme) = viewModelScope.launch { app.dvr.schedule(channel, programme) }
    fun recordSeries(channel: Channel, programme: Programme) = viewModelScope.launch {
        app.dvr.addSeries(channel, programme.title, epg.value)
    }
    fun cancelRecording(id: String) = viewModelScope.launch { app.dvr.cancel(id) }
    fun deleteRecording(id: String) = viewModelScope.launch { app.dvr.delete(id) }
    fun removeSeries(ruleId: String) = viewModelScope.launch { app.dvr.removeSeries(ruleId) }
}
