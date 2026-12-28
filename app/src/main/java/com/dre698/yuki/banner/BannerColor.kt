package com.dre698.yuki.banner

import android.graphics.Shader
import android.graphics.RenderEffect
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuff
import android.graphics.BlendMode
import android.graphics.Typeface
import android.graphics.Paint
import android.graphics.Canvas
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

// Shared by the hook and the preview, so a text logo has the same size in both
fun textBitmap(text: String, color: Int, face: Typeface?) = Paint(Paint.ANTI_ALIAS_FLAG).let { paint ->
    paint.textSize = 120f
    paint.color = color
    paint.typeface = face ?: Typeface.DEFAULT_BOLD
    val w = paint.measureText(text).toInt().coerceAtLeast(1)
    val h = (paint.fontMetrics.descent - paint.fontMetrics.ascent).toInt()
    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawText(text, 0f, -paint.fontMetrics.ascent, paint)
    }
}

// Drop shadow for views without setShadowLayer (logo, dot), same look as the text shadow
fun shadowEffect(density: Float, blur: Int, color: Int): RenderEffect {
    val radius = blur * density
    val shadow = RenderEffect.createColorFilterEffect(
        PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN),
        RenderEffect.createBlurEffect(radius, radius, RenderEffect.createOffsetEffect(0f, density), Shader.TileMode.DECAL),
    )
    return RenderEffect.createBlendModeEffect(shadow, RenderEffect.createOffsetEffect(0f, 0f), BlendMode.SRC_OVER)
}

fun shadowArgb(alpha: Int, rgb: Int) = (alpha * 255 / 100 shl 24) or (rgb and 0xFFFFFF)
