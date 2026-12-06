package com.dogankku.ekran.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dogankku.ekran.App
import com.dogankku.ekran.MainActivity
import com.dogankku.ekran.data.RecStatus
import com.dogankku.ekran.data.StreamRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/** Kayıtları arka planda yürüten ön plan servisi. Aynı anda birden fazla kayıt yapabilir. */
class RecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<String, Job>()
    private val app get() = application as App

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel(this)
        val id = intent?.getStringExtra("id")
        // Android, startForegroundService sonrası 5 sn içinde bildirim ister
        goForeground(id?.let { app.recordings.get(it)?.channelName } ?: "Kayıt")

        when (intent?.action) {
            ACTION_STOP -> id?.let { jobs[it]?.cancel() }
            else -> if (id != null && id !in jobs) begin(id)
        }
        if (jobs.isEmpty()) stopSelfSafely()
        return START_NOT_STICKY
    }

    private fun begin(id: String) {
        val store = app.recordings
        val rec = store.get(id) ?: return
        if (rec.status != RecStatus.SCHEDULED || rec.end <= System.currentTimeMillis()) return
        store.update(id) { it.copy(status = RecStatus.RECORDING) }
        jobs[id] = scope.launch {
            var lastNotify = 0L
            try {
                File(rec.file).parentFile?.mkdirs()
                FileOutputStream(rec.file, true).use { out ->
                    StreamRecorder(app.repository.http).record(rec.url, out, rec.end) { bytes ->
                        val now = System.currentTimeMillis()
                        if (now - lastNotify > 5_000) {
                            lastNotify = now
                            store.update(id) { it.copy(bytes = bytes) }
                            notifyProgress()
                        }
                    }
                }
                store.update(id) { it.copy(status = RecStatus.DONE, bytes = File(rec.file).length()) }
            } catch (e: CancellationException) {
                // Kullanıcı durdurdu: elde edilen kısım kalır
                store.update(id) { it.copy(status = RecStatus.DONE, bytes = File(rec.file).length()) }
            } catch (e: Exception) {
                store.update(id) { it.copy(status = RecStatus.FAILED, error = e.message, bytes = File(rec.file).length()) }
            } finally {
                scope.launch(Dispatchers.Main) {
                    jobs.remove(id)
                    if (jobs.isEmpty()) stopSelfSafely() else notifyProgress()
                }
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra("openRecordings", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Kaydediliyor")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    private fun goForeground(text: String) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(text), type)
    }

    private fun notifyProgress() {
        val active = app.recordings.all().filter { it.status == RecStatus.RECORDING }
        val text = active.joinToString(" · ") { "${it.channelName} (${it.bytes / 1_048_576} MB)" }.ifEmpty { "Hazırlanıyor" }
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    private fun stopSelfSafely() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "recordings"
        private const val NOTIF_ID = 4201
        const val ACTION_STOP = "stop"

        fun start(context: Context, id: String) {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java).putExtra("id", id))
        }

        fun stop(context: Context, id: String) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP).putExtra("id", id))
        }

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                    NotificationChannel(CHANNEL, "Kayıtlar", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }
}

/** Planlı kayıt alarmı ve cihaz açılışında yeniden planlama. */
class RecordingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        when (intent.action) {
            ACTION_START -> intent.getStringExtra("id")?.let { RecordingService.start(context, it) }
            Intent.ACTION_BOOT_COMPLETED, "android.intent.action.QUICKBOOT_POWERON" -> app.recordings.rescheduleAll()
        }
    }

    companion object {
        const val ACTION_START = "com.dogankku.ekran.RECORD_START"
    }
}
