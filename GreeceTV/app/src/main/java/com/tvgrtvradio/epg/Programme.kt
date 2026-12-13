package com.tvgrtvradio.epg

data class Programme(
    val channelKey: String,
    val start: Long,
    val stop: Long,
    val title: String,
    val subtitle: String? = null,
    val description: String? = null,
    val category: String? = null,
    /** Greek age rating such as K12 / K18, lifted out of the title. */
    val rating: String? = null,
    val icon: String? = null,
) {
    val id: String get() = "$channelKey@$start"
    val durationMs: Long get() = stop - start
    fun isLive(now: Long) = now in start until stop
    fun isPast(now: Long) = stop <= now
    fun progress(now: Long): Float = ((now - start).toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
}

data class EpgData(
    val byChannel: Map<String, List<Programme>> = emptyMap(),
    val loadedAt: Long = 0,
) {
    fun programmes(tvgId: String?): List<Programme> =
        tvgId?.let { byChannel[it.lowercase()] }.orEmpty()

    fun at(tvgId: String?, time: Long): Programme? =
        programmes(tvgId).firstOrNull { it.isLive(time) }

    fun next(tvgId: String?, time: Long): Programme? =
        programmes(tvgId).firstOrNull { it.start >= time }

    val isEmpty get() = byChannel.isEmpty()
}
