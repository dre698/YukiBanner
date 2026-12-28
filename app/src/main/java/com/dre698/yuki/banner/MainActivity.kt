@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Bundle
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import android.os.Looper
import android.os.Handler
import android.graphics.drawable.Drawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("cfg", 0) }
    private var rev by mutableIntStateOf(0)
    private var images by mutableIntStateOf(0)

    // One entry per finished drag or pinch, holding the values from before it
    private val history = mutableStateListOf<Map<String, Int>>()
    private val expanded = mutableStateMapOf<String, Boolean>()
    private var cropRecorded = false

    private fun record(vararg values: Pair<String, Int>) {
        history.add(values.associate { (key, default) -> key to prefs.getInt(key, default) })
        if (history.size > 30) history.removeAt(0)
    }

    private fun undo() {
        if (history.isNotEmpty()) history.removeAt(history.lastIndex).forEach { (key, value) -> put(key, value) }
    }

    private fun int(k: String, d: Int = 0): Int { rev; return prefs.getInt(k, d) }
    private fun bool(k: String, d: Boolean = false): Boolean { rev; return prefs.getBoolean(k, d) }
    private fun str(k: String): String { rev; return prefs.getString(k, "").orEmpty() }
    private fun put(k: String, v: Any) {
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

    @Composable
    private fun bgName() = when {
        isSystemInDarkTheme() && bool("customNight") -> "bg_night"
        bool("slideshow") -> "slide_0"
        else -> "bg"
    }

    private fun Modifier.draggable(prefix: String, scale: Float) = pointerInput(prefix, scale) {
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

    @Composable
    private fun Screen() {
        var tab by remember { mutableIntStateOf(0) }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("YukiBanner", Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    AnimatedVisibility(history.isNotEmpty(), enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                        FilledTonalIconButton(::undo, Modifier.padding(end = 8.dp).size(48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Undo move")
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
    private fun NavBar(selected: Int, onSelect: (Int) -> Unit) {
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

    // Options that depend on a switch slide open instead of popping in
    @Composable
    private fun Reveal(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
        AnimatedVisibility(visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
        }
    }

    @Composable
    private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
        Text(title, Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
            MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp), content = content)
    }

    @Composable
    private fun Header(icon: ImageVector, title: String, subtitle: String, trailing: @Composable () -> Unit = {}) {
        val s = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(s.secondaryContainer), Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), s.onSecondaryContainer)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant)
            }
            trailing()
        }
    }

    @Composable
    private fun BannerTab() {
        Section("Image") {
            Picker("bg", "Choose image", "Photo, GIF, WebP, or video", "*/*", { decodeBanner(it) != null || videoInfo(it) != null }) { put("customBg", true) }
            Reveal(bool("customBg")) { Item(onClick = { put("customBg", false); images++ }) {
                Header(Icons.Rounded.Delete, "Use default image", "Remove your picture")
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
                Range("scrim", "Left gradient scrim", 0, 0f..100f)
            }
        }
    }

    @Composable
    private fun LogoTab() {
        val mode = int("logoMode")
        Section("Logo") {
            Item {
                Header(Icons.Rounded.Star, "Logo type", "What sits at the top of the banner")
                Segments(listOf("XOS", "Text", "PNG", "Off"), mode) { put("logoMode", it) }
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
        Reveal(mode != 3) { Section("Position") { Position("logo") } }
    }

    @Composable
    private fun VersionTab() {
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
        Reveal(!bool("hideVersion") || !bool("hideBase") || !bool("hideTips")) {
            Section("All text") { Toggle("shadow", "Text shadow", "Keeps text readable on bright images", Icons.Rounded.Edit) }
        }
    }

    @Composable
    private fun TextStyleOptions(colorKey: String, prefix: String) {
        val follow = str(colorKey) == "auto"
        val open = expanded[prefix] == true
        Item(onClick = { expanded[prefix] = !open }) {
            Header(Icons.Rounded.Edit, "Style", "Color, look, and position") {
                Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, if (open) "Collapse" else "Expand")
            }
        }
        Reveal(open) {
            SwitchItem(Icons.Rounded.Favorite, "Match banner color", "Take the text color from the image", follow) {
                put(colorKey, if (follow) "" else "auto")
            }
            Reveal(!follow) { Item { ColorField(colorKey, "Text color") } }
            TextLook(prefix)
            Position(prefix)
        }
    }

    @Composable
    private fun TextLook(prefix: String, boldByDefault: Boolean = false) {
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
    }

    @Composable
    private fun MoreTab() {
        Section("Card") {
            Toggle("hideButton", "Hide Update button", "Remove the button on the card", Icons.Rounded.Close)
            Reveal(!bool("hideButton")) {
                Item {
                    Input("buttonText", "Button text (empty = original)")
                    ColorChoice("buttonColor", "Button color")
                }
                TextLook("button", true)
                Position("button")
            }
        }
        Section("Extra text") {
            Item {
                Input("extraText", "Any text, like your nickname")
                ColorField("extraColor", "Extra text color")
            }
            Reveal(str("extraText").isNotEmpty()) {
                TextLook("extra", true)
                Position("extra")
            }
        }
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
    private fun ColorChoice(key: String, label: String) {
        val follow = str(key) == "auto"
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Match banner color", Modifier.weight(1f))
            Switch(follow, { put(key, if (follow) "" else "auto") })
        }
        Reveal(!follow) { ColorField(key, label) }
    }

    @Composable
    private fun Slideshow() {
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

    private fun Modifier.anchored(key: String, left: Int?, top: Int, scale: Float): Modifier {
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
    private val variant by lazy {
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

    private fun load(name: String, custom: Boolean, fallback: String): Bitmap? = runCatching {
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
    private fun BannerImage(picture: Drawable) {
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

    // Everything is flattened first and the corners are cut once, so nothing under the scrim bleeds through the edge
    private fun Modifier.smoothCorners(radius: Dp) = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius.toPx())))
            }
            drawPath(outside, Color.Black, blendMode = BlendMode.Clear)
        }

    private fun color(key: String): Color? = str(key).takeIf { it.isNotBlank() }?.let {
        runCatching { Color(android.graphics.Color.parseColor("#" + it.removePrefix("#"))) }.getOrNull()
    }

    private fun Modifier.cropGesture(width: Int, height: Int): Modifier {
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

    private fun fontStyleOf(bold: Boolean, italic: Boolean) =
        (if (bold) android.graphics.Typeface.BOLD else 0) or (if (italic) android.graphics.Typeface.ITALIC else 0)

    // A picked font gets bold and italic from the typeface itself, the default one from the Text parameters
    private fun familyOf(base: android.graphics.Typeface?, prefix: String, boldByDefault: Boolean = false): FontFamily {
        if (base == null) return FontFamily.Default
        val style = fontStyleOf(bool("${prefix}Bold", boldByDefault), bool("${prefix}Italic"))
        return FontFamily(android.graphics.Typeface.create(base, style))
    }

    // Drawn in the card's own coordinates (316dp wide), then scaled
    @Composable
    private fun Preview() {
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
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = int("scrim") / 100f), Color.Transparent))))
                    val shadow = if (bool("shadow")) TextStyle(shadow = Shadow(Color(0xB0000000), Offset(0f, LocalDensity.current.density), 4 * LocalDensity.current.density))
                    else TextStyle()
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
                                .size(w.dp, h.dp).draggable("logo", logoScale),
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
                            style = LocalTextStyle.current.merge(shadow),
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
                                fontFamily = familyOf(face, spot), style = LocalTextStyle.current.merge(shadow), maxLines = 1)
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
                        )
                    }
                    if (str("extraText").isNotEmpty()) {
                        Text(
                            str("extraText"),
                            Modifier.fillMaxSize().anchored("extra", 16, 16, int("extraScale", 100) / 100f)
                                .alpha(int("extraAlpha", 100) / 100f),
                            color = color("extraColor") ?: Color.White,
                            fontSize = 14.sp, fontWeight = if (bool("extraBold", true)) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (bool("extraItalic")) FontStyle.Italic else null,
                            fontFamily = familyOf(face, "extra", true),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Item(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
        Surface(Modifier.fillMaxWidth(), RoundedCornerShape(4.dp), MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                Modifier.clickable(enabled = onClick != null) { onClick?.invoke() }.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }

    @Composable
    private fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            labels.forEachIndexed { i, label ->
                ToggleButton(
                    checked = selected == i,
                    onCheckedChange = { onSelect(i) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.toggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) { Text(label, maxLines = 1) }
            }
        }
    }

    @Composable
    private fun Step(sign: String, enabled: Boolean, description: String, onClick: () -> Unit) {
        FilledTonalIconButton(onClick, Modifier.size(36.dp).semantics { contentDescription = description }, enabled = enabled) {
            Text(sign, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun Range(key: String, label: String, default: Int, range: ClosedFloatingPointRange<Float>) {
        val value = int(key, default)
        val s = MaterialTheme.colorScheme
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                // Sits beside the value, so showing it never moves the slider under the finger
                AnimatedVisibility(value != default, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    IconButton({ put(key, default) }, Modifier.padding(end = 4.dp).size(32.dp)) {
                        Icon(Icons.Rounded.Refresh, "Reset $label", Modifier.size(20.dp), s.primary)
                    }
                }
                Text("$value", Modifier.background(s.secondaryContainer, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                    s.onSecondaryContainer, style = MaterialTheme.typography.labelLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Step("−", value > range.start, "Decrease $label") { put(key, value - 1) }
                Slider(value.toFloat(), { put(key, it.toInt()) }, Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = range)
                Step("+", value < range.endInclusive, "Increase $label") { put(key, value + 1) }
            }
        }
    }

    @Composable
    private fun Position(prefix: String) {
        Item {
            Range("${prefix}Scale", "Size (%)", 100, 50f..200f)
            Text("Anchor", fontWeight = FontWeight.SemiBold)
            Segments(listOf("Stock", "Center", "Right"), int("${prefix}AnchorX")) { put("${prefix}AnchorX", it) }
            Segments(listOf("Stock", "Middle", "Bottom"), int("${prefix}AnchorY")) { put("${prefix}AnchorY", it) }
            Range("${prefix}X", "Horizontal offset", 0, -250f..250f)
            Range("${prefix}Y", "Vertical offset", 0, -250f..250f)
            FilledTonalButton({ put("${prefix}X", 0); put("${prefix}Y", 0); put("${prefix}Scale", 100); put("${prefix}AnchorX", 0); put("${prefix}AnchorY", 0) }) {
                Text("Reset position and size")
            }
        }
    }

    @Composable
    private fun Input(key: String, label: String) {
        OutlinedTextField(str(key), { put(key, it) }, Modifier.fillMaxWidth(),
            label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.large)
    }

    @Composable
    private fun ColorField(key: String, label: String) {
        val current = str(key)
        Text(label, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            listOf("", "FFFFFF", "000000", "FF80AB", "B388FF", "82B1FF", "69F0AE", "FFD740", "FF8A65").forEach { hex ->
                val fill = if (hex.isEmpty()) MaterialTheme.colorScheme.surfaceContainerHighest
                else Color(android.graphics.Color.parseColor("#$hex"))
                val on = current.equals(hex, true)
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(fill)
                        .border(
                            if (on) 3.dp else 1.dp,
                            if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        )
                        .clickable { put(key, hex) },
                    Alignment.Center,
                ) { if (hex.isEmpty()) Text("A") }
            }
        }
        Input(key, "Hex")
    }

    @Composable
    private fun SwitchItem(icon: ImageVector, title: String, subtitle: String, checked: Boolean, toggle: () -> Unit) {
        Item(onClick = toggle) {
            Header(icon, title, subtitle) {
                Switch(checked, { toggle() }, thumbContent = {
                    Icon(if (checked) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(16.dp))
                })
            }
        }
    }

    @Composable
    private fun Toggle(key: String, title: String, subtitle: String, icon: ImageVector) {
        val value = bool(key)
        SwitchItem(icon, title, subtitle, value) { put(key, !value) }
    }

    @Composable
    private fun Picker(
        name: String,
        label: String,
        hint: String,
        mime: String = "image/*",
        valid: (File) -> Boolean = { true },
        onDone: () -> Unit,
    ) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                val tmp = File(cacheDir, name)
                val ok = runCatching {
                    contentResolver.openInputStream(uri)!!.use { input ->
                        tmp.outputStream().use { input.copyTo(it) }
                    }
                    valid(tmp).also { if (it) tmp.copyTo(File(filesDir, name), overwrite = true) }
                }.getOrDefault(false)
                tmp.delete()
                if (ok) {
                    onDone()
                    images++
                } else toast("Invalid file")
            }
        }
        Item(onClick = { launcher.launch(mime) }) {
            Header(Icons.Rounded.Add, label, hint)
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun typeface(file: File) = runCatching { android.graphics.Typeface.Builder(file).build() }.getOrNull()

    @Composable
    private fun FontSection() {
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
    private fun ResetItem() {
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
                    assets.forEach { File(filesDir, it).delete() }
                    rev++
                    images++
                    toast("Reset done, restart Settings")
                }) { Text("Reset") }
            },
            dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
        )
    }

    @Composable
    private fun BackupSection() {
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
    private fun Presets() {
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

    private val assets = listOf("bg", "bg_night", "logo", "font", "logoFont") + (0 until 20).map { "slide_$it" }

    private fun backup(uri: android.net.Uri) {
        ZipOutputStream(contentResolver.openOutputStream(uri, "wt")!!).use { zip ->
            zip.putNextEntry(ZipEntry("config.json"))
            zip.write(JSONObject(prefs.all).toString().toByteArray())
            assets.map { File(filesDir, it) }.filter { it.exists() }.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zip) }
            }
        }
    }

    private fun restore(uri: android.net.Uri) {
        val dir = File(cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        ZipInputStream(contentResolver.openInputStream(uri)!!).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (entry.name == "config.json" || entry.name in assets) {
                    File(dir, entry.name).outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val json = JSONObject(File(dir, "config.json").readText())
        assets.forEach { name ->
            File(dir, name).takeIf { it.exists() }?.copyTo(File(filesDir, name), overwrite = true)
        }
        prefs.edit().clear().apply()
        history.clear()
        json.keys().forEach { put(it, json.get(it)) }
        rev++
        images++
        dir.deleteRecursively()
    }

    private fun restartSettings() {
        val ok = runCatching {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.android.settings")).waitFor() == 0
        }.getOrDefault(false)
        Toast.makeText(this, if (ok) "Settings restarted" else "Failed, check root access", Toast.LENGTH_SHORT).show()
    }
}
