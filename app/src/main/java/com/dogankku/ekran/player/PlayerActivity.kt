package com.dogankku.ekran.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.dogankku.ekran.App
import com.dogankku.ekran.PlaybackQueue
import com.dogankku.ekran.data.Channel
import com.dogankku.ekran.data.Section
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Media3/ExoPlayer tabanlı oynatıcı.
 * - HLS, MPEG-TS, MP4/MKV; ses / altyazı seçimi (ayar menüsü)
 * - Film, bölüm ve geçmiş yayınlarda kaldığın yerden devam
 * - Canlı TV: CH+/CH−, kontroller gizliyken yukarı/aşağı, kumandadan numara ile kanal
 * - Kanal değişince ekranda kanal adı + şimdi/sırada (EPG)
 * - Resim içinde resim (Android 8+), Chromecast (Google Play Hizmetleri olan telefonlarda)
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private lateinit var playerView: PlayerView
    private lateinit var osd: TextView
    private var exo: ExoPlayer? = null
    private var castPlayer: CastPlayer? = null
    private val store by lazy { (application as App).store }
    private var retried = false

    private val handler = Handler(Looper.getMainLooper())
    private val hideOsd = Runnable { osd.visibility = View.GONE }
    private val digits = StringBuilder()
    private val commitDigits = Runnable { jumpToNumber() }
    private val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault())

    /** Şu an sesi/görüntüyü veren oynatıcı (yerel veya Chromecast). */
    private val active: Player? get() = castPlayer?.takeIf { it.isCastSessionAvailable } ?: exo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()

        val player = Players.build(this)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Canlı yayınlar bazen kopar: bir kez otomatik yeniden dene
                if (!retried) {
                    retried = true
                    player.prepare()
                    player.play()
                } else {
                    Toast.makeText(this@PlayerActivity, "Oynatılamadı: ${error.errorCodeName}", Toast.LENGTH_LONG).show()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) retried = false
            }
        })
        exo = player

        playerView = PlayerView(this).apply {
            this.player = player
            keepScreenOn = true
            setShowSubtitleButton(true)
            setShowNextButton(false)
            setShowPreviousButton(false)
        }
        osd = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(32, 20, 32, 20)
            setBackgroundColor(0xB0000000.toInt())
            visibility = View.GONE
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(playerView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(
                osd,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START)
                    .apply { setMargins(48, 48, 48, 48) },
            )
        }
        setupRecordButton(root)
        setupCast(root)
        setContentView(root)

        val ch = PlaybackQueue.current
        if (ch == null) { finish(); return }
        playChannel(ch)
    }

    // singleTask: PiP açıkken başka kanal seçilirse aynı oynatıcıda aç
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PlaybackQueue.current?.let(::playChannel)
    }

    private fun playChannel(ch: Channel) {
        saveProgress()
        val resume = if (ch.section != Section.LIVE) store.position(ch.streamUrl).takeIf { it > 5_000 } ?: 0L else 0L

        val cast = castPlayer?.takeIf { it.isCastSessionAvailable }
        if (cast != null) {
            loadOnCast(cast, ch, resume)
        } else {
            exo?.apply {
                setMediaItem(Players.mediaItem(ch))
                if (resume > 0) seekTo(resume)
                prepare()
                playWhenReady = true
            }
        }
        retried = false
        if (ch.section == Section.LIVE) showOsd(ch)
    }

    // ---------------- Kanal değiştirme ----------------

    private val isLive: Boolean get() = PlaybackQueue.current?.section == Section.LIVE

    private fun zap(delta: Int) {
        val items = PlaybackQueue.items
        if (items.size < 2 || !isLive) return
        PlaybackQueue.index = (PlaybackQueue.index + delta).mod(items.size)
        PlaybackQueue.current?.let(::playChannel)
    }

    private fun jumpToNumber() {
        val n = digits.toString().toIntOrNull()
        digits.clear()
        val items = PlaybackQueue.items
        if (n == null || n < 1 || n > items.size) {
            osd.text = "Kanal bulunamadı"
            handler.removeCallbacks(hideOsd); handler.postDelayed(hideOsd, 1500)
            return
        }
        PlaybackQueue.index = n - 1
        PlaybackQueue.current?.let(::playChannel)
    }

    private fun showOsd(ch: Channel) {
        val epg = PlaybackQueue.epg
        val now = epg.now(ch)
        val next = epg.next(ch)
        osd.text = buildString {
            append("${PlaybackQueue.index + 1}  ${ch.name}")
            if (now != null) append("\nŞimdi  ${hhmm.format(Date(now.start))}  ${now.title}")
            if (next != null) append("\nSırada  ${hhmm.format(Date(next.start))}  ${next.title}")
        }
        osd.visibility = View.VISIBLE
        handler.removeCallbacks(hideOsd)
        handler.postDelayed(hideOsd, 4000)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && isLive) {
            val controlsHidden = !playerView.isControllerFullyVisible
            val code = event.keyCode
            when {
                code == KeyEvent.KEYCODE_CHANNEL_UP -> { zap(-1); return true }
                code == KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(+1); return true }
                code == KeyEvent.KEYCODE_DPAD_UP && controlsHidden -> { zap(-1); return true }
                code == KeyEvent.KEYCODE_DPAD_DOWN && controlsHidden -> { zap(+1); return true }
                code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 || code in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> {
                    val d = if (code >= KeyEvent.KEYCODE_NUMPAD_0) code - KeyEvent.KEYCODE_NUMPAD_0 else code - KeyEvent.KEYCODE_0
                    if (digits.length < 4) digits.append(d)
                    osd.text = "Kanal: $digits"
                    osd.visibility = View.VISIBLE
                    handler.removeCallbacks(hideOsd)
                    handler.removeCallbacks(commitDigits)
                    handler.postDelayed(commitDigits, 1500)
                    return true
                }
                code == KeyEvent.KEYCODE_INFO || code == KeyEvent.KEYCODE_GUIDE -> {
                    PlaybackQueue.current?.let(::showOsd); return true
                }
            }
        }
        return playerView.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
    }

    // ---------------- Kayıt (Premium) ----------------

    private lateinit var recButton: TextView

    private fun setupRecordButton(root: FrameLayout) {
        recButton = TextView(this).apply {
            text = "● KAYDET"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(28, 16, 28, 16)
            setBackgroundColor(0xB0000000.toInt())
            isFocusable = true
            setOnClickListener { recordCurrent() }
        }
        val leanback = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        root.addView(
            recButton,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
                .apply { setMargins(48, 48, if (leanback) 48 else 200, 48) },
        )
        // Kontrollerle birlikte görünüp kaybolsun
        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            recButton.visibility = if (isLive) v else View.GONE
        })
        recButton.visibility = View.GONE
    }

    /** Şu anki programı (EPG yoksa 60 dk) kaydeder. */
    private fun recordCurrent() {
        val app = application as App
        if (!app.premium.active.value) {
            Toast.makeText(this, "Kayıt Premium özelliğidir (Ayarlar › Premium)", Toast.LENGTH_LONG).show()
            return
        }
        val ch = PlaybackQueue.current ?: return
        val now = System.currentTimeMillis()
        val prog = PlaybackQueue.epg.now(ch, now)
        val end = prog?.stop?.takeIf { it > now + 60_000 } ?: (now + 60 * 60_000L)
        app.recordings.schedule(ch, prog?.title ?: "Canlı kayıt", now, end)
        Toast.makeText(
            this, "Kayıt başladı · ${hhmm.format(Date(end))}'e kadar (Ayarlar › Kayıtlarım)", Toast.LENGTH_LONG,
        ).show()
    }

    // ---------------- Chromecast ----------------

    private fun setupCast(root: FrameLayout) {
        // TV kutusunda cast göndermeye gerek yok; Play Hizmetleri yoksa (Fire TV vb.) sessizce kapalı
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return
        val ctx = try {
            @Suppress("DEPRECATION")
            CastContext.getSharedInstance(this)
        } catch (_: Exception) {
            return
        }
        val button = MediaRouteButton(ContextThemeWrapper(this, androidx.appcompat.R.style.Theme_AppCompat_NoActionBar))
        CastButtonFactory.setUpMediaRouteButton(applicationContext, button)
        root.addView(
            button,
            FrameLayout.LayoutParams(144, 144, Gravity.TOP or Gravity.END).apply { setMargins(24, 24, 24, 24) },
        )

        castPlayer = CastPlayer(ctx).apply {
            setSessionAvailabilityListener(object : SessionAvailabilityListener {
                override fun onCastSessionAvailable() {
                    val local = exo ?: return
                    val ch = PlaybackQueue.current ?: return
                    val pos = if (ch.section == Section.LIVE) 0L else local.currentPosition
                    local.pause()
                    playerView.player = this@apply
                    playerView.controllerShowTimeoutMs = 0 // telefonda kumanda gibi kalsın
                    loadOnCast(this@apply, ch, pos)
                }

                override fun onCastSessionUnavailable() {
                    val local = exo ?: return
                    val pos = this@apply.currentPosition
                    playerView.player = local
                    playerView.controllerShowTimeoutMs = 5_000
                    PlaybackQueue.current?.let { ch ->
                        local.setMediaItem(Players.mediaItem(ch))
                        if (ch.section != Section.LIVE && pos > 0) local.seekTo(pos)
                        local.prepare()
                        local.play()
                    }
                }
            })
        }
    }

    /**
     * Chromecast'in varsayılan alıcısı MPEG-TS oynatamaz: Xtream canlı yayınlarda .ts → .m3u8 çevrilir.
     * Mime türü zorunlu olduğu için tahmin edilemeyenlere HLS denenir.
     */
    private fun loadOnCast(cast: CastPlayer, ch: Channel, positionMs: Long) {
        var url = ch.streamUrl
        if (url.contains("/live/") && url.substringBefore('?').endsWith(".ts")) {
            url = url.substringBeforeLast(".ts") + ".m3u8"
        }
        val mime = Players.mimeOf(url)?.takeIf { it != MimeTypes.VIDEO_MP2T } ?: MimeTypes.APPLICATION_M3U8
        cast.setMediaItem(Players.mediaItem(ch, url, forceMime = mime), positionMs)
        cast.prepare()
        cast.playWhenReady = true
    }

    // ---------------- Kaldığın yerden devam ----------------

    private fun saveProgress() {
        val p = active ?: return
        val ch = PlaybackQueue.items.firstOrNull { it.id == p.currentMediaItem?.mediaId } ?: return
        if (ch.section == Section.LIVE) return
        val dur = p.duration
        val pos = p.currentPosition
        // Sonuna gelindiyse baştan başlasın
        val toSave = if (dur != C.TIME_UNSET && dur > 0 && pos > dur - 60_000) 0L else pos
        store.savePosition(ch.streamUrl, toSave)
    }

    // ---------------- Resim içinde resim ----------------

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && exo?.isPlaying == true &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPip, newConfig)
        playerView.useController = !isInPip
        if (isInPip) osd.visibility = View.GONE
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        // Chromecast'e gönderilirken telefon kilitlense de yayın sürsün
        if (!inPip && castPlayer?.isCastSessionAvailable != true) exo?.pause()
    }

    override fun onDestroy() {
        saveProgress()
        handler.removeCallbacksAndMessages(null)
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        castPlayer = null
        exo?.release()
        exo = null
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
