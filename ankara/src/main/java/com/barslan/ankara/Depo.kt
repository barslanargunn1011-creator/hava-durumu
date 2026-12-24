package com.barslan.ankara

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Favoriler, ev/iş ve son aramalar; yalnızca telefonda durur. */
object Depo {
    private lateinit var p: SharedPreferences
    var duraklar by mutableStateOf<List<Durak>>(emptyList()); private set
    var hatlar by mutableStateOf<List<Pair<String, String>>>(emptyList()); private set
    var ev by mutableStateOf<Yer?>(null); private set
    var isYeri by mutableStateOf<Yer?>(null); private set
    var sonlar by mutableStateOf<List<Yer>>(emptyList()); private set

    fun hazirla(c: Context) {
        if (::p.isInitialized) return
        p = c.applicationContext.getSharedPreferences("ankara", Context.MODE_PRIVATE)
        duraklar = liste("duraklar") { Durak(it.getString("no"), it.getString("ad")) }
        hatlar = liste("hatlar") { it.getString("kod") to it.getString("ad") }
        sonlar = liste("sonlar", ::yer)
        ev = tek("ev"); isYeri = tek("is")
    }

    fun durakDegistir(d: Durak) {
        duraklar = if (duraklar.any { it.no == d.no }) duraklar.filter { it.no != d.no } else duraklar + Durak(d.no, d.ad)
        yaz("duraklar", duraklar) { JSONObject().put("no", it.no).put("ad", it.ad) }
    }

    fun hatDegistir(kod: String, ad: String) {
        hatlar = if (hatlar.any { it.first == kod }) hatlar.filter { it.first != kod } else hatlar + (kod to ad)
        yaz("hatlar", hatlar) { JSONObject().put("kod", it.first).put("ad", it.second) }
    }

    fun evYap(y: Yer?) { ev = y; p.edit().putString("ev", y?.let { json(it).toString() }).apply() }
    fun isYap(y: Yer?) { isYeri = y; p.edit().putString("is", y?.let { json(it).toString() }).apply() }

    fun sonEkle(y: Yer) {
        sonlar = (listOf(y) + sonlar.filter { it.ad != y.ad }).take(8)
        yaz("sonlar", sonlar, ::json)
    }

    private fun json(y: Yer) = JSONObject().put("ad", y.ad).put("lat", y.nokta.lat).put("lng", y.nokta.lng)
    private fun yer(o: JSONObject) = Yer(o.getString("ad"), Nokta(o.getDouble("lat"), o.getDouble("lng")))
    private fun tek(k: String) = runCatching { p.getString(k, null)?.let { yer(JSONObject(it)) } }.getOrNull()
    private fun <T> liste(k: String, f: (JSONObject) -> T): List<T> = runCatching {
        val a = JSONArray(p.getString(k, "[]")); (0 until a.length()).map { f(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())
    private fun <T> yaz(k: String, l: List<T>, f: (T) -> JSONObject) =
        p.edit().putString(k, JSONArray().apply { l.forEach { put(f(it)) } }.toString()).apply()
}
