package com.barslan.duvar

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.Calendar

/** Gündüz ve gece için ayrı duvar kâğıdı. Resimler hazır kırpılmış saklanır, değişim internetsiz olur. */
object GunGece {
    fun dosya(c: Context, gece: Boolean) = File(c.filesDir, if (gece) "gece.png" else "gunduz.png")
    fun hazir(c: Context) = dosya(c, true).exists() && dosya(c, false).exists()
    fun acik(c: Context) = Depo.prefs(c).getBoolean("gg", false)
    /** Gece yarısından dakika. */
    fun saat(c: Context, gece: Boolean) = Depo.prefs(c).getInt(if (gece) "ggGece" else "ggGunduz", if (gece) 19 * 60 else 7 * 60)

    fun ata(c: Context, gece: Boolean, b: Bitmap, x: Float) {
        val f = dosya(c, gece); val t = File(f.path + ".tmp")
        t.outputStream().use { Depo.kirp(c, b, x).compress(Bitmap.CompressFormat.PNG, 100, it) }; t.renameTo(f)
        if (acik(c)) { Depo.prefs(c).edit().remove("ggSon").apply(); uygula(c) }
    }
    fun ayarla(c: Context, acik: Boolean) {
        // İki otomatik değişim birbirini bozmasın
        Depo.prefs(c).edit().putBoolean("gg", acik).remove("ggSon").apply { if (acik) putInt("saat", 0) }.apply()
        if (acik) Depo.planla(c); planla(c)
    }
    fun saatAyarla(c: Context, gece: Boolean, dk: Int) { Depo.prefs(c).edit().putInt(if (gece) "ggGece" else "ggGunduz", dk).apply(); planla(c) }

    fun geceMi(simdi: Int, gunduz: Int, gece: Int) = if (gunduz <= gece) simdi < gunduz || simdi >= gece else simdi in gece until gunduz

    /** Şu ana uygun resmi koyar; zaten o duruyorsa dokunmaz. */
    @Synchronized fun uygula(c: Context) {
        if (!acik(c) || !hazir(c)) return
        val k = Calendar.getInstance(); val g = geceMi(k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE), saat(c, false), saat(c, true))
        val p = Depo.prefs(c); val son = if (g) "gece" else "gunduz"; if (p.getString("ggSon", "") == son) return
        val b = BitmapFactory.decodeFile(dosya(c, g).path) ?: return
        val wm = WallpaperManager.getInstance(c); val yer = p.getInt("yer", 3)
        if (yer and 1 != 0) wm.setBitmap(b, null, true, WallpaperManager.FLAG_SYSTEM)
        if (yer and 2 != 0) wm.setBitmap(b, null, true, WallpaperManager.FLAG_LOCK)
        p.edit().putString("ggSon", son).apply()
    }

    fun planla(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, 7, Intent(c, GunGeceAlici::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi); if (!acik(c)) return
        val sonraki = listOf(false, true).minOf { g ->
            Calendar.getInstance().apply { val m = saat(c, g); set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, sonraki, pi)
    }
}

/** Gündüz/gece saati geldi, telefon açıldı ya da saat değişti. */
class GunGeceAlici : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val p = goAsync(); val a = c.applicationContext
        Thread { try { GunGece.uygula(a); GunGece.planla(a) } catch (_: Exception) { } finally { p.finish() } }.start()
    }
}
