package com.barslan.piyasa

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Item(val name: String, val keys: List<String>, val usd: Boolean = false)
data class Quote(val name: String, val buy: Double, val sell: Double, val change: Double, val usd: Boolean)

val GOLD = listOf(
    Item("Gram Altın", listOf("gram-altin", "Gram Altın")),
    Item("Çeyrek Altın", listOf("ceyrek-altin", "Çeyrek Altın")),
    Item("Yarım Altın", listOf("yarim-altin", "Yarım Altın")),
    Item("Tam Altın", listOf("tam-altin", "Tam Altın")),
    Item("Cumhuriyet", listOf("cumhuriyet-altini", "Cumhuriyet Altını")),
    Item("Ons ($)", listOf("ons", "Ons"), usd = true),
    Item("22 Ayar Bilezik", listOf("22-ayar-bilezik", "22 Ayar Bilezik")),
    Item("Gümüş (gram)", listOf("gumus", "Gümüş"))
)

val FX = listOf(
    Item("Dolar", listOf("USD", "ABD DOLARI")),
    Item("Euro", listOf("EUR", "EURO")),
    Item("Sterlin", listOf("GBP", "İNGİLİZ STERLİNİ")),
    Item("İsviçre Frangı", listOf("CHF", "İSVİÇRE FRANGI")),
    Item("Riyal", listOf("SAR", "SUUDİ ARABİSTAN RİYALİ")),
    Item("Kanada Doları", listOf("CAD", "KANADA DOLARI")),
    Item("Ruble", listOf("RUB", "RUS RUBLESİ")),
    Item("Japon Yeni", listOf("JPY", "JAPON YENİ"))
)

private fun norm(s: String) = s.lowercase(Locale("tr", "TR"))
    .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u').replace('ş', 's').replace('ö', 'o').replace('ç', 'c')
    .filter { it.isLetterOrDigit() }

/** "4.210,55" ya da "4210.55" ya da "%0,45" biçimlerini sayıya çevirir. */
fun parseNumber(raw: String): Double {
    var s = raw.replace("%", "").replace("$", "").replace("₺", "").trim()
    if (s.contains(',')) s = s.replace(".", "").replace(',', '.')
    return s.toDoubleOrNull() ?: 0.0
}

suspend fun fetchAll(): Pair<Map<String, Quote>, String> = withContext(Dispatchers.IO) {
    val c = URL("https://finans.truncgil.com/today.json").openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    c.setRequestProperty("User-Agent", "Mozilla/5.0")
    val json = try { JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
    val byKey = json.keys().asSequence().associateBy { norm(it) }
    val out = mutableMapOf<String, Quote>()
    for (item in GOLD + FX) {
        val key = item.keys.firstNotNullOfOrNull { byKey[norm(it)] } ?: continue
        val o = json.optJSONObject(key) ?: continue
        fun field(vararg names: String) = names.firstNotNullOfOrNull { n ->
            o.keys().asSequence().firstOrNull { norm(it) == norm(n) }?.let { o.optString(it) }
        }.orEmpty()
        out[item.name] = Quote(
            item.name, parseNumber(field("Alış", "Alis", "Buying")), parseNumber(field("Satış", "Satis", "Selling")),
            parseNumber(field("Değişim", "Degisim", "Change")), item.usd
        )
    }
    val stamp = json.optString("Update_Date", json.optString("Meta_Data")).ifBlank {
        SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())
    }
    out to stamp
}

fun money(v: Double, usd: Boolean) = if (usd) "$" + String.format(Locale("tr", "TR"), "%,.2f", v)
else String.format(Locale("tr", "TR"), if (v >= 1000) "%,.0f" else if (v >= 100) "%,.2f" else "%,.3f", v) + " ₺"

fun changeText(v: Double) = (if (v > 0) "▲" else if (v < 0) "▼" else "•") + String.format(Locale("tr", "TR"), "%%%.2f", kotlin.math.abs(v))

fun changeColor(v: Double) = when { v > 0 -> 0xFF34D07F.toInt(); v < 0 -> 0xFFFF6B6B.toInt(); else -> 0xFFB0B0B8.toInt() }

// ---- Kayıt ----

fun save(context: Context, quotes: Map<String, Quote>, stamp: String) {
    val o = JSONObject()
    quotes.values.forEach { o.put(it.name, JSONObject().put("b", it.buy).put("s", it.sell).put("c", it.change).put("u", it.usd)) }
    context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("q", o.toString())
        .putString("stamp", stamp).putLong("at", System.currentTimeMillis()).apply()
}

fun load(context: Context): Pair<Map<String, Quote>, Long> {
    val p = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    val o = runCatching { JSONObject(p.getString("q", "{}")!!) }.getOrDefault(JSONObject())
    val map = o.keys().asSequence().associateWith {
        val q = o.getJSONObject(it)
        Quote(it, q.optDouble("b"), q.optDouble("s"), q.optDouble("c"), q.optBoolean("u"))
    }
    return map to p.getLong("at", 0)
}

// ---- Widget'lar ----

open class MarketWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        draw(context)
        refreshNow(context)
    }
}
class GoldWidget : MarketWidget()
class GoldSmallWidget : MarketWidget()
class GoldMiniWidget : MarketWidget()
class FxMiniWidget : MarketWidget()
class FxWidget : MarketWidget()
class FxSmallWidget : MarketWidget()

private val rows = listOf(
    intArrayOf(R.id.r0, R.id.n0, R.id.p0, R.id.c0), intArrayOf(R.id.r1, R.id.n1, R.id.p1, R.id.c1),
    intArrayOf(R.id.r2, R.id.n2, R.id.p2, R.id.c2), intArrayOf(R.id.r3, R.id.n3, R.id.p3, R.id.c3),
    intArrayOf(R.id.r4, R.id.n4, R.id.p4, R.id.c4), intArrayOf(R.id.r5, R.id.n5, R.id.p5, R.id.c5)
)

fun draw(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val (quotes, at) = load(context)
    val time = if (at > 0) SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date(at)) else "—"
    val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    listOf(Triple(GoldMiniWidget::class.java, R.layout.w_mini_gold, GOLD[0]), Triple(FxMiniWidget::class.java, R.layout.w_mini_fx, FX[0])).forEach { (type, layout, item) ->
        val ids = miniIds(context, type)
        val q = quotes[item.name]
        if (ids.isNotEmpty()) mini(context, ids, layout, item.name + (q?.let { " " + changeText(it.change) } ?: ""),
            q?.let { money(it.sell, it.usd) } ?: "—", open)
    }
    val specs = listOf(
        Triple(GoldWidget::class.java, R.layout.widget_gold, GOLD.take(6)),
        Triple(GoldSmallWidget::class.java, R.layout.widget_gold_small, listOf(GOLD[0], GOLD[1], GOLD[5])),
        Triple(FxWidget::class.java, R.layout.widget_fx, FX.take(6)),
        Triple(FxSmallWidget::class.java, R.layout.widget_fx_small, FX.take(3))
    )
    for ((type, layout, items) in specs) {
        val ids = manager.getAppWidgetIds(ComponentName(context, type))
        if (ids.isEmpty()) continue
        val v = RemoteViews(context.packageName, layout)
        v.setTextViewText(R.id.stamp, time)
        rows.forEachIndexed { i, (row, name, price, change) ->
            val item = items.getOrNull(i)
            if (item == null) { runCatching { v.setViewVisibility(row, View.GONE) }; return@forEachIndexed }
            val q = quotes[item.name]
            v.setTextViewText(name, item.name)
            v.setTextViewText(price, q?.let { money(it.sell, it.usd) } ?: "—")
            v.setTextViewText(change, q?.let { changeText(it.change) } ?: "")
            v.setTextColor(change, changeColor(q?.change ?: 0.0))
        }
        v.setOnClickPendingIntent(R.id.root, open)
        manager.updateAppWidget(ids, v)
    }
}

class MarketWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching { fetchAll() }.fold(
        { (q, s) -> save(applicationContext, q, s); History.record(applicationContext, q); draw(applicationContext); Result.success() },
        { Result.retry() }
    )
}

fun refreshNow(context: Context) {
    val netRule = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    val wm = WorkManager.getInstance(context)
    wm.enqueueUniqueWork("now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<MarketWorker>().setConstraints(netRule).build())
    wm.enqueueUniquePeriodicWork("periodic", ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<MarketWorker>(15, TimeUnit.MINUTES).setConstraints(netRule).build())
}

// ---- 2×1 widget ----

/** 2×1 widget'ın kimlikleri; ekranda yoksa boş. */
private fun miniIds(c: Context, cls: Class<*>) =
    android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(android.content.ComponentName(c, cls))

/** Üstte küçük etiket, altta büyük değer. */
private fun mini(c: Context, ids: IntArray, layout: Int, label: CharSequence, main: CharSequence,
                 open: android.app.PendingIntent?) {
    val v = android.widget.RemoteViews(c.packageName, layout)
    v.setTextViewText(R.id.m_label, label); v.setTextViewText(R.id.m_main, main)
    open?.let { v.setOnClickPendingIntent(R.id.m_root, it) }
    android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids, v)
}
