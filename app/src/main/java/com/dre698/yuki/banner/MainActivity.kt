@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import android.net.Uri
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import java.io.File

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("cfg", 0) }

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
        Scaffold(topBar = { TopAppBar(title = { Text("YukiBanner") }) }) { pad ->
            Column(
                Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Section("Banner") {
                    Picker("bg", "Pilih gambar") { prefs.edit().putBoolean("customBg", true).apply() }
                    TextButton({ prefs.edit().putBoolean("customBg", false).apply() }) { Text("Pakai gambar bawaan") }
                    val mode = Choice("heightMode", listOf("Auto", "Bawaan", "Manual"))
                    if (mode == 2) Range("height", "Tinggi (dp)", 178, 100f..320f)
                    Range("light", "Gelap / terang", 0, -100f..100f)
                    Range("opacity", "Opacity", 100, 0f..100f)
                }
                Section("Logo") {
                    val mode = Choice("logoMode", listOf("XOS", "Teks", "PNG", "Off"))
                    if (mode == 1) Input("logoText", "Teks logo")
                    if (mode == 2) Picker("logo", "Pilih PNG") {}
                    if (mode < 2) ColorField("logoColor", "Warna logo (hex)")
                    if (mode != 3) Position("logo")
                }
                Section("Teks") {
                    Toggle("hideVersion", "Sembunyikan versi")
                    Input("version", "Teks versi (kosong = asli)")
                    Position("version")
                    ColorField("textColor", "Warna teks (hex)")
                    Toggle("hideButton", "Sembunyikan tombol Update")
                    Toggle("hideTips", "Sembunyikan \"New version found\"")
                }
                Button(onClick = ::restartSettings, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Restart Settings")
                }
            }
        }
    }

    @Composable
    private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
                content()
            }
        }
    }

    @Composable
    private fun Choice(key: String, labels: List<String>): Int {
        var value by remember { mutableIntStateOf(prefs.getInt(key, 0)) }
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            labels.forEachIndexed { i, label ->
                ToggleButton(
                    checked = value == i,
                    onCheckedChange = { value = i; prefs.edit().putInt(key, i).apply() },
                    modifier = Modifier.weight(1f),
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                ) { Text(label) }
            }
        }
        return value
    }

    @Composable
    private fun Range(key: String, label: String, default: Int, range: ClosedFloatingPointRange<Float>) {
        var value by remember { mutableIntStateOf(prefs.getInt(key, default)) }
        Text("$label: $value")
        Slider(value.toFloat(), { value = it.toInt(); prefs.edit().putInt(key, value).apply() }, valueRange = range)
    }

    @Composable
    private fun Position(prefix: String) {
        var reset by remember { mutableIntStateOf(0) }
        key(reset) {
            Range("${prefix}X", "Geser horizontal (dp)", 0, -50f..250f)
            Range("${prefix}Y", "Geser vertikal (dp)", 0, -100f..250f)
        }
        TextButton({
            prefs.edit().remove("${prefix}X").remove("${prefix}Y").apply()
            reset++
        }) { Text("Reset posisi") }
    }

    @Composable
    private fun Input(key: String, label: String) {
        var value by remember { mutableStateOf(prefs.getString(key, "")!!) }
        OutlinedTextField(value, { value = it; prefs.edit().putString(key, it).apply() },
            Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
    }

    @Composable
    private fun ColorField(key: String, label: String) {
        var value by remember { mutableStateOf(prefs.getString(key, "")!!) }
        fun save(v: String) { value = v; prefs.edit().putString(key, v).apply() }
        OutlinedTextField(value, ::save, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("FFFFFF", "000000", "FF80AB", "82B1FF", "69F0AE", "FFD740").forEach { hex ->
                Box(
                    Modifier.size(36.dp)
                        .background(Color(android.graphics.Color.parseColor("#$hex")), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { save(hex) },
                )
            }
        }
        TextButton({ save("") }) { Text("Reset warna") }
    }

    @Composable
    private fun Toggle(key: String, label: String) {
        var value by remember { mutableStateOf(prefs.getBoolean(key, false)) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(label, Modifier.weight(1f))
            Switch(value, { value = it; prefs.edit().putBoolean(key, it).apply() })
        }
    }

    @Composable
    private fun Picker(name: String, label: String, onDone: () -> Unit) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                contentResolver.openInputStream(uri)?.use { input ->
                    File(filesDir, name).outputStream().use { input.copyTo(it) }
                }
                onDone()
                Toast.makeText(this, "Tersimpan", Toast.LENGTH_SHORT).show()
            }
        }
        FilledTonalButton({ launcher.launch("image/*") }) { Text(label) }
    }

    private fun restartSettings() {
        val ok = runCatching {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.android.settings")).waitFor() == 0
        }.getOrDefault(false)
        Toast.makeText(this, if (ok) "Settings direstart" else "Gagal, cek izin root", Toast.LENGTH_SHORT).show()
    }
}
