package com.dogankku.ekran.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class Repository(private val context: Context) {

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .build()

    private val cache = HashMap<String, Content>()

    suspend fun load(p: Playlist, force: Boolean = false): Content = withContext(Dispatchers.IO) {
        if (!force) cache[p.id]?.let { return@withContext it }
        val content = when (p.type) {
            SourceType.M3U -> loadM3u(p.url)
            SourceType.XTREAM -> loadXtream(p)
        }
        cache[p.id] = content
        content
    }

    private fun loadM3u(url: String): Content {
        if (url.startsWith("file://")) {
            return File(Uri.parse(url).path!!).bufferedReader().useLines { M3uParser.parse(it) }
        }
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Liste indirilemedi: HTTP ${r.code}")
            val body = r.body ?: throw IOException("Boş liste")
            return body.charStream().buffered().useLines { M3uParser.parse(it) }
        }
    }

    private suspend fun loadXtream(p: Playlist): Content = coroutineScope {
        val client = XtreamClient(http, p)
        val live = async(Dispatchers.IO) { client.live() }
        val movies = async(Dispatchers.IO) { client.movies() }
        val series = async(Dispatchers.IO) { client.series() }
        Content(mapOf(Section.LIVE to live.await(), Section.MOVIE to movies.await(), Section.SERIES to series.await()))
    }

    suspend fun episodes(p: Playlist, series: Channel): List<Channel> = withContext(Dispatchers.IO) {
        XtreamClient(http, p).episodes(series)
    }

    suspend fun checkXtream(p: Playlist): Boolean = withContext(Dispatchers.IO) {
        XtreamClient(http, p).authenticate()
    }

    /** Seçilen M3U dosyasını uygulama içine kopyalar; böylece izin kaybolsa da liste açılır. */
    suspend fun importM3uFile(uri: Uri, playlistId: String): String = withContext(Dispatchers.IO) {
        val dest = File(context.filesDir, "playlists/$playlistId.m3u").apply { parentFile?.mkdirs() }
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { input.copyTo(it) }
        } ?: throw IOException("Dosya açılamadı")
        Uri.fromFile(dest).toString()
    }

    fun forget(playlistId: String) {
        cache.remove(playlistId)
        File(context.filesDir, "playlists/$playlistId.m3u").delete()
    }

    companion object {
        const val USER_AGENT = "EkranIPTV/0.1 (Android)"
    }
}
