package com.barslan.piyasa

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fiyat geçmişi ve fiyat alarmları.
 * Kaynak geçmiş veri vermediği için geçmiş, telefonda biriktirilir: her yenilemede (en sık 10 dakikada bir) satış fiyatı kaydedilir,
 * 30 günden eskiler silinir. Grafik, uygulama kurulduktan sonra dolmaya başlar.
 */
object History {
    private const val KEEP = 30L * 24 * 3600_000
    private fun prefs(c: Context) = c.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun points(c: Context, name: String): List<Pair<Long, Double>> = runCatching {
        val a = JSONArray(prefs(c).getString(name, "[]"))
        (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getLong(0) to p.getDouble(1) } }
    }.getOrDefault(emptyList())

    fun record(c: Context, quotes: Map<String, Quote>) {
        val now = System.currentTimeMillis()
        val e = prefs(c).edit()
        quotes.values.forEach { q ->
            if (q.sell <= 0) return@forEach
            val old = points(c, q.name).filter { now - it.first < KEEP }
            if (old.isNotEmpty() && now - old.last().first < 10 * 60_000) return@forEach
            val a = JSONArray(); (old + (now to q.sell)).forEach { (t, v) -> a.put(JSONArray().put(t).put(v)) }
            e.putString(q.name, a.toString())
        }
        e.apply()
        checkAlarms(c, quotes)
    }

    // ---- Alarmlar ----
    data class Alarm(val id: Long, val name: String, val above: Boolean, val price: Double)

    fun alarms(c: Context): List<Alarm> = runCatching {
        val a = JSONArray(prefs(c).getString("_alarms", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Alarm(o.getLong("id"), o.getString("n"), o.getBoolean("u"), o.getDouble("p")) } }
    }.getOrDefault(emptyList())

    private fun saveAlarms(c: Context, list: List<Alarm>) {
        val a = JSONArray(); list.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("u", it.above).put("p", it.price)) }
        prefs(c).edit().putString("_alarms", a.toString()).apply()
    }

    fun addAlarm(c: Context, name: String, above: Boolean, price: Double) =
        saveAlarms(c, alarms(c) + Alarm(System.currentTimeMillis(), name, above, price))

    fun removeAlarm(c: Context, id: Long) = saveAlarms(c, alarms(c).filter { it.id != id })

    /** Hedefe ulaşan alarm bir kez bildirim verir ve silinir. */
    private fun checkAlarms(c: Context, quotes: Map<String, Quote>) {
        val hit = alarms(c).filter { a -> quotes[a.name]?.sell?.let { s -> s > 0 && if (a.above) s >= a.price else s <= a.price } == true }
        if (hit.isEmpty()) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("alarm", "Fiyat alarmları", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        hit.forEach { a ->
            val q = quotes[a.name]!!
            runCatching {
                nm.notify(a.id.toInt(), android.app.Notification.Builder(c, "alarm")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("${a.name} ${if (a.above) "yükseldi" else "düştü"}")
                    .setContentText("Şu an ${money(q.sell, q.usd)} · hedefin ${money(a.price, q.usd)}")
                    .setContentIntent(open).setAutoCancel(true).build())
            }
        }
        saveAlarms(c, alarms(c).filter { a -> hit.none { it.id == a.id } })
    }
}
