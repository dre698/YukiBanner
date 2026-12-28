@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import androidx.compose.ui.draw.clipToBounds
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import java.io.File

@Composable
internal fun MainActivity.Screen() {
    var tab by remember { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.systemBarsPadding().imePadding()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Yuki Banner", Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                AnimatedVisibility(history.isNotEmpty(), enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    FilledTonalIconButton(::undo, Modifier.padding(end = 8.dp).size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, "Undo move")
                    }
                }
                AnimatedVisibility(future.isNotEmpty(), enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    FilledTonalIconButton(::redo, Modifier.padding(end = 8.dp).size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, "Redo move")
                    }
                }
                FilledTonalIconButton(::restartSettings, Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Refresh, "Restart Settings")
                }
            }
            Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { Preview() }
            // Full-width slide in the order of the tabs. The spring starts fast and settles without bouncing
            val slide = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, IntOffset.VisibilityThreshold)
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f).clipToBounds(),
                transitionSpec = {
                    val side = if (targetState > initialState) 1 else -1
                    slideInHorizontally(slide) { it * side } togetherWith slideOutHorizontally(slide) { -it * side }
                },
                label = "tab",
            ) { page ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    when (page) {
                        0 -> BannerTab()
                        1 -> LogoTab()
                        2 -> VersionTab()
                        else -> MoreTab()
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            NavBar(tab) { tab = it }
        }
    }
}

@Composable
internal fun MainActivity.NavBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        "Banner" to Icons.Rounded.Home, "Logo" to Icons.Rounded.Star,
        "Version" to Icons.Rounded.Info, "More" to Icons.Rounded.Settings,
    )
    val s = MaterialTheme.colorScheme
    Surface(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), RoundedCornerShape(36.dp), s.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(6.dp)) {
            items.forEachIndexed { i, (label, icon) ->
                val on = i == selected
                val weight by animateFloatAsState(if (on) 2f else 1f, label = "nav")
                Row(
                    Modifier.weight(weight).height(52.dp).clip(CircleShape)
                        .background(if (on) s.secondaryContainer else Color.Transparent)
                        .clickable { onSelect(i) },
                    Arrangement.Center, Alignment.CenterVertically,
                ) {
                    val tint = if (on) s.onSecondaryContainer else s.onSurfaceVariant
                    Icon(icon, label, tint = tint)
                    if (on) Text(label, Modifier.padding(start = 8.dp), color = tint,
                        fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun MainActivity.BannerTab() {
    Section("Image") {
        val dark = isSystemInDarkTheme()
        Picker("bg", "Choose image", "Photo, GIF, WebP, or video", "*/*", { decodeBanner(it) != null || videoInfo(it) != null }) {
            put("customBg", true)
            put("slideshow", false)
            if (dark && bool("customNight")) toast("Dark image is active, remove it to see this one")
        }
        // Slideshow and dark image override the main one, so going back to default turns them off too
        Reveal(bool("customBg") || bool("slideshow") || (dark && bool("customNight"))) { Item(onClick = {
            put("customBg", false); put("slideshow", false); put("customNight", false); images++
        }) {
            Header(Icons.Rounded.Delete, "Use default image", "Also turns off slideshow and dark image")
        } }
    }
    Section("Dark mode image") {
        Picker("bg_night", "Choose dark image", "Used when the system is dark", "*/*", { decodeBanner(it) != null || videoInfo(it) != null }) { put("customNight", true) }
        Reveal(bool("customNight")) { Item(onClick = { put("customNight", false); images++ }) {
            Header(Icons.Rounded.Delete, "Remove dark image", "Use the main image in both modes")
        } }
    }
    Section("Video") {
        Toggle("sound", "Video sound", "Plays while the banner is on screen", Icons.Rounded.PlayArrow)
        Reveal(bool("sound")) { Item { Range("volume", "Volume (%)", 100, 0f..100f) } }
    }
    Section("Size and crop") {
        Item {
            Header(Icons.Rounded.Menu, "Banner height", "Auto follows the image ratio")
            Segments(listOf("Auto", "Default", "Manual"), int("heightMode")) { put("heightMode", it) }
            Reveal(int("heightMode") == 2) { Range("height", "Height", 178, 100f..320f) }
        }
        Item {
            Range("cropZoom", "Zoom (%)", 100, 100f..300f)
            Range("cropX", "Crop horizontal (%)", 50, 0f..100f)
            Range("cropY", "Crop vertical (%)", 50, 0f..100f)
        }
    }
    Section("Slideshow") { Slideshow() }
    Section("Adjust") {
        Item {
            Range("blur", "Blur (images)", 0, 0f..25f)
            Range("radius", "Corner radius (-1 = stock)", -1, -1f..48f)
        }
        Item {
            Range("light", "Darken / lighten", 0, -100f..100f)
            Range("opacity", "Opacity", 100, 0f..100f)
        }
        Item {
            Range("scrim", "Left scrim", 0, 0f..100f)
            Range("scrimRight", "Right scrim", 0, 0f..100f)
            Range("scrimTop", "Top scrim", 0, 0f..100f)
            Range("scrimBottom", "Bottom scrim", 0, 0f..100f)
            Range("vignette", "Vignette", 0, 0f..100f)
        }
    }
}

@Composable
internal fun MainActivity.LogoTab() {
    val mode = int("logoMode")
    Section("Logo") {
        Item {
            Header(Icons.Rounded.Star, "Logo type", "What sits at the top of the banner")
            Segments(listOf("Stock", "Text", "PNG", "Off"), mode) { put("logoMode", it) }
        }
        Reveal(mode == 1) { Item { Input("logoText", "Logo text") } }
        Reveal(mode == 2) { Picker("logo", "Choose PNG", "Recommended ratio 8:3") {} }
    }
    Reveal(mode < 2) {
        val follow = str("logoColor") == "auto"
        Section("Color") {
            SwitchItem(Icons.Rounded.Favorite, "Match banner color", "Take the logo color from the image", follow) {
                put("logoColor", if (follow) "" else "auto")
            }
            Reveal(!follow) { Item { ColorField("logoColor", "Logo color") } }
        }
    }
    Reveal(mode != 3) {
        Section("Shadow") { ShadowSwitch("logo") }
        Section("Position") { Position("logo") }
    }
}

@Composable
internal fun MainActivity.VersionTab() {
    Section("Version") {
        Toggle("hideVersion", "Hide version", "Remove the version number", Icons.Rounded.Close)
        Reveal(!bool("hideVersion")) {
            Item { Input("version", "Version text (empty = original)") }
            TextStyleOptions("textColor", "version")
        }
    }
    Section("Base line") {
        Toggle("hideBase", "Hide base line", "Remove \"Based on Android\"", Icons.Rounded.Close)
        Reveal(!bool("hideBase")) {
            Item { Input("baseText", "Base line (empty = original)") }
            TextStyleOptions("baseColor", "base")
        }
    }
    Section("New version found") {
        Toggle("hideTips", "Hide \"New version found\"", "Remove the hint and dot", Icons.Rounded.Notifications)
        Reveal(!bool("hideTips")) {
            Item { Input("tipsText", "Update hint (empty = original)") }
            TextStyleOptions("tipsColor", "tips")
        }
    }
}

// Everything about an element's look stays folded until asked for
@Composable
internal fun MainActivity.StyleGroup(key: String, content: @Composable ColumnScope.() -> Unit) {
    val open = expanded[key] == true
    Item(onClick = { expanded[key] = !open }) {
        Header(Icons.Rounded.Edit, "Style", "Color, look, and position") {
            Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, if (open) "Collapse" else "Expand")
        }
    }
    Reveal(open, content)
}

@Composable
internal fun MainActivity.TextStyleOptions(colorKey: String, prefix: String) {
    val follow = str(colorKey) == "auto"
    StyleGroup(prefix) {
        SwitchItem(Icons.Rounded.Favorite, "Match banner color", "Take the text color from the image", follow) {
            put(colorKey, if (follow) "" else "auto")
        }
        Reveal(!follow) { Item { ColorField(colorKey, "Text color") } }
        TextLook(prefix)
        Position(prefix)
    }
}

@Composable
internal fun MainActivity.TextLook(prefix: String, boldByDefault: Boolean = false) {
    val bold = bool("${prefix}Bold", boldByDefault)
    val italic = bool("${prefix}Italic")
    Item {
        // Same pills as Segments, but both can be on at once
        val pill = ToggleButtonDefaults.toggleButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            ToggleButton(bold, { put("${prefix}Bold", it) }, Modifier.weight(1f).height(48.dp),
                shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(), colors = pill) { Text("Bold") }
            ToggleButton(italic, { put("${prefix}Italic", it) }, Modifier.weight(1f).height(48.dp),
                shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(), colors = pill) { Text("Italic") }
        }
        Range("${prefix}Alpha", "Opacity (%)", 100, 0f..100f)
    }
    ShadowSwitch(prefix)
}

// Falls back to the old single "shadow" switch until this one is touched
@Composable
internal fun MainActivity.ShadowSwitch(prefix: String) {
    val on = bool("${prefix}Shadow", bool("shadow"))
    SwitchItem(Icons.Rounded.Edit, "Shadow", "Keeps it readable on bright images", on) { put("${prefix}Shadow", !on) }
    Reveal(on) {
        Item {
            Range("${prefix}ShadowAlpha", "Shadow opacity (%)", 69, 0f..100f)
            Range("${prefix}ShadowBlur", "Shadow blur", 4, 1f..16f)
            ColorField("${prefix}ShadowColor", "Shadow color (A = black)")
        }
    }
}

@Composable
internal fun MainActivity.MoreTab() {
    Section("Card") {
        Toggle("hideButton", "Hide Update button", "Remove the button on the card", Icons.Rounded.Close)
        Reveal(!bool("hideButton")) {
            Item { Input("buttonText", "Button text (empty = original)") }
            StyleGroup("button") {
                Item { ColorChoice("buttonColor", "Button color") }
                TextLook("button", true)
                Position("button")
            }
        }
    }
    Section("Extra text") {
        Item { Input("extraText", "Any text, like your nickname") }
        Reveal(str("extraText").isNotEmpty()) {
            StyleGroup("extra") {
                Item { ColorField("extraColor", "Extra text color") }
                TextLook("extra", true)
                Position("extra")
            }
        }
    }
    Section("Stickers") { StickerList() }
    Section("App") {
        Item {
            Header(Icons.Rounded.Edit, "Color style", "How strongly the banner colors show")
            val styles = listOf(PaletteStyle.TonalSpot, PaletteStyle.Vibrant, PaletteStyle.Expressive, PaletteStyle.FruitSalad)
            val current = styles.indexOfFirst { it.name == str("style") }.coerceAtLeast(0)
            styles.chunked(2).forEachIndexed { row, pair ->
                Segments(pair.map { it.name }, current - row * 2) { put("style", styles[row * 2 + it].name) }
            }
        }
        FontSection()
    }
    Section("Presets") { Presets() }
    Section("Backup") { BackupSection() }
    Section("Reset") { ResetItem() }
}

@Composable
internal fun MainActivity.Slideshow() {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            var count = 0
            uris.take(20).forEach { uri ->
                runCatching {
                    contentResolver.openInputStream(uri)!!.use { input ->
                        File(filesDir, "slide_$count").outputStream().use { input.copyTo(it) }
                    }
                    count++
                }
            }
            put("slideCount", count)
            put("slideshow", count > 0)
            images++
        }
    }
    Item(onClick = { picker.launch("image/*") }) {
        Header(Icons.Rounded.Add, "Choose slideshow images", "Up to 20, next one each time My Phone opens")
    }
    Reveal(bool("slideshow")) { Item(onClick = { put("slideshow", false); images++ }) {
        Header(Icons.Rounded.Close, "Stop slideshow", "${int("slideCount")} images selected")
    } }
}

@Composable
internal fun MainActivity.FontSection() {
    Picker("font", "Choose font", "TTF or OTF, for all banner text", "*/*", { typeface(it) != null }) {
        put("customFont", true)
    }
    Reveal(bool("customFont")) { Item(onClick = { put("customFont", false) }) { Header(Icons.Rounded.Delete, "Use default font", "Remove your font") } }
    Picker("logoFont", "Choose logo font", "Only for the text logo", "*/*", { typeface(it) != null }) {
        put("customLogoFont", true)
    }
    Reveal(bool("customLogoFont")) { Item(onClick = { put("customLogoFont", false) }) { Header(Icons.Rounded.Delete, "Use main font for logo", "Remove the logo font") } }
}

@Composable
internal fun MainActivity.ResetItem() {
    var asking by remember { mutableStateOf(false) }
    Item(onClick = { asking = true }) { Header(Icons.Rounded.Delete, "Reset everything", "Back to the default banner, presets are kept") }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Reset everything?") },
        text = { Text("All settings, images and fonts are removed. Saved presets stay.") },
        confirmButton = {
            TextButton({
                asking = false
                prefs.edit().clear().apply()
                history.clear()
                future.clear()
                savedFiles.forEach { File(filesDir, it).delete() }
                rev++
                images++
                toast("Reset done, restart Settings")
            }) { Text("Reset") }
        },
        dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
    )
}
