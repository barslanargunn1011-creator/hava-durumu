package com.barslan.mesajlar

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

/** Zamanlanmış mesaj: belirtilen saatte AlarmManager ile gönderilir. */
data class Planned(val id: Long, val address: String, val body: String, val at: Long, val undo: Boolean = false)

object Schedule {
    private fun prefs(c: Context) = c.getSharedPreferences("schedule", Context.MODE_PRIVATE)

    fun all(c: Context): List<Planned> = runCatching {
        val a = JSONArray(prefs(c).getString("list", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Planned(o.getLong("id"), o.getString("a"), o.getString("b"), o.getLong("t"), o.optBoolean("u")) } }
    }.getOrDefault(emptyList())

    private fun save(c: Context, list: List<Planned>) {
        val a = JSONArray(); list.forEach { a.put(JSONObject().put("id", it.id).put("a", it.address).put("b", it.body).put("t", it.at).put("u", it.undo)) }
        prefs(c).edit().putString("list", a.toString()).apply()
        changes.intValue++
    }

    fun forAddress(c: Context, address: String) = all(c).filter { it.address == address }.sortedBy { it.at }

    private fun pending(c: Context, id: Long) = PendingIntent.getBroadcast(c, id.toInt(),
        Intent(c, ScheduledSendReceiver::class.java).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Gönder'e basınca mesaj bu kadar bekler; bu sürede geri alınabilir. */
    const val UNDO_MS = 5_000L

    /**
     * Kısa geri alma süresiyle gönderir. Süreyi uygulama sayar; uygulama bu arada kapanırsa kayıt durur ve
     * yedek alarm mesajı yine gönderir. [fire] kaydı sildiği için mesaj iki kez gitmez.
     */
    @Synchronized fun sendWithUndo(c: Context, address: String, body: String) {
        val app = c.applicationContext
        val p = Planned(System.currentTimeMillis(), address, body, System.currentTimeMillis() + UNDO_MS, true)
        save(app, all(app) + p)
        arm(app, p.copy(at = p.at + 10_000L))
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ fire(app, p.id) }, UNDO_MS)
    }

    @Synchronized fun add(c: Context, address: String, body: String, at: Long) {
        val p = Planned(System.currentTimeMillis(), address, body, at)
        save(c, all(c) + p)
        arm(c, p)
    }

    /** Mesaj zaten gönderildiyse false. */
    @Synchronized fun cancel(c: Context, id: Long): Boolean {
        c.getSystemService(AlarmManager::class.java).cancel(pending(c, id))
        val list = all(c)
        if (list.none { it.id == id }) return false
        save(c, list.filter { it.id != id })
        return true
    }

    private fun arm(c: Context, p: Planned) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = pending(c, p.id)
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.at, pi)
    }

    /** Telefon yeniden başlayınca alarmlar silinir; kayıttakileri yeniden kur (vakti geçenleri hemen gönder). */
    fun rearm(c: Context) = all(c).forEach { arm(c, if (it.at < System.currentTimeMillis()) it.copy(at = System.currentTimeMillis() + 5_000) else it) }

    @Synchronized fun fire(c: Context, id: Long) {
        val p = all(c).firstOrNull { it.id == id } ?: return
        save(c, all(c).filter { it.id != id })
        c.getSystemService(AlarmManager::class.java).cancel(pending(c, id))
        runCatching { send(c, p.address, p.body) }
    }
}

class ScheduledSendReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Schedule.rearm(c)
        else Schedule.fire(c, intent.getLongExtra("id", 0))
    }
}
