package com.tvgrtvradio.dvr

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class DvrState(val recordings: List<Recording> = emptyList(), val rules: List<SeriesRule> = emptyList())

/** Small JSON-file store: a DVR has at most a few hundred entries. */
class DvrStore(context: Context) {
    private val file = File(context.filesDir, "dvr.json")
    private val mutex = Mutex()
    private val _state = MutableStateFlow(read())
    val state: StateFlow<DvrState> = _state.asStateFlow()

    fun get(id: String): Recording? = _state.value.recordings.firstOrNull { it.id == id }

    suspend fun update(transform: (DvrState) -> DvrState): DvrState = mutex.withLock {
        val next = transform(_state.value)
        _state.value = next
        withContext(Dispatchers.IO) { write(next) }
        next
    }

    suspend fun updateRecording(id: String, transform: (Recording) -> Recording) = update { s ->
        s.copy(recordings = s.recordings.map { if (it.id == id) transform(it) else it })
    }

    fun updateRecordingBlocking(id: String, transform: (Recording) -> Recording) =
        runBlocking { updateRecording(id, transform) }

    private fun read(): DvrState = runCatching {
        val o = JSONObject(file.readText())
        DvrState(
            recordings = o.optJSONArray("recordings")?.mapObjects(Recording::fromJson).orEmpty(),
            rules = o.optJSONArray("rules")?.mapObjects(SeriesRule::fromJson).orEmpty(),
        )
    }.getOrDefault(DvrState())

    private fun write(s: DvrState) {
        val o = JSONObject()
            .put("recordings", JSONArray(s.recordings.map { it.toJson() }))
            .put("rules", JSONArray(s.rules.map { it.toJson() }))
        val tmp = File(file.parentFile, "dvr.json.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file)
    }
}
