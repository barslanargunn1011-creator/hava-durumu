package com.barslan.yedekbag

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Her uygulamada bulunan yedek kapısı. Yedekle uygulaması:
 *  - "export.zip" dosyasını okur: uygulamanın files, shared_prefs ve databases klasörleri
 *  - "import.zip" dosyasına yazar, sonra call("restore") ile geri yükletir.
 * Yalnızca aynı imzayla derlenmiş uygulamalar erişebilir.
 */
class YedekProvider : ContentProvider() {
    private val dirs = listOf("files", "shared_prefs", "databases", "no_backup")

    override fun onCreate() = true

    private fun base(): File = context!!.filesDir.parentFile!!

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val c = context ?: return null
        val name = uri.lastPathSegment ?: return null
        val tmp = File(c.cacheDir, "yedek").apply { mkdirs() }
        return when (name) {
            "export.zip" -> {
                val out = File(tmp, "export.zip")
                ZipOutputStream(out.outputStream().buffered()).use { z ->
                    for (d in dirs) {
                        val root = File(base(), d)
                        if (!root.exists()) continue
                        root.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.forEach { f ->
                            z.putNextEntry(ZipEntry(f.relativeTo(base()).path))
                            f.inputStream().use { it.copyTo(z) }
                            z.closeEntry()
                        }
                    }
                }
                ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            "import.zip" -> {
                val f = File(tmp, "import.zip"); f.delete(); f.createNewFile()
                ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE)
            }
            else -> null
        }
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val c = context ?: return null
        if (method != "restore") return null
        val zip = File(File(c.cacheDir, "yedek"), "import.zip")
        if (!zip.exists() || zip.length() == 0L) return Bundle().apply { putBoolean("ok", false) }
        val root = base().canonicalPath
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val out = File(base(), e.name)
                // Klasör dışına yazmayı engelle
                if (!out.canonicalPath.startsWith(root + File.separator)) continue
                if (dirs.none { e.name.startsWith("$it/") }) continue
                if (e.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                out.outputStream().use { z.copyTo(it) }
            }
        }
        zip.delete()
        // Uygulama yeni verilerle açılsın diye süreci kısa süre sonra kapat
        Handler(Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 400)
        return Bundle().apply { putBoolean("ok", true) }
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String = "application/zip"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
