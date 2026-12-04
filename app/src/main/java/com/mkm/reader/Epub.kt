package com.mkm.reader

import android.content.Context
import android.net.Uri
import android.util.Xml
import android.webkit.WebResourceResponse
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.StringReader
import java.util.zip.ZipFile

/** Minimal EPUB reader: spine, table of contents, cover and resource serving. */
class EpubBook private constructor(private val zip: ZipFile) {
    var title = ""
        private set
    var author = ""
        private set
    var coverBytes: ByteArray? = null
        private set
    val spine = ArrayList<String>()
    val toc = HashMap<String, String>()
    private val names = HashMap<String, String>()
    private val spineSet = HashSet<String>()

    fun close() {
        try { zip.close() } catch (_: Exception) {}
    }

    private fun local(n: String?) = (n ?: "").substringAfter(':')

    private fun readBytes(path: String): ByteArray? {
        val real = names[path.lowercase()] ?: return null
        val e = zip.getEntry(real) ?: return null
        return try {
            synchronized(zip) { zip.getInputStream(e).use { it.readBytes() } }
        } catch (ex: Exception) {
            null
        }
    }

    private fun readText(path: String): String? =
        readBytes(path)?.let { String(it, Charsets.UTF_8).removePrefix("\uFEFF") }

    private fun joinPath(dir: String, href: String): String {
        val h = Uri.decode(href.substringBefore('#'))
        val parts = ArrayList<String>()
        for (seg in (if (dir.isEmpty()) h else "$dir/$h").split('/')) {
            when (seg) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    private inline fun xml(text: String, onStart: (XmlPullParser) -> Unit) {
        try {
            val p = Xml.newPullParser()
            p.setInput(StringReader(text))
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) onStart(p)
                ev = p.next()
            }
        } catch (_: Exception) {
        }
    }

    private class Item(val href: String, val type: String, val props: String)

    private fun parse(): Boolean {
        val en = zip.entries()
        while (en.hasMoreElements()) {
            val e = en.nextElement()
            names[e.name.lowercase()] = e.name
        }
        val container = readText("META-INF/container.xml") ?: return false
        var opfPath: String? = null
        xml(container) { p ->
            if (local(p.name) == "rootfile" && opfPath == null) opfPath = p.getAttributeValue(null, "full-path")
        }
        val opfFile = opfPath ?: return false
        val opf = readText(opfFile) ?: return false
        val opfDir = opfFile.substringBeforeLast('/', "")

        val items = LinkedHashMap<String, Item>()
        val refs = ArrayList<String>()
        var coverId: String? = null
        var tocId: String? = null
        var t = ""
        var a = ""
        xml(opf) { p ->
            when (local(p.name)) {
                "title" -> if (t.isEmpty()) t = p.nextText().trim()
                "creator" -> if (a.isEmpty()) a = p.nextText().trim()
                "item" -> items[p.getAttributeValue(null, "id") ?: ""] = Item(
                    p.getAttributeValue(null, "href") ?: "",
                    p.getAttributeValue(null, "media-type") ?: "",
                    p.getAttributeValue(null, "properties") ?: ""
                )
                "itemref" -> p.getAttributeValue(null, "idref")?.let { refs.add(it) }
                "meta" -> if (p.getAttributeValue(null, "name") == "cover") coverId = p.getAttributeValue(null, "content")
                "spine" -> tocId = p.getAttributeValue(null, "toc")
                else -> {}
            }
            Unit
        }
        title = t
        author = a

        for (id in refs) {
            val it = items[id] ?: continue
            if (it.type.contains("html") || it.type.contains("xml")) {
                val path = joinPath(opfDir, it.href)
                if (names.containsKey(path.lowercase())) {
                    val real = names[path.lowercase()]!!
                    spine.add(real)
                    spineSet.add(real)
                }
            }
        }

        // Table of contents (NCX first, EPUB3 nav as fallback)
        val ncx = items[tocId ?: ""] ?: items.values.firstOrNull { it.type == "application/x-dtbncx+xml" }
        if (ncx != null) {
            val ncxPath = joinPath(opfDir, ncx.href)
            val ncxDir = ncxPath.substringBeforeLast('/', "")
            readText(ncxPath)?.let { txt ->
                var label = ""
                xml(txt) { p ->
                    when (local(p.name)) {
                        "text" -> label = p.nextText().trim()
                        "content" -> {
                            val src = p.getAttributeValue(null, "src") ?: ""
                            val key = names[joinPath(ncxDir, src).lowercase()]
                            if (key != null && label.isNotEmpty() && !toc.containsKey(key)) toc[key] = label
                        }
                        else -> {}
                    }
                    Unit
                }
            }
        }
        if (toc.isEmpty()) {
            val nav = items.values.firstOrNull { it.props.split(' ').contains("nav") }
            if (nav != null) {
                val navPath = joinPath(opfDir, nav.href)
                val navDir = navPath.substringBeforeLast('/', "")
                readText(navPath)?.let { txt ->
                    Regex("<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(txt).forEach { m ->
                            val key = names[joinPath(navDir, m.groupValues[1]).lowercase()]
                            val label = m.groupValues[2].replace(Regex("<[^>]+>"), "").trim()
                            if (key != null && label.isNotEmpty() && !toc.containsKey(key)) toc[key] = label
                        }
                }
            }
        }

        // Cover image
        val cover = items[coverId ?: ""]
            ?: items.values.firstOrNull { it.props.split(' ').contains("cover-image") }
            ?: items.values.firstOrNull { it.type.startsWith("image/") && it.href.contains("cover", true) }
        if (cover != null) coverBytes = readBytes(joinPath(opfDir, cover.href))
        return spine.isNotEmpty()
    }

    fun indexOfPath(path: String): Int {
        val real = names[path.lowercase()] ?: return -1
        return spine.indexOf(real)
    }

    fun urlFor(i: Int): String =
        "https://epub.local/" + spine[i].split('/').joinToString("/") { Uri.encode(it) }

    private fun mimeOf(n: String): String = when (n.substringAfterLast('.', "")) {
        "xhtml", "xml" -> "application/xhtml+xml"
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "webp" -> "image/webp"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "js" -> "application/javascript"
        else -> "application/octet-stream"
    }

    fun serve(path: String, inject: (String) -> String): WebResourceResponse {
        val real = names[path.lowercase()]
        var bytes = real?.let { readBytes(it) }
        if (real == null || bytes == null) {
            return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }
        if (spineSet.contains(real)) {
            bytes = inject(String(bytes, Charsets.UTF_8)).toByteArray(Charsets.UTF_8)
        }
        return WebResourceResponse(mimeOf(real.lowercase()), "UTF-8", ByteArrayInputStream(bytes))
    }

    companion object {
        fun open(file: File): EpubBook? = try {
            val z = ZipFile(file)
            val b = EpubBook(z)
            if (b.parse()) b else { z.close(); null }
        } catch (e: Exception) {
            null
        }
    }
}

fun importEpub(ctx: Context, uri: Uri): Boolean {
    return try {
        val dir = File(ctx.filesDir, "books").apply { mkdirs() }
        val f = File(dir, "${System.currentTimeMillis()}.epub")
        val input = ctx.contentResolver.openInputStream(uri) ?: return false
        input.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        val b = EpubBook.open(f)
        if (b == null) {
            f.delete()
            return false
        }
        var coverPath: String? = null
        b.coverBytes?.let {
            val cf = File(dir, f.nameWithoutExtension + ".img")
            cf.writeBytes(it)
            coverPath = cf.absolutePath
        }
        val fallback = uri.lastPathSegment?.substringAfterLast('/')?.removeSuffix(".epub") ?: "Untitled"
        Services.db.addBook(b.title.ifBlank { fallback }, b.author, f.absolutePath, coverPath, b.spine.size)
        b.close()
        true
    } catch (e: Exception) {
        false
    }
}
