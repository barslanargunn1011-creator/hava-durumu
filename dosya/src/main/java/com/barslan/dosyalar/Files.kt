package com.barslan.dosyalar

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

val CATEGORIES = linkedMapOf(
    "🖼️ Resimler" to setOf("jpg", "jpeg", "png", "gif", "webp", "heic"),
    "🎬 Videolar" to setOf("mp4", "mkv", "mov", "avi", "3gp", "webm"),
    "🎵 Müzik" to setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus"),
    "📄 Belgeler" to setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt"),
    "📦 APK" to setOf("apk"),
    "🗜️ Arşivler" to setOf("zip", "rar", "7z", "tar", "gz")
)

fun fileIcon(f: File): String {
    if (f.isDirectory) return "📁"
    val ext = f.extension.lowercase()
    return CATEGORIES.entries.firstOrNull { ext in it.value }?.key?.substringBefore(' ') ?: "📃"
}

fun findByType(root: File, types: Set<String>): List<File> = root.walkTopDown()
    .onEnter { it.name != "Android" && !it.name.startsWith(".") }
    .filter { it.isFile && it.extension.lowercase() in types }
    .sortedByDescending { it.lastModified() }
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
