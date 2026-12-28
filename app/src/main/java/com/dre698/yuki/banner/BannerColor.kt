package com.dre698.yuki.banner

import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import java.io.File

import android.graphics.Bitmap
import android.graphics.Color

// Most dominant colorful hue, brightened so the logo stays readable
fun bannerColor(source: Bitmap): Int {
    val small = Bitmap.createScaledBitmap(source, 48, 48, true)
    val weight = FloatArray(24)
    val sat = FloatArray(24)
    val hue = FloatArray(24)
    val hsv = FloatArray(3)
    for (x in 0 until 48) for (y in 0 until 48) {
        val pixel = small.getPixel(x, y)
        if (Color.alpha(pixel) < 128) continue
        Color.colorToHSV(pixel, hsv)
        if (hsv[1] < .25f || hsv[2] < .25f) continue
        val i = (hsv[0] / 15f).toInt().coerceIn(0, 23)
        val w = hsv[1] * hsv[2]
        weight[i] += w
        sat[i] += hsv[1] * w
        hue[i] += hsv[0] * w
    }
    val best = weight.indices.maxByOrNull { weight[it] } ?: return Color.WHITE
    if (weight[best] == 0f) return Color.WHITE
    return Color.HSVToColor(
        floatArrayOf(hue[best] / weight[best], (sat[best] / weight[best]).coerceIn(.35f, .7f), 1f),
    )
}

// Software allocation so the first frame can also be drawn on a plain Canvas for the color pick
// Shrinks big pictures to the smallest size that still covers width x height
fun decodeBanner(file: File, width: Int = 0, height: Int = 0): Drawable? = runCatching {
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        val h = info.size.height
        val scale = maxOf(width / w.toFloat(), height / h.toFloat())
        if (scale > 0f && scale < 1f) {
            decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        }
    }
}.getOrNull()
