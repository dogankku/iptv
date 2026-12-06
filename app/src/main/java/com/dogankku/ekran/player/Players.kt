package com.dogankku.ekran.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.dogankku.ekran.App
import com.dogankku.ekran.data.Channel

/** Tüm oynatıcıların ortak kurulumu. */
@OptIn(UnstableApi::class)
object Players {

    /** @param maxHeight çoklu ekranda bant genişliği için çözünürlük sınırı (HLS varyantlarında). */
    fun build(context: Context, maxHeight: Int? = null): ExoPlayer {
        val app = context.applicationContext as App
        // http(s) OkHttp ile; file:// (kayıtlar) ve content:// yerel kaynaktan
        val dataSource = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(app.repository.http))
        val selector = DefaultTrackSelector(context).apply {
            if (maxHeight != null) {
                setParameters(buildUponParameters().setMaxVideoSize(maxHeight * 16 / 9, maxHeight))
            }
            // Türkçe ses/altyazı öncelikli
            setParameters(buildUponParameters().setPreferredAudioLanguage("tr").setPreferredTextLanguage("tr"))
        }
        return ExoPlayer.Builder(context)
            .setTrackSelector(selector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(dataSource))
            .build()
    }

    fun mimeOf(url: String): String? {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") || path.contains("/hls/") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".ts") || path.endsWith("/mpegts") -> MimeTypes.VIDEO_MP2T
            path.endsWith(".mp4") || path.endsWith(".m4v") -> MimeTypes.VIDEO_MP4
            path.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
            else -> null
        }
    }

    fun mediaItem(ch: Channel, url: String = ch.streamUrl, forceMime: String? = null): MediaItem =
        MediaItem.Builder()
            .setUri(url)
            .setMediaId(ch.id)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(ch.name).setArtworkUri(ch.logo?.let(android.net.Uri::parse)).build())
            .apply {
                val mime = forceMime ?: mimeOf(url)
                // .ts için mime vermeyelim: ExoPlayer içerikten anlar (yanlış uzantılı yayınlarda daha sağlam)
                if (mime == MimeTypes.APPLICATION_M3U8 || forceMime != null) setMimeType(mime)
            }
            .build()
}
