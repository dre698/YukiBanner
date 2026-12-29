@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import android.os.Looper
import android.os.Handler
import android.graphics.drawable.Drawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.AnimatedImageDrawable
import androidx.compose.foundation.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

@Composable
internal fun MainActivity.bgName() = when {
    isSystemInDarkTheme() && bool("customNight") -> "bg_night"
    bool("slideshow") -> "slide_${slide.coerceIn(0, maxOf(int("slideCount") - 1, 0))}"
    else -> "bg"
}

internal fun MainActivity.load(name: String, custom: Boolean, fallback: String): Bitmap? = runCatching {
    if (custom) {
        File(filesDir, name).let { file ->
            // Only the ratio and colors matter here, so big pictures are sampled down
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            var sample = 1
            while (options.outWidth / (sample * 2) >= resources.displayMetrics.widthPixels) sample *= 2
            options.inJustDecodeBounds = false
            options.inSampleSize = sample
            BitmapFactory.decodeFile(file.path, options) ?: videoInfo(file)?.frame
        }
    } else {
        val res = createPackageContext("com.android.settings", 0).resources
        val other = if (fallback == "tran_logo_os") "tran_myphone_logo" else "tran_myphone_background"
        val id = listOf(fallback, other).map { res.getIdentifier(it, "drawable", "com.android.settings") }.first { it != 0 }
        val d = res.getDrawable(id, null)
        Bitmap.createBitmap(d.intrinsicWidth, d.intrinsicHeight, Bitmap.Config.ARGB_8888).also {
            d.setBounds(0, 0, it.width, it.height)
            d.draw(Canvas(it))
        }
    }
}.getOrNull()

// Same matrix math as the hook, and redraws whenever an animated image asks for it
@Composable
internal fun MainActivity.BannerImage(picture: Drawable) {
    var frame by remember(picture) { mutableIntStateOf(0) }
    DisposableEffect(picture) {
        val handler = Handler(Looper.getMainLooper())
        val callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { frame++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) { handler.postAtTime(what, who, time) }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) { handler.removeCallbacks(what, who) }
        }
        picture.callback = callback
        (picture as? AnimatedImageDrawable)?.start()
        onDispose {
            (picture as? AnimatedImageDrawable)?.stop()
            if (picture.callback === callback) picture.callback = null
        }
    }
    val light = int("light")
    val alpha = int("opacity", 100) * 255 / 100
    val zoom = int("cropZoom", 100) / 100f
    val cropX = int("cropX", 50) / 100f
    val cropY = int("cropY", 50) / 100f
    Box(Modifier.fillMaxSize().clipToBounds().drawBehind {
        frame
        val w = picture.intrinsicWidth
        val h = picture.intrinsicHeight
        if (w <= 0 || h <= 0) return@drawBehind
        val s = maxOf(size.width / w, size.height / h) * zoom
        picture.setBounds(0, 0, w, h)
        picture.alpha = alpha
        if (light == 0) picture.clearColorFilter() else {
            val base = if (light > 0) 255 else 0
            picture.colorFilter = android.graphics.PorterDuffColorFilter(
                android.graphics.Color.argb(kotlin.math.abs(light) * 255 / 100, base, base, base),
                android.graphics.PorterDuff.Mode.SRC_ATOP,
            )
        }
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.translate((size.width - w * s) * cropX, (size.height - h * s) * cropY)
            canvas.scale(s, s)
            picture.draw(canvas)
            canvas.restore()
        }
    })
}

internal fun MainActivity.color(key: String): Color? = str(key).takeIf { it.isNotBlank() }?.let {
    runCatching { Color(android.graphics.Color.parseColor("#" + it.removePrefix("#"))) }.getOrNull()
}

internal fun MainActivity.fontStyleOf(bold: Boolean, italic: Boolean) =
    (if (bold) android.graphics.Typeface.BOLD else 0) or (if (italic) android.graphics.Typeface.ITALIC else 0)

// A picked font gets bold and italic from the typeface itself, the default one from the Text parameters
internal fun MainActivity.familyOf(base: android.graphics.Typeface?, prefix: String, boldByDefault: Boolean = false): FontFamily {
    if (base == null) return FontFamily.Default
    val style = fontStyleOf(bool("${prefix}Bold", boldByDefault), bool("${prefix}Italic"))
    return FontFamily(android.graphics.Typeface.create(base, style))
}

// Drawn in the card's own coordinates (316dp wide), then scaled
@Composable
internal fun MainActivity.Preview() {
    val name = bgName()
    val customBg = name != "bg" || bool("customBg")
    val mode = int("logoMode")
    val bg = remember(name, customBg, images) { load(name, customBg, "tran_bg_os_version") }
    val logo = remember(mode, images) { load("logo", mode == 2, "tran_logo_os") }
    val height = when (int("heightMode")) {
        0 -> bg?.let { (if (variant == 15) 316f else 328f) * it.height / it.width } ?: 178f
        2 -> int("height", 178).toFloat()
        else -> if (variant == 15) 129f else 216f
    }
    val old = variant == 15
    val cardWidth = if (old) 316 else 328
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
        // cap the height so the controls stay visible
        val scale = minOf(maxWidth / cardWidth.dp, 220f / height)
        val density = LocalDensity.current.density
        // Same text metrics as the TextViews in Settings: no extra line height or letter spacing
        CompositionLocalProvider(
            LocalDensity provides Density(density * scale, 1f),
            LocalTextStyle provides TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = true)),
        ) {
            Box(
                Modifier.size(cardWidth.dp, height.dp).smoothCorners(int("radius", -1).let { if (it >= 0) it.dp else if (old) 14.dp else 16.dp })
                    .background(Color(0xFF17C964)),
            ) {
                val light = int("light")
                val picture = remember(name, customBg, images) {
                    if (customBg) decodeBanner(File(filesDir, name), resources.displayMetrics.widthPixels * 2) else bg?.let { BitmapDrawable(resources, it) }
                }
                picture?.let {
                    val blur = int("blur")
                    Box(if (blur > 0) Modifier.fillMaxSize().blur((blur / density).dp) else Modifier.fillMaxSize()) {
                        BannerImage(it)
                    }
                }
                val video = remember(name, customBg, images) {
                    if (customBg && picture == null) videoInfo(File(filesDir, name)) else null
                }
                video?.let { info ->
                    key(info) {
                        AndroidView(
                            factory = { BannerVideo(it, info) },
                            modifier = Modifier.fillMaxSize(),
                            update = {
                                it.style(
                                    int("cropZoom", 100) / 100f, int("cropX", 50) / 100f, int("cropY", 50) / 100f,
                                    int("opacity", 100), int("light"),
                                    if (bool("sound")) int("volume", 100) else 0,
                                )
                            },
                        )
                    }
                }
                val srcWidth = picture?.intrinsicWidth ?: video?.width ?: 0
                val srcHeight = picture?.intrinsicHeight ?: video?.height ?: 0
                if (srcWidth > 0 && srcHeight > 0) Box(Modifier.fillMaxSize().cropGesture(srcWidth, srcHeight))
                val scrim = Scrim(int("scrim"), int("scrimRight"), int("scrimTop"), int("scrimBottom"), int("vignette"))
                Box(Modifier.fillMaxSize().drawBehind {
                    drawIntoCanvas {
                        scrim.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                        scrim.draw(it.nativeCanvas)
                    }
                })
                val px = LocalDensity.current.density
                fun shadowed(key: String) = bool("${key}Shadow", bool("shadow"))
                fun blur(key: String) = int("${key}ShadowBlur", 4)
                fun shade(key: String) = (color("${key}ShadowColor") ?: Color.Black)
                    .copy(alpha = int("${key}ShadowAlpha", 69) / 100f)
                fun shadow(key: String) = if (shadowed(key)) TextStyle(shadow = Shadow(shade(key), Offset(0f, px), blur(key) * px))
                else TextStyle()
                val logoShadow = if (shadowed("logo")) {
                    val effect = shadowEffect(px, blur("logo"), shade("logo").toArgb())
                    Modifier.graphicsLayer { renderEffect = effect.asComposeRenderEffect() }
                } else Modifier
                val auto = remember(bg) { bg?.let { Color(bannerColor(it)) } }
                val customFont = bool("customFont")
                val customLogoFont = bool("customLogoFont")
                val face = remember(customFont, images) { if (customFont) typeface(File(filesDir, "font")) else null }
                val logoFace = remember(customLogoFont, face, images) {
                    if (customLogoFont) typeface(File(filesDir, "logoFont")) ?: face else face
                }
                val logoScale = int("logoScale", 100) / 100f
                val tint = if (str("logoColor") == "auto") auto else color("logoColor")
                // A text logo is the same bitmap the hook puts in the logo view
                val art = if (mode == 1) textBitmap(
                    str("logoText"), (tint ?: Color.White).toArgb(),
                    logoFace,
                ) else logo
                if (mode != 3) art?.let {
                    // XOS 15 fits it in 128x48, newer cards in 240x48, and their own logo keeps its real size
                    val real = resources.displayMetrics.density
                    val fit = if (!old && mode == 0) 1f / real
                    else minOf((if (old) 128f else 240f) / it.width, 48f / it.height)
                    val w = it.width * fit
                    val h = it.height * fit
                    val top = when {
                        old -> 18f
                        variant == 16 -> 65f
                        mode == 0 -> height - 105f - h
                        else -> height - 153f + (48f - h) / 2f
                    }
                    Image(
                        it.asImageBitmap(), null,
                        Modifier.fillMaxSize().anchored("logo", if (old) 10 else null, top.toInt(), logoScale)
                            .size(w.dp, h.dp).draggable("logo", logoScale)
                            .then(logoShadow),
                        colorFilter = if (mode == 0 && tint != null) ColorFilter.tint(tint) else null,
                    )
                }
                val textAuto = remember(bg) { bg?.let { Color(bannerColor(it)) } }
                fun chosen(key: String) = if (str(key) == "auto") textAuto else color(key)
                if (!bool("hideVersion")) {
                    Text(str("version").ifEmpty { if (old) "15.1.2" else "$variant.0.0" },
                        Modifier.fillMaxSize().anchored("version", if (old) 20 else null, if (old) 79 else height.toInt() - 94, 1f).draggable("version", 1f)
                            .alpha(int("versionAlpha", 100) / 100f),
                        fontWeight = if (bool("versionBold")) FontWeight.Bold else null,
                        fontStyle = if (bool("versionItalic")) FontStyle.Italic else null,
                        style = LocalTextStyle.current.merge(shadow("version")),
                        color = chosen("textColor") ?: Color.White,
                        fontSize = (12 * int("versionScale", 100) / 100f).sp, fontFamily = familyOf(face, "version"))
                }
                // Both share one spot on the card, so the hint wins unless it is hidden
                val spot = if (!bool("hideTips")) "tips" else "base"
                if (old && (!bool("hideTips") || !bool("hideBase"))) {
                    val line = if (spot == "tips") "● " + str("tipsText").ifEmpty { "New version found" }
                    else str("baseText").ifEmpty { "Based on Android" }
                    key(spot) {
                        Text(line, Modifier.fillMaxSize().anchored(spot, 22, 95, 1f).draggable(spot, 1f).alpha(int("${spot}Alpha", 100) / 100f),
                            fontWeight = if (bool("${spot}Bold")) FontWeight.Bold else null,
                            fontStyle = if (bool("${spot}Italic")) FontStyle.Italic else null,
                            color = chosen("${spot}Color") ?: Color.White.copy(alpha = .7f),
                            fontSize = (12 * int("${spot}Scale", 100) / 100f).sp,
                            fontFamily = familyOf(face, spot), style = LocalTextStyle.current.merge(shadow(spot)), maxLines = 1)
                    }
                }
                if (!bool("hideButton")) {
                    val custom = if (str("buttonColor") == "auto") remember(bg) { bg?.let { Color(bannerColor(it)) } }
                    else color("buttonColor")
                    val fill = custom ?: Color.White.copy(alpha = .35f)
                    Text(
                        str("buttonText").ifEmpty { "Update" },
                        Modifier.fillMaxSize()
                            .anchored("button", if (old) 214 else null, height.toInt() - if (old) 50 else 62, int("buttonScale", 100) / 100f)
                            .alpha(int("buttonAlpha", 100) / 100f)
                            .background(fill, CircleShape)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        color = if (custom != null && custom.luminance() > .5f) Color.Black else Color.White,
                        fontSize = 12.sp, fontWeight = if (bool("buttonBold", true)) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (bool("buttonItalic")) FontStyle.Italic else null, fontFamily = FontFamily.Default,
                        style = LocalTextStyle.current.merge(shadow("button")),
                    )
                }
                repeat(MAX_STICKERS) { StickerPreview(it) }
                if (str("extraText").isNotEmpty()) {
                    Text(
                        str("extraText"),
                        Modifier.fillMaxSize().anchored("extra", 16, 16, int("extraScale", 100) / 100f)
                            .alpha(int("extraAlpha", 100) / 100f),
                        color = color("extraColor") ?: Color.White,
                        fontSize = 14.sp, fontWeight = if (bool("extraBold", true)) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (bool("extraItalic")) FontStyle.Italic else null,
                        fontFamily = familyOf(face, "extra", true),
                        style = LocalTextStyle.current.merge(shadow("extra")),
                    )
                }
            }
        }
    }
}
