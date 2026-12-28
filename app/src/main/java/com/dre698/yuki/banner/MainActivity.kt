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
import androidx.compose.ui.Modifier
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
import java.io.File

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
                Segments(listOf("Banner", "Logo", "Versi", "Lainnya"), tab) { tab = it }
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
                                Toggle("hideButton", "Sembunyikan tombol Update")
                                Toggle("hideTips", "Sembunyikan \"New version found\"")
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
        Picker("bg", "Pilih gambar", "Dari galeri") { put("customBg", true) }
        if (bool("customBg")) Item(onClick = { put("customBg", false); images++ }) { Text("Pakai gambar bawaan") }
        Item {
            Text("Tinggi banner")
            Segments(listOf("Auto", "Bawaan", "Manual"), int("heightMode")) { put("heightMode", it) }
            if (int("heightMode") == 2) Range("height", "Tinggi", 178, 100f..320f)
        }
        Item {
            Range("light", "Gelap / terang", 0, -100f..100f)
            Range("opacity", "Opacity", 100, 0f..100f)
        }
    }

    @Composable
    private fun LogoTab() {
        val mode = int("logoMode")
        Item { Segments(listOf("XOS", "Teks", "PNG", "Off"), mode) { put("logoMode", it) } }
        if (mode == 1) Item { Input("logoText", "Teks logo") }
        if (mode == 2) Picker("logo", "Pilih PNG", "Disarankan rasio 8:3") {}
        if (mode < 2) {
            val follow = str("logoColor") == "auto"
            val toggle = { put("logoColor", if (follow) "" else "auto") }
            Item(onClick = toggle) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Warna ikut banner", Modifier.weight(1f))
                    Switch(follow, { toggle() })
                }
            }
            if (!follow) Item { ColorField("logoColor", "Warna logo") }
        }
        if (mode != 3) Position("logo")
    }

    @Composable
    private fun VersionTab() {
        Toggle("hideVersion", "Sembunyikan versi")
        Item { Input("version", "Teks versi (kosong = asli)") }
        Item { ColorField("textColor", "Warna teks") }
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

    // Digambar pada koordinat asli kartu (lebar 316dp) lalu diskalakan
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
            // tinggi dibatasi supaya kontrol tetap kelihatan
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
                            alpha = int("opacity", 100) / 100f,
                            colorFilter = if (light == 0) null else ColorFilter.tint(
                                (if (light > 0) Color.White else Color.Black).copy(alpha = kotlin.math.abs(light) / 100f),
                                BlendMode.SrcAtop,
                            ),
                        )
                    }
                    val auto = remember(bg) { bg?.let { Color(bannerColor(it)) } }
                    val tint = if (str("logoColor") == "auto") auto else color("logoColor")
                    val logoAt = Modifier.offset((10 + int("logoX")).dp, (18 + int("logoY")).dp).size(128.dp, 48.dp)
                    if (mode == 1) {
                        Text(str("logoText"), logoAt, color = tint ?: Color.White,
                            fontSize = 36.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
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
                            color = textColor, fontSize = 12.sp)
                    }
                    if (!bool("hideTips")) {
                        Text("● New version found", Modifier.offset(22.dp, 95.dp),
                            color = textColor.copy(alpha = .7f), fontSize = 12.sp)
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
            Range("${prefix}X", "Geser horizontal", 0, -50f..250f)
            Range("${prefix}Y", "Geser vertikal", 0, -100f..250f)
            OutlinedButton({ put("${prefix}X", 0); put("${prefix}Y", 0) }) { Text("Reset posisi") }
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
    private fun Picker(name: String, label: String, hint: String, onDone: () -> Unit) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                contentResolver.openInputStream(uri)?.use { input ->
                    File(filesDir, name).outputStream().use { input.copyTo(it) }
                }
                onDone()
                images++
            }
        }
        Item(onClick = { launcher.launch("image/*") }) {
            Text(label, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @Composable
    private fun Debug() {
        val info = remember {
            val file = File(dataDir, "shared_prefs/cfg.xml")
            val read = runCatching { "${file.readText().length} karakter" }.getOrElse { it.toString() }
            listOf(
                "uid=${android.os.Process.myUid()} pid=${android.os.Process.myPid()}",
                "dir=$dataDir",
                "cfg ada=${file.exists()} ukuran=${file.length()}",
                "baca=$read",
                "keys=${prefs.all.keys.sorted()}",
                "bg=${File(filesDir, "bg").length()}",
            ).joinToString("\n")
        }
        Item { Text(info, fontSize = 12.sp) }
    }

    private fun restartSettings() {
        val ok = runCatching {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.android.settings")).waitFor() == 0
        }.getOrDefault(false)
        Toast.makeText(this, if (ok) "Settings direstart" else "Gagal, cek izin root", Toast.LENGTH_SHORT).show()
    }
}
