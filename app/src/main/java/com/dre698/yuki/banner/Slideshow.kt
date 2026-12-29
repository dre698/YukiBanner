@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_SLIDES = 20

@Composable
internal fun MainActivity.Slideshow() {
    val count = int("slideCount")
    val on = bool("slideshow")
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) addSlides(uris)
    }
    Item(onClick = {
        if (int("slideCount") < MAX_SLIDES) picker.launch("image/*") else toast("Slideshow is full")
    }) {
        Header(Icons.Rounded.Add, "Add slideshow images", "$count of $MAX_SLIDES")
    }
    Reveal(count > 0) {
        Item {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                repeat(count) { Thumbnail(it, slide.coerceAtMost(count - 1) == it) }
            }
            if (count > 1) {
                val selected = slide.coerceAtMost(count - 1)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ moveSlide(selected, selected - 1) }, Modifier.weight(1f), enabled = selected > 0) {
                        Text("Move left")
                    }
                    FilledTonalButton({ moveSlide(selected, selected + 1) }, Modifier.weight(1f), enabled = selected < count - 1) {
                        Text("Move right")
                    }
                }
            }
        }
        SwitchItem(Icons.Rounded.PlayArrow, "Slideshow", "Next image each time My Phone opens", on) {
            put("slideshow", !on)
        }
        Reveal(on) {
            Item { Range("slideInterval", "Also change every (s)", 0, 0f..60f) }
            Reveal(int("slideInterval") > 0) {
                val fade = bool("slideFade", true)
                SwitchItem(Icons.Rounded.Refresh, "Crossfade", "Blend into the next image", fade) { put("slideFade", !fade) }
            }
            Toggle("slideShuffle", "Shuffle", "Random order", Icons.Rounded.Refresh)
        }
        var asking by remember { mutableStateOf(false) }
        Item(onClick = { asking = true }) { Header(Icons.Rounded.Delete, "Clear all slides", "Remove all $count images") }
        if (asking) AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Clear all slides?") },
            text = { Text("All slideshow images are removed.") },
            confirmButton = {
                TextButton({
                    asking = false
                    clearSlides()
                }) { Text("Clear") }
            },
            dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MainActivity.Thumbnail(index: Int, selected: Boolean) {
    val file = File(filesDir, "slide_$index")
    val picture by produceState<Bitmap?>(null, index, images) {
        value = withContext(Dispatchers.IO) { thumbnail(file) }
    }
    val shape = RoundedCornerShape(16.dp)
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(104.dp, 72.dp).clip(shape).background(colors.surfaceContainerHighest)
            .border(if (selected) 3.dp else 0.dp, if (selected) colors.primary else colors.surfaceContainerHighest, shape)
            .clickable {
                slide = index
                put("slideshow", true)
            },
    ) {
        picture?.let { Image(it.asImageBitmap(), "Slide ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        FilledTonalIconButton({ removeSlide(index) }, Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp)) {
            Icon(Icons.Rounded.Close, "Remove slide ${index + 1}", Modifier.size(16.dp))
        }
    }
}

private fun thumbnail(file: File): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    var sample = 1
    while (options.outWidth / (sample * 2) >= 320) sample *= 2
    options.inJustDecodeBounds = false
    options.inSampleSize = sample
    return BitmapFactory.decodeFile(file.path, options)
}

// New picks go after the ones already there
private fun MainActivity.addSlides(uris: List<android.net.Uri>) {
    var count = int("slideCount")
    var skipped = 0
    val tmp = File(cacheDir, "slide")
    uris.forEach { uri ->
        val ok = count < MAX_SLIDES && runCatching {
            contentResolver.openInputStream(uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            thumbnail(tmp) != null && tmp.copyTo(File(filesDir, "slide_$count"), overwrite = true).exists()
        }.getOrDefault(false)
        if (ok) count++ else skipped++
    }
    tmp.delete()
    put("slideCount", count)
    put("slideshow", count > 0)
    images++
    if (skipped > 0) toast("$skipped not added")
}

private fun MainActivity.moveSlide(from: Int, to: Int) {
    val a = File(filesDir, "slide_$from")
    val b = File(filesDir, "slide_$to")
    val tmp = File(filesDir, "slide_tmp")
    if (!a.renameTo(tmp)) return
    b.renameTo(a)
    tmp.renameTo(b)
    slide = to
    images++
}

private fun MainActivity.clearSlides() {
    repeat(MAX_SLIDES) { File(filesDir, "slide_$it").delete() }
    put("slideCount", 0)
    put("slideshow", false)
    slide = 0
    images++
}

private fun MainActivity.removeSlide(index: Int) {
    val count = int("slideCount")
    File(filesDir, "slide_$index").delete()
    for (i in index + 1 until count) File(filesDir, "slide_$i").renameTo(File(filesDir, "slide_${i - 1}"))
    put("slideCount", count - 1)
    if (count <= 1) put("slideshow", false)
    if (slide > index) slide--
    images++
}
