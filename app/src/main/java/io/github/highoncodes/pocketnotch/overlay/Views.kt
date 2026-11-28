package io.github.highoncodes.pocketnotch.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import kotlin.math.hypot

private const val DOUBLE_TAP_MS = 260L

/**
 * The touchable window: just big enough for the pill. Draws the pill, its content and the eyes.
 * Positioned centered on [NotchModel.cx], so its own center always lines up with the pill.
 */
@SuppressLint("ViewConstructor")
class IslandView(context: Context, private val model: NotchModel) : View(context) {
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var wingGesture = false
    private var longPressed = false
    private var down = false
    private var pendingTapAt = 0L
    private var pendingX = 0f
    private var pendingY = 0f

    /** Screen x of this view's left edge. */
    private val originX get() = model.cx - width / 2f

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(-originX, 0f)
        model.drawIsland(canvas)
        canvas.restore()
    }

    /** Called every frame by the service: long presses and delayed single taps, without timers. */
    fun checkLongPress() {
        // A single tap waits a moment in case it becomes a double-tap (play/pause).
        if (pendingTapAt != 0L && SystemClock.uptimeMillis() - pendingTapAt > DOUBLE_TAP_MS) {
            pendingTapAt = 0L
            model.onTap(pendingX, pendingY)
        }
        if (!down || wingGesture || longPressed) return
        if (SystemClock.uptimeMillis() - downAt > 450) {
            longPressed = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            // Long-press always opens the player (handy during a call).
            if (model.nowPlaying != null) model.expand() else model.poke()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x + originX
        val y = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                if (model.expanded) model.collapse()
                return false
            }
            MotionEvent.ACTION_DOWN -> {
                down = true
                downX = x; downY = y; downAt = SystemClock.uptimeMillis()
                longPressed = false
                model.lastInteraction = model.t
                wingGesture = model.wing.onDown(model, x, y)
                if (wingGesture) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
            MotionEvent.ACTION_MOVE -> if (wingGesture) model.wing.onMove(model, x, y)
            MotionEvent.ACTION_UP -> {
                down = false
                val dp = resources.displayMetrics.density
                val dx = x - downX
                val dy = y - downY
                val gestures = SettingsStore.prefs.gestures && !model.expanded && model.nowPlaying != null
                if (wingGesture) model.wing.onUp(model, x, y)
                else if (!longPressed && gestures && kotlin.math.abs(dx) > 36 * dp && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.5f) {
                    // Swipe left = previous track, swipe right = next track.
                    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    pendingTapAt = 0L
                    model.onGesture(if (dx > 0) "next" else "previous")
                } else if (!longPressed && hypot(dx, dy) < 24 * dp) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    if (!gestures) model.onTap(x, y)
                    else if (pendingTapAt != 0L && SystemClock.uptimeMillis() - pendingTapAt <= DOUBLE_TAP_MS) {
                        pendingTapAt = 0L
                        model.onGesture("playpause")
                    } else {
                        pendingTapAt = SystemClock.uptimeMillis(); pendingX = x; pendingY = y
                    }
                }
                wingGesture = false
            }
            MotionEvent.ACTION_CANCEL -> {
                down = false
                if (wingGesture) model.wing.onUp(model, -1f, -1f)
                wingGesture = false
            }
        }
        return true
    }
}

/** The click-through window behind the pill: glow, shockwave rings, notes and confetti. */
@SuppressLint("ViewConstructor")
class FxView(context: Context, private val model: NotchModel) : View(context) {
    override fun onDraw(canvas: Canvas) = model.drawFx(canvas)
}
