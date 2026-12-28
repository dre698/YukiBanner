@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dre698.yuki.banner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File

// Options that depend on a switch slide open instead of popping in
@Composable
internal fun MainActivity.Reveal(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}

@Composable
internal fun MainActivity.Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
        MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp), content = content)
}

@Composable
internal fun MainActivity.Header(icon: ImageVector, title: String, subtitle: String, trailing: @Composable () -> Unit = {}) {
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
internal fun MainActivity.ColorChoice(key: String, label: String) {
    val follow = str(key) == "auto"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Match banner color", Modifier.weight(1f))
        Switch(follow, { put(key, if (follow) "" else "auto") })
    }
    Reveal(!follow) { ColorField(key, label) }
}

@Composable
internal fun MainActivity.Item(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(4.dp), MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.clickable(enabled = onClick != null) { onClick?.invoke() }.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
internal fun MainActivity.Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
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
internal fun MainActivity.Step(sign: String, enabled: Boolean, description: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, Modifier.size(36.dp).semantics { contentDescription = description }, enabled = enabled) {
        Text(sign, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun MainActivity.Range(key: String, label: String, default: Int, range: ClosedFloatingPointRange<Float>) {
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
internal fun MainActivity.Position(prefix: String) {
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
internal fun MainActivity.Input(key: String, label: String) {
    OutlinedTextField(str(key), { put(key, it) }, Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.large)
}

@Composable
internal fun MainActivity.ColorField(key: String, label: String) {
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
internal fun MainActivity.SwitchItem(icon: ImageVector, title: String, subtitle: String, checked: Boolean, toggle: () -> Unit) {
    Item(onClick = toggle) {
        Header(icon, title, subtitle) {
            Switch(checked, { toggle() }, thumbContent = {
                Icon(if (checked) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(16.dp))
            })
        }
    }
}

@Composable
internal fun MainActivity.Toggle(key: String, title: String, subtitle: String, icon: ImageVector) {
    val value = bool(key)
    SwitchItem(icon, title, subtitle, value) { put(key, !value) }
}

@Composable
internal fun MainActivity.Picker(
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
