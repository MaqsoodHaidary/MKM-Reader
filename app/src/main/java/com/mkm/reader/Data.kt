package com.mkm.reader

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Services {
    lateinit var db: UserDb
    lateinit var dict: Dict
    lateinit var settings: AppSettings
    lateinit var tts: TtsController
}

class MkmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Services.db = UserDb(this)
        Services.settings = AppSettings(this)
        Services.dict = Dict(this)
        Services.tts = TtsController(this)
        Thread { Services.dict.ensure() }.start()
    }
}

fun normWord(w: String): String = w.lowercase().replace('\u2019', '\'')

fun cleanMeaning(s: String): String = s
    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    .replace("~", "")
    .replace(Regex("[ \\t]+"), " ")
    .lines().joinToString("\n") { it.trim() }
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

// ---------------------------------------------------------------- user data

class Book(
    val id: Long, val title: String, val author: String, val file: String,
    val cover: String?, val chapter: Int, val scroll: Int, val chapters: Int
)

class WordRow(val word: String, val meaning: String, val status: Int, val reviews: Int)

class Stats(
    val unknown: Int, val known: Int, val reviews: Int, val today: Int,
    val week: List<Pair<String, Int>>, val streak: Int
)

class UserDb(private val ctx: Context) : SQLiteOpenHelper(ctx, "user.db", null, 1) {
    /** Bumped on every change so Compose screens re-query. */
    var rev by mutableIntStateOf(0)
        private set

    fun bump() { rev++ }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE books(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, author TEXT, file TEXT, cover TEXT, chapter INTEGER DEFAULT 0, scroll INTEGER DEFAULT 0, chapters INTEGER DEFAULT 0, added INTEGER)")
        db.execSQL("CREATE TABLE words(word TEXT PRIMARY KEY, status INTEGER, meaning TEXT, reviews INTEGER DEFAULT 0, added INTEGER, last_review INTEGER DEFAULT 0)")
        db.execSQL("CREATE TABLE review_log(day TEXT PRIMARY KEY, n INTEGER DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    // ---- books
    fun books(): List<Book> = readableDatabase.rawQuery(
        "SELECT id,title,author,file,cover,chapter,scroll,chapters FROM books ORDER BY added DESC", null
    ).use { c ->
        val l = ArrayList<Book>()
        while (c.moveToNext()) l.add(
            Book(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "",
                c.getString(4), c.getInt(5), c.getInt(6), c.getInt(7))
        )
        l
    }

    fun book(id: Long): Book? = books().firstOrNull { it.id == id }

    fun addBook(title: String, author: String, file: String, cover: String?, chapters: Int) {
        val cv = ContentValues().apply {
            put("title", title); put("author", author); put("file", file)
            put("cover", cover); put("chapters", chapters); put("added", System.currentTimeMillis())
        }
        writableDatabase.insert("books", null, cv)
        bump()
    }

    fun deleteBook(id: Long) {
        book(id)?.let {
            File(it.file).delete()
            it.cover?.let { c -> File(c).delete() }
        }
        writableDatabase.delete("books", "id=?", arrayOf(id.toString()))
        bump()
    }

    fun saveProgress(id: Long, chapter: Int, scroll: Int) {
        val cv = ContentValues().apply { put("chapter", chapter); put("scroll", scroll) }
        writableDatabase.update("books", cv, "id=?", arrayOf(id.toString()))
    }

    // ---- words
    fun wordStatus(word: String): Int = readableDatabase.rawQuery(
        "SELECT status FROM words WHERE word=?", arrayOf(word)
    ).use { if (it.moveToFirst()) it.getInt(0) else -1 }

    fun setWord(word: String, status: Int, meaning: String) {
        val cv = ContentValues().apply {
            put("status", status); put("meaning", meaning)
        }
        val n = writableDatabase.update("words", cv, "word=?", arrayOf(word))
        if (n == 0) {
            cv.put("word", word); cv.put("added", System.currentTimeMillis())
            writableDatabase.insert("words", null, cv)
        }
        bump()
    }

    fun removeWord(word: String) {
        writableDatabase.delete("words", "word=?", arrayOf(word))
        bump()
    }

    fun unknownJson(): String {
        val arr = JSONArray()
        readableDatabase.rawQuery("SELECT word FROM words WHERE status=0", null).use {
            while (it.moveToNext()) arr.put(it.getString(0))
        }
        return arr.toString()
    }

    fun unknownWords(): List<WordRow> = readableDatabase.rawQuery(
        "SELECT word,meaning,status,reviews FROM words WHERE status=0 ORDER BY added DESC", null
    ).use { c ->
        val l = ArrayList<WordRow>()
        while (c.moveToNext()) l.add(WordRow(c.getString(0), c.getString(1) ?: "", c.getInt(2), c.getInt(3)))
        l
    }

    fun recordReview(word: String, remembered: Boolean) {
        val d = writableDatabase
        d.execSQL("UPDATE words SET reviews=reviews+1, last_review=? WHERE word=?", arrayOf<Any>(System.currentTimeMillis(), word))
        if (remembered) d.execSQL("UPDATE words SET status=1 WHERE word=?", arrayOf<Any>(word))
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        d.execSQL("INSERT OR IGNORE INTO review_log(day,n) VALUES(?,0)", arrayOf<Any>(day))
        d.execSQL("UPDATE review_log SET n=n+1 WHERE day=?", arrayOf<Any>(day))
        bump()
    }

    fun stats(): Stats {
        val d = readableDatabase
        val unk = DatabaseUtils.longForQuery(d, "SELECT COUNT(*) FROM words WHERE status=0", null).toInt()
        val kn = DatabaseUtils.longForQuery(d, "SELECT COUNT(*) FROM words WHERE status=1", null).toInt()
        val total = DatabaseUtils.longForQuery(d, "SELECT COALESCE(SUM(n),0) FROM review_log", null).toInt()
        val log = HashMap<String, Int>()
        d.rawQuery("SELECT day,n FROM review_log", null).use {
            while (it.moveToNext()) log[it.getString(0)] = it.getInt(1)
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val lab = SimpleDateFormat("EEE", Locale.getDefault())
        val week = ArrayList<Pair<String, Int>>()
        for (i in 6 downTo 0) {
            val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -i)
            week.add(lab.format(c.time).take(3) to (log[fmt.format(c.time)] ?: 0))
        }
        val today = log[fmt.format(Date())] ?: 0
        var streak = 0
        var i = if (today > 0) 0 else 1
        while (true) {
            val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -i)
            if ((log[fmt.format(c.time)] ?: 0) > 0) { streak++; i++ } else break
        }
        return Stats(unk, kn, total, today, week, streak)
    }
}

// ---------------------------------------------------------------- dictionary

class DictEntry(val word: String, val meaning: String)

class Dict(private val ctx: Context) {
    private var db: SQLiteDatabase? = null

    @Synchronized
    fun ensure(): SQLiteDatabase? {
        db?.let { return it }
        try {
            val f = ctx.getDatabasePath("fa_en.db")
            if (!f.exists() || f.length() < 1_000_000) {
                f.parentFile?.mkdirs()
                val tmp = File(f.path + ".tmp")
                ctx.assets.open("fa_en.db").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                tmp.renameTo(f)
            }
            val d = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READWRITE)
            for (i in 1..7) d.execSQL("CREATE INDEX IF NOT EXISTS ix_e$i ON e$i(en COLLATE NOCASE)")
            db = d
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return db
    }

    private val sql = (1..7).joinToString(" UNION ALL ") {
        "SELECT en, fa FROM e$it WHERE en = ? COLLATE NOCASE"
    } + " LIMIT 4"

    private fun candidates(raw: String): List<String> {
        val s = normWord(raw)
        val out = LinkedHashSet<String>()
        out.add(s)
        val b = s.removeSuffix("'s").removeSuffix("'")
        out.add(b)
        fun add(x: String) { if (x.length >= 2) out.add(x) }
        if (b.endsWith("ies")) add(b.dropLast(3) + "y")
        if (b.endsWith("ied")) add(b.dropLast(3) + "y")
        if (b.endsWith("ves")) { add(b.dropLast(3) + "f"); add(b.dropLast(3) + "fe") }
        if (b.endsWith("es")) add(b.dropLast(2))
        if (b.endsWith("s")) add(b.dropLast(1))
        if (b.endsWith("ing")) {
            val r = b.dropLast(3)
            add(r); add(r + "e")
            if (r.length >= 3 && r[r.length - 1] == r[r.length - 2]) add(r.dropLast(1))
        }
        if (b.endsWith("ed")) {
            val r = b.dropLast(2)
            add(r); add(b.dropLast(1))
            if (r.length >= 3 && r[r.length - 1] == r[r.length - 2]) add(r.dropLast(1))
        }
        if (b.endsWith("er")) { add(b.dropLast(2)); add(b.dropLast(1)) }
        if (b.endsWith("est")) { add(b.dropLast(3)); add(b.dropLast(2)) }
        if (b.endsWith("ly")) add(b.dropLast(2))
        if (b.endsWith("n't")) add(b.dropLast(3))
        return out.toList()
    }

    fun lookup(raw: String): DictEntry? {
        val d = ensure() ?: return null
        for (cand in candidates(raw)) {
            d.rawQuery(sql, Array(7) { cand }).use { c ->
                val parts = ArrayList<String>()
                while (c.moveToNext()) {
                    val t = cleanMeaning(c.getString(1) ?: "")
                    if (t.isNotBlank() && t !in parts) parts.add(t)
                }
                if (parts.isNotEmpty()) return DictEntry(cand, parts.joinToString("\n\n"))
            }
        }
        return null
    }
}

// ---------------------------------------------------------------- settings

class AppSettings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("mkm_settings", Context.MODE_PRIVATE)

    var themeMode by mutableIntStateOf(sp.getInt("themeMode", 0))
        private set
    var accent by mutableIntStateOf(sp.getInt("accent", 0))
        private set
    var paper by mutableIntStateOf(sp.getInt("paper", 1))
        private set
    var font by mutableIntStateOf(sp.getInt("font", 0))
        private set
    var fontSize by mutableFloatStateOf(sp.getFloat("fontSize", 19f))
        private set
    var lineHeight by mutableFloatStateOf(sp.getFloat("lineHeight", 1.6f))
        private set
    var margin by mutableIntStateOf(sp.getInt("margin", 18))
        private set
    var justify by mutableStateOf(sp.getBoolean("justify", false))
        private set
    var highlight by mutableStateOf(sp.getBoolean("highlight", true))
        private set
    var keepOn by mutableStateOf(sp.getBoolean("keepOn", true))
        private set
    var ttsRate by mutableFloatStateOf(sp.getFloat("ttsRate", 1f))
        private set
    var ttsPitch by mutableFloatStateOf(sp.getFloat("ttsPitch", 1f))
        private set

    fun chooseTheme(v: Int) { themeMode = v; sp.edit().putInt("themeMode", v).apply() }
    fun chooseAccent(v: Int) { accent = v; sp.edit().putInt("accent", v).apply() }
    fun choosePaper(v: Int) { paper = v; sp.edit().putInt("paper", v).apply() }
    fun chooseFont(v: Int) { font = v; sp.edit().putInt("font", v).apply() }
    fun chooseSize(v: Float) { fontSize = v; sp.edit().putFloat("fontSize", v).apply() }
    fun chooseLine(v: Float) { lineHeight = v; sp.edit().putFloat("lineHeight", v).apply() }
    fun chooseMargin(v: Int) { margin = v; sp.edit().putInt("margin", v).apply() }
    fun chooseJustify(v: Boolean) { justify = v; sp.edit().putBoolean("justify", v).apply() }
    fun chooseHighlight(v: Boolean) { highlight = v; sp.edit().putBoolean("highlight", v).apply() }
    fun chooseKeepOn(v: Boolean) { keepOn = v; sp.edit().putBoolean("keepOn", v).apply() }
    fun chooseRate(v: Float) { ttsRate = v; sp.edit().putFloat("ttsRate", v).apply() }
    fun choosePitch(v: Float) { ttsPitch = v; sp.edit().putFloat("ttsPitch", v).apply() }

    fun readerJson(): String {
        val p = Papers[paper]
        val a = AccentColors[accent]
        return JSONObject().apply {
            put("bg", p.bg.hex())
            put("fg", p.fg.hex())
            put("font", Fonts[font].second)
            put("size", fontSize.toDouble())
            put("lh", lineHeight.toDouble())
            put("margin", margin)
            put("justify", justify)
            put("hl", highlight)
            put("accent", a.hex())
            put("hlc", a.rgba(0.28f))
            put("hlc2", a.rgba(0.55f))
        }.toString()
    }
}

// ---------------------------------------------------------------- text to speech

class TtsController(ctx: Context) : UtteranceProgressListener() {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val main = Handler(Looper.getMainLooper())

    var onFinished: (() -> Unit)? = null
    var speaking by mutableStateOf(false)
        private set

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setLanguage(Locale.US)
                tts?.setOnUtteranceProgressListener(this)
            }
        }
    }

    private fun chunk(text: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (s in text.replace(Regex("\\s+"), " ").split(Regex("(?<=[.!?])\\s+"))) {
            var part = s
            while (part.length > 3000) {
                if (sb.isNotEmpty()) { out.add(sb.toString()); sb.clear() }
                out.add(part.substring(0, 3000))
                part = part.substring(3000)
            }
            if (sb.length + part.length > 1500 && sb.isNotEmpty()) { out.add(sb.toString()); sb.clear() }
            sb.append(part).append(' ')
        }
        if (sb.isNotBlank()) out.add(sb.toString())
        return out
    }

    fun speak(text: String, rate: Float, pitch: Float) {
        val t = tts ?: return
        if (!ready) return
        t.setSpeechRate(rate)
        t.setPitch(pitch)
        val chunks = chunk(text)
        chunks.forEachIndexed { i, s ->
            t.speak(
                s,
                if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                null,
                if (i == chunks.lastIndex) "last" else "c$i"
            )
        }
        speaking = chunks.isNotEmpty()
    }

    fun speakWord(w: String) {
        val t = tts ?: return
        if (!ready) return
        speaking = false
        t.setSpeechRate(0.9f)
        t.setPitch(1f)
        t.speak(w, TextToSpeech.QUEUE_FLUSH, null, "word")
    }

    fun stop() {
        tts?.stop()
        speaking = false
    }

    override fun onStart(id: String?) {}

    override fun onDone(id: String?) {
        if (id == "last") main.post {
            speaking = false
            onFinished?.invoke()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onError(id: String?) {
        main.post { speaking = false }
    }
}
