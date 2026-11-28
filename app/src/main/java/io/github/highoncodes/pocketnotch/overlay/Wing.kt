package io.github.highoncodes.pocketnotch.overlay

import android.graphics.Canvas
import android.graphics.RectF

/** How the eyes should sit and feel while a wing is showing. */
class EyePose {
    var x = 0f
    var y = 0f
    var spread = 0f
    var scale = 1f
    var lookX = 0f
    var lookY = 0f
    var mood: Mood? = null      // null = let the model decide (blinks, grooving, ...)
    var tint: Int? = null
}

enum class Mood {
    NORMAL, HAPPY, WIDE, CLOSED, CURIOUS, CALM,
    SQUINT,   // email: "hmm, work"
    HEART,    // heart eyes
    STAR,     // sparkly stars (charging, starry reactions)
    DIZZY,    // spirals after a shake
    TIRED,    // low battery: droopy lids
    BORED,    // long silence: heavy lids, glancing around
    YAWN,     // morning: squeezed eyes and a little "o" mouth
    EXCITED,  // after a long hype: big shiny eyes
}

/**
 * A "wing" is one thing the notch can show: music wings, a track card, a notification glance,
 * the call timer, the player... The model asks every wing, highest priority first, whether it
 * wants the notch right now, and the first one that does gets it.
 *
 * To add a feature: subclass Wing, register it in [NotchModel.wings], done.
 */
abstract class Wing(val name: String) {
    /** Higher wins. */
    abstract val priority: Int

    /** Wants the notch right now? */
    abstract fun wants(m: NotchModel): Boolean

    /** Target pill size in px: width, height, corner radius. */
    abstract fun size(m: NotchModel): FloatArray

    /** Draw the wing's content inside the pill rect (already clipped, alpha applied). */
    abstract fun draw(c: Canvas, m: NotchModel, pill: RectF)

    /** Place and style the eyes. Defaults: centered in the compact pill. */
    open fun eyes(m: NotchModel, pill: RectF, e: EyePose) {}

    /** Glow colour and strength (0..1) while this wing is up, or null to use the music glow. */
    open fun glow(m: NotchModel): Pair<Int, Float>? = null

    /** A tap on the pill. Return true if handled. */
    open fun onTap(m: NotchModel, x: Float, y: Float): Boolean = false

    /** Finger down / move / up for wings with controls (the player). Return true to keep the gesture. */
    open fun onDown(m: NotchModel, x: Float, y: Float): Boolean = false
    open fun onMove(m: NotchModel, x: Float, y: Float) {}
    open fun onUp(m: NotchModel, x: Float, y: Float) {}

    /** The notch window covers this rect (px, screen space) so the wing can be touched. */
    open val interactive: Boolean get() = true
}
