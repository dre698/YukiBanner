package com.dre698.yuki.banner

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.ImageView
import android.widget.TextView
import de.robv.android.xposed.*
import de.robv.android.xposed.callbacks.XC_LoadPackage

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
                    if (name != "tran_os_version_layout") return
                    runCatching { apply(view) }.onFailure { XposedBridge.log(it) }
                }
            })
    }

    private fun <T : View> View.byName(name: String): T? =
        findViewById(resources.getIdentifier(name, "id", "com.android.settings"))

    private fun bitmap(c: Context, name: String): Bitmap? = runCatching {
        c.contentResolver.openInputStream(Uri.parse("content://com.dre698.yuki.banner.config/$name"))
            ?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    private fun textBitmap(text: String, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).let { paint ->
        paint.textSize = 120f
        paint.color = color
        paint.typeface = Typeface.DEFAULT_BOLD
        val w = paint.measureText(text).toInt().coerceAtLeast(1)
        val h = (paint.fontMetrics.descent - paint.fontMetrics.ascent).toInt()
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawText(text, 0f, -paint.fontMetrics.ascent, paint)
        }
    }

    private fun apply(root: View) {
        val c = root.context
        val cfg: Bundle = c.contentResolver.call(Uri.parse("content://com.dre698.yuki.banner.config"), "get", null, null) ?: return
        val bg = root.byName<ImageView>("os_version_bg") ?: return
        val logo = root.byName<ImageView>("os_version_logo")
        val card = root.byName<View>("os_version_card") ?: return

        if (cfg.getBoolean("customBg")) bitmap(c, "bg")?.let { bg.setImageBitmap(it) }
        bg.scaleType = ImageView.ScaleType.CENTER_CROP
        bg.imageAlpha = cfg.getInt("opacity", 100) * 255 / 100
        val light = cfg.getInt("light", 0)
        if (light != 0) {
            val base = if (light > 0) 255 else 0
            bg.setColorFilter(Color.argb(Math.abs(light) * 255 / 100, base, base, base), PorterDuff.Mode.SRC_ATOP)
        }

        val logoColor = parse(cfg.getString("logoColor"))
        when (cfg.getInt("logoMode", 0)) {
            0 -> logoColor?.let { logo?.setColorFilter(it, PorterDuff.Mode.SRC_IN) }
            1 -> logo?.apply {
                setImageBitmap(textBitmap(cfg.getString("logoText") ?: "", logoColor ?: Color.WHITE))
                scaleType = ImageView.ScaleType.FIT_START
            }
            2 -> logo?.apply {
                bitmap(c, "logo")?.let { setImageBitmap(it) }
                scaleType = ImageView.ScaleType.FIT_START
            }
            3 -> logo?.visibility = View.GONE
        }

        val version = cfg.getString("version").orEmpty()
        val textColor = parse(cfg.getString("textColor"))
        val heightMode = cfg.getInt("heightMode", 0)
        val density = c.resources.displayMetrics.density

        logo?.apply {
            translationX = cfg.getInt("logoX", 0) * density
            translationY = cfg.getInt("logoY", 0) * density
        }

        // Settings mengisi teks setelah inflate, jadi nilai dipaksa ulang sebelum draw
        val enforce = ViewTreeObserver.OnPreDrawListener {
            var changed = false
            root.byName<TextView>("os_number")?.let {
                if (version.isNotEmpty() && it.text.toString() != version) { it.text = version; changed = true }
            }
            if (textColor != null) listOf("os_number", "os_base", "tv_new_version_tips").forEach { id ->
                root.byName<TextView>(id)?.let {
                    if (it.currentTextColor != textColor) { it.setTextColor(textColor); changed = true }
                }
            }
            root.byName<TextView>("os_number")?.let {
                it.translationX = cfg.getInt("versionX", 0) * density
                it.translationY = cfg.getInt("versionY", 0) * density
            }
            val hidden = buildList {
                if (cfg.getBoolean("hideVersion")) add("os_number")
                if (cfg.getBoolean("hideButton")) add("bt_new_version_button")
                if (cfg.getBoolean("hideTips")) { add("tv_new_version_tips"); add("iv_update_dot") }
            }
            hidden.forEach { id ->
                root.byName<View>(id)?.let {
                    if (it.visibility != View.GONE) { it.visibility = View.GONE; changed = true }
                }
            }
            val d = bg.drawable
            val target = when {
                heightMode == 2 -> (cfg.getInt("height", 178) * density).toInt()
                heightMode == 0 && d != null && d.intrinsicWidth > 0 -> card.width * d.intrinsicHeight / d.intrinsicWidth
                else -> 0
            }
            if (target > 0 && card.layoutParams.height != target) {
                card.layoutParams = card.layoutParams.apply { height = target }
                changed = true
            }
            !changed
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(enforce)
            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(enforce)
        })
    }

    private fun parse(hex: String?): Int? =
        hex?.takeIf { it.isNotBlank() }?.let { runCatching { Color.parseColor("#" + it.removePrefix("#")) }.getOrNull() }
}
