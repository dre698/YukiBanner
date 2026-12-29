package com.dre698.yuki.banner

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.os.SystemClock
import android.widget.FrameLayout
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.ImageView
import android.widget.TextView
import de.robv.android.xposed.*
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.File
import java.util.concurrent.Executors

class Hook : IXposedHookLoadPackage {
    override fun handleLoadPackage(lp: XC_LoadPackage.LoadPackageParam) {
        if (lp.packageName != "com.android.settings") return
        XposedHelpers.findAndHookMethod(
            LayoutInflater::class.java, "inflate",
            Int::class.javaPrimitiveType, ViewGroup::class.java, Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(p: MethodHookParam) {
                    val view = p.result as? View ?: return
                    val name = runCatching { view.resources.getResourceEntryName(p.args[0] as Int) }.getOrNull()
                    if (name != "tran_os_version_layout" && name?.startsWith("tran_os_version_layout_") != true) return
                    runCatching { apply(view) }.onFailure { XposedBridge.log(it) }
                }
            })
    }

    // XOS 16 and 17 renamed some views of the XOS 15 card
    private val aliases = mapOf(
        "os_version_bg" to "tran_myphone_version_bg",
        "os_version_logo" to "tran_myphone_version_logo",
        "os_version_card" to "tran_myphone_version_card",
        "os_number" to "tran_myphone_number",
        "tv_new_version_tips" to "update_os_number",
    )

    private fun <T : View> View.byName(name: String): T? = listOfNotNull(name, aliases[name]).firstNotNullOfOrNull {
        val id = resources.getIdentifier(it, "id", "com.android.settings")
        if (id == 0) null else findViewById<T>(id)
    }

    private val uri = "content://com.dre698.yuki.banner.config"

    // Copy kept in Settings data, used when the app provider is unreachable
    private fun store(c: Context) = c.createDeviceProtectedStorageContext()

    private fun config(c: Context): Bundle? {
        val cache = store(c).getSharedPreferences("yukibanner", 0)
        val live = runCatching { c.contentResolver.call(Uri.parse(uri), "get", null, null) }
            .onFailure { XposedBridge.log("YukiBanner: provider failed: $it") }
            .getOrNull()
        if (live != null) {
            val edit = cache.edit().clear()
            live.keySet().forEach { k ->
                // The type is unknown here, and every typed getter needs to know it
                @Suppress("DEPRECATION")
                val v = live.get(k)
                when (v) {
                    is Int -> edit.putInt(k, v)
                    is Boolean -> edit.putBoolean(k, v)
                    is String -> edit.putString(k, v)
                }
            }
            edit.apply()
            return live
        }
        XposedBridge.log("YukiBanner: using cache (${cache.all.size} items)")
        if (cache.all.isEmpty()) return null
        return Bundle().apply {
            cache.all.forEach { (k, v) ->
                when (v) {
                    is Int -> putInt(k, v)
                    is Boolean -> putBoolean(k, v)
                    is String -> putString(k, v)
                }
            }
        }
    }

    // Copies only when the file in the app has changed since the last copy
    private fun fetch(c: Context, name: String, cfg: Bundle): File {
        val file = File(store(c).filesDir, "yukibanner_$name")
        val stamps = store(c).getSharedPreferences("yukibanner_stamps", 0)
        val stamp = cfg.getString("stamp_$name")
        if (stamp != null && file.exists() && stamps.getString(name, null) == stamp) return file
        runCatching {
            c.contentResolver.openInputStream(Uri.parse("$uri/$name"))?.use { input ->
                val tmp = File(file.path + ".tmp")
                tmp.outputStream().use { input.copyTo(it) }
                if (tmp.renameTo(file)) stamps.edit().putString(name, stamp).apply()
            }
        }.onFailure { XposedBridge.log("YukiBanner: $name from cache: $it") }
        return file
    }

    private fun bitmap(c: Context, name: String, cfg: Bundle): Bitmap? = BitmapFactory.decodeFile(fetch(c, name, cfg).path)

    // Decodes the next slide away from the UI thread
    private val decoder by lazy { Executors.newSingleThreadExecutor() }

    private fun following(cfg: Bundle, index: Int, count: Int) = when {
        count < 2 -> 0
        // any slide but the one on screen
        cfg.getBoolean("slideShuffle") -> (index + 1 + (0 until count - 1).random()) % count
        else -> (index + 1) % count
    }

    // One step per opening: Settings inflates the card twice in a row
    private fun nextSlide(c: Context, cfg: Bundle, count: Int): String {
        val state = store(c).getSharedPreferences("yukibanner_stamps", 0)
        var index = state.getInt("slide", -1)
        val now = SystemClock.elapsedRealtime()
        if (index < 0 || Math.abs(now - state.getLong("slide_at", 0)) > 2000) {
            index = following(cfg, index, count)
            state.edit().putInt("slide", index).putLong("slide_at", now).apply()
        }
        return "slide_${index % count}"
    }

    private fun roundCard(card: View, radius: Float) {
        runCatching { XposedHelpers.callMethod(card, "setRadius", radius) }
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
        card.clipToOutline = true
    }

    private fun addExtra(card: View, cfg: Bundle, color: Int?, face: Typeface?): TextView? {
        val value = cfg.getString("extraText").orEmpty()
        val parent = card as? ViewGroup ?: return null
        if (value.isEmpty()) return null
        val margin = (16 * card.resources.displayMetrics.density).toInt()
        val view = TextView(card.context).apply {
            text = value
            textSize = 14f
            setTextColor(color ?: Color.WHITE)
            typeface = face ?: Typeface.DEFAULT_BOLD
        }
        return runCatching {
            parent.addView(view, FrameLayout.LayoutParams(-2, -2).apply { setMargins(margin, margin, margin, margin) })
            view
        }.getOrNull()
    }

    private fun apply(root: View) {
        val c = root.context
        XposedBridge.log("YukiBanner: banner found")
        val cfg = config(c) ?: return
        val bg = root.byName<ImageView>("os_version_bg")
        val logo = root.byName<ImageView>("os_version_logo")
        val card = root.byName<View>("os_version_card")
        if (bg == null || card == null) {
            XposedBridge.log("YukiBanner: card views not found")
            return
        }

        val night = c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val bgName = when {
            night && cfg.getBoolean("customNight") -> "bg_night"
            cfg.getBoolean("slideshow") && cfg.getInt("slideCount", 0) > 0 -> nextSlide(c, cfg, cfg.getInt("slideCount", 0))
            cfg.getBoolean("customBg") -> "bg"
            else -> null
        }
        val file = bgName?.let { fetch(c, it, cfg) }
        val metrics = c.resources.displayMetrics
        val zoom = cfg.getInt("cropZoom", 100) / 100f
        val picture = file?.let {
            decodeBanner(it, (metrics.widthPixels * zoom).toInt(), (320 * metrics.density * zoom).toInt())
        }
        picture?.let {
            bg.setImageDrawable(it)
            (it as? AnimatedImageDrawable)?.start()
        }
        // Anything that is not an image is tried as a video
        val video = if (picture == null) file?.let { videoInfo(it) } else null
        // "scrim" is the left one, kept under its old name so saved settings still work
        val scrim = Scrim(
            cfg.getInt("scrim", 0), cfg.getInt("scrimRight", 0), cfg.getInt("scrimTop", 0),
            cfg.getInt("scrimBottom", 0), cfg.getInt("vignette", 0),
        )
        if (scrim.visible) bg.foreground = scrim
        bg.scaleType = ImageView.ScaleType.MATRIX
        bg.imageAlpha = cfg.getInt("opacity", 100) * 255 / 100
        val light = cfg.getInt("light", 0)
        if (light != 0) {
            val base = if (light > 0) 255 else 0
            bg.setColorFilter(Color.argb(Math.abs(light) * 255 / 100, base, base, base), PorterDuff.Mode.SRC_ATOP)
        }

        if (video != null) {
            val parent = bg.parent as ViewGroup
            val at = parent.indexOfChild(bg) + 1
            val player = BannerVideo(c, video)
            parent.addView(player, at, ViewGroup.LayoutParams(-1, -1))
            // the scrim has to sit above the video, not under it
            val shade = bg.foreground
            bg.foreground = null
            if (scrim.visible) parent.addView(View(c).apply { background = shade }, at + 1, ViewGroup.LayoutParams(-1, -1))
            player.style(
                zoom, cfg.getInt("cropX", 50) / 100f, cfg.getInt("cropY", 50) / 100f,
                cfg.getInt("opacity", 100), light, if (cfg.getBoolean("sound")) cfg.getInt("volume", 100) else 0,
            )
            bg.imageAlpha = 0
        }

        val blur = cfg.getInt("blur", 0)
        if (blur > 0) bg.setRenderEffect(RenderEffect.createBlurEffect(blur.toFloat(), blur.toFloat(), Shader.TileMode.CLAMP))
        val radius = cfg.getInt("radius", -1)
        if (radius >= 0) roundCard(card, radius * c.resources.displayMetrics.density)

        // Flattens image, video and scrim before the card rounds them, or the picture shows as a line on the corners
        if (scrim.visible) card.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        // Picked only when a color follows the banner, then remembered until the file or filters change
        val auto by lazy<Int?> {
            val stamps = store(c).getSharedPreferences("yukibanner_stamps", 0)
            val sig = cfg.getString("stamp_$bgName")?.let { "$bgName:$it:$light:${cfg.getInt("opacity", 100)}" }
            if (sig != null && stamps.getString("color_sig", null) == sig) return@lazy stamps.getInt("color", Color.WHITE)
            val picked = video?.frame?.let { bannerColor(it) } ?: bg.drawable?.let { d ->
                val old = d.copyBounds()
                val small = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                d.setBounds(0, 0, 96, 96)
                d.draw(Canvas(small))
                d.bounds = old
                bannerColor(small)
            }
            if (sig != null && picked != null) stamps.edit().putString("color_sig", sig).putInt("color", picked).apply()
            picked
        }
        fun resolve(value: String?) = if (value == "auto") auto else parse(value)
        val logoColor = resolve(cfg.getString("logoColor"))
        val face = if (cfg.getBoolean("customFont")) {
            runCatching { Typeface.Builder(fetch(c, "font", cfg)).build() }.getOrNull()
        } else null

        val logoFace = if (cfg.getBoolean("customLogoFont")) {
            runCatching { Typeface.Builder(fetch(c, "logoFont", cfg)).build() }.getOrNull() ?: face
        } else face

        when (cfg.getInt("logoMode", 0)) {
            0 -> logoColor?.let { logo?.setColorFilter(it, PorterDuff.Mode.SRC_IN) }
            1 -> logo?.apply {
                setImageBitmap(textBitmap(cfg.getString("logoText") ?: "", logoColor ?: Color.WHITE, logoFace))
                scaleType = ImageView.ScaleType.FIT_START
            }
            2 -> logo?.apply {
                bitmap(c, "logo", cfg)?.let { setImageBitmap(it) }
                scaleType = ImageView.ScaleType.FIT_START
            }
            3 -> logo?.visibility = View.GONE
        }

        // XOS 16/17 size the logo view by its content, so a big picture would blow up the card
        if (cfg.getInt("logoMode", 0) in 1..2) logo?.let {
            if (it.layoutParams.width == ViewGroup.LayoutParams.WRAP_CONTENT) {
                val dp = c.resources.displayMetrics.density
                it.layoutParams = it.layoutParams.apply { height = (48 * dp).toInt() }
                it.adjustViewBounds = true
                it.maxWidth = (240 * dp).toInt()
                it.scaleType = ImageView.ScaleType.FIT_CENTER
            }
        }
        // Newer Settings may assign its own background after inflate
        var ownBg = if (picture != null) bg.drawable else null

        val slideCount = cfg.getInt("slideCount", 0)
        val interval = cfg.getInt("slideInterval", 0) * 1000L
        val rotating = bgName?.startsWith("slide_") == true && picture != null && slideCount > 1 && interval > 0

        val version = cfg.getString("version").orEmpty()
        val textColor = resolve(cfg.getString("textColor"))
        val heightMode = cfg.getInt("heightMode", 0)
        val density = c.resources.displayMetrics.density

        val logoMode = cfg.getInt("logoMode", 0)
        // XOS for GT sets its own logo after inflate, so ours has to be put back
        val ownLogo = if (logoMode == 1 || logoMode == 2) logo?.drawable else null

        logo?.apply {
            pivotX = 0f
            pivotY = 0f
            scaleX = cfg.getInt("logoScale", 100) / 100f
            scaleY = scaleX
        }

        // Looked up once, because the listener below runs on every frame while a video plays
        val number = root.byName<TextView>("os_number")
        val base = root.byName<TextView>("os_base")
        val tips = root.byName<TextView>("tv_new_version_tips")
        val dot = root.byName<View>("iv_update_dot")
        val baseColor = resolve(cfg.getString("baseColor"))
        val tipsColor = resolve(cfg.getString("tipsColor"))
        val texts = listOf(number to textColor, base to baseColor, tips to tipsColor)
        if (tipsColor != null) {
            if (dot is ImageView) dot.setColorFilter(tipsColor) else dot?.backgroundTintList = ColorStateList.valueOf(tipsColor)
        }
        // Left alone unless changed, so the stock layout stays as it is
        val lines = listOf("base" to base, "tips" to tips).filter { (key, _) ->
            listOf("X", "Y", "AnchorX", "AnchorY").any { cfg.getInt("$key$it", 0) != 0 } || cfg.getInt("${key}Scale", 100) != 100
        }
        val custom = listOf(base to cfg.getString("baseText").orEmpty(), tips to cfg.getString("tipsText").orEmpty())
        val hidden = listOfNotNull(
            number.takeIf { cfg.getBoolean("hideVersion") },
            base.takeIf { cfg.getBoolean("hideBase") },
            tips.takeIf { cfg.getBoolean("hideTips") },
            dot.takeIf { cfg.getBoolean("hideTips") },
        )
        // INVISIBLE, not GONE: XOS 17 hangs the logo and version above this button
        val button = root.byName<View>("bt_new_version_button").takeIf { cfg.getBoolean("hideButton") }
        val versionScale = cfg.getInt("versionScale", 100) / 100f
        val cropX = cfg.getInt("cropX", 50) / 100f
        val cropY = cfg.getInt("cropY", 50) / 100f
        val matrix = Matrix()

        val action = root.byName<View>("bt_new_version_button")
        val actionText = cfg.getString("buttonText").orEmpty()
        val actionColor = resolve(cfg.getString("buttonColor"))
        val actionScale = cfg.getInt("buttonScale", 100) / 100f
        if (actionColor != null) action?.backgroundTintList = ColorStateList.valueOf(actionColor)
        // Only touched when chosen, so the stock button font stays otherwise
        if (cfg.containsKey("buttonBold") || cfg.containsKey("buttonItalic")) (action as? TextView)?.let {
            it.typeface = Typeface.create(Typeface.DEFAULT, fontStyle(cfg, "button", true))
        }
        val actionAlpha = cfg.getInt("buttonAlpha", 100) / 100f
        val moveAction = listOf("X", "Y", "AnchorX", "AnchorY").any { cfg.getInt("button$it", 0) != 0 } || actionScale != 1f
        val extra = addExtra(card, cfg, resolve(cfg.getString("extraColor")), face)
        extra?.typeface = Typeface.create(face ?: Typeface.DEFAULT, fontStyle(cfg, "extra", true))
        extra?.alpha = cfg.getInt("extraAlpha", 100) / 100f
        // Falls back to the old single "shadow" switch until the element has its own
        fun shadowed(key: String) = cfg.getBoolean("${key}Shadow", cfg.getBoolean("shadow"))
        fun blur(key: String) = cfg.getInt("${key}ShadowBlur", 4)
        fun shade(key: String) =
            shadowArgb(cfg.getInt("${key}ShadowAlpha", 69), parse(cfg.getString("${key}ShadowColor")) ?: Color.BLACK)
        fun TextView.textShadow(key: String) = setShadowLayer(blur(key) * density, 0f, density, shade(key))
        listOf(
            "os_number" to "version", "os_base" to "base",
            "tv_new_version_tips" to "tips", "bt_new_version_button" to "button",
        ).forEach { (id, key) ->
            if (shadowed(key)) (root.byName<View>(id) as? TextView)?.textShadow(key)
        }
        if (shadowed("extra")) extra?.textShadow("extra")
        listOf(logo to "logo", root.byName<View>("iv_update_dot") to "tips").forEach { (view, key) ->
            val it = view?.takeIf { shadowed(key) } ?: return@forEach
            it.setRenderEffect(shadowEffect(density, blur(key), shade(key)))
            // lets the shadow spill past the view edges
            (it.parent as? ViewGroup)?.clipChildren = false
        }
        val stickers = (0 until MAX_STICKERS).mapNotNull { i ->
            val key = "sticker$i"
            val parent = card as? ViewGroup
            if (parent == null || !cfg.getBoolean(key)) return@mapNotNull null
            val drawable = decodeSticker(fetch(c, "sticker_$i", cfg)) ?: return@mapNotNull null
            val (w, h) = stickerSize(drawable)
            val image = ImageView(c).apply {
                setImageDrawable(drawable)
                // turns around its own center, while the wrapper keeps the position and size
                rotation = cfg.getInt("${key}Rotation", 0).toFloat()
                scaleType = ImageView.ScaleType.FIT_XY
                alpha = cfg.getInt("${key}Alpha", 100) / 100f
                if (shadowed(key)) setRenderEffect(shadowEffect(density, blur(key), shade(key)))
            }
            val view = FrameLayout(c).apply {
                clipChildren = false
                addView(image, FrameLayout.LayoutParams(-1, -1))
            }
            val params = FrameLayout.LayoutParams((w * density).toInt(), (h * density).toInt(), Gravity.TOP or Gravity.LEFT)
            params.setMargins((stickerLeft(i) * density).toInt(), (16 * density).toInt(), 0, 0)
            runCatching {
                parent.addView(view, params)
                (drawable as? AnimatedImageDrawable)?.start()
                key to view
            }.getOrNull()
        }
        // Built once, so bold is not stacked on an already styled face on every frame
        val faces = listOf(number to "version", base to "base", tips to "tips").associate { (view, key) ->
            val style = fontStyle(cfg, key)
            view to if (style == Typeface.NORMAL) face else Typeface.create(face ?: view?.typeface, style)
        }
        val alphas = listOf(number to "version", base to "base", tips to "tips", dot to "tips")
            .map { (view, key) -> view to cfg.getInt("${key}Alpha", 100) / 100f }
            .filter { it.second != 1f }

        // Settings sets text after inflate, so values are re-applied before draw
        val enforce = ViewTreeObserver.OnPreDrawListener {
            var changed = false
            number?.let {
                if (version.isNotEmpty() && it.text.toString() != version) { it.text = version; changed = true }
            }
            custom.forEach { (view, wanted) ->
                if (view != null && wanted.isNotEmpty() && view.text.toString() != wanted) { view.text = wanted; changed = true }
            }
            texts.forEach { (view, color) ->
                if (view != null) {
                    if (color != null && view.currentTextColor != color) { view.setTextColor(color); changed = true }
                    val wanted = faces[view]
                    if (wanted != null && view.typeface != wanted) { view.typeface = wanted; changed = true }
                }
            }
            alphas.forEach { (view, alpha) ->
                if (view != null && view.alpha != alpha) { view.alpha = alpha; changed = true }
            }
            lines.forEach { (key, view) ->
                if (view != null && view.width > 0) {
                    view.pivotX = 0f
                    view.pivotY = 0f
                    view.scaleX = cfg.getInt("${key}Scale", 100) / 100f
                    view.scaleY = view.scaleX
                    val textWidth = view.paint.measureText(view.text, 0, view.text.length) + view.paddingLeft + view.paddingRight
                    if (place(view, card, cfg, key, textWidth, view.height.toFloat())) changed = true
                    // the dot is its own view, so it follows the hint
                    if (key == "tips" && dot != null) {
                        val x = view.translationX
                        val y = view.translationY + view.height * (view.scaleY - 1f) / 2f
                        if (dot.translationX != x || dot.translationY != y) {
                            dot.translationX = x
                            dot.translationY = y
                            changed = true
                        }
                    }
                }
            }
            number?.let {
                it.pivotX = 0f
                it.pivotY = 0f
                it.scaleX = versionScale
                it.scaleY = versionScale
                val textWidth = it.paint.measureText(it.text, 0, it.text.length) + it.paddingLeft + it.paddingRight
                if (place(it, card, cfg, "version", textWidth, it.height.toFloat())) changed = true
            }
            logo?.let {
                if (ownLogo != null && it.drawable !== ownLogo) {
                    it.setImageDrawable(ownLogo)
                    if (!it.adjustViewBounds) it.scaleType = ImageView.ScaleType.FIT_START
                    changed = true
                }
                if (logoMode == 3 && it.visibility != View.GONE) { it.visibility = View.GONE; changed = true }
            }
            hidden.forEach {
                if (it.visibility != View.GONE) { it.visibility = View.GONE; changed = true }
            }
            button?.let {
                if (it.visibility != View.INVISIBLE) { it.visibility = View.INVISIBLE; changed = true }
            }
            if (ownBg != null && bg.drawable !== ownBg) { bg.setImageDrawable(ownBg); changed = true }
            // the card keeps the first slide's ratio, so it doesn't jump on every change
            val d = if (rotating) picture else bg.drawable
            val target = when {
                heightMode == 2 -> (cfg.getInt("height", 178) * density).toInt()
                heightMode == 0 && video != null -> card.width * video.height / video.width
                heightMode == 0 && d != null && d.intrinsicWidth > 0 -> card.width * d.intrinsicHeight / d.intrinsicWidth
                else -> 0
            }
            if (target > 0 && card.layoutParams.height != target) {
                card.layoutParams = card.layoutParams.apply { height = target }
                changed = true
            }
            val image = bg.drawable
            if (image != null && bg.width > 0 && image.intrinsicWidth > 0) {
                val s = maxOf(bg.width / image.intrinsicWidth.toFloat(), bg.height / image.intrinsicHeight.toFloat()) * zoom
                matrix.setScale(s, s)
                matrix.postTranslate(
                    (bg.width - image.intrinsicWidth * s) * cropX,
                    (bg.height - image.intrinsicHeight * s) * cropY,
                )
                if (bg.imageMatrix != matrix) { bg.imageMatrix = matrix; changed = true }
            }
            logo?.let {
                val d2 = it.drawable
                if (d2 != null && d2.intrinsicWidth > 0 && it.width > 0) {
                    val fit = minOf(it.width / d2.intrinsicWidth.toFloat(), it.height / d2.intrinsicHeight.toFloat())
                    if (place(it, card, cfg, "logo", d2.intrinsicWidth * fit, d2.intrinsicHeight * fit)) changed = true
                }
            }
            (action as? TextView)?.let {
                if (actionText.isNotEmpty() && it.text.toString() != actionText) { it.text = actionText; changed = true }
                val on = actionColor?.let { color -> if (Color.luminance(color) > .5f) Color.BLACK else Color.WHITE }
                if (on != null && it.currentTextColor != on) { it.setTextColor(on); changed = true }
            }
            if (actionAlpha != 1f) action?.let { if (it.alpha != actionAlpha) { it.alpha = actionAlpha; changed = true } }
            action?.takeIf { moveAction && it.width > 0 }?.let {
                it.pivotX = 0f
                it.pivotY = 0f
                it.scaleX = actionScale
                it.scaleY = actionScale
                if (place(it, card, cfg, "button", it.width.toFloat(), it.height.toFloat())) changed = true
            }
            extra?.takeIf { it.width > 0 }?.let {
                it.pivotX = 0f
                it.pivotY = 0f
                it.scaleX = cfg.getInt("extraScale", 100) / 100f
                it.scaleY = it.scaleX
                if (place(it, card, cfg, "extra", it.width.toFloat(), it.height.toFloat())) changed = true
            }
            stickers.forEach { (key, view) ->
                if (view.width > 0) {
                    view.pivotX = 0f
                    view.pivotY = 0f
                    view.scaleX = cfg.getInt("${key}Scale", 100) / 100f
                    view.scaleY = view.scaleX
                    if (place(view, card, cfg, key, view.width.toFloat(), view.height.toFloat())) changed = true
                }
            }
            !changed
        }
        var index = bgName?.substringAfter("slide_", "")?.toIntOrNull() ?: 0
        var fade: ValueAnimator? = null
        val plainBackground = bg.background

        fun show(next: Drawable) {
            fade?.end()
            val old = bg.drawable
            val oldMatrix = Matrix(bg.imageMatrix)
            val full = cfg.getInt("opacity", 100) * 255 / 100
            ownBg = next
            bg.setImageDrawable(next)
            (next as? AnimatedImageDrawable)?.start()
            if (old == null || !cfg.getBoolean("slideFade", true)) return
            // the old picture stays behind while the new one fades in over it
            bg.background = Backdrop(old, oldMatrix)
            bg.imageAlpha = 0
            fade = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 600
                addUpdateListener {
                    val f = it.animatedValue as Float
                    bg.imageAlpha = (full * f).toInt()
                    if (full < 255) old.alpha = (full * (1 - f)).toInt()
                    bg.invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        bg.background = plainBackground
                        bg.imageAlpha = full
                    }
                })
                start()
            }
        }

        val rect = Rect()
        val rotate = object : Runnable {
            override fun run() {
                val tick = this
                // nothing changes while the card is off screen
                if (!bg.isShown || !bg.getGlobalVisibleRect(rect)) {
                    bg.postDelayed(tick, interval)
                    return
                }
                val next = following(cfg, index, slideCount)
                decoder.execute {
                    val drawable = runCatching {
                        decodeBanner(
                            fetch(c, "slide_$next", cfg),
                            (metrics.widthPixels * zoom).toInt(), (320 * metrics.density * zoom).toInt(),
                        )
                    }.getOrNull()
                    bg.post {
                        if (!bg.isAttachedToWindow) return@post
                        index = next
                        if (drawable != null) {
                            show(drawable)
                            store(c).getSharedPreferences("yukibanner_stamps", 0).edit().putInt("slide", next).apply()
                        }
                        bg.removeCallbacks(tick)
                        bg.postDelayed(tick, interval)
                    }
                }
            }
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                (bg.drawable as? AnimatedImageDrawable)?.start()
                stickers.forEach { (_, view) -> ((view.getChildAt(0) as ImageView).drawable as? AnimatedImageDrawable)?.start() }
                v.viewTreeObserver.addOnPreDrawListener(enforce)
                if (rotating) {
                    bg.removeCallbacks(rotate)
                    bg.postDelayed(rotate, interval)
                }
            }
            override fun onViewDetachedFromWindow(v: View) {
                bg.removeCallbacks(rotate)
                fade?.end()
                v.viewTreeObserver.removeOnPreDrawListener(enforce)
            }
        })
    }

    // Anchor 0 = original spot, 1 = center, 2 = opposite edge; the offset sliders are added on top
    private fun place(view: View, card: View, cfg: Bundle, key: String, width: Float, height: Float): Boolean {
        var left = 0
        var top = 0
        var node = view
        while (node !== card) {
            left += node.left
            top += node.top
            node = node.parent as? View ?: break
        }
        val density = view.resources.displayMetrics.density
        val w = width * view.scaleX
        val h = height * view.scaleY
        // A centered TextView draws its text inside a wider box
        val inner = if (view is TextView && view.gravity and Gravity.HORIZONTAL_GRAVITY_MASK == Gravity.CENTER_HORIZONTAL)
            (view.width - width) / 2f * view.scaleX else 0f
        val centered = Math.abs(left + view.width / 2f - card.width / 2f) < 2 * density
        val margin = minOf(left.toFloat(), 20 * density)
        val x = when (cfg.getInt("${key}AnchorX", 0)) {
            1 -> (card.width - w) / 2f - left - inner
            2 -> card.width - w - margin - left - inner
            // scaling pivots on the left edge, so keep centered views centered
            else -> if (centered) view.width * (1 - view.scaleX) / 2f else 0f
        } + cfg.getInt("${key}X", 0) * density
        val y = when (cfg.getInt("${key}AnchorY", 0)) {
            1 -> (card.height - h) / 2f - top
            2 -> card.height - h - 16 * density - top
            else -> 0f
        } + cfg.getInt("${key}Y", 0) * density
        if (view.translationX == x && view.translationY == y) return false
        view.translationX = x
        view.translationY = y
        return true
    }

    private fun fontStyle(cfg: Bundle, key: String, boldByDefault: Boolean = false) =
        (if (cfg.getBoolean("${key}Bold", boldByDefault)) Typeface.BOLD else 0) or
            (if (cfg.getBoolean("${key}Italic")) Typeface.ITALIC else 0)

    private fun parse(hex: String?): Int? =
        hex?.takeIf { it.isNotBlank() }?.let { runCatching { Color.parseColor("#" + it.removePrefix("#")) }.getOrNull() }
}

// Draws a picture exactly where the ImageView had it, without adding a view to the card
private class Backdrop(private val picture: Drawable, private val matrix: Matrix) : Drawable() {
    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.concat(matrix)
        picture.draw(canvas)
        canvas.restoreToCount(saved)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
