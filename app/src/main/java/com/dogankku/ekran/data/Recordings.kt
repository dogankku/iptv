package com.dogankku.ekran.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import com.dogankku.ekran.player.RecordingReceiver
import com.dogankku.ekran.player.RecordingService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class RecStatus(val title: String) {
    SCHEDULED("Planlandı"),
    RECORDING("Kaydediliyor"),
    DONE("Tamamlandı"),
    FAILED("Başarısız"),
    CANCELLED("İptal edildi"),
}

data class Recording(
    val id: String,
    val channelName: String,
    val title: String,
    val url: String,
    val start: Long,
    val end: Long,
    val file: String,
    val status: RecStatus,
    val bytes: Long = 0,
    val error: String? = null,
)

/** Kayıt listesi + planlama (AlarmManager). Dosyalar uygulamanın Movies klasörüne yazılır, izin gerekmez. */
class RecordingStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("recordings", Context.MODE_PRIVATE)

    fun all(): List<Recording> {
        val arr = JSONArray(prefs.getString("list", "[]"))
        return (0 until arr.length()).map { from(arr.getJSONObject(it)) }.sortedByDescending { it.start }
    }

    fun get(id: String): Recording? = all().firstOrNull { it.id == id }

    @Synchronized
    fun save(r: Recording) {
        val list = all().filterNot { it.id == r.id } + r
        prefs.edit().putString("list", JSONArray(list.map(::json)).toString()).commit()
    }

    @Synchronized
    fun update(id: String, f: (Recording) -> Recording) {
        get(id)?.let { save(f(it)) }
    }

    fun delete(id: String) {
        val r = get(id) ?: return
        cancelAlarm(r)
        if (r.status == RecStatus.RECORDING) RecordingService.stop(context, id)
        File(r.file).delete()
        prefs.edit().putString("list", JSONArray(all().filterNot { it.id == id }.map(::json)).toString()).commit()
    }

    /** Yeni kayıt: başlangıç geçmişteyse hemen başlar, değilse planlanır. */
    fun schedule(channel: Channel, title: String, start: Long, end: Long): Recording {
        val id = UUID.randomUUID().toString().take(8)
        val safe = "${channel.name}_$title".replace(Regex("""[^\p{L}\p{N} _-]"""), "").take(60).trim()
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir, "Kayitlar").apply { mkdirs() }
        val r = Recording(
            id = id,
            channelName = channel.name,
            title = title,
            url = channel.streamUrl,
            start = start,
            end = end,
            file = File(dir, "${safe}_$id.ts").absolutePath,
            status = RecStatus.SCHEDULED,
        )
        save(r)
        if (start <= System.currentTimeMillis() + 5_000) RecordingService.start(context, id) else setAlarm(r)
        return r
    }

    /** Planlı kaydı iptal eder veya süren kaydı durdurur (dosya kalır). */
    fun stop(id: String) {
        val r = get(id) ?: return
        cancelAlarm(r)
        if (r.status == RecStatus.RECORDING) RecordingService.stop(context, id)
        else if (r.status == RecStatus.SCHEDULED) update(id) { it.copy(status = RecStatus.CANCELLED) }
    }

    /** Cihaz yeniden başlayınca planlı kayıtları yeniden kur. */
    fun rescheduleAll() {
        val now = System.currentTimeMillis()
        all().forEach { r ->
            when {
                r.status == RecStatus.SCHEDULED && r.end > now -> setAlarm(r)
                r.status == RecStatus.RECORDING -> update(r.id) { it.copy(status = RecStatus.FAILED, error = "Cihaz yeniden başladı") }
            }
        }
    }

    // -------- Alarm --------

    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    private fun pending(r: Recording): PendingIntent = PendingIntent.getBroadcast(
        context, r.id.hashCode(),
        Intent(context, RecordingReceiver::class.java).setAction(RecordingReceiver.ACTION_START).putExtra("id", r.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun setAlarm(r: Recording) {
        val at = r.start - 30_000 // 30 sn erken başla
        if (canScheduleExact()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(r))
        } else {
            // İzin yoksa birkaç dakika sapabilir; kullanıcıya ayarlardan izin vermesi önerilir
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(r))
        }
    }

    private fun cancelAlarm(r: Recording) = alarms.cancel(pending(r))

    // -------- JSON --------

    private fun json(r: Recording) = JSONObject()
        .put("id", r.id).put("channelName", r.channelName).put("title", r.title).put("url", r.url)
        .put("start", r.start).put("end", r.end).put("file", r.file).put("status", r.status.name)
        .put("bytes", r.bytes).put("error", r.error ?: "")

    private fun from(o: JSONObject) = Recording(
        id = o.getString("id"),
        channelName = o.optString("channelName"),
        title = o.optString("title"),
        url = o.getString("url"),
        start = o.getLong("start"),
        end = o.getLong("end"),
        file = o.getString("file"),
        status = runCatching { RecStatus.valueOf(o.getString("status")) }.getOrDefault(RecStatus.FAILED),
        bytes = o.optLong("bytes"),
        error = o.optString("error").ifBlank { null },
    )
}
