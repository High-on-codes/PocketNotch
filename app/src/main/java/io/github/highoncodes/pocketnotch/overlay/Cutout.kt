package io.github.highoncodes.pocketnotch.overlay

import android.graphics.RectF
import android.os.Build
import android.view.WindowInsets
import kotlin.math.min

/**
 * The real camera hole at the top of the screen, in window pixels, or null.
 * Android's "bounding rect" for a punch-hole is a tall box from the top edge down (e.g. 122×132 px
 * for a 72 px camera), so on Android 12+ we measure the actual cutout path instead. Older versions
 * get a circle estimated from the box.
 */
object Cutout {
    fun topHole(insets: WindowInsets?, screenHeight: Int): RectF? {
        if (insets == null || Build.VERSION.SDK_INT < 28) return null
        val dc = insets.displayCutout ?: return null
        val box = dc.boundingRects.firstOrNull { it.top <= 4 && it.height() < screenHeight / 4 && it.width() > 0 } ?: return null
        if (Build.VERSION.SDK_INT >= 31) {
            val path = dc.cutoutPath
            if (path != null) {
                val b = RectF()
                path.computeBounds(b, true)
                // Keep only the part at the top (some phones have more than one cutout).
                if (b.width() > 0 && b.height() > 0 && b.top < screenHeight / 4f && b.width() < box.width() * 1.5f + 1) return b
            }
        }
        // Estimate: a circle in the middle of the box.
        val d = min(box.width(), box.height()) * 0.6f
        return RectF(box.exactCenterX() - d / 2, box.exactCenterY() - d / 2, box.exactCenterX() + d / 2, box.exactCenterY() + d / 2)
    }
}
