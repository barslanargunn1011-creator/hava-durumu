package com.barslan.pil

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

object Ayar {
    fun p(c: Context) = c.getSharedPreferences("pil", Context.MODE_PRIVATE)
    fun uyari(c: Context) = p(c).getBoolean("uyari", true)
    fun sinir(c: Context) = p(c).getInt("sinir", 80)
}

data class Pil(val yuzde: Int, val takili: Boolean, val dolu: Boolean, val derece: Float, val kalanDk: Int, val dongu: Int) {
    val kalan: String get() = when { dolu -> "Dolu"; kalanDk <= 0 -> "Hesaplanıyor"; else -> sure(kalanDk) }
    val isi: String get() = when { derece >= 45 -> "çok sıcak"; derece >= 39 -> "sıcak"; derece < 5 -> "soğuk"; else -> "normal" }
}

fun sure(dk: Int) = if (dk < 60) "$dk dk" else if (dk % 60 == 0) "${dk / 60} sa" else "${dk / 60} sa ${dk % 60} dk"

fun pilOku(c: Context, gelen: Intent? = null): Pil {
    val i = gelen ?: c.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: Intent()
    val yuzde = (i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100f / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)).roundToInt()
    val takili = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    val dolu = takili && (yuzde >= 100 || i.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_FULL)
    val bm = c.getSystemService(BatteryManager::class.java)
    val dk = if (takili) runCatching { bm.computeChargeTimeRemaining() }.getOrDefault(-1L).let { if (it > 0) (it / 60_000).toInt().coerceAtLeast(1) else Gecmis.kalan(c, yuzde, true) }
    else (if (Build.VERSION.SDK_INT >= 31) runCatching { c.getSystemService(PowerManager::class.java).batteryDischargePrediction?.toMinutes()?.toInt() }.getOrNull() else null)
        ?.takeIf { it > 0 } ?: Gecmis.kalan(c, yuzde, false)
    return Pil(yuzde, takili, dolu, i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f, dk, i.getIntExtra("android.os.extra.CYCLE_COUNT", 0))
}

/** Yüzde her değiştiğinde "zaman,yüzde,takılı" kaydı; kalan süre telefonun kendi tahmini yoksa buradan hesaplanır. */
object Gecmis {
    private class Kayit(val t: Long, val y: Int, val takili: Boolean)
    private fun oku(c: Context) = Ayar.p(c).getString("gecmis", "").orEmpty().split(";").mapNotNull {
        val a = it.split(","); if (a.size == 3) Kayit(a[0].toLongOrNull() ?: return@mapNotNull null, a[1].toIntOrNull() ?: return@mapNotNull null, a[2] == "1") else null
    }
    fun ekle(c: Context, p: Pil) {
        val l = oku(c); val son = l.lastOrNull()
        if (son != null && son.y == p.yuzde && son.takili == p.takili) return
        val yeni = (l + Kayit(System.currentTimeMillis(), p.yuzde, p.takili)).takeLast(200)
        Ayar.p(c).edit().putString("gecmis", yeni.joinToString(";") { "${it.t},${it.y},${if (it.takili) 1 else 0}" }).apply()
        saglikOrnegi(c, p)
    }
    fun kalan(c: Context, yuzde: Int, takili: Boolean): Int {
        val seri = oku(c).takeLastWhile { it.takili == takili }.filter { System.currentTimeMillis() - it.t < 8 * 3_600_000L }
        val ilk = seri.firstOrNull() ?: return -1
        val fark = abs(yuzde - ilk.y)
        if (fark < 3) return -1
        val dkYuzde = (System.currentTimeMillis() - ilk.t) / 60_000f / fark
        return (dkYuzde * (if (takili) 100 - yuzde else yuzde)).roundToInt()
    }

    /** Pilin şimdiki tam kapasitesi / fabrika kapasitesi. Telefonun verdiği sayılara dayanan bir tahmindir. */
    private fun saglikOrnegi(c: Context, p: Pil) {
        if (p.yuzde !in 40..95) return
        val uah = c.getSystemService(BatteryManager::class.java).getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val fabrika = fabrika(c)
        if (uah <= 0 || fabrika < 1000) return
        val oran = (uah / 1000.0 / (p.yuzde / 100.0) / fabrika * 100).roundToInt()
        if (oran !in 40..120) return
        val l = Ayar.p(c).getString("saglik", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() } + oran
        Ayar.p(c).edit().putString("saglik", l.takeLast(40).joinToString(",")).apply()
    }
    fun saglik(c: Context, p: Pil): Int? {
        fun l() = Ayar.p(c).getString("saglik", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }.sorted()
        if (l().isEmpty()) saglikOrnegi(c, p)
        return l().let { if (it.isEmpty()) null else it[it.size / 2].coerceAtMost(100) }
    }
    @SuppressLint("PrivateApi")
    fun fabrika(c: Context): Double = runCatching {
        val k = Class.forName("com.android.internal.os.PowerProfile")
        k.getMethod("getBatteryCapacity").invoke(k.getConstructor(Context::class.java).newInstance(c)) as Double
    }.getOrDefault(0.0)
}

class Kullanim(val bugunDk: Int, val dunDk: Int, val uygulamalar: List<Pair<String, Int>>)

fun kullanimIzni(c: Context) = c.getSystemService(AppOpsManager::class.java)
    .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED

/** Bugünün ve dünün ekran süresi, bugün ekranda en çok kalan uygulamalar. */
fun kullanim(c: Context): Kullanim {
    val simdi = System.currentTimeMillis()
    fun gun(g: Long) = LocalDate.now().minusDays(g).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val usm = c.getSystemService(UsageStatsManager::class.java)
    val pm = c.packageManager
    val ev = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName

    fun tara(bas: Long, bit: Long): Pair<Long, Map<String, Long>> {
        val e = usm.queryEvents(bas, bit); val o = UsageEvents.Event()
        var ekran = 0L; var acilis = -1L; var ilk = true
        val top = HashMap<String, Long>(); var on: String? = null; var onT = 0L
        fun kapat(t: Long) { on?.let { top[it] = (top[it] ?: 0) + (t - onT) }; on = null }
        while (e.hasNextEvent()) {
            e.getNextEvent(o); val t = o.timeStamp
            when (o.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> { acilis = t; ilk = false }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> { if (acilis >= 0) ekran += t - acilis else if (ilk) ekran += t - bas; acilis = -1; ilk = false; kapat(t) }
                UsageEvents.Event.ACTIVITY_RESUMED -> { kapat(t); on = o.packageName; onT = t }
                UsageEvents.Event.ACTIVITY_PAUSED -> if (on == o.packageName) kapat(t)
            }
        }
        if (acilis >= 0) ekran += bit - acilis
        kapat(bit)
        return ekran to top
    }
    val (bugun, uyg) = tara(gun(0), simdi)
    val (dun, _) = tara(gun(1), gun(0))
    val liste = uyg.filterKeys { it != ev && it != c.packageName && it != "com.android.systemui" }.entries.sortedByDescending { it.value }.take(5).filter { it.value >= 60_000 }.map { (k, v) ->
        (runCatching { pm.getApplicationLabel(pm.getApplicationInfo(k, 0)).toString() }.getOrDefault(k)) to (v / 60_000).toInt()
    }
    return Kullanim((bugun / 60_000).toInt(), (dun / 60_000).toInt(), liste)
}
