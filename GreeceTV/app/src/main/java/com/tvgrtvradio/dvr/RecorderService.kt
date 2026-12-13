package com.tvgrtvradio.dvr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.tvgrtvradio.R
import com.tvgrtvradio.app
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Foreground service that runs one coroutine per active recording. */
class RecorderService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.dvr_channel_name), NotificationManager.IMPORTANCE_LOW))
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GreeceTV:dvr").apply { setReferenceCounted(false) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(EXTRA_ID)
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        when (intent?.action) {
            ACTION_START -> if (id != null && !jobs.containsKey(id)) start(id)
            ACTION_STOP -> if (id != null) jobs[id]?.cancel(CancellationException("stopped")) ?: stopIfIdle()
            else -> stopIfIdle()
        }
        return START_NOT_STICKY
    }

    private fun start(id: String) {
        val dvr = app.dvr
        val rec = dvr.store.get(id)
        if (rec == null || rec.status != RecStatus.SCHEDULED) { stopIfIdle(); return }
        wakeLock?.acquire(rec.recordUntil - System.currentTimeMillis() + 60_000L)

        jobs[id] = scope.launch {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date(rec.startMs))
            val base = "${stamp}_${rec.channelName}_${rec.title}".replace(Regex("""[^\p{L}\p{N}._-]+"""), "_").take(120)
            var file: File? = null
            try {
                app.playlists.ensureLoaded(com.tvgrtvradio.data.MediaKind.TV)
                val channel = app.playlists.find(rec.channelId) ?: error(getString(R.string.dvr_channel_gone))
                dvr.store.updateRecording(id) { it.copy(status = RecStatus.RECORDING, error = null) }
                refreshNotification()
                var lastSave = 0L
                val recorder = StreamRecorder(app.httpClient, app.vip::clientFor)
                val sources = channel.streams.filter { it.recordable }.ifEmpty { error(getString(R.string.dvr_no_recordable)) }
                var best: StreamRecorder.Result? = null
                var lastError: Exception? = null
                // Geo-blocked or dead source: fall through to the next one.
                for (source in sources) {
                    try {
                        val spec = source.vipKey?.let { app.vip.resolve(it) } ?: source
                        val r = recorder.record(spec, dvr.recordingsDir, base, rec.recordUntil) { bytes ->
                            val now = System.currentTimeMillis()
                            if (now - lastSave > 10_000) {
                                lastSave = now
                                dvr.store.updateRecordingBlocking(id) { it.copy(sizeBytes = bytes) }
                            }
                        }
                        best = r
                        if (r.bytes > 0) break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e
                    }
                }
                val result = finalResult(best, lastError)
                file = result.file
                dvr.store.updateRecording(id) {
                    it.copy(status = if (result.bytes > 0) RecStatus.COMPLETED else RecStatus.FAILED,
                        filePath = result.file.path, sizeBytes = result.bytes,
                        error = if (result.bytes > 0) null else getString(R.string.dvr_no_data))
                }
            } catch (e: CancellationException) {
                val f = file ?: dvr.recordingsDir.listFiles { f -> f.name.startsWith(base) }?.firstOrNull()
                dvr.store.updateRecording(id) {
                    it.copy(status = if ((f?.length() ?: 0) > 0) RecStatus.COMPLETED else RecStatus.CANCELLED,
                        filePath = f?.path, sizeBytes = f?.length() ?: 0, endMs = minOf(it.endMs, System.currentTimeMillis()))
                }
            } catch (e: Exception) {
                val f = dvr.recordingsDir.listFiles { f -> f.name.startsWith(base) }?.firstOrNull()
                dvr.store.updateRecording(id) {
                    it.copy(status = if ((f?.length() ?: 0) > 0) RecStatus.COMPLETED else RecStatus.FAILED,
                        filePath = f?.path, sizeBytes = f?.length() ?: 0, error = e.message ?: e.javaClass.simpleName)
                }
            } finally {
                jobs.remove(id)
                refreshNotification()
                stopIfIdle()
            }
        }
    }

    private fun finalResult(result: StreamRecorder.Result?, error: Exception?): StreamRecorder.Result =
        result ?: throw (error ?: IllegalStateException(getString(R.string.dvr_none_recorded)))

    private fun stopIfIdle() {
        if (jobs.isEmpty()) {
            scope.launch {
                delay(500)
                if (jobs.isEmpty()) {
                    wakeLock?.takeIf { it.isHeld }?.release()
                    ServiceCompat.stopForeground(this@RecorderService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private fun refreshNotification() =
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())

    private fun notification(): Notification {
        val active = app.dvr.store.state.value.recordings.filter { it.status == RecStatus.RECORDING }
        val text = when (active.size) {
            0 -> getString(R.string.dvr_preparing)
            1 -> "${active[0].title} · ${active[0].channelName}"
            else -> getString(R.string.dvr_n_programmes, active.size)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_record)
            .setContentTitle(getString(R.string.dvr_notif_title))
            .setContentText(text)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        @Volatile var isRunning = false
            private set

        private const val CHANNEL = "dvr"
        private const val NOTIFICATION_ID = 42
        private const val ACTION_START = "start"
        private const val ACTION_STOP = "stop"
        private const val EXTRA_ID = "id"

        fun startIntent(context: Context, id: String) =
            Intent(context, RecorderService::class.java).setAction(ACTION_START).putExtra(EXTRA_ID, id)

        fun stopIntent(context: Context, id: String) =
            Intent(context, RecorderService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, id)
    }
}
