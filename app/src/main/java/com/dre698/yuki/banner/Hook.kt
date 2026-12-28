package com.dre698.yuki.banner

import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.ImageView
import android.widget.TextView
import de.robv.android.xposed.*
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.File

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
                when (val v = live.get(k)) {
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

    private fun textBitmap(text: String, color: Int, face: Typeface?) = Paint(Paint.ANTI_ALIAS_FLAG).let { paint ->
        paint.textSize = 120f
        paint.color = color
        paint.typeface = face ?: Typeface.DEFAULT_BOLD
        val w = paint.measureText(text).toInt().coerceAtLeast(1)
        val h = (paint.fontMetrics.descent - paint.fontMetrics.ascent).toInt()
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawText(text, 0f, -paint.fontMetrics.ascent, paint)
        }
    }

    private fun apply(root: View) {
        val c = root.context
        XposedBridge.log("YukiBanner: banner found")
        val cfg = config(c) ?: return
        val bg = root.byName<ImageView>("os_version_bg")
        val logo = root.byName<ImageView>("os_version_logo")
        val card = root.byName<View>("os_version_card")
        XposedBridge.log("YukiBanner: v2 bg=${bg != null} logo=${logo != null} card=${card != null} customBg=${cfg.getBoolean("customBg")} keys=${cfg.keySet().size}")
        if (bg == null || card == null) {
            dump(root, 0)
            return
        }

        val night = c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val bgName = when {
            night && cfg.getBoolean("customNight") -> "bg_night"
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
        val scrim = cfg.getInt("scrim", 0)
        if (scrim > 0) bg.foreground = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.argb(scrim * 255 / 100, 0, 0, 0), Color.TRANSPARENT))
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
            if (scrim > 0) parent.addView(View(c).apply { background = shade }, at + 1, ViewGroup.LayoutParams(-1, -1))
            player.style(
                zoom, cfg.getInt("cropX", 50) / 100f, cfg.getInt("cropY", 50) / 100f,
                cfg.getInt("opacity", 100), light,
            )
            bg.imageAlpha = 0
        }

        // Flattens image, video and scrim before the card rounds them, or the picture shows as a line on the corners
        if (scrim > 0) card.setLayerType(View.LAYER_TYPE_HARDWARE, null)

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

        when (cfg.getInt("logoMode", 0)) {
            0 -> logoColor?.let { logo?.setColorFilter(it, PorterDuff.Mode.SRC_IN) }
            1 -> logo?.apply {
                setImageBitmap(textBitmap(cfg.getString("logoText") ?: "", logoColor ?: Color.WHITE, face))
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
        val ownBg = if (picture != null) bg.drawable else null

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

        if (cfg.getBoolean("shadow")) listOf("os_number", "os_base", "tv_new_version_tips").forEach {
            root.byName<TextView>(it)?.setShadowLayer(4 * density, 0f, density, 0xB0000000.toInt())
        }

        // Looked up once, because the listener below runs on every frame while a video plays
        val number = root.byName<TextView>("os_number")
        val base = root.byName<TextView>("os_base")
        val tips = root.byName<TextView>("tv_new_version_tips")
        val texts = listOfNotNull(number, base, tips)
        val custom = listOf(base to cfg.getString("baseText").orEmpty(), tips to cfg.getString("tipsText").orEmpty())
        val hidden = listOfNotNull(
            number.takeIf { cfg.getBoolean("hideVersion") },
            base.takeIf { cfg.getBoolean("hideBase") },
            root.byName<View>("bt_new_version_button").takeIf { cfg.getBoolean("hideButton") },
            tips.takeIf { cfg.getBoolean("hideTips") },
            root.byName<View>("iv_update_dot").takeIf { cfg.getBoolean("hideTips") },
        )
        val versionScale = cfg.getInt("versionScale", 100) / 100f
        val cropX = cfg.getInt("cropX", 50) / 100f
        val cropY = cfg.getInt("cropY", 50) / 100f
        val matrix = Matrix()

        // Settings sets text after inflate, so values are re-applied before draw
        val enforce = ViewTreeObserver.OnPreDrawListener {
            var changed = false
            number?.let {
                if (version.isNotEmpty() && it.text.toString() != version) { it.text = version; changed = true }
            }
            custom.forEach { (view, wanted) ->
                if (view != null && wanted.isNotEmpty() && view.text.toString() != wanted) { view.text = wanted; changed = true }
            }
            texts.forEach {
                if (textColor != null && it.currentTextColor != textColor) { it.setTextColor(textColor); changed = true }
                if (face != null && it.typeface != face) { it.typeface = face; changed = true }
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
            if (ownBg != null && bg.drawable !== ownBg) { bg.setImageDrawable(ownBg); changed = true }
            val d = bg.drawable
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
            !changed
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                (bg.drawable as? AnimatedImageDrawable)?.start()
                v.viewTreeObserver.addOnPreDrawListener(enforce)
            }
            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(enforce)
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

    // Lists the real view ids when a layout does not match any known XOS version
    private fun dump(view: View, depth: Int) {
        val id = runCatching { view.resources.getResourceEntryName(view.id) }.getOrDefault("-")
        XposedBridge.log("YukiBanner: tree $depth ${view.javaClass.simpleName} $id")
        if (view is ViewGroup) for (i in 0 until view.childCount) dump(view.getChildAt(i), depth + 1)
    }

    private fun parse(hex: String?): Int? =
        hex?.takeIf { it.isNotBlank() }?.let { runCatching { Color.parseColor("#" + it.removePrefix("#")) }.getOrNull() }
}
