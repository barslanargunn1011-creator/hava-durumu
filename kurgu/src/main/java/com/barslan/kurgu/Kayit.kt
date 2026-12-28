package com.barslan.kurgu

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.net.Uri
import android.opengl.GLES20
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import android.util.Pair
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.DefaultGainProvider
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.C
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.GlEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.util.concurrent.Executors

/** Klibi tuvale yerleştirir: bulanık ya da düz zemin, yer, dönüş, ayna ve renk. */
private class KareEfekti(val k: Klip, val zemin: Int, val w: Int, val h: Int, val basUs: Long) : GlEffect {
    override fun toGlShaderProgram(c: Context, hdr: Boolean): BaseGlShaderProgram = Program()
    override fun isNoOp(en: Int, boy: Int) = false

    private inner class Program : BaseGlShaderProgram(false, 1) {
        private val gl = try { GlProgram(TEPE, PARCA) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        init { gl.setBufferAttribute("aYer", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE) }
        override fun configure(en: Int, boy: Int) = Size(w, h)
        override fun drawFrame(doku: Int, us: Long) {
            try {
                val y = yer(k, w.toFloat(), h.toFloat(), ((us - basUs) / (k.sure * 1000f)).coerceIn(0f, 1f)); val b = yer(k.copy(doldur = true, olcek = 1.02f, kayX = 0f, kayY = 0f, hareket = false), w.toFloat(), h.toFloat())
                val a = Math.toRadians(k.donus.toDouble()); val m = Renk.matris(k)
                gl.use(); gl.setSamplerTexIdUniform("uDoku", doku, 0)
                gl.setFloatsUniform("uTuval", floatArrayOf(w.toFloat(), h.toFloat())); gl.setFloatsUniform("uKlip", floatArrayOf(y.en, y.boy)); gl.setFloatsUniform("uKay", floatArrayOf(y.x, y.y)); gl.setFloatsUniform("uDolu", floatArrayOf(b.en, b.boy))
                gl.setFloatsUniform("uDonus", floatArrayOf(Math.cos(a).toFloat(), Math.sin(a).toFloat())); gl.setFloatUniform("uAyna", if (k.ters) -1f else 1f)
                gl.setFloatsUniform("uZemin", floatArrayOf((zemin shr 16 and 255) / 255f, (zemin shr 8 and 255) / 255f, (zemin and 255) / 255f, if (zemin == 0) 0f else 1f))
                gl.setFloatsUniform("uR", floatArrayOf(m[0], m[1], m[2], m[4] / 255)); gl.setFloatsUniform("uG", floatArrayOf(m[5], m[6], m[7], m[9] / 255)); gl.setFloatsUniform("uB", floatArrayOf(m[10], m[11], m[12], m[14] / 255))
                gl.bindAttributesAndUniforms(); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4); GlUtil.checkGlError()
            } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e, us) }
        }
        override fun release() { super.release(); runCatching { gl.delete() } }
    }

    private companion object {
        const val TEPE = "attribute vec4 aYer; varying vec2 vN; void main(){ gl_Position = aYer; vN = aYer.xy; }"
        const val PARCA = """precision highp float;
varying vec2 vN; uniform sampler2D uDoku; uniform vec2 uTuval, uKlip, uKay, uDolu, uDonus; uniform float uAyna; uniform vec4 uZemin, uR, uG, uB;
vec2 geri(vec2 d, vec2 boyut){ d.x *= uAyna; d = vec2(uDonus.x * d.x + uDonus.y * d.y, -uDonus.y * d.x + uDonus.x * d.y); return d / boyut + 0.5; }
vec3 renk(vec3 c){ vec4 x = vec4(c, 1.0); return clamp(vec3(dot(uR, x), dot(uG, x), dot(uB, x)), 0.0, 1.0); }
vec3 al(vec2 t){ return texture2D(uDoku, vec2(t.x, 1.0 - t.y)).rgb; }
void main(){
  vec2 p = vec2(vN.x, -vN.y) * uTuval * 0.5; vec2 t = geri(p - uKay, uKlip); vec2 kenar = 0.5 - abs(t - 0.5);
  float ic = clamp(min(kenar.x * uKlip.x, kenar.y * uKlip.y) + 0.5, 0.0, 1.0); vec3 z = uZemin.rgb;
  if (ic < 1.0 && uZemin.a < 0.5) {
    vec2 b = geri(p, uDolu); vec3 s = vec3(0.0); float n = 0.0; float yc = 0.075 * max(uTuval.x, uTuval.y);
    for (int i = 0; i < 40; i++) { float f = float(i); float r = sqrt((f + 0.5) / 40.0); float a = f * 2.399963; float g = exp(-2.2 * r * r); s += al(clamp(b + vec2(cos(a), sin(a)) * r * yc / uDolu, 0.004, 0.996)) * g; n += g; }
    z = renk(s / n) * 0.72;
  }
  vec3 c = ic > 0.0 ? renk(al(clamp(t, 0.0, 1.0))) : z; gl_FragColor = vec4(mix(z, c, ic), 1.0);
}"""
    }
}

private class Ayar(val s: Float, val x: Float, val y: Float, val ox: Float, val oy: Float, val a: Float) : OverlaySettings {
    override fun getAlphaScale() = s
    override fun getBackgroundFrameAnchor(): Pair<Float, Float> = Pair.create(x, y)
    override fun getScale(): Pair<Float, Float> = Pair.create(ox, oy)
    override fun getRotationDegrees() = a
}
private val BOS: Bitmap by lazy { Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888) }

private class YaziKatmani(val y: Yazi, w: Int) : BitmapOverlay() {
    private val b by lazy { yaziResmi(y, w) }
    override fun getBitmap(us: Long): Bitmap = if (yaziHali(y, us / 1000) != null) b else BOS
    override fun getOverlaySettings(us: Long): OverlaySettings { val d = yaziHali(y, us / 1000) ?: return Ayar(0f, 0f, 0f, 1f, 1f, 0f); return Ayar(d.saydam, y.x * 2 - 1, 1 - (y.y + d.y) * 2, d.olcek, d.olcek, -y.aci) }
}
/** Önceki klibin son karesi, yeni klibin üstünde. */
private class GecisKatmani(val c: Context, val p: Proje, val i: Int, val w: Int, val h: Int) : BitmapOverlay() {
    private val t0 = p.baslangic(i + 1); private val g = p.gecisMs(i); private var b: Bitmap? = null
    private fun hal(us: Long) = ((us / 1000f - t0) / g).let { if (us / 1000 < t0) null else gecisHali(p.klipler[i].gecis, it) }
    override fun getBitmap(us: Long): Bitmap { if (hal(us) == null) { if (us / 1000 > t0 + g) b = null; return BOS }; return b ?: (sonKare(c, p, p.klipler[i], w / 2, h / 2) ?: BOS).also { b = it } }
    override fun getOverlaySettings(us: Long): OverlaySettings { val d = hal(us) ?: return Ayar(0f, 0f, 0f, 1f, 1f, 0f); return Ayar(d.saydam, d.x * 2, -d.y * 2, d.olcek * 2, d.olcek * 2, -d.aci) }
}
private class PerdeKatmani(val p: Proje, val w: Int, val h: Int) : BitmapOverlay() {
    private val siyah = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt()) }; private val beyaz = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
    override fun getBitmap(us: Long): Bitmap = if (perde(p, us / 1000).first == -1) beyaz else siyah
    override fun getOverlaySettings(us: Long): OverlaySettings = Ayar(perde(p, us / 1000).second, 0f, 0f, w / 4f, h / 4f, 0f)
}

private fun kazanc(v: Float) = ChannelMixingAudioProcessor().apply { for (n in 1..8) putChannelMixingMatrix(ChannelMixingMatrix(n, n, FloatArray(n * n) { if (it % (n + 1) == 0) v else 0f })) }
private class SabitHiz(val h: Float) : SpeedProvider { override fun getSpeed(timeUs: Long) = h; override fun getNextSpeedChangeTimeUs(timeUs: Long) = C.TIME_UNSET }

fun kompozisyon(c: Context, p: Proje, kisa: Int): Composition {
    val (w, h) = p.boyut(kisa)
    val ana = p.klipler.mapIndexed { i, k ->
        val ses = ArrayList<AudioProcessor>(); val goruntu = ArrayList<Effect>(); val sesli = k.tur == Tur.VIDEO && k.sesli && k.ses > 0.005f
        val m = MediaItem.Builder().setUri(k.uri)
        if (k.tur == Tur.FOTO) m.setImageDurationMs(k.sure) else m.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(k.bas).setEndPositionMs(k.son).build())
        // Hazır "ses ve görüntü birlikte" efekti klibin videodaki başlangıcını da bölüyor; ilk klip dışında kayıyordu
        if (k.tur == Tur.VIDEO && k.hiz != 1f) { goruntu.add(SpeedChangeEffect(k.hiz)); if (sesli) ses.add(SpeedChangingAudioProcessor(SabitHiz(k.hiz))) }
        if (sesli && k.ses != 1f) ses.add(kazanc(k.ses))
        if (k.tur == Tur.VIDEO) goruntu.add(FrameDropEffect.createDefaultFrameDropEffect(30f))
        goruntu.add(KareEfekti(k, p.zemin, w, h, p.baslangic(i) * 1000))
        EditedMediaItem.Builder(m.build()).apply { if (k.tur == Tur.FOTO) { setDurationUs(k.sure * 1000); setFrameRate(30) } else setRemoveAudio(!sesli) }.setEffects(Effects(ses, goruntu)).build()
    }
    val sesVar = p.muzik != null || p.klipler.any { it.tur == Tur.VIDEO && it.sesli && it.ses > 0.005f }
    val diziler = arrayListOf(EditedMediaItemSequence.Builder(ana).experimentalSetForceAudioTrack(sesVar).build())
    p.muzik?.takeIf { it.ses > 0.005f }?.let { m ->
        // Müzik videonun sonuna kadar tekrarlanır, sonda kısılır
        val l = ArrayList<EditedMediaItem>(); var kalan = p.toplam; val dongu = (m.sure - m.bas).coerceAtLeast(500)
        while (kalan > 0 && l.size < 400) {
            val s = minOf(kalan, dongu); val son = kalan - s <= 0; val ses = arrayListOf<AudioProcessor>(); if (m.ses != 1f) ses.add(kazanc(m.ses))
            if (son && m.kis) { val f = minOf(2000L, s) * 1000; ses.add(GainProcessor(DefaultGainProvider.Builder(1f).addFadeAt(s * 1000 - f, f, DefaultGainProvider.FADE_OUT_LINEAR).build())) }
            l.add(EditedMediaItem.Builder(MediaItem.Builder().setUri(m.uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(m.bas).setEndPositionMs(m.bas + s).build()).build()).setRemoveVideo(true).setEffects(Effects(ses, emptyList())).build()); kalan -= s
        }
        diziler.add(EditedMediaItemSequence.Builder(l).build())
    }
    val ust = ArrayList<TextureOverlay>()
    p.klipler.indices.filter { p.gecisMs(it) > 0 && gecisHali(p.klipler[it].gecis, 0f) != null }.forEach { ust.add(GecisKatmani(c, p, it, w, h)) }
    if (p.klipler.dropLast(1).any { it.gecis == Gecis.SIYAH || it.gecis == Gecis.BEYAZ }) ust.add(PerdeKatmani(p, w, h))
    p.yazilar.forEach { ust.add(YaziKatmani(it, w)) }
    return Composition.Builder(diziler).setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).setEffects(Effects(emptyList(), ust.chunked(7).map { OverlayEffect(it) })).build()
}

/** Kaydın durumu; ekran ve servis buradan izler. */
object Kayit {
    class Durum(val yuzde: Int, val bitti: Uri? = null, val hata: String? = null)
    var durum by mutableStateOf<Durum?>(null)
    internal var is_: Pair<Proje, Int>? = null
    fun basla(c: Context, p: Proje, kisa: Int) { if (durum?.let { it.bitti == null && it.hata == null } == true) return; is_ = Pair.create(p, kisa); durum = Durum(0); c.startForegroundService(Intent(c, KayitServis::class.java)) }
    fun iptal(c: Context) { durum = null; c.stopService(Intent(c, KayitServis::class.java)) }
}

class KayitServis : Service() {
    private var t: Transformer? = null; private val el = Handler(Looper.getMainLooper()); private var cikti: File? = null
    private val yazici = Executors.newSingleThreadExecutor()
    override fun onBind(i: Intent?): IBinder? = null
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private fun bildirim(y: Int): Notification = Notification.Builder(this, "kayit").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Video kaydediliyor").setContentText("%$y").setProgress(100, y, y == 0).setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)).build()

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        nm.createNotificationChannel(NotificationChannel("kayit", "Video kaydı", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, bildirim(0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        val x = Kayit.is_; if (x == null || t != null) { if (x == null) stopSelf(); return START_NOT_STICKY }; Kayit.is_ = null
        runCatching { calis(x.first, x.second, true) }.onFailure { bitir(null, it.message ?: "Bilinmeyen hata") }
        return START_NOT_STICKY
    }

    private fun calis(p: Proje, kisa: Int, ilk: Boolean) {
        val (w, h) = p.boyut(kisa); val bit = (w * h * 30 * .16f).toInt().coerceIn(3_000_000, 14_000_000)
        val gerek = (bit / 8L + 24_000) * p.toplam / 1000 * 2; if (StatFs(filesDir.path).availableBytes < gerek + 50_000_000) { bitir(null, "Telefonda yer az. Yaklaşık ${gerek / 1_000_000 + 50} MB boş yer gerekiyor."); return }
        val f = File(cacheDir, "kayit").apply { deleteRecursively(); mkdirs() }.let { File(it, "video.mp4") }; cikti = f
        val x = Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(DefaultEncoderFactory.Builder(this).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bit).build()).setEnableFallback(true).build())
            .addListener(object : Transformer.Listener {
                override fun onCompleted(c: Composition, r: ExportResult) { yazici.execute { val u = runCatching { galeriyeKoy(f) }; el.post { bitir(u.getOrNull(), if (u.isSuccess) null else "Galeriye yazılamadı") } } }
                override fun onError(c: Composition, r: ExportResult, e: ExportException) {
                    android.util.Log.e("Kurgu", "kayıt ${e.errorCodeName}", e)
                    // Bazı telefonlar 1080p'yi kaldıramıyor; bir kez 720p ile dene
                    if (ilk && kisa > 720) el.post { runCatching { calis(p, 720, false) }.onFailure { bitir(null, it.message) } } else bitir(null, "Video kaydedilemedi (${e.errorCodeName})")
                }
            }).build()
        t = x; x.start(kompozisyon(this, p, kisa), f.path); val h0 = ProgressHolder(); var son = -1
        el.post(object : Runnable { override fun run() { if (t !== x || Kayit.durum == null) return; if (x.getProgress(h0) == Transformer.PROGRESS_STATE_AVAILABLE && h0.progress != son) { son = h0.progress; Kayit.durum = Kayit.Durum(son); nm.notify(1, bildirim(son)) }; if (Kayit.durum?.let { it.bitti == null && it.hata == null } == true) el.postDelayed(this, 300) } })
    }
    private fun galeriyeKoy(f: File): Uri {
        val ad = "Video_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.ROOT).format(java.util.Date()) + ".mp4"
        val u = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, ad); put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4"); put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Video Düzenleyici"); put(MediaStore.MediaColumns.IS_PENDING, 1) })!!
        try { contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } } } catch (e: Exception) { contentResolver.delete(u, null, null); throw e }
        contentResolver.update(u, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); return u
    }
    private fun bitir(u: Uri?, hata: String?) {
        t = null; cikti?.delete(); if (Kayit.durum != null) Kayit.durum = Kayit.Durum(100, u, hata); stopForeground(STOP_FOREGROUND_REMOVE)
        if (u != null) nm.notify(2, Notification.Builder(this, "kayit").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Video hazır").setContentText("Galeriye kaydedildi, izlemek için dokun.").setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(this, 2, Intent(Intent.ACTION_VIEW).setDataAndType(u, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
        stopSelf()
    }
    /** Android 15 uzun süren veri servislerini durdurabilir. */
    override fun onTimeout(id: Int, tur: Int) { t?.cancel(); bitir(null, "Telefon kaydı durdurdu, yeniden dene") }
    override fun onDestroy() { t?.cancel(); t = null; cikti?.delete(); yazici.shutdown(); super.onDestroy() }
}
