package com.dogankku.ekran.data

import java.util.Calendar
import java.util.TimeZone

/**
 * Geçmiş yayın (catch-up / timeshift) adreslerini üretir.
 *
 * Desteklenen yer tutucular (Kodi/TiviMate ile uyumlu):
 *  {utc} {start}           başlangıç, unix saniye
 *  {utcend} {end}          bitiş, unix saniye
 *  {lutc} {now} {timestamp} şu an, unix saniye
 *  {offset}                şu an - başlangıç, saniye
 *  {duration}              süre, saniye    —  {duration:60} süre/60 (dakika)
 *  {Y} {m} {d} {H} {M} {S} başlangıcın tarih/saat parçaları (catchupTz saat diliminde)
 *  ${start} ${end} ${timestamp} ${duration} ${offset}  aynıları ($ önekli yazım)
 */
object Catchup {

    private const val DEFAULT_DAYS = 7

    fun days(ch: Channel): Int = when {
        ch.catchupDays > 0 -> ch.catchupDays
        ch.catchupType != null && ch.section == Section.LIVE -> DEFAULT_DAYS
        else -> 0
    }

    fun isAvailable(ch: Channel, startMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        val d = days(ch)
        return d > 0 && startMs < nowMs && startMs > nowMs - d * 86_400_000L
    }

    /** Programın catch-up adresi; desteklenmiyorsa null. */
    fun url(ch: Channel, startMs: Long, endMs: Long, nowMs: Long = System.currentTimeMillis()): String? {
        if (days(ch) <= 0) return null
        val type = ch.catchupType ?: "default"
        val source = ch.catchupSource
        val base = ch.streamUrl
        val template = when (type) {
            "append" -> base + (source ?: return null)
            "shift", "timeshift" -> base + (if ('?' in base) "&" else "?") + "utc={utc}&lutc={lutc}"
            "flussonic", "flussonic-hls", "fs" -> flussonic(base) ?: return null
            else -> source ?: (base + (if ('?' in base) "&" else "?") + "utc={utc}&lutc={lutc}")
        }
        return fill(template, startMs, endMs, nowMs, ch.catchupTz)
    }

    fun fill(template: String, startMs: Long, endMs: Long, nowMs: Long, tz: String?): String {
        val start = startMs / 1000
        val end = endMs / 1000
        val now = nowMs / 1000
        val duration = (end - start).coerceAtLeast(60)
        val cal = Calendar.getInstance(tz?.let(TimeZone::getTimeZone) ?: TimeZone.getDefault()).apply {
            timeInMillis = startMs
        }
        fun two(v: Int) = v.toString().padStart(2, '0')

        var out = template.replace(Regex("""\$?\{duration:(\d+)\}""")) { m ->
            (duration / m.groupValues[1].toLong().coerceAtLeast(1)).toString()
        }
        val map = mapOf(
            "utc" to start, "start" to start,
            "utcend" to end, "end" to end,
            "lutc" to now, "now" to now, "timestamp" to now,
            "offset" to (now - start), "duration" to duration,
        )
        map.forEach { (k, v) -> out = out.replace("\${$k}", v.toString()).replace("{$k}", v.toString()) }
        out = out
            .replace("{Y}", cal.get(Calendar.YEAR).toString())
            .replace("{m}", two(cal.get(Calendar.MONTH) + 1))
            .replace("{d}", two(cal.get(Calendar.DAY_OF_MONTH)))
            .replace("{H}", two(cal.get(Calendar.HOUR_OF_DAY)))
            .replace("{M}", two(cal.get(Calendar.MINUTE)))
            .replace("{S}", two(cal.get(Calendar.SECOND)))
        return out
    }

    /** Flussonic: .../index.m3u8 → .../index-{start}-{duration}.m3u8 ; .../mpegts → .../timeshift_abs-{start}.ts */
    private fun flussonic(url: String): String? = when {
        url.contains("/mpegts") -> url.replace(Regex("/mpegts.*$"), "/timeshift_abs-{utc}.ts")
        url.contains(".m3u8") -> url.replace(Regex("""/([^/]*)\.m3u8"""), "/$1-{utc}-{duration}.m3u8")
        else -> null
    }
}
