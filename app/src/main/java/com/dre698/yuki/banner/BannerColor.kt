package com.dre698.yuki.banner

import android.graphics.Bitmap
import android.graphics.Color

// Warna dominan yang paling berwarna, dibuat terang supaya logo tetap terbaca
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
