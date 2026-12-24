package com.barslan.dosyalar

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.util.LruCache
import android.util.Size
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.core.content.FileProvider
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

enum class Kind(val title: String, val color: Color, val exts: Set<String>) {
    DOC("Belgeler", Color(0xFFFFB86B), setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "csv")),
    IMAGE("Resimler", Color(0xFFFF8FA3), setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "bmp")),
    VIDEO("Videolar", Color(0xFFA99BFF), setOf("mp4", "mkv", "mov", "avi", "3gp", "webm")),
    MUSIC("Müzik", Color(0xFF5FD6A4), setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus", "amr")),
    APK("Uygulamalar", Color(0xFF7CC4FF), setOf("apk")),
    ARCHIVE("Arşivler", Color(0xFFD2A98A), setOf("zip", "rar", "7z", "tar", "gz")),
    OTHER("Diğer", Color(0xFFAEB7C4), emptySet())
}

fun kindOf(f: File) = Kind.entries.firstOrNull { f.extension.lowercase() in it.exts } ?: Kind.OTHER

/** Gizli (nokta ile başlayan) öğeler üst çubuktaki "Gizli" düğmesiyle gösterilir. */
@Volatile var showHidden = false

fun hiddenOk(name: String) = showHidden || !name.startsWith(".")

private fun visible(f: File) = f.name != "Android" && hiddenOk(f.name) && f.name != TRASH_NAME

fun findByType(root: File, types: Set<String>): List<File> = root.walkTopDown()
    .onEnter { it == root || visible(it) }
    .filter { it.isFile && it.extension.lowercase() in types }
    .map { it to it.lastModified() }.sortedByDescending { it.second }.map { it.first }
    .toList()

fun recent(root: File): List<File> = root.walkTopDown()
    .onEnter { it == root || visible(it) }
    .filter { it.isFile && hiddenOk(it.name) }
    .map { it to it.lastModified() }.sortedByDescending { it.second }.map { it.first }
    .take(150)
    .toList()

fun search(root: File, query: String): List<File> = root.walkTopDown()
    .onEnter { it == root || it.name != "Android" }
    .filter { it != root && it.name.contains(query, ignoreCase = true) }
    .take(300)
    .toList()

/** Aynı adda dosya varsa "ad (1)" şeklinde yeni ad üretir; üstüne yazmaz. */
fun freeName(dir: File, name: String): File {
    var target = File(dir, name)
    val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
    var n = 1
    while (target.exists()) {
        target = File(dir, "${name.substring(0, dot)} (${n++})${name.substring(dot)}")
    }
    return target
}

/** Kopyalar ya da taşır. Taşımada asıl dosya yalnızca kopya tamamlanınca silinir. */
fun paste(source: File, dir: File, move: Boolean): Boolean = runCatching {
    val from = source.canonicalPath
    val to = dir.canonicalPath
    if (to == from || to.startsWith(from + File.separator)) return false
    if (move && source.parentFile?.canonicalPath == to) return true
    val target = freeName(dir, source.name)
    if (move && source.renameTo(target)) return true
    if (!source.copyRecursively(target, overwrite = false)) return false
    if (move) source.deleteRecursively() else true
}.getOrDefault(false)

private val thumbs = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

fun thumbnail(f: File, kind: Kind, px: Int = 160): Bitmap? = thumbs.get("$px:" + f.path) ?: runCatching {
    if (kind == Kind.VIDEO) ThumbnailUtils.createVideoThumbnail(f, Size(px, px), null)
    else ThumbnailUtils.createImageThumbnail(f, Size(px, px), null)
}.getOrNull()?.also { thumbs.put("$px:" + f.path, it) }

private fun uriFor(context: Context, f: File) =
    FileProvider.getUriForFile(context, "com.barslan.dosyalar.files", f)

private fun mime(f: File) =
    if (f.extension.lowercase() == "apk") "application/vnd.android.package-archive"
    else MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase())
        ?: if (sniffKind(f) == "pdf") "application/pdf" else "*/*"

fun openFile(context: Context, f: File) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(context, f), mime(f))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
        noteOpened(context, f)
    }.onFailure { Toast.makeText(context, "Bu dosyayı açacak uygulama yok.", Toast.LENGTH_SHORT).show() }
}

/** ZArchiver'ın kurulu paket adı (ücretsiz ya da Pro); yoksa null. */
fun zarchiverPackage(context: Context): String? =
    listOf("ru.zdevs.zarchiver", "ru.zdevs.zarchiver.pro").firstOrNull { pkg ->
        runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
    }

/** Arşivi ZArchiver'da açar. Açılamazsa false döner; çağıran uygulama içi arşiv ekranına geçer. */
fun openWithZArchiver(context: Context, f: File): Boolean {
    val pkg = zarchiverPackage(context) ?: return false
    return runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(context, f), mime(f))
                .setPackage(pkg)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        noteOpened(context, f)
        true
    }.getOrDefault(false)
}

private const val OPENED_PREFS = "son_acilanlar"
private const val OPENED_MAX = 40

/** Bir dosya açılınca kaydeder: en yeni en başta, en çok 40 kayıt. */
fun noteOpened(context: Context, f: File) {
    if (Vault.contains(context, f)) return // kasadaki dosyalar Son açılanlar'da görünmez
    val prefs = context.getSharedPreferences(OPENED_PREFS, Context.MODE_PRIVATE)
    val old = runCatching { JSONArray(prefs.getString("list", "[]")) }.getOrDefault(JSONArray())
    val out = JSONArray().put(JSONObject().put("p", f.path).put("t", System.currentTimeMillis()))
    for (i in 0 until old.length()) {
        if (out.length() >= OPENED_MAX) break
        val o = old.getJSONObject(i)
        if (o.getString("p") != f.path) out.put(o)
    }
    prefs.edit().putString("list", out.toString()).apply()
}

/** Son açılan dosyalar (yol, açılma zamanı), en yeni en başta. Silinmiş dosyalar atlanır. */
fun openedFiles(context: Context): List<Pair<File, Long>> {
    val raw = context.getSharedPreferences(OPENED_PREFS, Context.MODE_PRIVATE).getString("list", "[]")
    val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    return (0 until arr.length()).mapNotNull { i ->
        val o = arr.getJSONObject(i)
        val file = File(o.getString("p"))
        if (file.exists()) file to o.getLong("t") else null
    }
}

fun shareFile(context: Context, f: File) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).setType(mime(f))
            .putExtra(Intent.EXTRA_STREAM, uriFor(context, f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Paylaş"))
    }.onFailure { Toast.makeText(context, "Paylaşılamadı.", Toast.LENGTH_SHORT).show() }
}

fun shareFiles(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    if (files.size == 1) return shareFile(context, files[0])
    runCatching {
        val uris = ArrayList(files.map { uriFor(context, it) })
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Paylaş"))
    }.onFailure { Toast.makeText(context, "Paylaşılamadı.", Toast.LENGTH_SHORT).show() }
}

/** Silinen öğelerin taşındığı klasör adı (kök dizinde görünür). */
const val TRASH_NAME = "Silinenler"

private const val TRASH_PREFS = "trash_origin"

/** Öğeyi Silinenler klasörüne taşır; eski konumu kaydeder ki geri yüklenebilsin. */
fun moveToTrash(context: Context, f: File, root: File): Boolean = runCatching {
    val dir = File(root, TRASH_NAME).apply { mkdirs() }
    if (f.parentFile?.canonicalPath == dir.canonicalPath) return false
    val origin = f.parentFile?.absolutePath ?: root.absolutePath
    val target = freeName(dir, f.name)
    val ok = f.renameTo(target) || (f.copyRecursively(target, overwrite = false) && f.deleteRecursively())
    if (ok) context.getSharedPreferences(TRASH_PREFS, Context.MODE_PRIVATE).edit()
        .putString(target.name, origin + "\n" + f.name)
        .putLong("t:" + target.name, System.currentTimeMillis()).apply()
    ok
}.getOrDefault(false)

/** Silinenler'de en fazla bu kadar gün tutulur; sonra kalıcı olarak silinir. */
const val TRASH_DAYS = 30L

/** Süresi dolan çöp öğelerini kalıcı olarak siler (taşınma zamanı yoksa son değişiklik zamanına bakar). */
fun purgeTrash(context: Context, root: File) {
    val prefs = context.getSharedPreferences(TRASH_PREFS, Context.MODE_PRIVATE)
    val limit = System.currentTimeMillis() - TRASH_DAYS * 24L * 60 * 60 * 1000
    trashItems(root).forEach { f ->
        val at = prefs.getLong("t:" + f.name, f.lastModified())
        if (at < limit && f.deleteRecursively()) prefs.edit().remove(f.name).remove("t:" + f.name).apply()
    }
}

/** Silinenler'deki öğeyi eski klasörüne geri koyar; eski klasör yoksa Depolama'nın köküne. */
fun restoreFromTrash(context: Context, f: File, root: File): Boolean = runCatching {
    val prefs = context.getSharedPreferences(TRASH_PREFS, Context.MODE_PRIVATE)
    val saved = prefs.getString(f.name, null)
    val originDir = saved?.substringBefore('\n')?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isDirectory } ?: root
    val originName = saved?.substringAfter('\n', "")?.takeIf { it.isNotBlank() } ?: f.name
    val target = freeName(originDir, originName)
    val ok = f.renameTo(target) || (f.copyRecursively(target, overwrite = false) && f.deleteRecursively())
    if (ok) prefs.edit().remove(f.name).remove("t:" + f.name).apply()
    ok
}.getOrDefault(false)

/** Silinenler klasöründeki öğeler, en yeni silinen en üstte. */
fun trashItems(root: File): List<File> = File(root, TRASH_NAME).listFiles().orEmpty()
    .map { it to it.lastModified() }.sortedByDescending { it.second }.map { it.first }


// =====================================================================
// Akıllı arama: ada ek olarak içerik (metin dosyaları), tarih ifadeleri
// ("dün", "geçen hafta", "aralık", "2025"), tür ("pdf", "video", "apk")
// ve boyut ("büyük") ile arar. Eşleşen satır kartta gösterilir.
// =====================================================================

private val TEXT_EXTS = setOf("txt", "md", "csv", "json", "xml", "html", "htm", "log", "srt", "ini", "conf", "kt", "java", "py", "js", "css", "yml", "yaml", "vcf", "ics")
private val TR_MONTHS = listOf("ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül", "ekim", "kasım", "aralık")
private val TYPE_WORDS = mapOf(
    "pdf" to setOf("pdf"), "belge" to Kind.DOC.exts, "belgeler" to Kind.DOC.exts, "word" to setOf("doc", "docx"), "excel" to setOf("xls", "xlsx", "csv"),
    "sunum" to setOf("ppt", "pptx"), "resim" to Kind.IMAGE.exts, "fotoğraf" to Kind.IMAGE.exts, "foto" to Kind.IMAGE.exts, "video" to Kind.VIDEO.exts,
    "müzik" to Kind.MUSIC.exts, "şarkı" to Kind.MUSIC.exts, "ses" to Kind.MUSIC.exts, "apk" to Kind.APK.exts, "uygulama" to Kind.APK.exts,
    "zip" to Kind.ARCHIVE.exts, "arşiv" to Kind.ARCHIVE.exts, "rar" to setOf("rar"), "metin" to TEXT_EXTS
)

data class Hit(val file: File, val snippet: String)

fun smartSearch(context: Context, root: File, raw: String): List<Hit> {
    val tr = java.util.Locale("tr", "TR")
    var q = raw.lowercase(tr).trim()
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    val dateTests = mutableListOf<(java.time.LocalDate) -> Boolean>()
    mapOf<String, (java.time.LocalDate) -> Boolean>(
        "bugün" to { d -> d == today }, "dün" to { d -> d == today.minusDays(1) },
        "geçen hafta" to { d -> d.isAfter(today.minusDays(15)) && d.isBefore(today.minusDays(6)) }, "bu hafta" to { d -> d.isAfter(today.minusDays(7)) },
        "bu ay" to { d -> d.year == today.year && d.monthValue == today.monthValue },
        "geçen ay" to { d -> d.withDayOfMonth(1) == today.minusMonths(1).withDayOfMonth(1) },
        "bu yıl" to { d -> d.year == today.year }, "geçen yıl" to { d -> d.year == today.year - 1 }
    ).forEach { (p, t) -> if (q.contains(p)) { dateTests.add(t); q = q.replace(p, " ") } }
    var types: Set<String>? = null
    var big = false
    val words = mutableListOf<String>()
    for (w in q.split(' ', ',').map { it.trim() }.filter { it.isNotBlank() && it !in setOf("dosya", "dosyası", "dosyaları", "ve", "ile", "olan", "içinde", "geçen") }) {
        when {
            w.length == 4 && w.all(Char::isDigit) -> { val y = w.toInt(); dateTests.add { it.year == y } }
            w in TR_MONTHS -> { val m = TR_MONTHS.indexOf(w) + 1; dateTests.add { it.monthValue == m } }
            TYPE_WORDS.containsKey(w) -> types = (types ?: emptySet()) + TYPE_WORDS[w]!!
            w == "büyük" || w == "büyükler" -> big = true
            else -> words.add(w)
        }
    }
    val out = mutableListOf<Hit>()
    // PDF, Office ve fotoğrafların içindeki yazılar (bkz. TextIndex)
    val inside = TextIndex.find(context, words)
    val chats = chatRoots(root).filter { it.second.path.contains("/Android/") }.asSequence().flatMap { it.second.walkTopDown().onEnter { d -> !d.name.startsWith(".") } }
    (root.walkTopDown().onEnter { it == root || (it.name != "Android" && hiddenOk(it.name)) } + chats).forEach { f ->
        if (f == root || out.size >= 300) return@forEach
        if (types != null && (f.isDirectory || f.extension.lowercase() !in types!!)) return@forEach
        if (big && (f.isDirectory || f.length() < 20L * 1024 * 1024)) return@forEach
        if (dateTests.isNotEmpty()) {
            val d = java.time.Instant.ofEpochMilli(f.lastModified()).atZone(zone).toLocalDate()
            if (dateTests.any { !it(d) }) return@forEach
        }
        if (words.isEmpty()) { if (types != null || big || dateTests.isNotEmpty()) out.add(Hit(f, "")); return@forEach }
        val name = f.name.lowercase(tr)
        if (words.all { name.contains(it) }) { out.add(Hit(f, "")); return@forEach }
        inside[f.path]?.let { out.add(Hit(f, it)); return@forEach }
        // İçerikte ara: küçük metin dosyaları
        if (f.isFile && f.extension.lowercase() in TEXT_EXTS && f.length() < 1_000_000) {
            val text = runCatching { f.readText() }.getOrNull() ?: return@forEach
            val low = text.lowercase(tr)
            if (words.all { low.contains(it) }) {
                val i = low.indexOf(words.first())
                val start = (i - 40).coerceAtLeast(0)
                out.add(Hit(f, "…" + text.substring(start, (i + 80).coerceAtMost(text.length)).replace('\n', ' ').trim() + "…"))
            }
        }
    }
    return out.map { it to it.file.lastModified() }.sortedByDescending { it.second }.map { it.first }
}

/** Türlere göre kaplanan alan (depolama çubuğu için). */
fun categorySizes(root: File): Map<Kind, Long> {
    val m = HashMap<Kind, Long>()
    root.walkTopDown().onEnter { it == root || (it.name != "Android" && hiddenOk(it.name)) }
        .filter { it.isFile }.forEach { f -> val k = kindOf(f); m[k] = (m[k] ?: 0L) + f.length() }
    return m
}

/** APK dosyasının içindeki uygulama simgesi (kurulu olmasa da). */
fun apkIcon(context: Context, f: File): Bitmap? = thumbs.get("apk:" + f.path) ?: runCatching {
    val pm = context.packageManager
    val info = pm.getPackageArchiveInfo(f.path, 0)?.applicationInfo ?: return null
    info.sourceDir = f.path
    info.publicSourceDir = f.path
    val d = pm.getApplicationIcon(info)
    val bmp = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    d.setBounds(0, 0, 144, 144)
    d.draw(canvas)
    bmp
}.getOrNull()?.also { thumbs.put("apk:" + f.path, it) }

/** Favori klasörler: ana ekranda kısayol olarak görünür. */
object Favorites {
    private fun p(c: android.content.Context) = c.getSharedPreferences("favoriler", android.content.Context.MODE_PRIVATE)
    fun list(c: android.content.Context): List<File> = p(c).getStringSet("paths", emptySet()).orEmpty().map(::File).filter { it.exists() }.sortedBy { it.name.lowercase() }
    fun has(c: android.content.Context, f: File) = p(c).getStringSet("paths", emptySet()).orEmpty().contains(f.path)
    fun toggle(c: android.content.Context, f: File) {
        val s = p(c).getStringSet("paths", emptySet()).orEmpty().toMutableSet()
        if (!s.remove(f.path)) s.add(f.path)
        p(c).edit().putStringSet("paths", s).apply()
    }
}
