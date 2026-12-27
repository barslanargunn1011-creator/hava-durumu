package com.barslan.iptv

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Process

/**
 * Prizma Home'un ana ekranına ve TV Kumandası'na favori kanalları verir; kumandanın komutlarını eşleşmiş TV'ye iletir.
 * Yalnızca aynı imzalı uygulamalar kullanabilir.
 */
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
    /** Kumandadan: "durum", "tus" (arg: tuş) ve "oynat" (arg: kanal). Yanıt: bagli, ad ve TV'nin durumu (json). */
    override fun call(m: String, a: String?, x: android.os.Bundle?): android.os.Bundle? {
        val c = context ?: return null; val y = android.os.Bundle()
        if (c.packageManager.checkSignatures(Binder.getCallingUid(), Process.myUid()) != PackageManager.SIGNATURE_MATCH) return null
        val kimlik = Binder.clearCallingIdentity()
        try {
            y.putBoolean("eslesmis", Ag.bagli); if (!Ag.bagli) return y
            Ag.uyanik(); var e = Ag.tv(); val son = System.currentTimeMillis() + 3500
            while (e == null && System.currentTimeMillis() < son) { Thread.sleep(150); e = Ag.tv() }
            y.putBoolean("bagli", e != null); if (e == null) return y
            y.putString("ad", e.ad)
            val j = when (m) {
                "oynat" -> { val o = a?.let { k -> Merkez.kat.bul(k) ?: Merkez.favoriler().firstOrNull { it.anahtar == k } } ?: return y; org.json.JSONObject().put("t", "oynat").put("oge", o.json()) }
                "tus" -> org.json.JSONObject().put("t", "tus").put("c", a); else -> org.json.JSONObject().put("t", "durum") }
            val r = Ag.sor(e, j); y.putBoolean("bagli", r != null); r?.let { d ->
                y.putBoolean("oynuyor", d.optBoolean("oynuyor")); y.putBoolean("canli", d.optBoolean("canli")); y.putLong("konum", d.optLong("ko")); y.putLong("sure", d.optLong("su"))
                d.optJSONObject("oge")?.let { val o = ogeden(it); y.putString("anahtar", o.anahtar); y.putString("baslik", Merkez.ad(o)); y.putString("grup", o.grup); y.putString("logo", o.logo) } }
        } finally { Binder.restoreCallingIdentity(kimlik) }
        return y
    }
    override fun getType(u: Uri) = "vnd.android.cursor.dir/kanal"
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
