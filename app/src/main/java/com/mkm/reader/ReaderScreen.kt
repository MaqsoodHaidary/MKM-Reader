@file:OptIn(ExperimentalMaterial3Api::class)

package com.mkm.reader

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.File

class JsBridge(private val wordCb: (String) -> Unit, private val readyCb: () -> Unit) {
    private val h = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onWord(w: String) { h.post { wordCb(w) } }

    @JavascriptInterface
    fun onReady() { h.post { readyCb() } }
}

private fun injectReader(html: String, json: String): String {
    val block = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"/>" +
        "<script>/*<![CDATA[*/window.__S=$json;/*]]>*/</script>" +
        "<script>/*<![CDATA[*/$READER_JS/*]]>*/</script>"
    val m = Regex("</head>", RegexOption.IGNORE_CASE).find(html)
    if (m != null) return html.substring(0, m.range.first) + block + html.substring(m.range.first)
    val b = Regex("<body[^>]*>", RegexOption.IGNORE_CASE).find(html)
    if (b != null) return html.substring(0, b.range.last + 1) + block + html.substring(b.range.last + 1)
    return block + html
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReaderScreen(bookId: Long, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val db = Services.db
    val st = Services.settings
    val tts = Services.tts

    val book = remember { db.book(bookId) }
    val epub = remember { book?.let { EpubBook.open(File(it.file)) } }
    if (book == null || epub == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val last = epub.spine.size - 1

    var chapter by remember { mutableIntStateOf(book.chapter.coerceIn(0, maxOf(0, last))) }
    var pendingScroll by remember { mutableIntStateOf(book.scroll) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var word by remember { mutableStateOf<String?>(null) }
    var showToc by remember { mutableStateOf(false) }
    var showOpts by remember { mutableStateOf(false) }
    var readAloud by remember { mutableStateOf(false) }
    var readyTick by remember { mutableIntStateOf(0) }

    val json = st.readerJson()
    val jsonRef = remember { arrayOf("") }
    jsonRef[0] = json
    val scrollRef = remember { intArrayOf(book.scroll) }
    val paperBg = Papers[st.paper].bg

    fun label(i: Int) = epub.toc[epub.spine[i]] ?: "Section ${i + 1}"

    fun goTo(i: Int) {
        if (readAloud) { readAloud = false; tts.stop() }
        pendingScroll = 0
        chapter = i.coerceIn(0, last)
    }

    fun speakFromView() {
        val w = web ?: return
        w.evaluateJavascript("window.textFromView&&window.textFromView()") { raw ->
            val text = try { JSONTokener(raw).nextValue() as? String } catch (e: Exception) { null }
            if (text.isNullOrBlank()) {
                if (readAloud) {
                    if (chapter < last) { pendingScroll = 0; chapter += 1 } else readAloud = false
                }
            } else {
                tts.speak(text, st.ttsRate, st.ttsPitch)
            }
        }
    }

    SideEffect {
        tts.onFinished = {
            if (readAloud) {
                if (chapter < last) { pendingScroll = 0; chapter += 1 } else readAloud = false
            }
        }
    }

    LaunchedEffect(readyTick) {
        if (readyTick > 0 && readAloud) {
            delay(400)
            if (readAloud) speakFromView()
        }
    }
    LaunchedEffect(json) {
        web?.evaluateJavascript("window.applySettings&&window.applySettings($json)", null)
    }
    LaunchedEffect(db.rev) {
        web?.evaluateJavascript("window.setMarks&&window.setMarks(${db.unknownJson()})", null)
    }

    val view = LocalView.current
    DisposableEffect(st.keepOn) {
        view.keepScreenOn = st.keepOn
        onDispose { view.keepScreenOn = false }
    }

    val owner = ctx as? ComponentActivity
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) db.saveProgress(bookId, chapter, scrollRef[0])
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose {
            owner?.lifecycle?.removeObserver(obs)
            db.saveProgress(bookId, chapter, scrollRef[0])
            tts.stop()
            tts.onFinished = null
            epub.close()
        }
    }

    Column(Modifier.fillMaxSize().background(paperBg)) {
        // ---- top bar
        Row(
            Modifier.fillMaxWidth().background(heroBrush()).statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.ChevronLeft, "Back", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(book.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                Text(label(chapter), color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = { showToc = true }) { Icon(Icons.Rounded.Toc, "Chapters", tint = Color.White) }
            IconButton(onClick = { showOpts = true }) { Icon(Icons.Rounded.TextFields, "Text options", tint = Color.White) }
            IconButton(
                onClick = {
                    if (readAloud) { readAloud = false; tts.stop() } else { readAloud = true; speakFromView() }
                },
                modifier = Modifier.background(if (readAloud) Color.White.copy(alpha = 0.25f) else Color.Transparent, CircleShape)
            ) {
                Icon(if (readAloud) Icons.Rounded.Stop else Icons.Rounded.Headphones, "Read aloud", tint = Color.White)
            }
        }

        // ---- book
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.domStorageEnabled = false
                        settings.setSupportZoom(false)
                        settings.builtInZoomControls = false
                        isVerticalScrollBarEnabled = true
                        isHorizontalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        setOnScrollChangeListener { _, _, y, _, _ -> scrollRef[0] = y }
                        addJavascriptInterface(
                            JsBridge(
                                wordCb = { w ->
                                    if (readAloud) { readAloud = false; tts.stop() }
                                    word = w
                                },
                                readyCb = {
                                    val wv = web
                                    wv?.evaluateJavascript("window.setMarks(${db.unknownJson()})", null)
                                    val y = pendingScroll
                                    if (y > 0 && wv != null) {
                                        wv.postDelayed({ wv.scrollTo(0, y) }, 250)
                                        pendingScroll = 0
                                    }
                                    readyTick++
                                }
                            ), "Android"
                        )
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                                val u = r.url
                                if (u.host != "epub.local") {
                                    return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                                }
                                return epub.serve(u.path.orEmpty().trimStart('/')) { html -> injectReader(html, jsonRef[0]) }
                            }

                            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                                val u = r.url
                                if (u.host == "epub.local") {
                                    val idx = epub.indexOfPath(u.path.orEmpty().trimStart('/'))
                                    if (idx >= 0 && idx != chapter) { goTo(idx); return true }
                                    return false
                                }
                                return true
                            }
                        }
                        web = this
                    }
                },
                update = { v ->
                    v.setBackgroundColor(AColor.rgb((paperBg.red * 255).toInt(), (paperBg.green * 255).toInt(), (paperBg.blue * 255).toInt()))
                    if (v.tag != chapter) {
                        v.tag = chapter
                        scrollRef[0] = 0
                        v.loadUrl(epub.urlFor(chapter))
                    }
                },
                onRelease = { it.destroy() }
            )
        }

        // ---- bottom bar
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { goTo(chapter - 1) }, enabled = chapter > 0) { Icon(Icons.Rounded.ChevronLeft, "Previous") }
            Column(Modifier.weight(1f).clickable { showToc = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${chapter + 1} / ${last + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(
                    progress = { (chapter + 1f) / (last + 1) },
                    modifier = Modifier.fillMaxWidth(0.7f).height(4.dp).clip(CircleShape)
                )
            }
            IconButton(onClick = { goTo(chapter + 1) }, enabled = chapter < last) { Icon(Icons.Rounded.ChevronRight, "Next") }
        }
    }

    word?.let { w ->
        WordSheet(w) {
            word = null
            web?.evaluateJavascript("window.clearTap&&window.clearTap()", null)
        }
    }

    if (showToc) {
        ModalBottomSheet(onDismissRequest = { showToc = false }) {
            Text("Chapters", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                itemsIndexed(epub.spine) { i, _ ->
                    ListItem(
                        headlineContent = { Text(label(i), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Icon(if (i == chapter) Icons.Rounded.AutoStories else Icons.Rounded.Bookmarks, null, tint = if (i == chapter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                        modifier = Modifier.clickable { showToc = false; goTo(i) }
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showOpts) {
        ModalBottomSheet(onDismissRequest = { showOpts = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text("Reading options", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                ReaderOptionsPanel()
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun WordSheet(word: String, onDismiss: () -> Unit) {
    val dict = Services.dict
    val db = Services.db
    val tts = Services.tts
    var entry by remember(word) { mutableStateOf<DictEntry?>(null) }
    var loading by remember(word) { mutableStateOf(true) }
    LaunchedEffect(word) {
        loading = true
        entry = withContext(Dispatchers.IO) { dict.lookup(word) }
        loading = false
    }
    val key = normWord(word)
    val status = remember(db.rev, key) { db.wordStatus(key) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(word, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                FilledTonalIconButton(onClick = { tts.speakWord(word) }) { Icon(Icons.Rounded.VolumeUp, "Pronounce") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                entry?.let { e ->
                    if (e.word != key) AssistChip(onClick = {}, label = { Text("from “${e.word}”") }, leadingIcon = { Icon(Icons.Rounded.Translate, null, Modifier.size(18.dp)) })
                }
                when (status) {
                    0 -> AssistChip(onClick = {}, label = { Text("In your review list") }, leadingIcon = { Icon(Icons.Rounded.School, null, Modifier.size(18.dp)) })
                    1 -> AssistChip(onClick = {}, label = { Text("Marked as known") }, leadingIcon = { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) })
                    else -> {}
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.heightIn(min = 80.dp, max = 260.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    when {
                        loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        entry == null -> Text("No translation found in the dictionary.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> Text(
                            entry!!.meaning,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content)
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { db.setWord(key, 0, entry?.meaning ?: ""); onDismiss() },
                    modifier = Modifier.weight(1f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE2572B), contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.Close, null)
                    Spacer(Modifier.width(6.dp))
                    Text("I don't know")
                }
                Button(
                    onClick = { db.setWord(key, 1, entry?.meaning ?: ""); onDismiss() },
                    modifier = Modifier.weight(1f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E9E4F), contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.Check, null)
                    Spacer(Modifier.width(6.dp))
                    Text("I know")
                }
            }
        }
    }
}
