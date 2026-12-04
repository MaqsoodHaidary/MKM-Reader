@file:OptIn(ExperimentalMaterial3Api::class)

package com.mkm.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val Red = Color(0xFFE2572B)
private val Green = Color(0xFF2E9E4F)
private val Blue = Color(0xFF1E6FD9)
private val Amber = Color(0xFFF2A100)

@Composable
fun ReviewScreen() {
    val db = Services.db
    val stats = remember(db.rev) { db.stats() }
    val words = remember(db.rev) { db.unknownWords() }
    var session by remember { mutableStateOf<List<WordRow>?>(null) }

    val s = session
    if (s != null) {
        FlashSession(s) { session = null }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            val total = stats.known + stats.unknown
            val frac = if (total == 0) 0f else stats.known.toFloat() / total
            HeroHeader("Word Review", "Your vocabulary progress", Icons.Rounded.Insights) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(frac, "${(frac * 100).toInt()}%")
                    Spacer(Modifier.width(20.dp))
                    Column {
                        Text("${stats.unknown}", color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        Text("words still to learn", color = Color.White.copy(alpha = 0.9f))
                        Spacer(Modifier.height(6.dp))
                        Text("${stats.known} mastered", color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(Modifier.weight(1f), Icons.Rounded.Close, Red, "${stats.unknown}", "Don't know")
                    StatTile(Modifier.weight(1f), Icons.Rounded.Check, Green, "${stats.known}", "Known")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(Modifier.weight(1f), Icons.Rounded.Refresh, Blue, "${stats.reviews}", "Total reviews")
                    StatTile(Modifier.weight(1f), Icons.Rounded.Today, Amber, "${stats.today}", "Reviewed today")
                }
                StreakCard(stats.streak)
                WeekChart(stats.week)
                Button(
                    onClick = { session = words.shuffled() },
                    enabled = words.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(Icons.Rounded.School, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (words.isEmpty()) "No words to review yet" else "Start review (${words.size} words)", fontWeight = FontWeight.Bold)
                }
                Text("Words to learn", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                if (words.isEmpty()) {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.AutoStories, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "While reading, tap a word and choose “I don't know” to collect it here.",
                                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        items(words, key = { it.word }) { w ->
            WordItem(w, onKnown = { db.setWord(w.word, 1, w.meaning) }, onDelete = { db.removeWord(w.word) })
        }
    }
}

@Composable
private fun Ring(progress: Float, label: String) {
    val anim by animateFloatAsState(progress, tween(900), label = "ring")
    Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 14.dp.toPx()
            val tl = Offset(sw / 2, sw / 2)
            val sz = Size(size.width - sw, size.height - sw)
            drawArc(Color.White.copy(alpha = 0.25f), -90f, 360f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(Color.White, -90f, 360f * anim, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("known", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StatTile(modifier: Modifier, icon: ImageVector, tint: Color, value: String, label: String) {
    Card(modifier, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint)
            }
            Spacer(Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StreakCard(streak: Int) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Amber.copy(alpha = 0.16f))) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(36.dp), tint = Amber)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(if (streak == 0) "No streak yet" else "$streak day streak", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Review a few words every day to keep it going.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WeekChart(week: List<Pair<String, Int>>) {
    val max = maxOf(1, week.maxOf { it.second })
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Insights, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Words reviewed this week", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                week.forEach { (day, n) ->
                    val h by animateDpAsState(maxOf(6f, 96f * n / max).dp, tween(700), label = "bar")
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$n", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.width(26.dp).height(h).clip(RoundedCornerShape(10.dp))
                                .background(if (n > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(day, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun WordItem(w: WordRow, onKnown: () -> Unit, onDelete: () -> Unit) {
    Card(
        Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.word, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                if (w.meaning.isNotBlank()) Text(
                    w.meaning, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onKnown) { Icon(Icons.Rounded.Check, "I know it now", tint = Green) }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun FlashSession(words: List<WordRow>, onExit: () -> Unit) {
    val db = Services.db
    val tts = Services.tts
    var idx by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    var learned by remember { mutableIntStateOf(0) }
    var again by remember { mutableIntStateOf(0) }
    val rot by animateFloatAsState(if (flipped) 180f else 0f, tween(450), label = "flip")
    BackHandler { onExit() }

    Column(Modifier.fillMaxSize()) {
        HeroHeader("Review session", if (idx < words.size) "Card ${idx + 1} of ${words.size}" else "Finished", Icons.Rounded.School)
        Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (idx >= words.size) {
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.EmojiEvents, null, Modifier.size(84.dp), tint = Amber)
                Spacer(Modifier.height(12.dp))
                Text("Nice work!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("$learned learned · $again to practise again", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Button(onClick = onExit, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) { Text("Done") }
            } else {
                val w = words[idx]
                LinearProgressIndicator(progress = { idx.toFloat() / words.size }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .graphicsLayer { rotationY = rot; cameraDistance = 14f * density }
                        .clip(RoundedCornerShape(28.dp))
                        .background(if (rot <= 90f) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer)
                        .clickable { flipped = !flipped },
                    contentAlignment = Alignment.Center
                ) {
                    if (rot <= 90f) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Text(w.word, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            FilledTonalIconButton(onClick = { tts.speakWord(w.word) }) { Icon(Icons.Rounded.VolumeUp, "Pronounce") }
                            Spacer(Modifier.height(16.dp))
                            Text("Tap the card to reveal the meaning", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Box(Modifier.graphicsLayer { rotationY = 180f }.padding(24.dp)) {
                            Text(
                                w.meaning.ifBlank { "No translation saved." },
                                style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { db.recordReview(w.word, false); again++; flipped = false; idx++ },
                        enabled = flipped, modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White)
                    ) { Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Still learning") }
                    Button(
                        onClick = { db.recordReview(w.word, true); learned++; flipped = false; idx++ },
                        enabled = flipped, modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White)
                    ) { Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(6.dp)); Text("I know it") }
                }
                TextButton(onClick = onExit) { Text("End session") }
            }
        }
    }
}
