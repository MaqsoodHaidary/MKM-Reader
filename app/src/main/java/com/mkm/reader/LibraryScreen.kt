@file:OptIn(ExperimentalMaterial3Api::class)

package com.mkm.reader

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun decodeSampled(path: String, target: Int): android.graphics.Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    var s = 1
    while (o.outWidth / (s * 2) >= target) s *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
}

@Composable
fun LibraryScreen(onOpen: (Long) -> Unit) {
    val db = Services.db
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val books = remember(db.rev) { db.books() }
    var importing by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Book?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            val ok = withContext(Dispatchers.IO) { importEpub(ctx, uri) }
            importing = false
            db.bump()
            if (!ok) Toast.makeText(ctx, "Could not open this EPUB file", Toast.LENGTH_LONG).show()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(
                "MKM Reader",
                if (books.isEmpty()) "Import an EPUB to start reading" else "${books.size} book(s) in your library",
                Icons.Rounded.AutoStories
            )
            if (books.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(120.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoStories, null, Modifier.size(60.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Your shelf is empty", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tap “Import EPUB”, pick a book, then tap any word to see its meaning.",
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(books, key = { it.id }) { b -> BookCard(b, { onOpen(b.id) }, { toDelete = b }) }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { if (!importing) picker.launch(arrayOf("application/epub+zip", "application/octet-stream", "*/*")) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text(if (importing) "Importing…" else "Import EPUB") }
        )
    }

    toDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Remove book?") },
            text = { Text("“${b.title}” will be removed from your library. Your word lists are kept.") },
            confirmButton = { TextButton(onClick = { db.deleteBook(b.id); toDelete = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BookCard(b: Book, onClick: () -> Unit, onDelete: () -> Unit) {
    val palette = listOf(
        Color(0xFF6C4DD8) to Color(0xFFD81B76), Color(0xFF00897B) to Color(0xFF1E6FD9),
        Color(0xFFE2572B) to Color(0xFFD81B76), Color(0xFF1E6FD9) to Color(0xFF6C4DD8)
    )
    val pair = palette[(b.id % palette.size).toInt()]
    val bmp = remember(b.cover) { b.cover?.let { decodeSampled(it, 400) }?.asImageBitmap() }
    val frac = if (b.chapter == 0 && b.scroll == 0) 0f else ((b.chapter + 1f) / maxOf(1, b.chapters)).coerceIn(0f, 1f)
    Card(onClick = onClick, shape = RoundedCornerShape(20.dp), elevation = CardDefaults.cardElevation(4.dp)) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(0.72f)) {
                if (bmp != null) {
                    Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Box(
                        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(pair.first, pair.second))),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.AutoStories, null, Modifier.size(56.dp), tint = Color.White.copy(alpha = 0.9f)) }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(32.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) { Icon(Icons.Rounded.Delete, "Remove", Modifier.size(18.dp), tint = Color.White) }
            }
            Column(Modifier.padding(12.dp)) {
                Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (b.author.isNotBlank()) Text(
                    b.author, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
                Spacer(Modifier.height(4.dp))
                Text("${(frac * 100).toInt()}% read", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
