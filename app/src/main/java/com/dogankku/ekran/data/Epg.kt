package com.dogankku.ekran.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.GZIPInputStream

data class Programme(
    val start: Long,
    val stop: Long,
    val title: String,
    val desc: String? = null,
    val category: String? = null,
) {
    fun isLive(now: Long = System.currentTimeMillis()) = now in start until stop
    fun progress(now: Long = System.currentTimeMillis()): Float =
        ((now - start).toFloat() / (stop - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}

/**
 * Kanal başına sıralı program listesi.
 * Anahtar: XMLTV kanal id'si. Kanal eşlemesi [lookup] ile yapılır (önce tvg-id, sonra ad).
 */
class EpgData(
    private val byId: Map<String, List<Programme>>,
    private val idByName: Map<String, String>,
) {
    val isEmpty: Boolean get() = byId.isEmpty()

    /** Kanalın XMLTV id'si: tvg-id doğrudan varsa o, yoksa adı normalize edip eşle. */
    fun idFor(ch: Channel): String? {
        ch.tvgId?.let { if (byId.containsKey(it)) return it }
        ch.tvgId?.let { t -> idByName[normalize(t)]?.let { return it } }
        return idByName[normalize(ch.name)]
    }

    fun programmes(ch: Channel): List<Programme> = idFor(ch)?.let { byId[it] }.orEmpty()

    fun now(ch: Channel, t: Long = System.currentTimeMillis()): Programme? =
        programmes(ch).firstOrNull { t >= it.start && t < it.stop }

    fun next(ch: Channel, t: Long = System.currentTimeMillis()): Programme? =
        programmes(ch).firstOrNull { it.start >= t }

    fun range(ch: Channel, from: Long, to: Long): List<Programme> =
        programmes(ch).filter { it.stop > from && it.start < to }

    companion object {
        val EMPTY = EpgData(emptyMap(), emptyMap())

        /** "TRT 1 HD", "trt1.tr", "TR: TRT 1 FHD" → "trt1" gibi kaba eşleme anahtarı. */
        fun normalize(s: String): String = s.lowercase()
            .replace(Regex("""^[a-z]{2,3}\s*[:|]\s*"""), "")      // "TR: " öneki
            .replace(Regex("""\.(tr|uk|us|de|fr|nl|[a-z]{2})$"""), "") // "trt1.tr" soneki
            .replace(Regex("""\b(fhd|uhd|hd|sd|4k|hevc|h265|backup|yedek)\b"""), "")
            .replace(Regex("""[^\p{L}\p{N}]"""), "")
    }
}

/**
 * Akış tabanlı XMLTV ayrıştırıcı (gzip otomatik algılanır).
 * Bellek için yalnızca [from, to] aralığındaki ve [wantedIds]/[wantedNames] ile eşleşen kanalların programlarını tutar.
 */
object XmltvParser {

    fun parse(
        input: InputStream,
        wantedIds: Set<String>,
        wantedNames: Set<String>,
        from: Long,
        to: Long,
    ): EpgData {
        val stream = maybeGunzip(input)
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(stream, null)
        }

        val idByName = HashMap<String, String>()
        val keep = HashSet<String>()
        val result = HashMap<String, MutableList<Programme>>()

        var channelId: String? = null
        var progChannel: String? = null
        var start = 0L
        var stop = 0L
        var title: String? = null
        var desc: String? = null
        var category: String? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "channel" -> {
                        channelId = parser.getAttributeValue(null, "id")
                        channelId?.let { id ->
                            if (id in wantedIds) keep += id
                            val n = EpgData.normalize(id)
                            if (n in wantedNames) { keep += id; idByName.putIfAbsent(n, id) }
                            idByName.putIfAbsent(n, id)
                        }
                    }
                    "display-name" -> if (channelId != null) {
                        val n = EpgData.normalize(parser.nextText())
                        if (n.isNotEmpty()) {
                            idByName.putIfAbsent(n, channelId!!)
                            if (n in wantedNames) keep += channelId!!
                        }
                    }
                    "programme" -> {
                        progChannel = parser.getAttributeValue(null, "channel")
                        start = parseTime(parser.getAttributeValue(null, "start"))
                        stop = parseTime(parser.getAttributeValue(null, "stop"))
                        title = null; desc = null; category = null
                    }
                    "title" -> if (progChannel != null && title == null) title = parser.nextText().trim()
                    "desc" -> if (progChannel != null && desc == null) desc = parser.nextText().trim()
                    "category" -> if (progChannel != null && category == null) category = parser.nextText().trim()
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "channel" -> channelId = null
                    "programme" -> {
                        val ch = progChannel
                        // <channel> listesi olmayan EPG'lerde de çalışsın: istenen id'lerle doğrudan eşleşme
                        val wanted = ch != null && (ch in keep || ch in wantedIds ||
                            EpgData.normalize(ch).let { it in wantedNames })
                        if (wanted && start > 0 && stop > start && stop > from && start < to) {
                            result.getOrPut(ch!!) { ArrayList() } += Programme(start, stop, title ?: "", desc, category)
                            idByName.putIfAbsent(EpgData.normalize(ch), ch)
                        }
                        progChannel = null
                    }
                }
            }
            event = parser.next()
        }
        result.values.forEach { it.sortBy(Programme::start) }
        return EpgData(result, idByName)
    }

    private fun maybeGunzip(input: InputStream): InputStream {
        val b = BufferedInputStream(input, 64 * 1024)
        b.mark(2)
        val m1 = b.read()
        val m2 = b.read()
        b.reset()
        return if (m1 == 0x1f && m2 == 0x8b) GZIPInputStream(b, 64 * 1024) else b
    }

    /** "20261206120000 +0300" → epoch ms. Saat dilimi yoksa UTC kabul edilir. */
    fun parseTime(s: String?): Long {
        if (s == null || s.length < 12) return 0
        return try {
            val t = s.trim()
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    t.substring(0, 4).toInt(), t.substring(4, 6).toInt() - 1, t.substring(6, 8).toInt(),
                    t.substring(8, 10).toInt(), t.substring(10, 12).toInt(),
                    if (t.length >= 14 && t[12].isDigit()) t.substring(12, 14).toInt() else 0,
                )
            }
            var ms = cal.timeInMillis
            val tz = Regex("""([+-])(\d{2}):?(\d{2})\s*$""").find(t)
            if (tz != null) {
                val sign = if (tz.groupValues[1] == "-") -1 else 1
                val off = (tz.groupValues[2].toInt() * 60 + tz.groupValues[3].toInt()) * 60_000L
                ms -= sign * off
            }
            ms
        } catch (_: Exception) {
            0
        }
    }
}
