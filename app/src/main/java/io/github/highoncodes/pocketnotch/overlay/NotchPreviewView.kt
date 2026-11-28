package io.github.highoncodes.pocketnotch.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import io.github.highoncodes.pocketnotch.audio.AudioTap
import io.github.highoncodes.pocketnotch.engine.BeatEngine
import io.github.highoncodes.pocketnotch.media.MediaMonitor
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The companion app's live preview: the top of a phone with the real notch model running in it.
 * It follows the same settings and events as the real notch. With [draggable], dragging the island
 * moves it (saves the left/right and up/down offsets).
 */
@SuppressLint("ViewConstructor")
class NotchPreviewView(context: Context, private val draggable: Boolean = false) : View(context) {
    private val tap = AudioTap()
    private val model = NotchModel(context, tap, BeatEngine(tap), MediaMonitor(context), preview = true)
    private var last = 0L
    private var running = false
    private val bg = Paint()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cutout: Rect? = null
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var startOffX = 0f
    private var startOffY = 0f

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!running) return
            val dt = if (last == 0L) 1f / 60 else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
            last = now
            model.tick(dt)
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** Show the music state in the preview even when nothing is playing. */
    var fakeMusic: Boolean = false
        set(v) {
            field = v
            model.previewTrack = if (v) io.github.highoncodes.pocketnotch.NowPlaying(
                "Preview", "PocketNotch", "Preview", context.packageName, true, 200_000, 60_000,
                tint = 0xFFFF4D79.toInt(),
            ) else null
        }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        last = 0L
        Choreographer.getInstance().postFrameCallback(frame)
    }

    override fun onDetachedFromWindow() {
        running = false
        model.dispose()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Mirror this phone's real camera cutout, shifted into the preview's width.
        val screenW = resources.displayMetrics.widthPixels
        var cut: Rect? = null
        if (Build.VERSION.SDK_INT >= 28) {
            cut = rootWindowInsets?.displayCutout?.boundingRects?.firstOrNull { it.top <= 4 && it.height() < resources.displayMetrics.heightPixels / 4 }
                ?.let { Rect(it).apply { offset(-(screenW - w) / 2, 0) } }
        }
        cutout = cut
        model.setGeometry(w, (28 * resources.displayMetrics.density).toInt(), cut)
        bg.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Color.rgb(0x1D, 0x24, 0x40), Color.rgb(0x3A, 0x20, 0x50), Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        // A pretend status bar.
        ink.color = Color.argb(220, 255, 255, 255)
        ink.textSize = 12 * d
        ink.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText(SimpleDateFormat("H:mm", Locale.getDefault()).format(Date()), 16 * d, 19 * d, ink)
        val rx = width - 16 * d
        canvas.drawRoundRect(RectF(rx - 20 * d, 9 * d, rx - 2 * d, 18 * d), 2.5f * d, 2.5f * d, ink)
        canvas.drawRect(RectF(rx - 1.5f * d, 11.5f * d, rx, 15.5f * d), ink)
        for (i in 0 until 4) canvas.drawRect(RectF(rx - 42 * d + i * 4 * d, 18 * d - (i + 1) * 2.4f * d, rx - 39.5f * d + i * 4 * d, 18 * d), ink)
        // The camera hole, if this phone has one.
        cutout?.let {
            ink.color = Color.BLACK
            canvas.drawCircle(it.exactCenterX(), it.exactCenterY(), it.width() / 2f, ink)
        }
        model.drawFx(canvas)
        model.drawIsland(canvas)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!draggable) return false
        val w = width.coerceAtLeast(1)
        val d = resources.displayMetrics.density
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragStartX = e.x; dragStartY = e.y
                startOffX = SettingsStore.prefs.offsetX
                startOffY = SettingsStore.prefs.offsetY
            }
            MotionEvent.ACTION_MOVE -> {
                val ox = (startOffX + (e.x - dragStartX) / (w / 4f)).coerceIn(-1f, 1f)
                val oy = (startOffY + (e.y - dragStartY) / (80 * d)).coerceIn(0f, 1f)
                SettingsStore.edit { it.copy(offsetX = ox, offsetY = oy) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }
}
