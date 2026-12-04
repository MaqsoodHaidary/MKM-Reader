@file:OptIn(ExperimentalMaterial3Api::class)

package com.mkm.reader

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val s = Services.settings
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader("Settings", "Make reading yours", Icons.Rounded.Tune)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionCard("Appearance", Icons.Rounded.Palette) {
                Text("App theme", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("System", "Light", "Dark").forEachIndexed { i, n ->
                        FilterChip(selected = s.themeMode == i, onClick = { s.chooseTheme(i) }, label = { Text(n) },
                            leadingIcon = if (s.themeMode == i) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Accent color", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AccentColors.forEachIndexed { i, c ->
                        ColorDot(c, AccentNames[i], s.accent == i) { s.chooseAccent(i) }
                    }
                }
            }
            SectionCard("Reading", Icons.Rounded.MenuBook) { ReaderOptionsPanel() }
            SectionCard("Read aloud", Icons.Rounded.Headphones) {
                SliderRow(Icons.Rounded.Speed, "Speed", s.ttsRate, 0.5f..2f, "${"%.1f".format(s.ttsRate)}×") { s.chooseRate(it) }
                SliderRow(Icons.Rounded.GraphicEq, "Pitch", s.ttsPitch, 0.5f..2f, "${"%.1f".format(s.ttsPitch)}") { s.choosePitch(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = { Services.tts.speak("Hello! This is how MKM Reader will sound.", s.ttsRate, s.ttsPitch) }) {
                        Icon(Icons.Rounded.VolumeUp, null); Spacer(Modifier.width(6.dp)); Text("Test voice")
                    }
                    OutlinedButton(onClick = {
                        try {
                            ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "Open Settings › Accessibility › Text-to-speech", Toast.LENGTH_LONG).show()
                        }
                    }) { Icon(Icons.Rounded.Settings, null); Spacer(Modifier.width(6.dp)); Text("Voice & language") }
                }
            }
            SectionCard("About", Icons.Rounded.Info) {
                Text("MKM Reader 1.0", fontWeight = FontWeight.Bold)
                Text(
                    "Tap any word while reading to see its Persian meaning from the built-in offline dictionary.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun ReaderOptionsPanel() {
    val s = Services.settings
    val paper = Papers[s.paper]
    val family = when (s.font) {
        0 -> FontFamily.Serif
        2 -> FontFamily.Monospace
        3 -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // live preview
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(paper.bg).padding(s.margin.dp.coerceAtMost(28.dp) + 4.dp)) {
            Text(
                "The quick brown fox jumps over the lazy dog. Tap any word to see its meaning.",
                color = paper.fg,
                style = TextStyle(
                    fontFamily = family, fontSize = s.fontSize.sp, lineHeight = (s.fontSize * s.lineHeight).sp,
                    textAlign = if (s.justify) TextAlign.Justify else TextAlign.Start
                )
            )
        }
        Text("Page color", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Papers.forEachIndexed { i, p -> ColorDot(p.bg, p.name, s.paper == i) { s.choosePaper(i) } }
        }
        Text("Font", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fonts.forEachIndexed { i, f ->
                FilterChip(selected = s.font == i, onClick = { s.chooseFont(i) }, label = { Text(f.first) })
            }
        }
        SliderRow(Icons.Rounded.FormatSize, "Text size", s.fontSize, 13f..34f, "${s.fontSize.roundToInt()} pt") { s.chooseSize(it) }
        SliderRow(Icons.Rounded.FormatLineSpacing, "Line spacing", s.lineHeight, 1.2f..2.3f, "${"%.1f".format(s.lineHeight)}×") { s.chooseLine(it) }
        SliderRow(Icons.Rounded.Tune, "Side margins", s.margin.toFloat(), 4f..48f, "${s.margin}") { s.chooseMargin(it.roundToInt()) }
        SwitchRow(Icons.Rounded.FormatAlignJustify, "Justify text", s.justify) { s.chooseJustify(it) }
        SwitchRow(Icons.Rounded.Highlight, "Highlight words to review", s.highlight) { s.chooseHighlight(it) }
        SwitchRow(Icons.Rounded.Visibility, "Keep screen on while reading", s.keepOn) { s.chooseKeepOn(it) }
    }
}

@Composable
private fun SectionCard(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun ColorDot(color: Color, name: String, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(color)
                .border(
                    BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    CircleShape
                )
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(Icons.Rounded.Check, null, tint = if (color.red * 0.3f + color.green * 0.6f + color.blue * 0.1f > 0.55f) Color.Black else Color.White)
        }
        Spacer(Modifier.height(4.dp))
        Text(name, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SliderRow(icon: ImageVector, label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(valueText, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
