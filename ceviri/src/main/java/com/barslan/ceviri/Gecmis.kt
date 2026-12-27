package com.barslan.ceviri

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Bir çeviri kaydı. */
data class Kayit(val kaynak: String, val hedef: String, val metin: String, val sonuc: String, val yildiz: Boolean)

/** Çeviri geçmişi ve yıldızlı çeviriler (cihazda saklanır). */
object Gecmis {
    private const val AD = "ceviri_gecmis"

    fun oku(c: Context): MutableList<Kayit> {
        val a = JSONArray(c.getSharedPreferences(AD, 0).getString("liste", "[]") ?: "[]")
        return MutableList(a.length()) { i ->
            a.getJSONObject(i).let { Kayit(it.getString("k"), it.getString("h"), it.getString("m"), it.getString("s"), it.optBoolean("y")) }
        }
    }

    private fun yaz(c: Context, l: List<Kayit>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("k", it.kaynak).put("h", it.hedef).put("m", it.metin).put("s", it.sonuc).put("y", it.yildiz)) }
        c.getSharedPreferences(AD, 0).edit().putString("liste", a.toString()).apply()
    }

    fun ekle(c: Context, kaynak: String, hedef: String, metin: String, sonuc: String) {
        val l = oku(c)
        if (l.any { it.metin == metin && it.hedef == hedef }) return
        l.add(0, Kayit(kaynak, hedef, metin, sonuc, false))
        yaz(c, l.take(100))
    }

    fun yildizli(c: Context, metin: String, hedef: String): Boolean =
        oku(c).any { it.metin == metin && it.hedef == hedef && it.yildiz }

    fun yildizla(c: Context, metin: String, hedef: String) {
        val l = oku(c)
        val i = l.indexOfFirst { it.metin == metin && it.hedef == hedef }
        if (i >= 0) { l[i] = l[i].copy(yildiz = !l[i].yildiz); yaz(c, l) }
    }

    fun sil(c: Context, k: Kayit) {
        yaz(c, oku(c).filterNot { it.metin == k.metin && it.hedef == k.hedef })
    }
}
