package com.barslan.hesap

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Döviz çevirici için kurlar (Altın ve Döviz ile aynı kaynak). Son alınan kurlar saklanır, internet yoksa onlar kullanılır. */
object Fx {
    private val ITEMS = listOf(
        Triple("Dolar", "USD", "USD"), Triple("Euro", "EUR", "EUR"), Triple("Sterlin", "GBP", "GBP"),
        Triple("İsviçre Frangı", "CHF", "CHF"), Triple("Gram Altın", "gr", "gram-altin"), Triple("Çeyrek Altın", "çyr", "ceyrek-altin")
    )
    private fun norm(s: String) = s.lowercase(Locale("tr", "TR"))
        .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u').replace('ş', 's').replace('ö', 'o').replace('ç', 'c').filter { it.isLetterOrDigit() }
    private fun num(raw: String): Double {
        var s = raw.replace("%", "").replace("$", "").replace("₺", "").trim()
        if (s.contains(',')) s = s.replace(".", "").replace(',', '.')
        return s.toDoubleOrNull() ?: 0.0
    }

    fun cached(c: Context): Map<String, Double> {
        val o = runCatching { JSONObject(c.getSharedPreferences("fx", Context.MODE_PRIVATE).getString("r", "{}")!!) }.getOrDefault(JSONObject())
        return o.keys().asSequence().associateWith { o.getDouble(it) }
    }
    fun stamp(c: Context) = c.getSharedPreferences("fx", Context.MODE_PRIVATE).getLong("at", 0)

    suspend fun refresh(c: Context): Map<String, Double> = withContext(Dispatchers.IO) {
        runCatching {
            val con = URL("https://finans.truncgil.com/today.json").openConnection() as HttpURLConnection
            con.connectTimeout = 10000; con.readTimeout = 10000; con.setRequestProperty("User-Agent", "Mozilla/5.0")
            val json = try { JSONObject(con.inputStream.bufferedReader().use { it.readText() }) } finally { con.disconnect() }
            val byKey = json.keys().asSequence().associateBy { norm(it) }
            val out = JSONObject()
            ITEMS.forEach { (name, _, key) ->
                val o = byKey[norm(key)]?.let { json.optJSONObject(it) } ?: return@forEach
                val sell = o.keys().asSequence().firstOrNull { norm(it) in setOf("satis", "selling") }?.let { num(o.optString(it)) } ?: 0.0
                if (sell > 0) out.put(name, sell)
            }
            if (out.length() > 0) c.getSharedPreferences("fx", Context.MODE_PRIVATE).edit().putString("r", out.toString())
                .putLong("at", System.currentTimeMillis()).apply()
        }
        cached(c)
    }

    /** Türk lirası tabanlı birim listesi (1 birim = kaç TL). */
    fun units(rates: Map<String, Double>): List<Birim> =
        listOf(Birim("Türk Lirası", "₺", { it }, { it })) + ITEMS.mapNotNull { (name, sym, _) ->
            rates[name]?.let { r -> Birim(name, sym, { it * r }, { it / r }) }
        }
}
