package com.barslan.duvar

import android.app.WallpaperManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.view.WindowManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.random.Random

/** Bir duvar kâğıdı: telefonda çizilen (tur/tohum), Wikimedia fotoğrafı (dosya) veya telefondaki fotoğraf (uri). */
data class Kagit(val tur: Int = -1, val tohum: Int = 0, val dosya: String = "", val kucuk: String = "", val yapan: String = "", val lisans: String = "", val uri: String = "") {
    val id get() = if (uri.isNotEmpty()) uri else if (dosya.isNotEmpty()) dosya else "$tur:$tohum"
    val foto get() = dosya.isNotEmpty()
    fun json(): JSONObject = JSONObject().put("t", tur).put("s", tohum).put("d", dosya).put("k", kucuk).put("y", yapan).put("l", lisans).put("u", uri)
    companion object { fun of(o: JSONObject) = Kagit(o.optInt("t", -1), o.optInt("s"), o.optString("d"), o.optString("k"), o.optString("y"), o.optString("l"), o.optString("u")) }
}

object Depo {
    val KONULAR = listOf("Dağ", "Deniz", "Orman", "Göl", "Gökyüzü", "Uzay", "Şehir", "Hayvan", "Çiçek", "Kış", "Çöl", "Türkiye")
    private const val UA = "BurakDuvarKagidi/1.0 (https://github.com/barslanargunn1011-creator/hava-durumu)"
    private val mem = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 6).toInt()) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount / 1024 }

    fun prefs(c: Context) = c.getSharedPreferences("duvar", Context.MODE_PRIVATE)
    fun favoriler(c: Context): List<Kagit> = runCatching { JSONArray(prefs(c).getString("fav", "[]")).let { a -> List(a.length()) { Kagit.of(a.getJSONObject(it)) } } }.getOrDefault(emptyList())
    fun favYaz(c: Context, l: List<Kagit>) = prefs(c).edit().putString("fav", JSONArray(l.map { it.json() }).toString()).apply()

    fun ekran(c: Context): Pair<Int, Int> {
        val wm = c.getSystemService(WindowManager::class.java)
        val (w, h) = if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        else android.util.DisplayMetrics().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
        return minOf(w, h) to maxOf(w, h)
    }

    /** Sunucuyu yormamak için aynı anda en çok 4 indirme. */
    private val sira = java.util.concurrent.Semaphore(4)

    private fun get(url: String): ByteArray {
        var son: IOException? = null
        repeat(3) { n ->
            if (n > 0) Thread.sleep(1200L * n)
            sira.acquire()
            try {
                val con = URL(url).openConnection() as HttpURLConnection
                con.connectTimeout = 15000; con.readTimeout = 30000; con.setRequestProperty("User-Agent", UA)
                try {
                    if (con.responseCode == 200) return con.inputStream.use { it.readBytes() }
                    son = IOException("Sunucu yanıtı ${con.responseCode}")
                } finally { con.disconnect() }
            } catch (e: IOException) { son = e } finally { sira.release() }
            android.util.Log.w("Duvar", "$url: $son")
        }
        throw son!!
    }

    private fun api(params: String): JSONObject {
        repeat(3) { n ->
            val o = JSONObject(String(get("https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&$params")))
            if (!o.has("error")) return o
            Thread.sleep(1500L * (n + 1))
        }
        throw IOException("Fotoğraf sunucusu meşgul")
    }

    /**
     * Wikimedia Commons'ın özgür lisanslı "seçkin resim"lerinden hazırlanmış liste (assets/foto.json: konu -> [dosya, küçük resim, yapan, lisans]).
     * Commons'ın arama sunucusu sık sık meşgul olduğu için uygulama arama yapmaz. Sıra her gün değişir.
     */
    fun fotolar(c: Context, konu: String): List<Kagit> {
        val a = JSONObject(c.assets.open("foto.json").bufferedReader().use { it.readText() }).getJSONArray(konu)
        return List(a.length()) { i -> a.getJSONArray(i).let { Kagit(dosya = it.getString(0), kucuk = it.getString(1), yapan = it.getString(2), lisans = it.getString(3)) } }
            .shuffled(Random(System.currentTimeMillis() / 86_400_000L))
    }

    fun kucuk(c: Context, k: Kagit): Bitmap? {
        mem.get(k.id)?.let { return it }
        val b = runCatching {
            when {
                k.uri.isNotEmpty() -> uriOku(c, k.uri, 700)
                k.foto -> { val d = onbellek(c, k.kucuk); BitmapFactory.decodeByteArray(d, 0, d.size) }
                else -> Cizim.ciz(k.tur, k.tohum, 300, 640)
            }
        }.onFailure { android.util.Log.w("Duvar", "kucuk ${k.id}", it) }.getOrNull() ?: return null
        mem.put(k.id, b); return b
    }

    private fun onbellek(c: Context, url: String): ByteArray {
        val dir = File(c.cacheDir, "resim").apply { mkdirs() }
        val f = File(dir, MessageDigest.getInstance("MD5").digest(url.toByteArray()).joinToString("") { "%02x".format(it) })
        if (f.exists()) { f.setLastModified(System.currentTimeMillis()); return f.readBytes() }
        val d = get(url)
        val t = File.createTempFile("indir", null, dir); t.writeBytes(d); t.renameTo(f)
        // En çok 120 MB sakla
        val all = dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }; var sum = 0L
        all.forEach { sum += it.length(); if (sum > 120_000_000 && it != f) it.delete() }
        return d
    }

    private fun kisalt(s: ImageDecoder.Source, enAz: Int): Bitmap = ImageDecoder.decodeBitmap(s) { dec, info, _ ->
        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = maxOf(enAz.toFloat() / info.size.width, enAz.toFloat() / info.size.height)
        if (k < 1f) dec.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
    }
    private fun uriOku(c: Context, uri: String, enAz: Int) = kisalt(ImageDecoder.createSource(c.contentResolver, Uri.parse(uri)), enAz)

    /** Tam kalite; en az ekran yüksekliği kadar. */
    fun buyuk(c: Context, k: Kagit): Bitmap {
        val (w, h) = ekran(c)
        return when {
            k.uri.isNotEmpty() -> uriOku(c, k.uri, h)
            k.foto -> {
                val o = api("titles=${URLEncoder.encode(k.dosya, "UTF-8")}&prop=imageinfo&iiprop=url%7Csize&iiurlwidth=3840")
                val i = o.getJSONObject("query").getJSONArray("pages").getJSONObject(0).getJSONArray("imageinfo").getJSONObject(0)
                kisalt(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(onbellek(c, i.optString("thumburl").ifEmpty { i.getString("url") }))), h)
            }
            else -> Cizim.ciz(k.tur, k.tohum, w, h)
        }
    }

    /** Ekrana göre kırpar. [x] 0 sol, 1 sağ. */
    fun kirp(c: Context, b: Bitmap, x: Float): Bitmap {
        val (w, h) = ekran(c)
        if (b.width == w && b.height == h) return b
        val k = maxOf(w.toFloat() / b.width, h.toFloat() / b.height)
        val sw = (w / k).toInt().coerceIn(1, b.width); val sh = (h / k).toInt().coerceIn(1, b.height)
        val sx = ((b.width - sw) * x).toInt(); val sy = (b.height - sh) / 2
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(b, Rect(sx, sy, sx + sw, sy + sh), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)) }
    }

    /** [yer]: 1 ana ekran, 2 kilit ekranı, 3 ikisi */
    fun uygula(c: Context, k: Kagit, yer: Int, x: Float = 0.5f, b: Bitmap = buyuk(c, k)) {
        val wm = WallpaperManager.getInstance(c)
        if (!wm.isWallpaperSupported || !wm.isSetWallpaperAllowed) throw IOException("Telefon duvar kâğıdı değiştirmeye izin vermiyor")
        val r = kirp(c, b, x)
        if (yer and 1 != 0) wm.setBitmap(r, null, true, WallpaperManager.FLAG_SYSTEM)
        if (yer and 2 != 0) wm.setBitmap(r, null, true, WallpaperManager.FLAG_LOCK)
    }

    // ---- Otomatik değişim ----
    /** kaynak: "ciz", "fav" veya konu adı */
    fun degistir(c: Context): Kagit {
        val p = prefs(c); val kaynak = p.getString("kaynak", "ciz")!!; val yer = p.getInt("yer", 3); val onceki = p.getString("sonId", "")
        fun ciz() = Kagit(Random.nextInt(Cizim.TURLER.size), Random.nextInt(1, 1_000_000))
        val k = when {
            kaynak == "fav" -> favoriler(c).filter { it.uri.isEmpty() }.let { l -> l.filter { it.id != onceki }.ifEmpty { l } }.randomOrNull() ?: ciz()
            kaynak in KONULAR -> fotolar(c, kaynak).filter { it.id != onceki }.random()
            else -> ciz()
        }
        uygula(c, k, yer)
        p.edit().putString("sonId", k.id).putString("son", k.json().toString()).putLong("sonZaman", System.currentTimeMillis()).apply()
        DuvarWidget.refresh(c, null)
        return k
    }

    fun planla(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java); val p = prefs(c); val saat = p.getInt("saat", 0)
        if (saat == 0) { js.cancel(1); return }
        val ag = p.getString("kaynak", "ciz") in KONULAR
        p.edit().putLong("plan", System.currentTimeMillis()).apply()
        js.schedule(JobInfo.Builder(1, ComponentName(c, DailyJob::class.java)).setPeriodic(saat * 3600_000L)
            .setRequiredNetworkType(if (!ag) JobInfo.NETWORK_TYPE_NONE else if (p.getBoolean("wifi", true)) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true).build())
    }
}

class DailyJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        // Android aralığı ayarlar ayarlamaz ilk işi hemen başlatır; seçim yapılırken duvar kâğıdı değişmesin
        val pr = Depo.prefs(this); val gecen = System.currentTimeMillis() - maxOf(pr.getLong("plan", 0), pr.getLong("sonZaman", 0))
        if (gecen in 0 until pr.getInt("saat", 24) * 1800_000L) return false
        Thread { val ok = runCatching { Depo.degistir(this) }.isSuccess; jobFinished(p, !ok) }.start()
        return true
    }
    override fun onStopJob(p: JobParameters) = true
}
