@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.io.File

const val MAX_STICKERS = 5

// Default spot, shared by the hook and the preview: a row along the top
fun stickerLeft(index: Int) = 16 + index * 52

fun decodeSticker(file: File) = decodeBanner(file, 512, 512)

// Size in dp: the longer side is 64, the ratio is kept
fun stickerSize(d: Drawable): Pair<Float, Float> {
    val k = 64f / maxOf(d.intrinsicWidth, d.intrinsicHeight, 1)
    return d.intrinsicWidth * k to d.intrinsicHeight * k
}

@Composable
internal fun MainActivity.StickerPreview(index: Int) {
    val key = "sticker$index"
    if (!bool(key)) return
    val drawable = remember(images) { decodeSticker(File(filesDir, "sticker_$index")) } ?: return
    var frame by remember { mutableIntStateOf(0) }
    DisposableEffect(drawable) {
        val handler = Handler(Looper.getMainLooper())
        drawable.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { frame++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) { handler.postAtTime(what, time) }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) { handler.removeCallbacks(what) }
        }
        (drawable as? AnimatedImageDrawable)?.start()
        onDispose {
            (drawable as? AnimatedImageDrawable)?.stop()
            drawable.callback = null
        }
    }
    val (w, h) = stickerSize(drawable)
    val scale = int("${key}Scale", 100) / 100f
    val rotation = int("${key}Rotation").toFloat()
    val px = LocalDensity.current.density
    val shadow = if (bool("${key}Shadow", bool("shadow"))) {
        val shade = (color("${key}ShadowColor") ?: androidx.compose.ui.graphics.Color.Black)
            .copy(alpha = int("${key}ShadowAlpha", 69) / 100f)
        val effect = shadowEffect(px, int("${key}ShadowBlur", 4), shade.toArgb())
        Modifier.graphicsLayer { renderEffect = effect.asComposeRenderEffect() }
    } else Modifier
    val outline = if (expanded[key] == true) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary) else Modifier
    Box(
        Modifier.fillMaxSize().anchored(key, stickerLeft(index), 16, scale).size(w.dp, h.dp).draggable(key, scale)
            .graphicsLayer { rotationZ = rotation }
            .then(outline)
            .alpha(int("${key}Alpha", 100) / 100f).then(shadow)
            .drawBehind {
                frame
                drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                drawIntoCanvas { drawable.draw(it.nativeCanvas) }
            },
    )
}

@Composable
internal fun MainActivity.StickerList() {
    repeat(MAX_STICKERS) { i ->
        val key = "sticker$i"
        if (bool(key)) {
            val open = expanded[key] == true
            Item(onClick = { expanded[key] = !open }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    StickerThumb(i)
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text("Sticker ${i + 1}", fontWeight = FontWeight.SemiBold)
                        Text("Image, look, and position", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, if (open) "Collapse" else "Expand")
                }
            }
            Reveal(open) {
                Picker("sticker_$i", "Change image", "PNG, GIF, or WebP", "image/*", { decodeSticker(it) != null }) {}
                Item {
                    Range("${key}Alpha", "Opacity (%)", 100, 0f..100f)
                    Range("${key}Rotation", "Rotation (°)", 0, -180f..180f)
                }
                ShadowSwitch(key)
                Position(key)
                Item(onClick = { removeSticker(i) }) {
                    Header(Icons.Rounded.Delete, "Remove sticker", "Also resets its settings")
                }
            }
        }
    }
    val free = (0 until MAX_STICKERS).firstOrNull { !bool("sticker$it") } ?: return
    key(free) {
        Picker("sticker_$free", "Add sticker", "PNG, GIF, or WebP, up to $MAX_STICKERS", "image/*", { decodeSticker(it) != null }) {
            put("sticker$free", true)
        }
    }
}

// The slot's own picture, so it is clear which sticker is which
@Composable
private fun MainActivity.StickerThumb(index: Int) {
    val drawable = remember(images) { decodeSticker(File(filesDir, "sticker_$index")) }
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(4.dp)
            .drawBehind {
                val d = drawable ?: return@drawBehind
                val k = minOf(size.width / d.intrinsicWidth, size.height / d.intrinsicHeight)
                val w = (d.intrinsicWidth * k).toInt()
                val h = (d.intrinsicHeight * k).toInt()
                val x = (size.width.toInt() - w) / 2
                val y = (size.height.toInt() - h) / 2
                d.setBounds(x, y, x + w, y + h)
                drawIntoCanvas { d.draw(it.nativeCanvas) }
            },
    )
}

private fun MainActivity.removeSticker(index: Int) {
    val edit = prefs.edit()
    prefs.all.keys.filter { it.startsWith("sticker$index") }.forEach { edit.remove(it) }
    edit.apply()
    expanded.remove("sticker$index")
    File(filesDir, "sticker_$index").delete()
    // undo steps may still point at the removed sticker
    history.clear()
    future.clear()
    rev++
    images++
}
