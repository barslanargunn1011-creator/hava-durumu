package com.barslan.tarayici

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

class Bulunan(val url: String, val hls: Boolean)

/** Sitenin istediği başlıklarla dosya okur. */
class Istek(val ua: String, val referer: String, val cerez: (String) -> String?) {
    fun ac(u: String, bas: Long = -1, boy: Long = -1): HttpURLConnection {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 25_000; c.setRequestProperty("User-Agent", ua); if (referer.isNotEmpty()) c.setRequestProperty("Referer", referer)
        cerez(u)?.let { c.setRequestProperty("Cookie", it) }; if (bas >= 0) c.setRequestProperty("Range", "bytes=$bas-${bas + boy - 1}")
        if (c.responseCode !in 200..299) { val k = c.responseCode; c.disconnect(); error("HTTP $k") }
        return c
    }
    fun metin(u: String): String { val c = ac(u); return try { c.inputStream.bufferedReader().use { r -> val b = CharArray(4_000_000); var n = 0; while (n < b.size) { val k = r.read(b, n, b.size - n); if (k < 0) break; n += k }; String(b, 0, n) } } finally { c.disconnect() } }
}

/** Parçalı videoları arka planda indirip MP4'e çevirir; ilerleme bildirim çubuğunda görünür. */
class VideoServis : Service() {
    class Is(val ad: String, val url: String, val ses: String?, val istek: Istek)
    companion object {
        private val sira = LinkedBlockingQueue<Is>(); @Volatile private var iptal = false; @Volatile private var calisiyor = false
        fun ekle(c: Context, i: Is) { sira += i; c.startForegroundService(Intent(c, VideoServis::class.java)) }
    }
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        nm.createNotificationChannel(NotificationChannel("video", "Video indirme", NotificationManager.IMPORTANCE_LOW))
        val b = bildir("Video hazırlanıyor", 0)
        if (Build.VERSION.SDK_INT >= 34) startForeground(41, b, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(41, b)
        if (i?.action == "iptal") { iptal = true; sira.clear(); if (!calisiyor) stopSelf(); return START_NOT_STICKY }
        if (!calisiyor) { calisiyor = true; thread { while (true) { val x = sira.poll() ?: break; iptal = false; yap(x) }; calisiyor = false; Handler(Looper.getMainLooper()).post { if (sira.isEmpty()) stopSelf() } } }
        return START_NOT_STICKY
    }
    /** Android 15 uzun süren indirmeyi durdurabilir. */
    override fun onTimeout(startId: Int, fgsType: Int) { iptal = true; stopSelf() }

    private fun bildir(t: String, y: Int): Notification = Notification.Builder(this, "video").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(t).setContentText(if (y > 0) "%$y" else "").setProgress(100, y, y == 0).setOngoing(true).setOnlyAlertOnce(true)
        .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "İptal", PendingIntent.getService(this, 1, Intent(this, VideoServis::class.java).setAction("iptal"), PendingIntent.FLAG_IMMUTABLE)).build()).build()
    private fun soyle(t: String) = Handler(Looper.getMainLooper()).post { Toast.makeText(applicationContext, t, Toast.LENGTH_LONG).show() }.let { }

    private fun yap(x: Is) {
        val d = File(cacheDir, "video").apply { deleteRecursively(); mkdirs() }; val v = File(d, "v"); val s = File(d, "s"); val son = File(d, "son.mp4")
        try {
            nm.notify(41, bildir(x.ad, 0))
            val vl = Hls.liste(x.istek.metin(x.url), x.url); val sl = x.ses?.let { Hls.liste(x.istek.metin(it), it) }
            if (vl.korumali || sl?.korumali == true) { soyle("Bu video korumalı, indirilemiyor"); return }
            if (vl.canli) { soyle("Canlı yayın indirilemiyor"); return }
            require(vl.parcalar.isNotEmpty())
            val hepsi = vl.parcalar.size + (sl?.parcalar?.size ?: 0); var n = 0; var once = -1
            fun indir(l: Hls.Liste, f: File) = f.outputStream().buffered(1 shl 16).use { o -> l.parcalar.forEach { p -> if (iptal) throw InterruptedException(); parca(x.istek, p, o); n++; val y = n * 95 / hepsi; if (y != once) { once = y; nm.notify(41, bildir(x.ad, y)) } } }
            indir(vl, v); if (sl != null) indir(sl, s)
            nm.notify(41, bildir(x.ad, 97))
            val tamam = runCatching { cevir(listOfNotNull(v, if (sl != null) s else null), son) }.isSuccess && son.length() > 0
            if (iptal) throw InterruptedException()
            if (!tamam && sl != null) { soyle("Video birleştirilemedi"); return }
            kaydet(if (tamam) son else v, x.ad + if (tamam) ".mp4" else ".ts", if (tamam) "video/mp4" else "video/mp2t"); soyle("Video indirildi: ${x.ad}")
            nm.notify((x.ad + x.url).hashCode(), Notification.Builder(this, "video").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("Video indirildi").setContentText(x.ad).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(this, 2, Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).build())
        } catch (e: InterruptedException) { soyle("İndirme iptal edildi") } catch (e: Exception) { soyle("Video indirilemedi: ${x.ad}") } finally { d.deleteRecursively() }
    }
    private fun parca(k: Istek, p: Hls.Parca, o: OutputStream) {
        var hata: Exception? = null
        repeat(3) { n -> try { val c = k.ac(p.url, p.bas, p.boy); val b = try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() }; o.write(b); return } catch (e: Exception) { hata = e; if (iptal) throw InterruptedException(); Thread.sleep(700L * (n + 1)) } }
        throw hata!!
    }
    /** Görüntü ve sesi yeniden sıkıştırmadan tek MP4'te toplar. */
    private fun cevir(l: List<File>, son: File) {
        val m = MediaMuxer(son.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); val kay = ArrayList<Triple<MediaExtractor, Int, Int>>()
        try {
            l.forEachIndexed { i, f -> val e = MediaExtractor().apply { setDataSource(f.path) }; var gor = false; var ses = false
                for (t in 0 until e.trackCount) { val fm = e.getTrackFormat(t); val tur = fm.getString(MediaFormat.KEY_MIME) ?: ""
                    val al = (tur.startsWith("video/") && i == 0 && !gor) || (tur.startsWith("audio/") && !ses && (i == 1 || l.size == 1)); if (!al) continue
                    if (tur.startsWith("video/")) gor = true else ses = true
                    val y = MediaExtractor().apply { setDataSource(f.path); selectTrack(t) }; kay += Triple(y, m.addTrack(fm), if (fm.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) fm.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0) }
                e.release() }
            require(kay.isNotEmpty()); m.start()
            val b = ByteBuffer.allocate(maxOf(4 shl 20, kay.maxOf { it.third })); val bi = MediaCodec.BufferInfo(); val ilk = kay.minOf { maxOf(0, it.first.sampleTime) }
            // En erken örnek önce yazılır ki ses ve görüntü iç içe olsun
            while (true) {
                if (iptal) throw InterruptedException()
                val i = kay.indices.filter { kay[it].first.sampleTime >= 0 }.minByOrNull { kay[it].first.sampleTime } ?: break; val (e, iz, _) = kay[i]
                val n = e.readSampleData(b, 0); if (n < 0) break
                bi.set(0, n, maxOf(0, e.sampleTime - ilk), if (e.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                m.writeSampleData(iz, b, bi); e.advance()
            }
            m.stop()
        } finally { kay.forEach { it.first.release() }; runCatching { m.release() } }
    }
    private fun kaydet(f: File, ad: String, tur: String) {
        val r = contentResolver; val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, ad); put(MediaStore.Downloads.MIME_TYPE, tur); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS); put(MediaStore.Downloads.IS_PENDING, 1) })!!
        try { r.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o, 1 shl 16) } }; r.update(u, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null) } catch (e: Exception) { r.delete(u, null, null); throw e }
    }
}
