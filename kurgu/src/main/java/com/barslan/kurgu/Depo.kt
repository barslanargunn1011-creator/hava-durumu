package com.barslan.kurgu

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Taslaklar uygulamanın kendi klasöründe JSON olarak durur. */
object Depo {
    private fun klasor(c: Context) = File(c.filesDir, "taslak").apply { mkdirs() }
    private var no = System.currentTimeMillis()
    fun yeniId() = synchronized(this) { ++no }

    fun hepsi(c: Context): List<Proje> = klasor(c).listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { runCatching { oku(JSONObject(it.readText())) }.getOrNull() }.filter { it.klipler.isNotEmpty() }.sortedByDescending { it.degisti }
    @Synchronized fun yaz(c: Context, p: Proje) { val f = File(klasor(c), "${p.id}.json"); val g = File(f.path + ".yeni"); g.writeText(json(p).toString()); g.renameTo(f) }
    /** Taslağı ve yalnızca onun kullandığı kopyaları siler. */
    fun sil(c: Context, p: Proje) {
        File(klasor(c), "${p.id}.json").delete(); val kullanilan = hepsi(c).flatMap { it.klipler }.map { it.uri }.toSet()
        p.klipler.map { it.uri }.distinct().filter { it !in kullanilan && it.startsWith("file:") }.forEach { u -> Uri.parse(u).path?.let { File(it) }?.takeIf { it.path.startsWith(c.filesDir.path) }?.delete() }
    }

    fun json(p: Proje) = JSONObject().put("id", p.id).put("oran", p.oran.name).put("zemin", p.zemin).put("degisti", p.degisti)
        .put("klip", JSONArray(p.klipler.map { k -> JSONObject().put("id", k.id).put("uri", k.uri).put("tur", k.tur.name).put("en", k.en).put("boy", k.boy).put("kaynak", k.kaynak).put("bas", k.bas).put("son", k.son).put("sesli", k.sesli)
            .put("hiz", k.hiz.toDouble()).put("ses", k.ses.toDouble()).put("donus", k.donus).put("ters", k.ters).put("olcek", k.olcek.toDouble()).put("kx", k.kayX.toDouble()).put("ky", k.kayY.toDouble()).put("doldur", k.doldur).put("filtre", k.filtre)
            .put("parlak", k.parlak.toDouble()).put("kontrast", k.kontrast.toDouble()).put("doygun", k.doygun.toDouble()).put("sicak", k.sicak.toDouble()).put("gecis", k.gecis.name).put("hareket", k.hareket) }))
        .put("yazi", JSONArray(p.yazilar.map { y -> JSONObject().put("id", y.id).put("metin", y.metin).put("bas", y.bas).put("son", y.son).put("x", y.x.toDouble()).put("y", y.y.toDouble()).put("boyut", y.boyut.toDouble()).put("aci", y.aci.toDouble())
            .put("renk", y.renk).put("zemin", y.zemin).put("font", y.font).put("cikartma", y.cikartma).put("canlan", y.canlan.name) }))
        .apply { p.muzik?.let { m -> put("muzik", JSONObject().put("uri", m.uri).put("ad", m.ad).put("sure", m.sure).put("bas", m.bas).put("ses", m.ses.toDouble()).put("kis", m.kis)) } }

    private fun JSONObject.f(a: String, v: Float = 0f) = optDouble(a, v.toDouble()).toFloat()
    private fun JSONArray.liste() = (0 until length()).map { getJSONObject(it) }
    fun oku(o: JSONObject) = Proje(o.getLong("id"), o.getJSONArray("klip").liste().map { k ->
        Klip(k.getLong("id"), k.getString("uri"), Tur.valueOf(k.getString("tur")), k.getInt("en"), k.getInt("boy"), k.getLong("kaynak"), k.getLong("bas"), k.getLong("son"), k.optBoolean("sesli", true), k.f("hiz", 1f), k.f("ses", 1f), k.optInt("donus"), k.optBoolean("ters"),
            k.f("olcek", 1f), k.f("kx"), k.f("ky"), k.optBoolean("doldur"), k.optInt("filtre"), k.f("parlak"), k.f("kontrast"), k.f("doygun"), k.f("sicak"), runCatching { Gecis.valueOf(k.getString("gecis")) }.getOrDefault(Gecis.YOK), k.optBoolean("hareket")) },
        o.getJSONArray("yazi").liste().map { y -> Yazi(y.getLong("id"), y.getString("metin"), y.getLong("bas"), y.getLong("son"), y.f("x", .5f), y.f("y", .5f), y.f("boyut", .08f), y.f("aci"), y.optInt("renk", -1), y.optInt("zemin"), y.optInt("font"), y.optBoolean("cikartma"),
            runCatching { Canlan.valueOf(y.getString("canlan")) }.getOrDefault(Canlan.BELIR)) },
        o.optJSONObject("muzik")?.let { m -> Muzik(m.getString("uri"), m.getString("ad"), m.getLong("sure"), m.optLong("bas"), m.f("ses", .7f), m.optBoolean("kis", true)) },
        runCatching { Oran.valueOf(o.getString("oran")) }.getOrDefault(Oran.DIK), o.optInt("zemin"), o.optLong("degisti"))

    /** Seçilen dosyayı klibe çevirir. Fotoğraf küçültülüp kopyalanır; video yerinde kalır, kalıcı izin alınamazsa kopyalanır. */
    fun klipYap(c: Context, u: Uri): Klip? = runCatching {
        val mime = c.contentResolver.getType(u) ?: ""
        if (mime.startsWith("video/") || mime.isEmpty() && videoMu(c, u)) {
            val yol = if (u.scheme == "file") u else if (runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess) u else kopya(c, u, "mp4")
            videoKlip(c, yol)
        } else {
            val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, i, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val o = 2160f / maxOf(i.size.width, i.size.height); if (o < 1) d.setTargetSize((i.size.width * o).toInt().coerceAtLeast(1), (i.size.height * o).toInt().coerceAtLeast(1)) }
            val f = File(c.filesDir, "medya").apply { mkdirs() }.let { File(it, "${yeniId()}.jpg") }; f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 93, it) }
            Klip(yeniId(), Uri.fromFile(f).toString(), Tur.FOTO, b.width, b.height, 60_000, 0, 3000, sesli = false)
        }
    }.onFailure { android.util.Log.w("Kurgu", "eklenemedi $u", it) }.getOrNull()
    private fun videoMu(c: Context, u: Uri) = runCatching { MediaMetadataRetriever().let { r -> r.setDataSource(c, u); (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes").also { r.release() } } }.getOrDefault(false)
    private fun kopya(c: Context, u: Uri, ek: String): Uri { val f = File(c.filesDir, "medya").apply { mkdirs() }.let { File(it, "${yeniId()}.$ek") }; c.contentResolver.openInputStream(u)!!.use { g -> f.outputStream().use { g.copyTo(it) } }; return Uri.fromFile(f) }

    private fun videoKlip(c: Context, u: Uri): Klip {
        val r = MediaMetadataRetriever(); try {
            r.setDataSource(c, u); fun i(k: Int) = r.extractMetadata(k)?.toIntOrNull() ?: 0
            val w = i(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val h = i(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT); val yan = i(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
            val sure = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0; require(w > 0 && h > 0 && sure > 0)
            return Klip(yeniId(), u.toString(), Tur.VIDEO, if (yan) h else w, if (yan) w else h, sure, 0, sure, sesli = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
        } finally { r.release() }
    }

    fun muzikYap(c: Context, u: Uri): Muzik? = runCatching {
        val yol = if (runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess) u else kopya(c, u, "ses")
        val r = MediaMetadataRetriever(); try { r.setDataSource(c, yol); require(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
            val ad = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }?.substringBeforeLast('.') ?: "Müzik"
            Muzik(yol.toString(), ad, r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()) } finally { r.release() }
    }.getOrNull()

    /** Uygulamanın ürettiği telifsiz müzik; ilk seçilişte hazırlanır. */
    fun hazirMuzik(c: Context, i: Int): Muzik { val f = File(c.filesDir, "muzik").apply { mkdirs() }.let { File(it, "hazir$i.wav") }; if (!f.exists()) { val g = File(f.path + ".yeni"); wavYaz(muzikUret(48f, i), g); g.renameTo(f) }; return Muzik(Uri.fromFile(f).toString(), HAZIR_MUZIK[i], 48_000) }
}
