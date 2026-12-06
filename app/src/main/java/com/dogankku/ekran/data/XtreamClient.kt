package com.dogankku.ekran.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Xtream Codes player_api.php istemcisi. Engelleyici çağrılar: IO thread'inde kullanın. */
class XtreamClient(private val http: OkHttpClient, playlist: Playlist) {

    private val base = normalizeServer(playlist.url)
    private val user = playlist.username
    private val pass = playlist.password

    private fun api(action: String?, vararg extra: Pair<String, String>): String {
        val url = "$base/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", user)
            .addQueryParameter("password", pass)
            .apply {
                if (action != null) addQueryParameter("action", action)
                extra.forEach { (k, v) -> addQueryParameter(k, v) }
            }
            .build()
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Sunucu hatası: HTTP ${r.code}")
            return r.body?.string() ?: throw IOException("Boş yanıt")
        }
    }

    /** Giriş bilgileri doğru mu? */
    fun authenticate(): Boolean {
        val body = api(null)
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return false
        return json.optJSONObject("user_info")?.optInt("auth", 0) == 1
    }

    /** Sunucu saat dilimi (catch-up adresleri sunucu saatiyle yazılır). */
    fun serverTimezone(): String? = runCatching {
        JSONObject(api(null)).optJSONObject("server_info")?.optString("timezone")?.ifBlank { null }
    }.getOrNull()

    /** Xtream panelinin XMLTV adresi. */
    val epgUrl: String get() = "$base/xmltv.php?username=$user&password=$pass"

    private fun categories(action: String): Map<String, String> {
        val arr = runCatching { JSONArray(api(action)) }.getOrElse { return emptyMap() }
        return buildMap {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                put(o.optString("category_id"), o.optString("category_name", "Diğer"))
            }
        }
    }

    private inline fun list(action: String, map: (JSONObject) -> Channel?): List<Channel> {
        val arr = runCatching { JSONArray(api(action)) }.getOrElse { return emptyList() }
        val out = ArrayList<Channel>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            map(o)?.let(out::add)
        }
        return out
    }

    fun live(timezone: String? = null): List<Channel> {
        val cats = categories("get_live_categories")
        return list("get_live_streams") { o ->
            val id = o.optString("stream_id").ifEmpty { return@list null }
            Channel(
                id = "live:$id",
                name = o.optString("name"),
                logo = o.optString("stream_icon").ifBlank { null },
                group = cats[o.optString("category_id")] ?: "Diğer",
                streamUrl = "$base/live/$user/$pass/$id.ts",
                section = Section.LIVE,
                tvgId = o.optString("epg_channel_id").ifBlank { null },
                catchupDays = if (o.optInt("tv_archive", 0) == 1) o.optInt("tv_archive_duration", 0) else 0,
                catchupType = "default",
                // Xtream timeshift: /timeshift/kullanıcı/şifre/süre(dk)/YYYY-MM-DD:HH-MM/id.ts
                catchupSource = "$base/timeshift/$user/$pass/{duration:60}/{Y}-{m}-{d}:{H}-{M}/$id.ts",
                catchupTz = timezone,
            )
        }
    }

    fun movies(): List<Channel> {
        val cats = categories("get_vod_categories")
        return list("get_vod_streams") { o ->
            val id = o.optString("stream_id").ifEmpty { return@list null }
            val ext = o.optString("container_extension").ifBlank { "mp4" }
            Channel(
                id = "movie:$id",
                name = o.optString("name"),
                logo = o.optString("stream_icon").ifBlank { null },
                group = cats[o.optString("category_id")] ?: "Diğer",
                streamUrl = "$base/movie/$user/$pass/$id.$ext",
                section = Section.MOVIE,
            )
        }
    }

    fun series(): List<Channel> {
        val cats = categories("get_series_categories")
        return list("get_series") { o ->
            val id = o.optString("series_id").ifEmpty { return@list null }
            Channel(
                id = "series:$id",
                name = o.optString("name"),
                logo = o.optString("cover").ifBlank { null },
                group = cats[o.optString("category_id")] ?: "Diğer",
                streamUrl = "",
                section = Section.SERIES,
                seriesId = id,
            )
        }
    }

    /** Dizinin tüm bölümleri, sezon/bölüm sırasıyla. */
    fun episodes(series: Channel): List<Channel> {
        val json = runCatching { JSONObject(api("get_series_info", "series_id" to series.seriesId!!)) }
            .getOrElse { return emptyList() }
        val seasons = json.optJSONObject("episodes") ?: return emptyList()
        val out = ArrayList<Channel>()
        val keys = seasons.keys().asSequence().sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }
        for (season in keys) {
            val arr = seasons.optJSONArray(season) ?: continue
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                val id = e.optString("id")
                if (id.isEmpty()) continue
                val ext = e.optString("container_extension").ifBlank { "mp4" }
                val num = e.optString("episode_num")
                out += Channel(
                    id = "episode:$id",
                    name = "S$season B$num · ${e.optString("title")}",
                    logo = e.optJSONObject("info")?.optString("movie_image")?.ifBlank { null } ?: series.logo,
                    group = "Sezon $season",
                    streamUrl = "$base/series/$user/$pass/$id.$ext",
                    section = Section.SERIES,
                )
            }
        }
        return out
    }

    companion object {
        fun normalizeServer(input: String): String {
            var s = input.trim().trimEnd('/')
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
            return s.removeSuffix("/player_api.php").removeSuffix("/get.php")
        }
    }
}
