package com.tvgrtvradio.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val favorites = stringSetPreferencesKey("favorites")
        val recents = stringPreferencesKey("recents")
        val last = stringPreferencesKey("last_channel")
        val resume = booleanPreferencesKey("resume_last")
        val tvUrl = stringPreferencesKey("tv_url")
        val radioUrl = stringPreferencesKey("radio_url")
    }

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
    )

    private companion object {
        const val SEP = "\u001F"
        const val MAX_RECENTS = 20
    }
}
