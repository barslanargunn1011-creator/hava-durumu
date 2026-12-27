package com.barslan.iptv

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

/** İndirilen film/bölüm ya da yayın kaydı. durum: 0 bekliyor, 1 sürüyor, 2 bitti, 3 hata, 4 planlı kayıt */
data class Is(val id: String, val oge: Oge, val kayit: Boolean, val ad: String, val bas: Long, val bit: Long, val durum: Int, val inen: Long = 0, val boy: Long = 0, val not: String = "") {
    val dosya get() = File(Merkez.ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: Merkez.ctx.filesDir, "$id." + if (kayit) "ts" else oge.uzanti.ifEmpty { "mp4" })
}

object Indir {
    var isler by mutableStateOf<List<Is>>(emptyList()); private set
    private val p get() = Merkez.ctx.getSharedPreferences("indir", Context.MODE_PRIVATE)
    @Volatile var iptal = HashSet<String>()

    fun yukle() { val a = JSONArray(p.getString("l", "[]")); isler = (0 until a.length()).map { a.getJSONObject(it) }.map { Is(it.optString("id"), ogeden(it.getJSONObject("o")), it.optBoolean("k"), it.optString("ad"), it.optLong("b"), it.optLong("s"), it.optInt("d").let { d -> if (d == 1) 3 else d }, it.optLong("i"), it.optLong("n"), it.optString("not")) } }
    @Synchronized private fun koy(l: List<Is>) { isler = l; p.edit().putString("l", JSONArray().apply { l.forEach { put(JSONObject().put("id", it.id).put("o", it.oge.json()).put("k", it.kayit).put("ad", it.ad).put("b", it.bas).put("s", it.bit).put("d", it.durum).put("i", it.inen).put("n", it.boy).put("not", it.not)) } }.toString()).apply() }
    @Synchronized fun guncelle(id: String, f: (Is) -> Is) = koy(isler.map { if (it.id == id) f(it) else it })
    fun dosyasi(o: Oge): File? = isler.firstOrNull { !it.kayit && it.durum == 2 && it.oge.anahtar == o.anahtar }?.dosya?.takeIf { it.exists() }

    fun film(o: Oge) { if (isler.any { !it.kayit && it.oge.anahtar == o.anahtar && it.durum != 3 }) return; koy(isler.filter { it.kayit || it.oge.anahtar != o.anahtar } + Is(Merkez.yeniId(), o, false, Merkez.ad(o), 0, 0, 0)); baslat(); Merkez.ileti("İndiriliyor: ${Merkez.ad(o)}") }
    /** Yayını şimdi (bitişe kadar) ya da ileride kaydeder. */
    fun kaydet(o: Oge, ad: String, bas: Long, bit: Long) {
        val ileri = bas > System.currentTimeMillis() + 20_000
        val i = Is(Merkez.yeniId(), o, true, ad, bas, bit, if (ileri) 4 else 0); koy(isler + i)
        if (ileri) { Hatirlat.kur(Merkez.ctx); Merkez.ileti("Kayıt planlandı: $ad") } else { baslat(); Merkez.ileti("Kaydediliyor: $ad") }
    }
    fun kayitta(o: Oge) = isler.firstOrNull { it.kayit && it.durum == 1 && it.oge.anahtar == o.anahtar }
    fun durdur(i: Is) { iptal = HashSet(iptal + i.id) }
    fun sil(i: Is) { durdur(i); i.dosya.delete(); koy(isler.filter { it.id != i.id }); Hatirlat.kur(Merkez.ctx) }
    fun tekrar(i: Is) { iptal = HashSet(iptal - i.id); guncelle(i.id) { it.copy(durum = 0, not = "") }; baslat() }
    fun baslat() { runCatching { Merkez.ctx.startForegroundService(Intent(Merkez.ctx, IndirServis::class.java)) } }
}

class IndirServis : Service() {
    override fun onBind(i: Intent?) = null
    private val calisan = HashSet<String>()
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Hatirlat.kanal(this); on("Hazırlanıyor…", 0)
        i?.getStringExtra("kayit")?.let { k -> Indir.guncelle(k) { it.copy(durum = 0) } }
        calistir(); return START_NOT_STICKY
    }
    private fun on(y: String, yuzde: Int) {
        val n = Notification.Builder(this, "indir").setSmallIcon(R.drawable.ic_bildirim).setContentTitle(y).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(Hatirlat.ac(this)).apply { if (yuzde > 0) setProgress(100, yuzde, false) else setProgress(0, 0, true) }.build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(7, n)
    }
    /** Kayıtlar hemen, indirmeler sırayla başlar. */
    @Synchronized private fun calistir() {
        val l = Indir.isler.filter { it.durum == 0 && it.id !in calisan }
        (l.filter { it.kayit } + if (calisan.none { c -> Indir.isler.any { it.id == c && !it.kayit } }) l.filter { !it.kayit }.take(1) else emptyList()).forEach { x -> calisan.add(x.id); Merkez.havuz.execute { yap(x) } }
        if (calisan.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    }
    private fun yap(x: Is) {
        Indir.guncelle(x.id) { it.copy(durum = 1) }
        val h = runCatching { if (x.kayit) kaydet(x) else indir(x) }.exceptionOrNull(); val iptal = x.id in Indir.iptal; val var0 = x.dosya.length() > 100_000
        val yeni = when { x.kayit && var0 -> 2; h == null && !iptal -> 2; else -> 3 }
        Indir.guncelle(x.id) { it.copy(durum = yeni, inen = x.dosya.length(), not = if (yeni == 3) (if (iptal) "Durduruldu" else h?.let { e -> Merkez.hataYazisi(e) } ?: "Hata") else "") }
        if (yeni == 2) Hatirlat.bildir(this, x.id.hashCode(), if (x.kayit) "Kayıt tamam" else "İndirme tamam", x.ad, "indir")
        synchronized(this) { calisan.remove(x.id) }; calistir()
    }
    private var sonG = 0L
    private fun ilerle(x: Is, inen: Long, boy: Long) { val t = System.currentTimeMillis(); if (t - sonG < 1000) return; sonG = t; Indir.guncelle(x.id) { it.copy(inen = inen, boy = boy) }; val y = if (boy > 0) (inen * 100 / boy).toInt() else 0; on((if (x.kayit) "Kaydediliyor: " else "%$y · ") + x.ad, y) }

    private fun indir(x: Is) {
        val u = Merkez.adres(x.oge) ?: throw IOException("Adres yok"); if (".m3u8" in u) { hls(x, u, Long.MAX_VALUE); return }
        val d = x.dosya; var dene = 0
        while (true) {
            val var0 = d.length()
            try {
                var c = (URL(u).openConnection() as HttpURLConnection); var yol = u
                for (n in 0..5) { c = (URL(yol).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = false; setRequestProperty("User-Agent", x.oge.ua.ifEmpty { Ag0.UA }); if (var0 > 0) setRequestProperty("Range", "bytes=$var0-") }; if (c.responseCode !in 300..399) break; yol = URL(URL(yol), c.getHeaderField("Location") ?: throw IOException("Yönlendirme")).toString(); c.disconnect() }
                if (c.responseCode == 416) return
                if (c.responseCode !in 200..299) throw IOException("Sunucu yanıtı: ${c.responseCode}")
                val devam = c.responseCode == 206; val boy = c.contentLengthLong.let { if (it > 0) it + (if (devam) var0 else 0) else 0 }; var inen = if (devam) var0 else 0L
                if (boy > 0 && (d.parentFile?.usableSpace ?: Long.MAX_VALUE) < boy - inen + 100_000_000) throw IllegalStateException("Yeterli yer yok")
                c.inputStream.use { i -> java.io.FileOutputStream(d, devam).use { o -> val b = ByteArray(128 * 1024); while (true) { if (x.id in Indir.iptal) return; val n = i.read(b); if (n < 0) break; o.write(b, 0, n); inen += n; dene = 0; ilerle(x, inen, boy) } } }
                if (boy > 0 && d.length() < boy) throw IOException("Eksik indi"); return
            } catch (e: IOException) { if (++dene > 5) throw e; Thread.sleep(2000L * dene) }
        }
    }
    private fun kaydet(x: Is) {
        val u = Merkez.adres(x.oge) ?: throw IOException("Adres yok"); if (".m3u8" in u) { hls(x, u, x.bit); return }
        var hata = 0; var top = 0L
        java.io.FileOutputStream(x.dosya, true).use { o ->
            while (System.currentTimeMillis() < x.bit && x.id !in Indir.iptal) try {
                Ag0.ac(u, x.oge.ua, 20_000).let { c -> try { c.inputStream.use { i -> val b = ByteArray(64 * 1024); while (System.currentTimeMillis() < x.bit && x.id !in Indir.iptal) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); top += n; hata = 0; ilerle(x, top, 0); if ((x.dosya.parentFile?.usableSpace ?: Long.MAX_VALUE) < 200_000_000) throw IllegalStateException("Yer kalmadı") } } } finally { c.disconnect() } }
            } catch (e: IOException) { if (++hata > 20) throw e; Thread.sleep(3000) }
        }
    }
    /** HLS: parçalar sırayla tek dosyaya eklenir. */
    private fun hls(x: Is, u0: String, son: Long) {
        var u = u0; var t = Ag0.yazi(u, x.oge.ua)
        if ("#EXT-X-STREAM-INF" in t) { val l = t.lines(); var iyi = -1L; var sec = ""; l.forEachIndexed { i, s -> if (s.startsWith("#EXT-X-STREAM-INF")) { val b = Regex("[:,]BANDWIDTH=(\\d+)").find(s)?.groupValues?.get(1)?.toLong() ?: 0; val a = l.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }; if (a != null && b > iyi) { iyi = b; sec = a.trim() } } }; u = URL(URL(u), sec).toString(); t = Ag0.yazi(u, x.oge.ua) }
        val alinan = HashSet<String>(); var top = 0L; var hata = 0
        java.io.FileOutputStream(x.dosya).use { o ->
            while (System.currentTimeMillis() < son && x.id !in Indir.iptal) {
                if (Regex("#EXT-X-KEY:METHOD=(?!NONE)").containsMatchIn(t)) throw IllegalStateException("Şifreli yayın kaydedilemiyor")
                val parca = t.lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { URL(URL(u), it.trim()).toString() }; val harita = Regex("#EXT-X-MAP:URI=\"([^\"]+)\"").find(t)?.groupValues?.get(1)?.let { URL(URL(u), it).toString() }
                val hepsi = listOfNotNull(harita) + parca; val vod = "#EXT-X-ENDLIST" in t
                for (s in hepsi) { if (x.id in Indir.iptal || System.currentTimeMillis() >= son) return; if (!alinan.add(s)) continue
                    try { Ag0.akis(s, x.oge.ua) { top += it.copyTo(o) }; hata = 0 } catch (e: IOException) { if (++hata > 8) throw e; if (vod) alinan.remove(s) }
                    ilerle(x, if (vod) alinan.size.toLong() else top, if (vod) hepsi.size.toLong() else 0) }
                if (vod) return
                Thread.sleep(2500); t = runCatching { Ag0.yazi(u, x.oge.ua) }.getOrElse { if (++hata > 20) throw it; t }
            }
        }
    }
}

/** Program hatırlatmaları ve planlı kayıtlar. */
object Hatirlat {
    /** Uygulama açıkken ekranda gösterilen uyarı. */
    var uyari by mutableStateOf<Merkez.Hatir?>(null)
    fun kanal(c: Context) { val m = c.getSystemService(NotificationManager::class.java); m.createNotificationChannel(NotificationChannel("hatir", "Program hatırlatma", NotificationManager.IMPORTANCE_HIGH)); m.createNotificationChannel(NotificationChannel("indir", "İndirme ve kayıt", NotificationManager.IMPORTANCE_LOW)) }
    fun ac(c: Context, anahtar: String? = null): PendingIntent = PendingIntent.getActivity(c, (anahtar ?: "").hashCode(), Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).apply { if (anahtar != null) putExtra("ac", anahtar) }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun bildir(c: Context, id: Int, baslik: String, yazi: String, k: String, anahtar: String? = null) { kanal(c); runCatching { c.getSystemService(NotificationManager::class.java).notify(id, Notification.Builder(c, k).setSmallIcon(R.drawable.ic_bildirim).setContentTitle(baslik).setContentText(yazi).setAutoCancel(true).setContentIntent(ac(c, anahtar)).build()) } }
    private const val ONCE = 5 * 60_000L
    private fun islem(c: Context) = PendingIntent.getBroadcast(c, 5, Intent(c, HatirAlici::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** En yakın olay için tek alarm kurar. */
    fun kur(c: Context) {
        val s = System.currentTimeMillis(); val g = c.getSharedPreferences("hatir", Context.MODE_PRIVATE)
        val h = Merkez.hatirlar().filter { it.p.bas > s && !g.contains("${it.oge.anahtar}|${it.p.bas}") }.map { maxOf(it.p.bas - ONCE, s + 1000) }; val k = Indir.isler.filter { it.durum == 4 }.map { maxOf(it.bas - 10_000, s + 1000) }
        val a = c.getSystemService(AlarmManager::class.java); val z = (h + k).minOrNull(); if (z == null) { a.cancel(islem(c)); return }
        if (Build.VERSION.SDK_INT < 31 || a.canScheduleExactAlarms()) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, z, islem(c)) else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, z, islem(c))
    }
    fun calis(c: Context) {
        val s = System.currentTimeMillis(); val g = c.getSharedPreferences("hatir", Context.MODE_PRIVATE)
        Merkez.hatirlar().forEach { h -> val k = "${h.oge.anahtar}|${h.p.bas}"
            if (h.p.bit < s) { Merkez.kay.yaz("hat:$k", null); g.edit().remove(k).apply() }
            else if (h.p.bas - ONCE <= s + 5000 && !g.contains(k)) { g.edit().putBoolean(k, true).apply(); val dk = ((h.p.bas - s) / 60_000).coerceAtLeast(0); bildir(c, k.hashCode(), h.p.ad, Merkez.ad(h.oge) + if (dk > 0) " · $dk dakika sonra" else " · başladı", "hatir", h.oge.anahtar); Merkez.ana.post { uyari = h } } }
        Indir.isler.filter { it.durum == 4 && it.bas - 15_000 <= s }.forEach { if (it.bit <= s) Indir.guncelle(it.id) { x -> x.copy(durum = 3, not = "Cihaz kapalıydı") } else runCatching { c.startForegroundService(Intent(c, IndirServis::class.java).putExtra("kayit", it.id)) } }
        kur(c)
    }
}
class HatirAlici : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { Hatirlat.calis(c) } }
