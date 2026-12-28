package com.dre698.yuki.banner

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable

// Edge gradients and vignette drawn over the banner, shared by Settings and the preview. Strengths are 0..100
class Scrim(
    private val left: Int,
    private val right: Int,
    private val top: Int,
    private val bottom: Int,
    private val vignette: Int,
) : Drawable() {
    val visible = left > 0 || right > 0 || top > 0 || bottom > 0 || vignette > 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    private fun black(strength: Int) = Color.argb(strength * 255 / 100, 0, 0, 0)

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return
        fun edge(strength: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
            if (strength <= 0) return
            paint.shader = LinearGradient(x0, y0, x1, y1, black(strength), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
        }
        edge(left, 0f, 0f, w, 0f)
        edge(right, w, 0f, 0f, 0f)
        edge(top, 0f, 0f, 0f, h)
        edge(bottom, 0f, h, 0f, 0f)
        if (vignette > 0) {
            // a unit circle stretched into an ellipse that reaches the corners
            paint.shader = RadialGradient(0f, 0f, 1f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, black(vignette)),
                floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(w * .707f, h * .707f)
                    postTranslate(w / 2f, h / 2f)
                })
            }
            canvas.drawRect(0f, 0f, w, h, paint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
