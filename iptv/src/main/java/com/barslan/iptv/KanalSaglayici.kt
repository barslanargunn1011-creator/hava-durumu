package com.barslan.iptv

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Process

/** Prizma Home'un ana ekranına favori kanalları verir. Yalnızca aynı imzalı uygulamalar okuyabilir. */
class KanalSaglayici : ContentProvider() {
    override fun onCreate() = true
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        val c = context ?: return null
        if (c.packageManager.checkSignatures(Binder.getCallingUid(), Process.myUid()) != PackageManager.SIGNATURE_MATCH) return null
        val k = MatrixCursor(arrayOf("anahtar", "ad", "logo", "program", "bas", "bit")); val kimlik = Binder.clearCallingIdentity()
        try {
            val t = System.currentTimeMillis(); val l = Merkez.favoriler(CANLI).ifEmpty { Merkez.sonlar().map { it.oge }.filter { it.tur == CANLI } }.take(15)
            val prog = runCatching { Merkez.kat.akislar(l.map { it.epg }, t, t + 1) }.getOrDefault(emptyMap())
            l.forEach { x -> val y = prog[x.epg]?.firstOrNull(); k.addRow(arrayOf(x.anahtar, Merkez.ad(x), x.logo, y?.ad.orEmpty(), y?.bas ?: 0L, y?.bit ?: 0L)) }
        } finally { Binder.restoreCallingIdentity(kimlik) }
        return k
    }
    override fun getType(u: Uri) = "vnd.android.cursor.dir/kanal"
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
