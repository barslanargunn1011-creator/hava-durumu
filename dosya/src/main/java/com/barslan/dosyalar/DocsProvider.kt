package com.barslan.dosyalar

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException

/**
 * Dosya Yöneticisi'ni sistemin dosya seçicisine bağlar: diğer uygulamalarda "Dosya seç" dediğinde
 * bu uygulama da kaynak olarak listelenir. Yalnızca okuma; depolama izni yoksa kök gösterilmez.
 */
class DocsProvider : DocumentsProvider() {

    private val root: File by lazy { Environment.getExternalStorageDirectory() }

    override fun onCreate() = true

    override fun queryRoots(projection: Array<String>?): Cursor {
        val columns = projection ?: ROOT_COLUMNS
        val c = MatrixCursor(columns)
        if (Environment.isExternalStorageManager()) {
            c.addValues(columns, mapOf(
                Root.COLUMN_ROOT_ID to ROOT_ID,
                Root.COLUMN_DOCUMENT_ID to root.path,
                Root.COLUMN_TITLE to "Dosya Yöneticisi",
                Root.COLUMN_SUMMARY to "Dahili depolama",
                Root.COLUMN_FLAGS to (Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_IS_CHILD),
                Root.COLUMN_MIME_TYPES to "*/*",
                Root.COLUMN_ICON to (context?.applicationInfo?.icon ?: 0),
            ))
        }
        return c
    }

    override fun queryDocument(documentId: String, projection: Array<String>?): Cursor {
        val columns = projection ?: DOC_COLUMNS
        return MatrixCursor(columns).apply { addDoc(file(documentId), columns) }
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<String>?, sortOrder: String?): Cursor {
        val columns = projection ?: DOC_COLUMNS
        val c = MatrixCursor(columns)
        file(parentDocumentId).listFiles()
            ?.filter { !it.name.startsWith(".") }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.forEach { c.addDoc(it, columns) }
        return c
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        file(documentId).canonicalPath.startsWith(file(parentDocumentId).canonicalPath + File.separator)

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val f = file(documentId)
        if (mode != "r" || !f.isFile) throw FileNotFoundException("Yalnızca okuma")
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
    }

    /** Kimlik olarak mutlak yol kullanılır; depo kökünün dışına çıkılmasına izin verilmez. */
    private fun file(id: String): File {
        val f = File(id)
        if (!f.canonicalPath.startsWith(root.canonicalPath)) throw FileNotFoundException("Kapsam dışı")
        return f
    }

    private fun MatrixCursor.addDoc(f: File, columns: Array<String>) {
        val values = if (f.isDirectory) mapOf(
            Document.COLUMN_DOCUMENT_ID to f.path,
            Document.COLUMN_DISPLAY_NAME to if (f == root) "Dahili depolama" else f.name,
            Document.COLUMN_MIME_TYPE to Document.MIME_TYPE_DIR,
            Document.COLUMN_LAST_MODIFIED to f.lastModified(),
            Document.COLUMN_FLAGS to 0,
        ) else mapOf(
            Document.COLUMN_DOCUMENT_ID to f.path,
            Document.COLUMN_DISPLAY_NAME to f.name,
            Document.COLUMN_MIME_TYPE to mimeOf(f),
            Document.COLUMN_LAST_MODIFIED to f.lastModified(),
            Document.COLUMN_SIZE to f.length(),
            Document.COLUMN_FLAGS to 0,
        )
        addValues(columns, values)
    }

    private fun MatrixCursor.addValues(columns: Array<String>, values: Map<String, Any?>) {
        val row = newRow()
        columns.forEach { row.add(values[it]) }
    }

    private fun mimeOf(f: File): String = when (f.extension.lowercase()) {
        "apk" -> "application/vnd.android.package-archive"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"
    }

    companion object {
        const val AUTHORITY = "com.barslan.dosyalar.documents"
        private const val ROOT_ID = "storage"
        private val ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID, Root.COLUMN_MIME_TYPES, Root.COLUMN_FLAGS, Root.COLUMN_ICON,
            Root.COLUMN_TITLE, Root.COLUMN_SUMMARY, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_AVAILABLE_BYTES,
        )
        private val DOC_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS, Document.COLUMN_SIZE,
        )
    }
}
