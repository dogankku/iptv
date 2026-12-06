package com.dogankku.ekran.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.OutputStream
import kotlin.coroutines.coroutineContext

/**
 * Canlı yayını dosyaya yazar.
 * - Doğrudan TS/MP4 akışı: baytları kopyalar, koparsa süre bitene kadar yeniden bağlanır.
 * - HLS: oynatma listesini yoklar, yeni segmentleri sırayla ekler (MPEG-TS segmentli yayınlar).
 */
class StreamRecorder(private val http: OkHttpClient) {

    /** @param onBytes toplam yazılan bayt (bildirim için) */
    suspend fun record(url: String, out: OutputStream, endAt: Long, onBytes: (Long) -> Unit) {
        val isHls = url.substringBefore('?').lowercase().let { it.endsWith(".m3u8") || it.contains("/hls/") }
        if (isHls) recordHls(url, out, endAt, onBytes) else recordDirect(url, out, endAt, onBytes)
    }

    private suspend fun recordDirect(url: String, out: OutputStream, endAt: Long, onBytes: (Long) -> Unit) {
        var total = 0L
        var failures = 0
        val buf = ByteArray(64 * 1024)
        while (coroutineContext.isActive && System.currentTimeMillis() < endAt) {
            try {
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                    val input = r.body!!.byteStream()
                    while (coroutineContext.isActive && System.currentTimeMillis() < endAt) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        failures = 0
                        onBytes(total)
                    }
                }
            } catch (e: IOException) {
                if (++failures > 20) throw e
                delay(2_000)
            }
            // Bağlantı kapandıysa kısa bekleyip yeniden bağlan (canlı yayın süre bitene kadar sürer)
            if (System.currentTimeMillis() < endAt) delay(1_000)
        }
        out.flush()
    }

    private suspend fun recordHls(url: String, out: OutputStream, endAt: Long, onBytes: (Long) -> Unit) {
        var playlistUrl = url
        var total = 0L
        var failures = 0
        val seen = LinkedHashSet<String>()

        // Ana liste ise en yüksek bant genişliğine sahip varyantı seç
        fetchText(playlistUrl).let { master ->
            if (master.contains("#EXT-X-STREAM-INF")) {
                playlistUrl = resolve(playlistUrl, pickVariant(master) ?: throw IOException("Varyant bulunamadı"))
            }
        }

        while (coroutineContext.isActive && System.currentTimeMillis() < endAt) {
            try {
                val text = fetchText(playlistUrl)
                val target = Regex("""#EXT-X-TARGETDURATION:(\d+)""").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 6
                for (seg in segments(text)) {
                    val abs = resolve(playlistUrl, seg)
                    if (!seen.add(abs)) continue
                    if (seen.size > 500) seen.remove(seen.first())
                    http.newCall(Request.Builder().url(abs).build()).execute().use { r ->
                        if (!r.isSuccessful) throw IOException("Segment HTTP ${r.code}")
                        total += r.body!!.byteStream().copyTo(out)
                    }
                    onBytes(total)
                    if (System.currentTimeMillis() >= endAt) break
                }
                failures = 0
                if (text.contains("#EXT-X-ENDLIST")) break
                delay((target * 1000 / 2).coerceIn(1_000, 10_000))
            } catch (e: IOException) {
                if (++failures > 20) throw e
                delay(2_000)
            }
        }
        out.flush()
    }

    private fun fetchText(url: String): String =
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body!!.string()
        }

    companion object {
        fun segments(playlist: String): List<String> =
            playlist.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()

        fun pickVariant(master: String): String? {
            val lines = master.lines().map { it.trim() }
            var best: String? = null
            var bestBw = -1L
            lines.forEachIndexed { i, l ->
                if (l.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("""BANDWIDTH=(\d+)""").find(l)?.groupValues?.get(1)?.toLongOrNull() ?: 0
                    val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                    if (uri != null && bw > bestBw) { bestBw = bw; best = uri }
                }
            }
            return best
        }

        fun resolve(base: String, ref: String): String =
            if (ref.startsWith("http://") || ref.startsWith("https://")) ref
            else base.toHttpUrl().resolve(ref)?.toString() ?: ref
    }
}
