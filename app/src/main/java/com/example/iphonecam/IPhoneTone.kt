package com.example.iphonecam

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

object IPhoneTone {

    private const val MAX_SIDE = 3200
    private const val GAIN_R = 1.05f
    private const val GAIN_G = 1.01f
    private const val GAIN_B = 0.92f
    private const val CONTRAST = 0.30f
    private const val SHOULDER_START = 0.90f
    private const val SHOULDER_SLOPE = 0.85f
    private const val SATURATION = 100
    private const val SHARPEN = 10

    private fun curve(x: Float): Float {
        var s = x + CONTRAST * x * (1f - x) * (2f * x - 1f)
        if (s > SHOULDER_START) s = SHOULDER_START + (s - SHOULDER_START) * SHOULDER_SLOPE
        return s.coerceIn(0f, 1f)
    }

    private fun buildLut(gain: Float): IntArray {
        val white = curve(1f)
        return IntArray(256) { i ->
            val v = min(1f, (i / 255f) * gain)
            ((curve(v) / white) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
    }

    private val lutR = buildLut(GAIN_R)
    private val lutG = buildLut(GAIN_G)
    private val lutB = buildLut(GAIN_B)

    private fun clamp(v: Int) = if (v < 0) 0 else if (v > 255) 255 else v

    fun apply(input: Bitmap): Bitmap {
        var src = input
        val longest = max(src.width, src.height)
        if (longest > MAX_SIDE) {
            val k = MAX_SIDE.toFloat() / longest
            src = Bitmap.createScaledBitmap(
                src, (src.width * k).toInt(), (src.height * k).toInt(), true
            )
        }
        val w = src.width
        val h = src.height

        val small = Bitmap.createScaledBitmap(src, max(1, w / 2), max(1, h / 2), true)
        val blur = Bitmap.createScaledBitmap(small, w, h, true)
        if (small !== src) small.recycle()

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val band = 256
        val a = IntArray(w * band)
        val b = IntArray(w * band)

        var y = 0
        while (y < h) {
            val bh = min(band, h - y)
            src.getPixels(a, 0, w, 0, y, w, bh)
            blur.getPixels(b, 0, w, 0, y, w, bh)

            for (i in 0 until w * bh) {
                val p = a[i]
                val q = b[i]
                var r = (p shr 16) and 255
                var g = (p shr 8) and 255
                var bl = p and 255

                r = clamp(r + ((r - ((q shr 16) and 255)) * SHARPEN) / 100)
                g = clamp(g + ((g - ((q shr 8) and 255)) * SHARPEN) / 100)
                bl = clamp(bl + ((bl - (q and 255)) * SHARPEN) / 100)

                r = lutR[r]; g = lutG[g]; bl = lutB[bl]

                val lum = (r * 299 + g * 587 + bl * 114) / 1000
                r = clamp(lum + ((r - lum) * SATURATION) / 100)
                g = clamp(lum + ((g - lum) * SATURATION) / 100)
                bl = clamp(lum + ((bl - lum) * SATURATION) / 100)

                a[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
            }
            out.setPixels(a, 0, w, 0, y, w, bh)
            y += bh
        }
        blur.recycle()
        return out
    }
}
