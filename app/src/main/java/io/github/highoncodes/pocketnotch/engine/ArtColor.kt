package io.github.highoncodes.pocketnotch.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import kotlin.math.max
import kotlin.math.min

object ArtColor {
    const val DEFAULT_TINT = 0xFFFF4D79.toInt()

    /**
     * The image's most vivid colour, pushed bright and saturated so it works as a glow.
     * Weighted toward saturated pixels, so a black cover with a red logo glows red.
     */
    fun glowColor(src: Bitmap?): Int? {
        if (src == null) return null
        return try {
            val small = Bitmap.createScaledBitmap(src, 24, 24, true)
            var r = 0.0; var g = 0.0; var b = 0.0; var total = 0.0
            for (y in 0 until small.height) for (x in 0 until small.width) {
                val c = small.getPixel(x, y)
                if (Color.alpha(c) < 40) continue
                val pr = Color.red(c) / 255.0; val pg = Color.green(c) / 255.0; val pb = Color.blue(c) / 255.0
                val mx = max(pr, max(pg, pb)); val mn = min(pr, min(pg, pb))
                val sat = if (mx <= 0) 0.0 else (mx - mn) / mx
                val w = 0.05 + sat * sat * mx * 4
                r += pr * w; g += pg * w; b += pb * w; total += w
            }
            if (small !== src) small.recycle()
            if (total <= 0) null else vivid(r / total, g / total, b / total)
        } catch (t: Throwable) {
            null
        }
    }

    fun glowColor(d: Drawable?): Int? = d?.let { glowColor(toBitmap(it, 48)) }

    fun toBitmap(d: Drawable, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        d.setBounds(0, 0, size, size)
        d.draw(c)
        return bmp
    }

    fun vivid(r: Double, g: Double, b: Double): Int {
        val hsv = FloatArray(3)
        Color.RGBToHSV((r * 255).toInt(), (g * 255).toInt(), (b * 255).toInt(), hsv)
        if (hsv[1] >= 0.12f) hsv[1] = max(hsv[1], 0.6f)   // keep near-greys grey (they glow white)
        hsv[2] = max(hsv[2], 0.92f)
        return Color.HSVToColor(hsv)
    }

    fun hue(h: Float, s: Float = 0.7f, v: Float = 1f): Int =
        Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s, v))

    fun hueOf(c: Int): Float {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        return hsv[0]
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(x: Int, y: Int) = (x + (y - x) * k).toInt().coerceIn(0, 255)
        return Color.argb(
            ch(Color.alpha(a), Color.alpha(b)), ch(Color.red(a), Color.red(b)),
            ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)),
        )
    }

    fun withAlpha(c: Int, a: Float): Int = (c and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
}
