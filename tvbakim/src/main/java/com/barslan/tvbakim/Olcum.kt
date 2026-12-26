package com.barslan.tvbakim

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File
import java.util.Locale

class Uygulama(val pkg: String, val ad: String, val boyut: Long, val onbellek: Long, val son: Long, val simge: Bitmap?)
class Durum(val disk: Long, val diskBos: Long, val ram: Long, val ramBos: Long, val onbellek: Long, val izin: Boolean, val liste: List<Uygulama>)

@Suppress("DEPRECATION")
fun izinVar(c: Context) = c.getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED

fun bosRam(c: Context) = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }

fun olc(c: Context): Durum {
    val s = StatFs(Environment.getDataDirectory().path)
    val r = bosRam(c); val izin = izinVar(c); val pm = c.packageManager
    val ss = c.getSystemService(StorageStatsManager::class.java)
    val simdi = System.currentTimeMillis()
    val son = if (izin) runCatching { c.getSystemService(UsageStatsManager::class.java).queryAndAggregateUsageStats(simdi - 365L * 86_400_000, simdi).mapValues { it.value.lastTimeUsed } }.getOrDefault(emptyMap()) else emptyMap()
    val l = pm.getInstalledApplications(0).filter { it.packageName != c.packageName && (it.flags and ApplicationInfo.FLAG_SYSTEM == 0 || it.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0) }.map { a ->
        val st = if (izin) runCatching { ss.queryStatsForPackage(StorageManager.UUID_DEFAULT, a.packageName, Process.myUserHandle()) }.getOrNull() else null
        // İzin yoksa yalnızca kurulum dosyasının boyutu bilinir
        val boyut = st?.let { it.appBytes + it.dataBytes } ?: (listOf(a.sourceDir) + (a.splitSourceDirs?.toList() ?: emptyList())).sumOf { File(it).length() }
        a to Uygulama(a.packageName, pm.getApplicationLabel(a).toString(), boyut, st?.cacheBytes ?: 0, son[a.packageName] ?: 0, null)
    }
    // Sistem uygulamaları kaldırılamaz; listede yalnızca sonradan kurulanlar durur
    val kurulan = l.filter { it.first.flags and ApplicationInfo.FLAG_SYSTEM == 0 }.map { it.second }.sortedByDescending { it.boyut }
        .map { u -> Uygulama(u.pkg, u.ad, u.boyut, u.onbellek, u.son, runCatching { pm.getApplicationIcon(u.pkg).let { d -> Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 96, 96); d.draw(Canvas(b)) } } }.getOrNull()) }
    return Durum(s.totalBytes, s.availableBytes, r.totalMem, r.availMem, l.sumOf { it.second.onbellek }, izin, kurulan)
}

/** Arka planda duran uygulamaları kapatır; açılan bellek miktarını döndürür. */
fun bellekAc(c: Context): Long {
    val once = bosRam(c).availMem
    val am = c.getSystemService(ActivityManager::class.java)
    // BuGök ve müzik gibi önde çalışanları Android zaten kapatmaz
    c.packageManager.getInstalledApplications(0).filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != c.packageName && it.packageName != "com.barslan.anaekran" }.forEach { runCatching { am.killBackgroundProcesses(it.packageName) } }
    Thread.sleep(1500)
    return (bosRam(c).availMem - once).coerceAtLeast(0)
}

private val TR = Locale("tr", "TR")
fun boyut(b: Long): String = when {
    b >= 1_000_000_000 -> String.format(TR, "%.1f GB", b / 1e9)
    b >= 1_000_000 -> "${b / 1_000_000} MB"
    else -> "${b / 1000} KB"
}
fun once(t: Long): String {
    if (t <= 86_400_000L) return "Uzun süredir açılmadı"
    val g = (System.currentTimeMillis() - t) / 86_400_000L
    return when { g < 1 -> "Bugün"; g < 2 -> "Dün"; g < 30 -> "$g gün önce"; g < 365 -> "${g / 30} ay önce"; else -> "1 yıldan önce" }
}
fun eski(t: Long) = System.currentTimeMillis() - t > 45 * 86_400_000L
