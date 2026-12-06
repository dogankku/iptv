package com.dogankku.ekran.player

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.dogankku.ekran.App
import com.dogankku.ekran.PlaybackQueue
import com.dogankku.ekran.data.Channel
import com.dogankku.ekran.data.Section

/**
 * Media3/ExoPlayer tabanlı oynatıcı.
 * - HLS, MPEG-TS, MP4/MKV
 * - Ses / altyazı seçimi (oynatıcı ayar menüsünden)
 * - Film ve bölümlerde kaldığın yerden devam
 * - Canlı TV'de kanal yukarı/aşağı (kumanda CH+/CH- veya kontroller gizliyken yukarı/aşağı ok)
 * - Resim içinde resim (Android 8+)
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private lateinit var playerView: PlayerView
    private var player: ExoPlayer? = null
    private val store by lazy { (application as App).store }
    private var retried = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()

        val dataSource = OkHttpDataSource.Factory((application as App).repository.http)
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource))
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Canlı yayınlar bazen kopar: bir kez otomatik yeniden dene
                if (!retried) {
                    retried = true
                    exo.prepare()
                    exo.play()
                } else {
                    Toast.makeText(this@PlayerActivity, "Oynatılamadı: ${error.errorCodeName}", Toast.LENGTH_LONG).show()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) retried = false
            }
        })
        player = exo

        playerView = PlayerView(this).apply {
            this.player = exo
            keepScreenOn = true
            setShowSubtitleButton(true)
            setShowNextButton(false)
            setShowPreviousButton(false)
        }
        setContentView(playerView)

        val ch = PlaybackQueue.current
        if (ch == null) { finish(); return }
        playChannel(ch)
    }

    // singleTask: PiP açıkken başka kanal seçilirse aynı oynatıcıda aç
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        PlaybackQueue.current?.let(::playChannel)
    }

    private fun playChannel(ch: Channel) {
        val exo = player ?: return
        saveProgress()
        val item = MediaItem.Builder()
            .setUri(ch.streamUrl)
            .setMediaId(ch.id)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(ch.name).build())
            .apply { if (ch.streamUrl.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        exo.setMediaItem(item)
        if (ch.section != Section.LIVE) {
            val pos = store.position(ch.streamUrl)
            if (pos > 5_000) exo.seekTo(pos)
        }
        exo.prepare()
        exo.playWhenReady = true
        retried = false
    }

    private fun zap(delta: Int) {
        val items = PlaybackQueue.items
        if (items.size < 2 || PlaybackQueue.current?.section != Section.LIVE) return
        PlaybackQueue.index = (PlaybackQueue.index + delta).mod(items.size)
        PlaybackQueue.current?.let {
            playChannel(it)
            Toast.makeText(this, "${PlaybackQueue.index + 1}. ${it.name}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val controlsHidden = !playerView.isControllerFullyVisible
            when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP -> { zap(-1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(+1); return true }
                KeyEvent.KEYCODE_DPAD_UP -> if (controlsHidden) { zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> if (controlsHidden) { zap(+1); return true }
            }
        }
        return playerView.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
    }

    private fun saveProgress() {
        val exo = player ?: return
        val ch = PlaybackQueue.items.firstOrNull { it.id == exo.currentMediaItem?.mediaId } ?: return
        if (ch.section == Section.LIVE) return
        val dur = exo.duration
        val pos = exo.currentPosition
        // Sonuna gelindiyse baştan başlasın
        val toSave = if (dur != C.TIME_UNSET && dur > 0 && pos > dur - 60_000) 0L else pos
        store.savePosition(ch.streamUrl, toSave)
    }

    // ---------- Resim içinde resim ----------
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && player?.isPlaying == true &&
            packageManager.hasSystemFeature("android.software.picture_in_picture")
        ) {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPip, newConfig)
        playerView.useController = !isInPip
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPip) player?.pause()
    }

    override fun onDestroy() {
        saveProgress()
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
