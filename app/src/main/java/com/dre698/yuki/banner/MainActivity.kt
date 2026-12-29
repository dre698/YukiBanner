@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.unit.Dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import java.io.File

class MainActivity : ComponentActivity() {
    internal val prefs by lazy { getSharedPreferences("cfg", 0) }

    internal var rev by mutableIntStateOf(0)

    internal var images by mutableIntStateOf(0)

    // The slide shown in the preview
    internal var slide by mutableIntStateOf(0)

    // One entry per finished drag or pinch, holding the values from before it
    internal val history = mutableStateListOf<Map<String, Int>>()

    // Moves taken back by undo, dropped as soon as a new move is made
    internal val future = mutableStateListOf<Map<String, Int>>()

    internal val expanded = mutableStateMapOf<String, Boolean>()

    internal var cropRecorded = false

    internal fun record(vararg values: Pair<String, Int>) {
        future.clear()
        values.forEach { (key, default) -> if (!prefs.contains(key)) prefs.edit().putInt(key, default).apply() }
        history.add(values.associate { (key, default) -> key to prefs.getInt(key, default) })
        if (history.size > 30) history.removeAt(0)
    }

    internal fun undo() = step(history, future)

    internal fun redo() = step(future, history)

    private fun step(from: MutableList<Map<String, Int>>, to: MutableList<Map<String, Int>>) {
        if (from.isEmpty()) return
        val values = from.removeAt(from.lastIndex)
        to.add(values.keys.associateWith { prefs.getInt(it, values.getValue(it)) })
        values.forEach { (key, value) -> put(key, value) }
    }

    internal fun int(k: String, d: Int = 0): Int { rev; return prefs.getInt(k, d) }

    internal fun bool(k: String, d: Boolean = false): Boolean { rev; return prefs.getBoolean(k, d) }

    internal fun str(k: String): String { rev; return prefs.getString(k, "").orEmpty() }

    internal fun put(k: String, v: Any) {
        prefs.edit().apply {
            when (v) {
                is Int -> putInt(k, v)
                is Boolean -> putBoolean(k, v)
                else -> putString(k, v.toString())
            }
        }.apply()
        rev++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val name = bgName()
            val custom = name != "bg" || bool("customBg")
            val seed = remember(name, custom, images) {
                load(name, custom, "tran_bg_os_version")?.let(::bannerColor) ?: android.graphics.Color.WHITE
            }
            val scheme = rememberDynamicColorScheme(
                seedColor = Color(seed),
                isDark = isSystemInDarkTheme(),
                style = if (seed == android.graphics.Color.WHITE) PaletteStyle.Monochrome
                else PaletteStyle.entries.firstOrNull { it.name == str("style") } ?: PaletteStyle.TonalSpot,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
            MaterialExpressiveTheme(colorScheme = scheme, typography = roundedTypography()) { Screen() }
        }
    }

    internal fun Modifier.draggable(prefix: String, scale: Float) = pointerInput(prefix, scale) {
        var x = 0f
        var y = 0f
        detectDragGestures(onDragStart = {
            record("${prefix}X" to 0, "${prefix}Y" to 0)
            x = prefs.getInt("${prefix}X", 0).toFloat()
            y = prefs.getInt("${prefix}Y", 0).toFloat()
        }) { change, drag ->
            change.consume()
            x = (x + drag.x * scale / density).coerceIn(-250f, 250f)
            y = (y + drag.y * scale / density).coerceIn(-250f, 250f)
            put("${prefix}X", x.toInt())
            put("${prefix}Y", y.toInt())
        }
    }

    internal fun Modifier.anchored(key: String, left: Int?, top: Int, scale: Float): Modifier {
        val ax = int("${key}AnchorX")
        val ay = int("${key}AnchorY")
        val offsetX = int("${key}X")
        val offsetY = int("${key}Y")
        return layout { measurable, constraints ->
            val item = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            layout(width, height) {
                val center = (width - item.width * scale) / 2f
                val base = left?.dp?.toPx() ?: center
                val x = when (ax) {
                    1 -> center
                    2 -> width - item.width * scale - minOf(base, 20.dp.toPx())
                    else -> base
                } + offsetX.dp.toPx()
                val y = when (ay) {
                    1 -> (height - item.height * scale) / 2f
                    2 -> height - item.height * scale - 16.dp.toPx()
                    else -> top.dp.toPx()
                } + offsetY.dp.toPx()
                item.placeWithLayer(x.toInt(), y.toInt()) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }

    // 15 = XOS 15 card, 17 = renamed ids, 16 = anything newer than 15 otherwise
    internal val variant by lazy {
        runCatching {
            val res = createPackageContext("com.android.settings", 0).resources
            fun has(name: String, type: String) = res.getIdentifier(name, type, "com.android.settings") != 0
            when {
                has("tran_bg_os_version", "drawable") -> 15
                has("tran_myphone_version_bg", "id") -> 17
                has("tran_myphone_background", "drawable") -> 16
                else -> 15
            }
        }.getOrDefault(15)
    }

    // Everything is flattened first and the corners are cut once, so nothing under the scrim bleeds through the edge
    internal fun Modifier.smoothCorners(radius: Dp) = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius.toPx())))
            }
            drawPath(outside, Color.Black, blendMode = BlendMode.Clear)
        }

    internal fun Modifier.cropGesture(width: Int, height: Int): Modifier {
        // a new touch starts a new undo step
        return pointerInput(width, height) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                cropRecorded = false
            }
        }.pointerInput(width, height) {
            var zoom = prefs.getInt("cropZoom", 100).toFloat()
            var x = prefs.getInt("cropX", 50).toFloat()
            var y = prefs.getInt("cropY", 50).toFloat()
            // the sliders may have changed a value since the last gesture
            fun sync(value: Float, key: String, default: Int) =
                prefs.getInt(key, default).let { if (kotlin.math.abs(value - it) >= 1f) it.toFloat() else value }
            detectTransformGestures { _, pan, change, _ ->
                if (!cropRecorded) {
                    record("cropZoom" to 100, "cropX" to 50, "cropY" to 50)
                    cropRecorded = true
                }
                zoom = (sync(zoom, "cropZoom", 100) * change).coerceIn(100f, 300f)
                x = sync(x, "cropX", 50)
                y = sync(y, "cropY", 50)
                val scale = maxOf(size.width / width.toFloat(), size.height / height.toFloat()) * zoom / 100f
                val overX = size.width - width * scale
                val overY = size.height - height * scale
                if (overX < -1f) x = (x + pan.x / overX * 100f).coerceIn(0f, 100f)
                if (overY < -1f) y = (y + pan.y / overY * 100f).coerceIn(0f, 100f)
                put("cropZoom", (zoom + .5f).toInt())
                put("cropX", (x + .5f).toInt())
                put("cropY", (y + .5f).toInt())
            }

        }
    }

    internal fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    internal fun typeface(file: File) = runCatching { android.graphics.Typeface.Builder(file).build() }.getOrNull()

    internal fun restartSettings() {
        val ok = runCatching {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.android.settings")).waitFor() == 0
        }.getOrDefault(false)
        Toast.makeText(this, if (ok) "Settings restarted" else "Failed, check root access", Toast.LENGTH_SHORT).show()
    }
}
