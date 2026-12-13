package com.tvgrtvradio.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class Settings(
    val favorites: Set<String> = emptySet(),
    val recents: List<String> = emptyList(),
    val lastChannelId: String? = null,
    val resumeLastChannel: Boolean = false,
    val tvPlaylistUrl: String = PlaylistRepository.DEFAULT_TV_URL,
    val radioPlaylistUrl: String = PlaylistRepository.DEFAULT_RADIO_URL,
    val guideUrl: String = DEFAULT_GUIDE_URL,
    /** Fall back to the channel's next stream when one fails. */
    val autoSwitchStreams: Boolean = true,
    val stallTimeoutSec: Int = 20,
    val infoTimeoutSec: Int = 5,
    /** Cable boxes differ: by default ▲ goes to the next (higher) channel. */
    val invertZap: Boolean = false,
    /** 0 = force 16:9 (default), 1 = fit, 2 = zoom (crop), 3 = stretch. */
    val aspectMode: Int = 0,
    val prePaddingMin: Int = 1,
    val postPaddingMin: Int = 3,
) {
    companion object {
        const val DEFAULT_GUIDE_URL = "https://raw.githubusercontent.com/possiblelife/gtrvlst/main/grgu.xml"
        val STALL_OPTIONS = listOf(10, 20, 30, 45)
        val INFO_OPTIONS = listOf(3, 5, 8, 12)
        val PRE_OPTIONS = listOf(0, 1, 2, 5, 10)
        val POST_OPTIONS = listOf(0, 3, 5, 10, 15, 30)
    }
}

class SettingsStore(private val context: Context) {

    private object Keys {
        val favorites = stringSetPreferencesKey("favorites")
        val recents = stringPreferencesKey("recents")
        val last = stringPreferencesKey("last_channel")
        val resume = booleanPreferencesKey("resume_last")
        val tvUrl = stringPreferencesKey("tv_url")
        val radioUrl = stringPreferencesKey("radio_url")
        val guideUrl = stringPreferencesKey("guide_url")
        val autoSwitch = booleanPreferencesKey("auto_switch")
        val stall = intPreferencesKey("stall_timeout")
        val info = intPreferencesKey("info_timeout")
        val invertZap = booleanPreferencesKey("invert_zap")
        val aspect = intPreferencesKey("aspect_v2")
        val prePad = intPreferencesKey("pre_padding")
        val postPad = intPreferencesKey("post_padding")
    }

    suspend fun update(transform: (Settings) -> Settings) = context.dataStore.edit { p ->
        val next = transform(p.toSettings())
        p[Keys.resume] = next.resumeLastChannel
        p[Keys.autoSwitch] = next.autoSwitchStreams
        p[Keys.stall] = next.stallTimeoutSec
        p[Keys.info] = next.infoTimeoutSec
        p[Keys.invertZap] = next.invertZap
        p[Keys.aspect] = next.aspectMode
        p[Keys.prePad] = next.prePaddingMin
        p[Keys.postPad] = next.postPaddingMin
        if (next.guideUrl == Settings.DEFAULT_GUIDE_URL) p.remove(Keys.guideUrl) else p[Keys.guideUrl] = next.guideUrl
    }

    suspend fun clearFavorites() = context.dataStore.edit { it.remove(Keys.favorites) }

    val settings: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    suspend fun toggleFavorite(id: String) = context.dataStore.edit { p ->
        val set = p[Keys.favorites].orEmpty()
        p[Keys.favorites] = if (id in set) set - id else set + id
    }

    suspend fun markWatched(id: String) = context.dataStore.edit { p ->
        val list = p[Keys.recents].orEmpty().split(SEP).filter { it.isNotEmpty() && it != id }
        p[Keys.recents] = (listOf(id) + list).take(MAX_RECENTS).joinToString(SEP)
        p[Keys.last] = id
    }

    suspend fun clearRecents() = context.dataStore.edit { it.remove(Keys.recents) }

    suspend fun setResumeLast(enabled: Boolean) = context.dataStore.edit { it[Keys.resume] = enabled }

    suspend fun setPlaylistUrl(kind: MediaKind, url: String) = context.dataStore.edit {
        val key = if (kind == MediaKind.TV) Keys.tvUrl else Keys.radioUrl
        if (url.isBlank()) it.remove(key) else it[key] = url.trim()
    }

    private fun Preferences.toSettings() = Settings(
        favorites = this[Keys.favorites].orEmpty(),
        recents = this[Keys.recents].orEmpty().split(SEP).filter { it.isNotEmpty() },
        lastChannelId = this[Keys.last],
        resumeLastChannel = this[Keys.resume] ?: false,
        tvPlaylistUrl = this[Keys.tvUrl] ?: PlaylistRepository.DEFAULT_TV_URL,
        radioPlaylistUrl = this[Keys.radioUrl] ?: PlaylistRepository.DEFAULT_RADIO_URL,
        guideUrl = this[Keys.guideUrl] ?: Settings.DEFAULT_GUIDE_URL,
        autoSwitchStreams = this[Keys.autoSwitch] ?: true,
        stallTimeoutSec = this[Keys.stall] ?: 20,
        infoTimeoutSec = this[Keys.info] ?: 5,
        invertZap = this[Keys.invertZap] ?: false,
        aspectMode = this[Keys.aspect] ?: 0,
        prePaddingMin = this[Keys.prePad] ?: 1,
        postPaddingMin = this[Keys.postPad] ?: 3,
    )

    private companion object {
        const val SEP = "\u001F"
        const val MAX_RECENTS = 20
    }
}
