package com.dre698.yuki.banner

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File

class ConfigProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?) = Bundle().apply {
        (listOf("bg", "bg_night", "logo", "font", "logoFont") + (0 until 20).map { "slide_$it" } +
            (0 until MAX_STICKERS).map { "sticker_$it" }).forEach { name ->
            val file = File(context!!.filesDir, name)
            if (file.exists()) putString("stamp_$name", "${file.lastModified()}:${file.length()}")
        }
        context!!.getSharedPreferences("cfg", 0).all.forEach { (k, v) ->
            when (v) {
                is Int -> putInt(k, v)
                is Boolean -> putBoolean(k, v)
                is String -> putString(k, v)
            }
        }
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val name = uri.lastPathSegment?.takeIf { it == "bg" || it == "bg_night" || it == "logo" || it == "font" || it == "logoFont" || it.matches(Regex("slide_\\d{1,2}|sticker_[0-4]")) } ?: return null
        return ParcelFileDescriptor.open(File(context!!.filesDir, name), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
