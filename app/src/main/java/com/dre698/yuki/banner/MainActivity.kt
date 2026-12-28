@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    private fun int(k: String, d: Int = 0): Int { rev; return prefs.getInt(k, d) }
    private fun bool(k: String): Boolean { rev; return prefs.getBoolean(k, false) }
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
            val scheme = rememberDynamicColorScheme(
                seedColor = colorResource(android.R.color.system_accent1_500),
                isDark = isSystemInDarkTheme(),
                style = PaletteStyle.Expressive,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
            MaterialExpressiveTheme(colorScheme = scheme) { Screen() }
        }
    }

    @Composable
    private fun Screen() {
        var tab by remember { mutableIntStateOf(0) }
        val bar = MaterialTheme.colorScheme.surfaceContainer
        Scaffold(
            containerColor = bar,
            topBar = {
                TopAppBar(
                    title = { Text("YukiBanner", style = MaterialTheme.typography.headlineMediumEmphasized) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = bar),
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(onClick = ::restartSettings) { Text("Restart Settings") }
            },
        ) { pad ->
            Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
                Preview()
                Spacer(Modifier.height(12.dp))
                Segments(listOf("Banner", "Logo", "Version", "More"), tab) { tab = it }
                Spacer(Modifier.height(12.dp))
                key(tab) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(24.dp)),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        when (tab) {
                            0 -> BannerTab()
                            1 -> LogoTab()
                            2 -> VersionTab()
                            else -> {
                                Toggle("hideButton", "Hide Update button")
                                Toggle("hideTips", "Hide \"New version found\"")
                                FontSection()
                                BackupSection()
                                Debug()
                            }
                        }
                        Spacer(Modifier.height(96.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun BannerTab() {
        Picker("bg", "Choose image", "From gallery") { put("customBg", true) }
        if (bool("customBg")) Item(onClick = { put("customBg", false); images++ }) { Text("Use default image") }
        Item {
            Text("Banner height")
            Segments(listOf("Auto", "Default", "Manual"), int("heightMode")) { put("heightMode", it) }
            if (int("heightMode") == 2) Range("height", "Height", 178, 100f..320f)
        }
        Item {
            Range("cropX", "Crop horizontal (%)", 50, 0f..100f)
            Range("cropY", "Crop vertical (%)", 50, 0f..100f)
        }
        Item {
            Range("light", "Darken / lighten", 0, -100f..100f)
            Range("opacity", "Opacity", 100, 0f..100f)
        }
    }

    @Composable
    private fun LogoTab() {
        val mode = int("logoMode")
        Item { Segments(listOf("XOS", "Text", "PNG", "Off"), mode) { put("logoMode", it) } }
        if (mode == 1) Item { Input("logoText", "Logo text") }
        if (mode == 2) Picker("logo", "Choose PNG", "Recommended ratio 8:3") {}
        if (mode < 2) {
            val follow = str("logoColor") == "auto"
            val toggle = { put("logoColor", if (follow) "" else "auto") }
            Item(onClick = toggle) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Match banner color", Modifier.weight(1f))
                    Switch(follow, { toggle() })
                }
            }
            if (!follow) Item { ColorField("logoColor", "Logo color") }
        }
        if (mode != 3) Position("logo")
    }

    @Composable
    private fun VersionTab() {
        Toggle("hideVersion", "Hide version")
        Item { Input("version", "Version text (empty = original)") }
        Item { ColorField("textColor", "Text color") }
        Position("version")
    }

    private fun load(name: String, custom: Boolean, fallback: String): Bitmap? = runCatching {
        if (custom) {
            BitmapFactory.decodeFile(File(filesDir, name).path)
        } else {
            val res = createPackageContext("com.android.settings", 0).resources
            val d = res.getDrawable(res.getIdentifier(fallback, "drawable", "com.android.settings"), null)
            Bitmap.createBitmap(d.intrinsicWidth, d.intrinsicHeight, Bitmap.Config.ARGB_8888).also {
                d.setBounds(0, 0, it.width, it.height)
                d.draw(Canvas(it))
            }
        }
    }.getOrNull()

    private fun color(key: String): Color? = str(key).takeIf { it.isNotBlank() }?.let {
        runCatching { Color(android.graphics.Color.parseColor("#" + it.removePrefix("#"))) }.getOrNull()
    }

    // Drawn in the card's own coordinates (316dp wide), then scaled
    @Composable
    private fun Preview() {
        val customBg = bool("customBg")
        val mode = int("logoMode")
        val bg = remember(customBg, images) { load("bg", customBg, "tran_bg_os_version") }
        val logo = remember(mode, images) { load("logo", mode == 2, "tran_logo_os") }
        val height = when (int("heightMode")) {
            0 -> bg?.let { 316f * it.height / it.width } ?: 178f
            2 -> int("height", 178).toFloat()
            else -> 129f
        }
        BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
            // cap the height so the controls stay visible
            val scale = minOf(maxWidth / 316.dp, 220f / height)
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density * scale, 1f)) {
                Box(
                    Modifier.size(316.dp, height.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF17C964)),
                ) {
                    val light = int("light")
                    bg?.let {
                        Image(
                            it.asImageBitmap(), null, Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            alignment = BiasAlignment(int("cropX", 50) / 50f - 1f, int("cropY", 50) / 50f - 1f),
                            alpha = int("opacity", 100) / 100f,
                            colorFilter = if (light == 0) null else ColorFilter.tint(
                                (if (light > 0) Color.White else Color.Black).copy(alpha = kotlin.math.abs(light) / 100f),
                                BlendMode.SrcAtop,
                            ),
                        )
                    }
                    val auto = remember(bg) { bg?.let { Color(bannerColor(it)) } }
                    val customFont = bool("customFont")
                    val family = remember(customFont, images) {
                        if (customFont) typeface(File(filesDir, "font"))?.let { FontFamily(it) } else null
                    }
                    val logoScale = int("logoScale", 100) / 100f
                    val tint = if (str("logoColor") == "auto") auto else color("logoColor")
                    val logoAt = Modifier.offset((10 + int("logoX")).dp, (18 + int("logoY")).dp).size(128.dp, 48.dp)
                        .graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                    if (mode == 1) {
                        Text(str("logoText"), logoAt, color = tint ?: Color.White,
                            fontSize = 36.sp, fontWeight = FontWeight.Bold, fontFamily = family, maxLines = 1, softWrap = false)
                    } else if (mode != 3) {
                        logo?.let {
                            Image(
                                it.asImageBitmap(), null, logoAt, alignment = Alignment.TopStart,
                                colorFilter = if (mode == 0 && tint != null) ColorFilter.tint(tint) else null,
                            )
                        }
                    }
                    val textColor = color("textColor") ?: Color.White
                    if (!bool("hideVersion")) {
                        Text(str("version").ifEmpty { "15.1.2" },
                            Modifier.offset((20 + int("versionX")).dp, (79 + int("versionY")).dp),
                            color = textColor, fontSize = (12 * int("versionScale", 100) / 100f).sp, fontFamily = family)
                    }
                    if (!bool("hideTips")) {
                        Text("● New version found", Modifier.offset(22.dp, 95.dp),
                            color = textColor.copy(alpha = .7f), fontSize = 12.sp, fontFamily = family)
                    }
                    if (!bool("hideButton")) {
                        Text(
                            "Update",
                            Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 20.dp)
                                .background(Color.White.copy(alpha = .35f), CircleShape)
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Item(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceBright,
        ) {
            Column(
                Modifier.clickable(enabled = onClick != null) { onClick?.invoke() }.padding(16.dp),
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
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                ) { Text(label, maxLines = 1) }
            }
        }
    }

    @Composable
    private fun Range(key: String, label: String, default: Int, range: ClosedFloatingPointRange<Float>) {
        val value = int(key, default)
        Column {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(label)
                Text("$value", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(value.toFloat(), { put(key, it.toInt()) }, valueRange = range)
        }
    }

    @Composable
    private fun Position(prefix: String) {
        Item {
            Range("${prefix}Scale", "Size (%)", 100, 50f..200f)
            Range("${prefix}X", "Horizontal offset", 0, -50f..250f)
            Range("${prefix}Y", "Vertical offset", 0, -100f..250f)
            OutlinedButton({ put("${prefix}X", 0); put("${prefix}Y", 0); put("${prefix}Scale", 100) }) { Text("Reset position and size") }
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
        Text(label)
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
    private fun Toggle(key: String, label: String) {
        val value = bool(key)
        Item(onClick = { put(key, !value) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f))
                Switch(value, { put(key, it) })
            }
        }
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
            Text(label, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @Composable
    private fun Debug() {
        val info = remember {
            val file = File(dataDir, "shared_prefs/cfg.xml")
            val read = runCatching { "${file.readText().length} chars" }.getOrElse { it.toString() }
            listOf(
                "uid=${android.os.Process.myUid()} pid=${android.os.Process.myPid()}",
                "dir=$dataDir",
                "cfg exists=${file.exists()} size=${file.length()}",
                "read=$read",
                "keys=${prefs.all.keys.sorted()}",
                "bg=${File(filesDir, "bg").length()}",
            ).joinToString("\n")
        }
        Item { Text(info, fontSize = 12.sp) }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun typeface(file: File) = runCatching { android.graphics.Typeface.Builder(file).build() }.getOrNull()

    @Composable
    private fun FontSection() {
        Picker("font", "Choose font", "TTF or OTF, for version and logo text", "*/*", { typeface(it) != null }) {
            put("customFont", true)
        }
        if (bool("customFont")) Item(onClick = { put("customFont", false) }) { Text("Use default font") }
    }

    @Composable
    private fun BackupSection() {
        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) toast(if (runCatching { backup(uri) }.isSuccess) "Backup saved" else "Backup failed")
        }
        val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) toast(if (runCatching { restore(uri) }.isSuccess) "Settings restored" else "Restore failed")
        }
        Item(onClick = { save.launch("yukibanner-backup.zip") }) { Text("Back up settings") }
        Item(onClick = { load.launch(arrayOf("application/zip")) }) { Text("Restore settings") }
    }

    private val assets = listOf("bg", "logo", "font")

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
