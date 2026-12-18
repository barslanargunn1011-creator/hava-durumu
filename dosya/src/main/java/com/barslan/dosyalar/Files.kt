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

enum class Kind(val title: String, val color: Color, val exts: Set<String>) {
    DOC("Belgeler", Color(0xFFFFA726), setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "csv")),
    IMAGE("Resimler", Color(0xFFEF5361), setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "bmp")),
    VIDEO("Videolar", Color(0xFF7B6CF6), setOf("mp4", "mkv", "mov", "avi", "3gp", "webm")),
    MUSIC("Müzik", Color(0xFF22C38E), setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus", "amr")),
    APK("Uygulamalar", Color(0xFF42A5F5), setOf("apk")),
    ARCHIVE("Arşivler", Color(0xFF8D7B6E), setOf("zip", "rar", "7z", "tar", "gz")),
    OTHER("Diğer", Color(0xFF8E99A8), emptySet())
}

fun kindOf(f: File) = Kind.entries.firstOrNull { f.extension.lowercase() in it.exts } ?: Kind.OTHER

private fun visible(f: File) = f.name != "Android" && !f.name.startsWith(".") && f.name != TRASH_NAME

fun findByType(root: File, types: Set<String>): List<File> = root.walkTopDown()
    .onEnter { it == root || visible(it) }
    .filter { it.isFile && it.extension.lowercase() in types }
    .sortedByDescending { it.lastModified() }
    .toList()

fun recent(root: File): List<File> = root.walkTopDown()
    .onEnter { it == root || visible(it) }
    .filter { it.isFile && !it.name.startsWith(".") }
    .sortedByDescending { it.lastModified() }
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

fun thumbnail(f: File, kind: Kind): Bitmap? = thumbs.get(f.path) ?: runCatching {
    if (kind == Kind.VIDEO) ThumbnailUtils.createVideoThumbnail(f, Size(160, 160), null)
    else ThumbnailUtils.createImageThumbnail(f, Size(160, 160), null)
}.getOrNull()?.also { thumbs.put(f.path, it) }

private fun uriFor(context: Context, f: File) =
    FileProvider.getUriForFile(context, "com.barslan.dosyalar.files", f)

private fun mime(f: File) =
    if (f.extension.lowercase() == "apk") "application/vnd.android.package-archive"
    else MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"

fun openFile(context: Context, f: File) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(context, f), mime(f))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }.onFailure { Toast.makeText(context, "Bu dosyayı açacak uygulama yok.", Toast.LENGTH_SHORT).show() }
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
        .putString(target.name, origin + "\n" + f.name).apply()
    ok
}.getOrDefault(false)

/** Silinenler'deki öğeyi eski klasörüne geri koyar; eski klasör yoksa Depolama'nın köküne. */
fun restoreFromTrash(context: Context, f: File, root: File): Boolean = runCatching {
    val prefs = context.getSharedPreferences(TRASH_PREFS, Context.MODE_PRIVATE)
    val saved = prefs.getString(f.name, null)
    val originDir = saved?.substringBefore('\n')?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isDirectory } ?: root
    val originName = saved?.substringAfter('\n', "")?.takeIf { it.isNotBlank() } ?: f.name
    val target = freeName(originDir, originName)
    val ok = f.renameTo(target) || (f.copyRecursively(target, overwrite = false) && f.deleteRecursively())
    if (ok) prefs.edit().remove(f.name).apply()
    ok
}.getOrDefault(false)

/** Silinenler klasöründeki öğeler, en yeni silinen en üstte. */
fun trashItems(root: File): List<File> = File(root, TRASH_NAME).listFiles().orEmpty()
    .sortedByDescending { it.lastModified() }
