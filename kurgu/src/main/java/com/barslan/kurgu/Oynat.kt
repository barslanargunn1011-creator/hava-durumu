package com.barslan.kurgu

import android.content.Context
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters

/** Önizleme: videoları ExoPlayer oynatır, fotoğraflarda süreyi kendi sayar; müzik ikinci oynatıcıda. */
class Oynat(c: Context) {
    private val v = ExoPlayer.Builder(c).build().apply { setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true); pauseAtEndOfMediaItems = true; setHandleAudioBecomingNoisy(true) }
    private val mz = ExoPlayer.Builder(c).build().apply { repeatMode = Player.REPEAT_MODE_ONE }
    var p: Proje = Proje(0); private set
    var t by mutableLongStateOf(0L); private set
    var oynuyor by mutableStateOf(false); private set
    /** Ekrandaki klip; yeni videonun ilk karesi gelene kadar eskisi görünür. */
    var gorunen by mutableIntStateOf(0); private set
    var hata by mutableStateOf(false); private set
    private var beklenen = -1; private var beklemeSonu = 0L; private var klipSonu = false; private var liste = emptyList<Triple<String, Long, Long>>(); private var kurulu: Muzik? = null
    private var aktif = -1; private var sonArama = 0L; private var bekleyenArama = -1L; private var kesir = 0.0

    init {
        v.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(on: Boolean, neden: Int) { if (!on && neden == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) klipSonu = true else if (!on && oynuyor && neden != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) dur() }
            override fun onPlaybackStateChanged(d: Int) {
                if (d == Player.STATE_ENDED) klipSonu = true
                // Hazır olması, aranan karenin çizildiği anlamına gelir; ilk kare olayı önceki aramadan da gelebiliyor
                if (d == Player.STATE_READY && beklenen >= 0) { gorunen = beklenen; beklenen = -1 }
            }
            override fun onPlayerError(e: PlaybackException) { android.util.Log.w("Kurgu", "önizleme", e); hata = true; dur() }
        })
    }
    fun bagla(tv: TextureView) = v.setVideoTextureView(tv)
    fun birak(tv: TextureView) = v.clearVideoTextureView(tv)
    fun kapat() { v.release(); mz.release() }
    private fun videoSirasi(i: Int) = p.klipler.take(i).count { it.tur == Tur.VIDEO }

    /** Taslak değişince; oynatma listesi yalnızca kesimler değiştiyse yenilenir. */
    fun kur(y: Proje) {
        p = y; val l = y.klipler.filter { it.tur == Tur.VIDEO }.map { Triple(it.uri, it.bas, it.son) }
        if (l != liste) { liste = l; hata = false; aktif = -1; if (l.isEmpty()) v.clearMediaItems() else { v.setMediaItems(l.map { (u, a, b) -> MediaItem.Builder().setUri(u).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(a).setEndPositionMs(b).build()).build() }); v.prepare() } }
        val m = y.muzik
        if (m?.uri != kurulu?.uri || m?.bas != kurulu?.bas) { if (m == null) mz.clearMediaItems() else { mz.setMediaItem(MediaItem.Builder().setUri(m.uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(m.bas).build()).build()); mz.prepare() } }
        kurulu = m; t = t.coerceIn(0, maxOf(0, y.toplam)); if (y.klipler.isNotEmpty()) { yerles(oynuyor, true); if (oynuyor) muzikBaslat() }
    }

    /** Oynatıcıyı [t] anına getirir. */
    private fun yerles(cal: Boolean, tam: Boolean) {
        val i = p.sira(t); val k = p.klipler.getOrNull(i) ?: return; klipSonu = false
        if (k.tur == Tur.FOTO) { v.playWhenReady = false; aktif = i; beklenen = -1; gorunen = i; if (p.klipler.getOrNull(i + 1)?.tur == Tur.VIDEO) ara(videoSirasi(i + 1), 0, true) }
        else {
            val vi = videoSirasi(i); val yer = ((t - p.baslangic(i)) * k.hiz).toLong().coerceIn(0, maxOf(0, k.son - k.bas - 1)); v.playbackParameters = PlaybackParameters(k.hiz); v.volume = k.ses
            val yeni = v.currentMediaItemIndex != vi; if (yeni || tam && kaba || kotlin.math.abs(v.currentPosition - yer) > 25) ara(vi, yer, tam)
            if (gorunen != i) { if (yeni || p.klipler.getOrNull(gorunen)?.tur == Tur.FOTO && v.playbackState != Player.STATE_READY) { beklenen = i; beklemeSonu = System.currentTimeMillis() + 1200 } else { gorunen = i; beklenen = -1 } } else beklenen = -1
            aktif = i; v.playWhenReady = cal
        }
    }
    /** Son arama en yakın anahtar kareyeydi; bırakınca aynı an için bile tam kare aranmalı. */
    private var kaba = false
    private fun ara(i: Int, ms: Long, tam: Boolean) { kaba = !tam; v.setSeekParameters(if (tam) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC); v.seekTo(i, ms) }
    private fun muzikBaslat() { val m = p.muzik ?: return; val d = (m.sure - m.bas).coerceAtLeast(500); mz.seekTo(t % d); mz.volume = m.ses; mz.playWhenReady = true }

    fun oyna() { if (p.klipler.isEmpty()) return; if (t >= p.toplam - 30) t = 0; kesir = 0.0; oynuyor = true; yerles(true, true); muzikBaslat() }
    fun dur() { oynuyor = false; v.playWhenReady = false; mz.playWhenReady = false }
    /** Zaman çizgisinde gezinme; sürüklerken hızlı, bırakınca tam kare. */
    fun git(ms: Long, tam: Boolean) {
        if (oynuyor) dur(); t = ms.coerceIn(0, p.toplam); val s = System.currentTimeMillis()
        if (tam || s - sonArama > 90) { sonArama = s; bekleyenArama = -1; yerles(false, tam) } else bekleyenArama = s
    }

    /** Her ekran karesinde çağrılır. */
    fun adim(dt: Double) {
        if (beklenen >= 0 && System.currentTimeMillis() > beklemeSonu) { gorunen = beklenen; beklenen = -1 }
        if (bekleyenArama >= 0 && System.currentTimeMillis() - bekleyenArama > 100) { bekleyenArama = -1; yerles(false, true) }
        if (!oynuyor) return
        val k = p.klipler.getOrNull(aktif) ?: return; val t0 = p.baslangic(aktif)
        if (k.tur == Tur.FOTO) { kesir += dt; val x = kesir.toLong(); kesir -= x; t = minOf(t + x, t0 + k.sure); if (t >= t0 + k.sure) sonraki() }
        else if (klipSonu) sonraki()
        else if (v.isPlaying && v.currentMediaItemIndex == videoSirasi(aktif)) t = (t0 + (v.currentPosition / k.hiz).toLong()).coerceIn(t0, t0 + k.sure)
        p.muzik?.let { m -> val kalan = p.toplam - t; mz.volume = m.ses * if (m.kis && kalan < 2000) (kalan / 2000f).coerceIn(0f, 1f) else 1f }
    }
    private fun sonraki() { val i = aktif + 1; if (i > p.klipler.lastIndex) { t = p.toplam; dur() } else { t = p.baslangic(i); yerles(true, true) } }
}
