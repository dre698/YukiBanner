@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Composable
internal fun MainActivity.BackupSection() {
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) toast(if (runCatching { backup(uri) }.isSuccess) "Backup saved" else "Backup failed")
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) toast(if (runCatching { restore(uri) }.isSuccess) "Settings restored" else "Restore failed")
    }
    Item(onClick = { save.launch("yukibanner-backup.zip") }) { Header(Icons.Rounded.Share, "Back up settings", "Save everything to a zip") }
    Item(onClick = { load.launch(arrayOf("application/zip")) }) { Header(Icons.Rounded.Refresh, "Restore settings", "Load a backup zip") }
}

@Composable
internal fun MainActivity.Presets() {
    (1..3).forEach { n ->
        val file = File(filesDir, "preset$n.zip")
        val saved = remember(images) { file.exists() }
        Item {
            Header(Icons.Rounded.Star, "Preset $n", if (saved) "Saved" else "Empty")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({
                    val ok = runCatching { backup(android.net.Uri.fromFile(file)) }.isSuccess
                    images++
                    toast(if (ok) "Preset saved" else "Save failed")
                }) { Text("Save current") }
                Button({
                    val ok = runCatching { restore(android.net.Uri.fromFile(file)) }.isSuccess
                    toast(if (ok) "Applied, restart Settings" else "Apply failed")
                }, enabled = saved) { Text("Apply") }
            }
        }
    }
}

internal val savedFiles = listOf("bg", "bg_night", "logo", "font", "logoFont") + (0 until 20).map { "slide_$it" } +
    (0 until MAX_STICKERS).map { "sticker_$it" }

internal fun MainActivity.backup(uri: android.net.Uri) {
    ZipOutputStream(contentResolver.openOutputStream(uri, "wt")!!).use { zip ->
        zip.putNextEntry(ZipEntry("config.json"))
        zip.write(JSONObject(prefs.all).toString().toByteArray())
        savedFiles.map { File(filesDir, it) }.filter { it.exists() }.forEach { file ->
            zip.putNextEntry(ZipEntry(file.name))
            file.inputStream().use { it.copyTo(zip) }
        }
    }
}

internal fun MainActivity.restore(uri: android.net.Uri) {
    val dir = File(cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
    ZipInputStream(contentResolver.openInputStream(uri)!!).use { zip ->
        generateSequence { zip.nextEntry }.forEach { entry ->
            if (entry.name == "config.json" || entry.name in savedFiles) {
                File(dir, entry.name).outputStream().use { zip.copyTo(it) }
            }
        }
    }
    val json = JSONObject(File(dir, "config.json").readText())
    savedFiles.forEach { name ->
        File(dir, name).takeIf { it.exists() }?.copyTo(File(filesDir, name), overwrite = true)
    }
    prefs.edit().clear().apply()
    history.clear()
    future.clear()
    json.keys().forEach { put(it, json.get(it)) }
    rev++
    images++
    dir.deleteRecursively()
}
