package com.tvgrtvradio.dvr

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.tvgrtvradio.R
import com.tvgrtvradio.data.Channel
import com.tvgrtvradio.data.SettingsStore
import com.tvgrtvradio.data.canRecord
import com.tvgrtvradio.epg.EpgData
import com.tvgrtvradio.epg.Programme
import java.io.File
import java.util.UUID

/** Cable-box style DVR: one-off and series recordings, scheduled with exact alarms. */
class DvrManager(private val context: Context, val store: DvrStore, private val settings: SettingsStore) {

    private val alarms = context.getSystemService(AlarmManager::class.java)

    val recordingsDir: File
        get() = (context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: File(context.filesDir, "recordings"))
            .apply { mkdirs() }

    fun freeBytes(): Long = runCatching { StatFs(recordingsDir.path).availableBytes }.getOrDefault(0)

    /** Exact alarms are what lets a recording start while the app is closed. */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun findFor(programme: Programme): Recording? =
        store.state.value.recordings.firstOrNull { it.programmeId == programme.id && it.status != RecStatus.CANCELLED }

    fun seriesRuleFor(channel: Channel, title: String): SeriesRule? =
        store.state.value.rules.firstOrNull { it.channelId == channel.id && it.title.equals(title, true) }

    fun activeOn(channelId: String, now: Long = System.currentTimeMillis()): Recording? =
        store.state.value.recordings.firstOrNull { it.channelId == channelId && it.status == RecStatus.RECORDING && now < it.recordUntil }

    suspend fun schedule(channel: Channel, programme: Programme, ruleId: String? = null): Recording? {
        if (!channel.canRecord) return null
        findFor(programme)?.let { return it }
        val prefs = settings.current()
        val rec = Recording(
            prePaddingMs = prefs.prePaddingMin * 60_000L,
            postPaddingMs = prefs.postPaddingMin * 60_000L,
            id = UUID.randomUUID().toString(),
            channelId = channel.id, channelName = channel.name, channelLogo = channel.logo,
            title = programme.title, description = programme.description,
            startMs = programme.start, endMs = programme.stop,
            status = RecStatus.SCHEDULED, programmeId = programme.id, seriesRuleId = ruleId,
        )
        store.update { it.copy(recordings = it.recordings + rec) }
        arm(rec)
        return rec
    }

    /** One-touch record of whatever is on now (no guide data: the next hour). */
    suspend fun recordNow(channel: Channel, current: Programme?): Recording? {
        if (!channel.canRecord) return null
        activeOn(channel.id)?.let { return it }
        val now = System.currentTimeMillis()
        val programme = current ?: Programme(channel.id, now, now + 60 * 60_000L, channel.name)
        return schedule(channel, programme)
    }

    suspend fun addSeries(channel: Channel, title: String, epg: EpgData) {
        if (seriesRuleFor(channel, title) == null) {
            val rule = SeriesRule(UUID.randomUUID().toString(), channel.id, channel.name, title)
            store.update { it.copy(rules = it.rules + rule) }
        }
        applySeriesRules(listOf(channel), epg)
    }

    suspend fun removeSeries(ruleId: String) {
        store.update { s -> s.copy(rules = s.rules.filterNot { it.id == ruleId }) }
        store.state.value.recordings.filter { it.seriesRuleId == ruleId && it.status == RecStatus.SCHEDULED }
            .forEach { cancel(it.id) }
    }

    /** Called whenever the guide refreshes: books new airings for every series rule. */
    suspend fun applySeriesRules(channels: List<Channel>, epg: EpgData) {
        val now = System.currentTimeMillis()
        for (rule in store.state.value.rules) {
            val channel = channels.firstOrNull { it.id == rule.channelId } ?: continue
            epg.programmes(channel.tvgId)
                .filter { it.stop > now && it.title.equals(rule.title, ignoreCase = true) }
                .forEach { schedule(channel, it, rule.id) }
        }
    }

    suspend fun cancel(id: String) {
        val rec = store.get(id) ?: return
        disarm(rec)
        if (rec.status == RecStatus.RECORDING) {
            context.startService(RecorderService.stopIntent(context, id))
        } else {
            store.updateRecording(id) { it.copy(status = RecStatus.CANCELLED) }
        }
    }

    suspend fun delete(id: String) {
        val rec = store.get(id) ?: return
        if (rec.status == RecStatus.RECORDING || rec.status == RecStatus.SCHEDULED) cancel(id)
        rec.filePath?.let { File(it).delete() }
        store.update { s -> s.copy(recordings = s.recordings.filterNot { it.id == id }) }
    }

    /**
     * Run on app start and on boot: re-arms alarms (they don't survive a reboot), starts anything
     * that should already be recording, and cleans up entries left behind by a killed process.
     */
    suspend fun reconcile(serviceRunning: Boolean = RecorderService.isRunning) {
        val now = System.currentTimeMillis()
        for (rec in store.state.value.recordings) {
            when {
                rec.status == RecStatus.RECORDING && !serviceRunning ->
                    store.updateRecording(rec.id) {
                        val ok = (it.filePath?.let(::File)?.length() ?: 0) > 0
                        it.copy(status = if (ok) RecStatus.COMPLETED else RecStatus.FAILED,
                            error = context.getString(if (ok) R.string.dvr_interrupted else R.string.dvr_interrupted_empty))
                    }
                rec.status == RecStatus.SCHEDULED && rec.recordUntil <= now ->
                    store.updateRecording(rec.id) { it.copy(status = RecStatus.FAILED, error = context.getString(R.string.dvr_missed)) }
                rec.status == RecStatus.SCHEDULED && rec.recordFrom <= now -> startNow(rec.id)
                rec.status == RecStatus.SCHEDULED -> arm(rec)
            }
        }
    }

    fun startNow(id: String) {
        ContextCompat.startForegroundService(context, RecorderService.startIntent(context, id))
    }

    private fun arm(rec: Recording) {
        if (rec.recordFrom <= System.currentTimeMillis()) {
            startNow(rec.id); return
        }
        val pi = pending(rec.id)
        if (canScheduleExact()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, rec.recordFrom, pi)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, rec.recordFrom, 60_000L, pi)
        }
    }

    private fun disarm(rec: Recording) = alarms.cancel(pending(rec.id))

    private fun pending(id: String): PendingIntent = PendingIntent.getBroadcast(
        context, id.hashCode(),
        Intent(context, DvrAlarmReceiver::class.java).setAction(DvrAlarmReceiver.ACTION_START).putExtra(DvrAlarmReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
