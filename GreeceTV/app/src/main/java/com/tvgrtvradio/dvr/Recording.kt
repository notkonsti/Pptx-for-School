package com.tvgrtvradio.dvr

import org.json.JSONArray
import org.json.JSONObject

enum class RecStatus { SCHEDULED, RECORDING, COMPLETED, FAILED, CANCELLED }

data class Recording(
    val id: String,
    val channelId: String,
    val channelName: String,
    val channelLogo: String?,
    val title: String,
    val description: String?,
    /** Programme times as shown in the guide. Padding is applied on top. */
    val startMs: Long,
    val endMs: Long,
    val status: RecStatus,
    val programmeId: String? = null,
    val seriesRuleId: String? = null,
    val filePath: String? = null,
    val sizeBytes: Long = 0,
    val error: String? = null,
    val prePaddingMs: Long = PRE_PADDING_MS,
    val postPaddingMs: Long = POST_PADDING_MS,
) {
    val recordFrom get() = startMs - prePaddingMs
    val recordUntil get() = endMs + postPaddingMs

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("channelId", channelId).put("channelName", channelName)
        .put("channelLogo", channelLogo).put("title", title).put("description", description)
        .put("startMs", startMs).put("endMs", endMs).put("status", status.name)
        .put("programmeId", programmeId).put("seriesRuleId", seriesRuleId)
        .put("filePath", filePath).put("sizeBytes", sizeBytes).put("error", error)
        .put("prePaddingMs", prePaddingMs).put("postPaddingMs", postPaddingMs)

    companion object {
        const val PRE_PADDING_MS = 60_000L
        const val POST_PADDING_MS = 3 * 60_000L

        fun fromJson(o: JSONObject) = Recording(
            id = o.getString("id"),
            channelId = o.getString("channelId"),
            channelName = o.getString("channelName"),
            channelLogo = o.optStringOrNull("channelLogo"),
            title = o.getString("title"),
            description = o.optStringOrNull("description"),
            startMs = o.getLong("startMs"),
            endMs = o.getLong("endMs"),
            status = runCatching { RecStatus.valueOf(o.getString("status")) }.getOrDefault(RecStatus.FAILED),
            programmeId = o.optStringOrNull("programmeId"),
            seriesRuleId = o.optStringOrNull("seriesRuleId"),
            filePath = o.optStringOrNull("filePath"),
            sizeBytes = o.optLong("sizeBytes"),
            error = o.optStringOrNull("error"),
            prePaddingMs = o.optLong("prePaddingMs", PRE_PADDING_MS),
            postPaddingMs = o.optLong("postPaddingMs", POST_PADDING_MS),
        )
    }
}

/** "Record series": every future airing of [title] on [channelId]. */
data class SeriesRule(val id: String, val channelId: String, val channelName: String, val title: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("channelId", channelId)
        .put("channelName", channelName).put("title", title)

    companion object {
        fun fromJson(o: JSONObject) = SeriesRule(
            o.getString("id"), o.getString("channelId"), o.getString("channelName"), o.getString("title"),
        )
    }
}

internal fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

internal inline fun <T> JSONArray.mapObjects(block: (JSONObject) -> T): List<T> =
    (0 until length()).map { block(getJSONObject(it)) }
