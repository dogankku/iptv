package com.dogankku.ekran.player

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.dogankku.ekran.PlaybackQueue
import com.dogankku.ekran.data.Channel

/**
 * Çoklu ekran: 2–4 canlı kanal aynı anda.
 * Sesi yalnızca seçili (çerçeveli) pencere verir. Dokun/odakla = sesi oraya ver,
 * çift dokun veya kumandada OK'a uzun bas = o kanalı tam ekran aç.
 */
@OptIn(UnstableApi::class)
class MultiViewActivity : ComponentActivity() {

    companion object {
        /** Başlatmadan önce doldurulur (Intent'e büyük liste koymamak için). */
        var channels: List<Channel> = emptyList()
    }

    private val tiles = ArrayList<Tile>()
    private var active = 0

    private class Tile(val channel: Channel, val frame: FrameLayout, val player: ExoPlayer)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.decorView.keepScreenOn = true

        val premium = (application as com.dogankku.ekran.App).premium.active.value
        val list = channels.take(if (premium) 4 else com.dogankku.ekran.data.Premium.FREE_MULTIVIEW)
        if (list.isEmpty()) { finish(); return }
        // 2 kanalda 540p, 3-4 kanalda 360p sınırı: bant genişliği ve kod çözücü yükü için
        val maxH = if (list.size <= 2) 540 else 360

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        val rows = if (list.size <= 2) 1 else 2
        val perRow = if (list.size == 1) 1 else 2
        var i = 0
        repeat(rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            repeat(perRow) {
                val ch = list.getOrNull(i)
                val cell = if (ch != null) createTile(ch, maxH, i) else View(this)
                row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
                i++
            }
        }
        setContentView(root)
        activate(0)
        tiles.firstOrNull()?.frame?.requestFocus()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createTile(ch: Channel, maxH: Int, index: Int): View {
        val player = Players.build(this, maxHeight = maxH).apply {
            setMediaItem(Players.mediaItem(ch))
            volume = 0f
            prepare()
            playWhenReady = true
        }
        val pv = PlayerView(this).apply {
            this.player = player
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            isClickable = false
            isFocusable = false
        }
        val label = TextView(this).apply {
            text = ch.name
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(16, 8, 16, 8)
            setBackgroundColor(0x88000000.toInt())
        }
        val frame = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            setPadding(4, 4, 4, 4)
            addView(pv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(label, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))
            setOnFocusChangeListener { _, has -> if (has) activate(index) }
        }
        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { activate(index); return true }
            override fun onDoubleTap(e: MotionEvent): Boolean { openFull(index); return true }
        })
        frame.setOnTouchListener { _, ev -> gestures.onTouchEvent(ev) }
        tiles += Tile(ch, frame, player)
        return frame
    }

    private fun activate(index: Int) {
        active = index
        tiles.forEachIndexed { i, t ->
            t.player.volume = if (i == index) 1f else 0f
            t.frame.background = if (i == index) GradientDrawable().apply {
                setStroke(6, 0xFFFF5A3C.toInt())
                setColor(Color.BLACK)
            } else null
        }
    }

    private fun openFull(index: Int) {
        val ch = tiles.getOrNull(index)?.channel ?: return
        PlaybackQueue.set(tiles.map { it.channel }, index)
        startActivity(Intent(this, PlayerActivity::class.java))
        finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val center = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER
        if (center && event.action == KeyEvent.ACTION_DOWN && event.isLongPress) {
            openFull(active); return true
        }
        if (center && event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            activate(active); return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        super.onStart()
        tiles.forEach { it.player.play() }
    }

    override fun onStop() {
        super.onStop()
        tiles.forEach { it.player.pause() }
    }

    override fun onDestroy() {
        tiles.forEach { it.player.release() }
        tiles.clear()
        super.onDestroy()
    }
}
