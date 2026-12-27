package com.barslan.iptv

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Rational
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.json.JSONObject

data class Iz(val ad: String, val dil: String, val secili: Boolean, val calisir: Boolean, val grup: Tracks.Group, val i: Int)

/** Tek oynatıcı: ekran, küçük pencere, arka plan ve kumanda hep buna bağlanır. */
object Motor {
    var oge by mutableStateOf<Oge?>(null); private set
    /** Geçmişten izlenen program (canlıda null). */
    var gecmis by mutableStateOf<Program?>(null); private set
    var acik by mutableStateOf(false)
    var oynuyor by mutableStateOf(false); private set
    var yukleniyor by mutableStateOf(false); private set
    var hata by mutableStateOf<String?>(null); private set
    var konum by mutableLongStateOf(0L); private set
    var sure by mutableLongStateOf(0L); private set
    var canli by mutableStateOf(false); private set
    var hiz by mutableFloatStateOf(1f); private set
    var bicim by mutableStateOf(""); private set
    var sesler by mutableStateOf<List<Iz>>(emptyList()); private set
    var yazilar by mutableStateOf<List<Iz>>(emptyList()); private set
    var sesUyari by mutableStateOf(false); private set
    var uykuBitis by mutableLongStateOf(0L)
    var oturum: MediaSession? = null; private set
    var oynatici: ExoPlayer? by mutableStateOf(null); private set
    var oran = Rational(16, 9); private set
    /** Kanal değiştirme ve sıradaki bölüm için açık olan liste. */
    var kuyruk: List<Oge> = emptyList(); private set
    var kuyrukSurum by mutableIntStateOf(0); private set
    /** Çocuk profilinin günlük süresi doldu. */
    var sureDoldu by mutableStateOf(false)
    var yalnizSes by mutableStateOf(false); private set
    private var dakika = 0; private var esit: android.media.audiofx.Equalizer? = null; private var guc: android.media.audiofx.LoudnessEnhancer? = null
    fun yalnizSesYap(v: Boolean) { yalnizSes = v; oynatici?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, v).build() } }
    /** 0 kapalı, 1 konuşma, 2 gece, 3 yükselt */
    fun sesModu(m: Int) { Merkez.yerelYaz("sesmod", "$m"); sesUygula() }
    private fun sesUygula() {
        runCatching { esit?.release() }; runCatching { guc?.release() }; esit = null; guc = null; val x = oynatici ?: return; val m = Merkez.yerel("sesmod", "0").toInt(); x.volume = if (m == 2) 0.55f else 1f; if (m == 0) return
        val id = x.audioSessionId; if (id == C.AUDIO_SESSION_ID_UNSET) return
        if (m == 1 || m == 2) esit = runCatching { android.media.audiofx.Equalizer(0, id).apply { val (alt, ust) = bandLevelRange.let { it[0] to it[1] }; for (b in 0 until numberOfBands) { val f = getCenterFreq(b.toShort()) / 1000; val v = when { f < 150 -> -700; f < 700 -> 0; f in 700..4500 -> 500; else -> 100 }; setBandLevel(b.toShort(), v.coerceIn(alt.toInt(), ust.toInt()).toShort()) }; enabled = true } }.getOrNull()
        if (m == 2 || m == 3) guc = runCatching { android.media.audiofx.LoudnessEnhancer(id).apply { setTargetGain(if (m == 2) 900 else 700); enabled = true } }.getOrNull()
    }
    private fun sureBak(): Boolean { val k = Merkez.kalanDk(); if (k == null || k > 0) return false; sureDoldu = true; oynatici?.pause(); return true }
    /** Durdurulmuş canlı yayın dosyadan izleniyor. */
    var geride by mutableStateOf(false); private set
    /** Bir önceki izlenen kanal. */
    var onceki by mutableStateOf<Oge?>(null); private set
    private var denenen = HashSet<String>()
    private var deneme = 0; private var hls = false; private var istek = 0; private var sonKayit = 0L
    private val ctx get() = Merkez.ctx; private val ana get() = Merkez.ana

    private fun httpFabrika(o: Oge) = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(12_000).setReadTimeoutMs(20_000)
        .setUserAgent(o.ua.ifEmpty { Merkez.kaynak(o)?.ua.orEmpty().ifEmpty { Ag0.UA } }).apply { if (o.referer.isNotEmpty()) setDefaultRequestProperties(mapOf("Referer" to o.referer)) }
    /** Kare sınırı işareti (AUD) olmayan yayınlarda sınırı kendimiz buluruz. İşaretli yayında açılırsa kareler bölünüp görüntü donar; bu yüzden yalnızca görüntü gelmezse denenir. */
    private var sinirBul = false; private var kareGeldi = false; private var hazirAn = 0L
    private fun ayristirici() = DefaultExtractorsFactory().setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or if (sinirBul) DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS else 0)
    fun fabrika(o: Oge) = DefaultMediaSourceFactory(ctx, ayristirici())
        .setDataSourceFactory(DefaultDataSource.Factory(ctx, httpFabrika(o)))

    fun yeniOynatici(o: Oge, odak: Boolean): ExoPlayer {
        val (en, cok) = when (Merkez.yerel("tampon", "1")) { "0" -> 5_000 to 15_000; "2" -> 40_000 to 120_000; else -> 15_000 to 50_000 }
        return ExoPlayer.Builder(ctx, DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)).setMediaSourceFactory(fabrika(o))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(en, cok, 1000, 2000).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), odak)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build()
    }
    fun medya(o: Oge, u: String): MediaItem = MediaItem.Builder().setUri(u).setMediaMetadata(MediaMetadata.Builder().setTitle(Merkez.ad(o)).setArtist(o.grup).setArtworkUri(o.logo.takeIf { it.startsWith("http") }?.let { Uri.parse(it) }).build())
        .apply { val y = u.substringBefore('?').lowercase(); if (y.endsWith(".m3u8") || ".m3u8" in y) setMimeType(MimeTypes.APPLICATION_M3U8) else if (y.endsWith(".mpd")) setMimeType(MimeTypes.APPLICATION_MPD) }.build()

    private val dinle = object : Player.Listener {
        override fun onIsPlayingChanged(p: Boolean) { oynuyor = p; if (p) { deneme = 0; hata = null; runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, OynatServis::class.java)) } } else kaydet(); Pencere.guncelle() }
        override fun onPlaybackStateChanged(s: Int) { yukleniyor = s == Player.STATE_BUFFERING; if (s == Player.STATE_ENDED) bitti() }
        override fun onPlayerError(e: PlaybackException) = sorun(e)
        override fun onRenderedFirstFrame() { kareGeldi = true }
        override fun onAudioSessionIdChanged(id: Int) = sesUygula()
        override fun onVideoSizeChanged(v: VideoSize) { if (v.width > 0) { oran = Rational(v.width, v.height); bicim = when { v.height >= 2000 || v.width >= 3800 -> "4K"; v.height >= 1000 || v.width >= 1900 -> "FHD"; v.height >= 700 -> "HD"; else -> "SD" } + (oynatici?.videoFormat?.let { f -> (if (f.frameRate > 45) " · ${f.frameRate.toInt()} fps" else "") + (if ((f.colorInfo?.colorTransfer ?: 0) in listOf(C.COLOR_TRANSFER_ST2084, C.COLOR_TRANSFER_HLG)) " · HDR" else "") }.orEmpty()); Pencere.guncelle() } }
        override fun onTracksChanged(t: Tracks) = izler(t)
        override fun onCues(c: CueGroup) = Yazi.gelen(c.cues.mapNotNull { it.text?.toString() }.joinToString("\n").trim())
    }

    fun oynat(o: Oge, liste: List<Oge>? = null, baslangic: Long? = null, p: Program? = null, ekran: Boolean = true, yedek: Boolean = false) {
        kaydet(); val eski = oge; Durak.bitir(); geride = false
        if (!yedek) denenen = HashSet(); denenen.add(o.anahtar)
        if (eski?.tur == CANLI && o.tur == CANLI && eski.anahtar != o.anahtar && !yedek) onceki = eski
        if (liste != null) { kuyruk = liste; kuyrukSurum++ }
        if (eski?.kaynak != o.kaynak || eski.ua != o.ua || eski.referer != o.referer) birakOynatici()
        oge = o; gecmis = p; hata = null; deneme = 0; sinirBul = false; canli = o.tur == CANLI && p == null; konum = 0; sure = 0; bicim = ""; sesUyari = false; sesler = emptyList(); yazilar = emptyList(); kapattim = false; Yazi.sifirla(); if (ekran) acik = true
        hls = canli && (Merkez.yerel("hls") == "1")
        hazirla(baslangic ?: if (o.tur == CANLI) 0 else Merkez.son(o.anahtar)?.takeIf { !it.bitti }?.konum ?: 0)
        if (o.tur == CANLI && p == null) { Merkez.sonYaz(o, 0, 0) }
        if (o.tur == BOLUM && liste == null && kuyruk.none { it.anahtar == o.anahtar }) Merkez.havuz.execute { val b = Merkez.kat.bolumler(o.ust); ana.post { if (oge?.anahtar == o.anahtar) { kuyruk = b; kuyrukSurum++ } } }
    }

    private fun hazirla(bas: Long) {
        val o = oge ?: return; if (sureBak()) { yukleniyor = false; return }
        val n = ++istek; yukleniyor = true; val p = gecmis; val h = hls
        Merkez.havuz.execute {
            val y = Indir.dosyasi(o)?.takeIf { p == null }?.let { Uri.fromFile(it).toString() }
            val u = y ?: runCatching { if (p != null) Merkez.arsivAdresi(o, p) else Merkez.adres(o, h) }.getOrNull()
            ana.post {
                if (n != istek) return@post
                if (u == null) { hata = "Bu içeriğin adresi bulunamadı. Listeyi yenile."; yukleniyor = false; return@post }
                val e = oynatici ?: yeniOynatici(o, true).also { x ->
                    x.addListener(dinle); oynatici = x; tercih(x); if (yalnizSes) yalnizSesYap(true); sesUygula()
                    oturum = MediaSession.Builder(ctx, x).setId("bariptv").setSessionActivity(android.app.PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra("oynatici", true), android.app.PendingIntent.FLAG_IMMUTABLE)).build(); sayac()
                }
                kareGeldi = false; hazirAn = System.currentTimeMillis(); e.setMediaSource(fabrika(o).createMediaSource(medya(o, u)), if (bas > 0) bas else C.TIME_UNSET); e.setPlaybackSpeed(if (canli) 1f else hiz); e.prepare(); e.play()
            }
        }
    }
    private fun tercih(e: ExoPlayer) {
        val b = e.trackSelectionParameters.buildUpon().setPreferredAudioLanguage(Merkez.ayar("sesdil", "tr"))
        if (Merkez.ayar("altyazi", "1") == "1") b.setPreferredTextLanguage("tr").setSelectUndeterminedTextLanguage(Yazi.ceviri) else b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        e.trackSelectionParameters = b.build()
    }

    private fun sorun(e: PlaybackException) {
        val x = oynatici ?: return
        if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) { x.seekToDefaultPosition(); x.prepare(); return }
        if (geride) { Durak.bitir(); geride = false; hazirla(0); return }
        deneme++
        val o = oge ?: return; val yer = if (canli) 0L else konum
        if (deneme <= if (canli) 5 else 2) {
            // Xtream canlı yayınında ts açılmazsa m3u8 denenir
            if (canli && Merkez.kaynak(o)?.xtream == true && deneme % 2 == 0) hls = !hls
            yukleniyor = true; val n = istek; ana.postDelayed({ if (n == istek) hazirla(yer) }, 700L * deneme); return
        }
        if (canli && Merkez.ayar("yedek", "1") == "1") { val n = istek; val kod = e; Merkez.havuz.execute { val y = runCatching { Merkez.yedekler(o) }.getOrDefault(emptyList()).firstOrNull { it.anahtar !in denenen }
            ana.post { if (n != istek) return@post; if (y != null) { Merkez.ileti("Yayın açılmadı, yedeği deneniyor: ${y.ad}"); oynat(y, ekran = acik, yedek = true) } else hataGoster(kod) } }; return }
        hataGoster(e)
    }
    private fun hataGoster(e: PlaybackException) {
        yukleniyor = false
        val k = (e.cause as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
        hata = when {
            k == 403 || k == 401 -> "Sunucu izin vermedi ($k). Aynı anda izleme sınırı dolmuş ya da hesabın süresi bitmiş olabilir."
            k == 404 -> "Yayın şu an yok (404)."
            k != null -> "Sunucu hatası ($k)."
            e.errorCode in 2000..2999 -> "Yayına bağlanılamadı. İnterneti kontrol et."
            e.errorCode in 4000..4999 -> "Bu cihaz görüntü biçimini açamıyor. Başka oynatıcıyla açmayı dene."
            else -> "Yayın açılamadı."
        }
    }
    fun sureUzat() { Merkez.sureEkle(30); sureDoldu = false; if (oynatici == null) hazirla(konum) else oynatici?.play() }
    fun yenidenDene() { deneme = 0; hata = null; hazirla(if (canli) 0 else konum) }

    private fun izler(t: Tracks) {
        fun l(tur: Int) = t.groups.filter { it.type == tur }.flatMap { g -> (0 until g.length).map { i -> val f = g.getTrackFormat(i)
            val dil = f.language?.takeIf { it != "und" }?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(Metin.TR).replaceFirstChar { c -> c.titlecase(Metin.TR) } }.orEmpty()
            val ek = if (tur == C.TRACK_TYPE_AUDIO) when (f.sampleMimeType) { MimeTypes.AUDIO_AC3 -> "Dolby"; MimeTypes.AUDIO_E_AC3 -> "Dolby+"; MimeTypes.AUDIO_E_AC3_JOC -> "Atmos"; MimeTypes.AUDIO_DTS -> "DTS"; else -> "" } + (if (f.channelCount > 2) " ${f.channelCount - 1}.1" else "") else ""
            Iz(listOf(dil.ifEmpty { f.label ?: "İz ${i + 1}" }, f.label?.takeIf { dil.isNotEmpty() && !it.equals(dil, true) }.orEmpty(), ek.trim()).filter { it.isNotEmpty() }.joinToString(" · "), f.language.orEmpty(), g.isTrackSelected(i), g.isTrackSupported(i, true), g, i) } }
        sesler = l(C.TRACK_TYPE_AUDIO); yazilar = l(C.TRACK_TYPE_TEXT); Yazi.dil = yazilar.firstOrNull { it.secili }?.dil.orEmpty()
        // Türkçesi yoksa ve çeviri açıksa yabancı altyazı seçilip çevrilir
        if (Yazi.ceviri && !kapattim && Yazi.dis == null && Merkez.ayar("altyazi", "1") == "1" && yazilar.isNotEmpty() && yazilar.none { it.secili }) (yazilar.firstOrNull { it.dil.startsWith("en") } ?: yazilar[0]).let { z -> ana.post { izSec(z) } }
        sesUyari = sesler.isNotEmpty() && sesler.none { it.calisir }
    }
    /** Kullanıcı bu yayında altyazıyı kendisi kapattı. */
    private var kapattim = false
    fun altyaziSec() { kapattim = false; if (Yazi.dis == null && yazilar.isNotEmpty() && yazilar.none { it.secili }) izSec(yazilar.firstOrNull { it.dil.startsWith("en") } ?: yazilar[0]) }
    fun izSec(z: Iz) { oynatici?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(z.grup.type, false).setOverrideForType(TrackSelectionOverride(z.grup.mediaTrackGroup, z.i)).build() } }
    fun altyaziKapat() { kapattim = true; Yazi.disSil(); oynatici?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build() } }

    private fun duraktan() { val o = oge ?: return; val x = oynatici ?: return; geride = true; yukleniyor = true
        x.setMediaSource(androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(Durak.Kaynak.Fabrika(), ayristirici()).createMediaSource(medya(o, "durak://yayin"))); x.prepare(); x.play() }
    fun durdurDevam() { oynatici?.let { if (it.isPlaying) { it.pause(); val n = istek
            // Kısa duraklatmada tampon yeter; uzarsa yayın dosyaya yazılmaya başlar
            if (canli && !geride && Merkez.ayar("durak", "1") == "1") ana.postDelayed({ val o = oge; if (n == istek && o != null && canli && !geride && oynatici?.playWhenReady == false) { oynatici?.stop(); Durak.basla(o) } }, 2500) } else if (Durak.aktif && !geride) duraktan() else { if (hata != null) yenidenDene() else { if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() } } } }
    fun git(ms: Long) { oynatici?.let { it.seekTo(ms.coerceIn(0, if (sure > 0) sure else Long.MAX_VALUE)); konum = it.currentPosition } }
    fun atla(ms: Long) = git((oynatici?.currentPosition ?: 0) + ms)
    fun hizYap(v: Float) { hiz = v; oynatici?.setPlaybackSpeed(v) }
    fun canliya() { val o = oge ?: return; if (gecmis != null || geride) oynat(o) else { oynatici?.seekToDefaultPosition(); oynatici?.play() } }

    fun komsu(yon: Int): Oge? { val o = oge ?: return null; val i = kuyruk.indexOfFirst { it.anahtar == o.anahtar }; if (i < 0) return null
        return if (o.tur == CANLI) kuyruk[(i + yon + kuyruk.size) % kuyruk.size].takeIf { kuyruk.size > 1 } else if (o.tur == BOLUM) kuyruk.getOrNull(i + yon) else null }
    fun oncekine() { onceki?.let { oynat(it, ekran = acik) } }
    /** Ekrandaki yayın bilgisi. */
    fun bilgi(): List<Pair<String, String>> { val x = oynatici ?: return emptyList(); val v = x.videoFormat; val s = x.audioFormat; fun mb(b: Int) = if (b > 0) "%.1f Mbit/sn".format(Metin.TR, b / 1e6) else ""
        return listOf("Görüntü" to listOf(v?.let { "${it.width}×${it.height}" }.orEmpty(), v?.frameRate?.takeIf { it > 0 }?.let { "%.0f fps".format(it) }.orEmpty(), v?.sampleMimeType?.substringAfter('/').orEmpty(), mb(v?.bitrate ?: 0)).filter { it.isNotEmpty() }.joinToString(" · "), "Ses" to listOf(s?.sampleMimeType?.substringAfter('/').orEmpty(), s?.let { "${it.channelCount} kanal" }.orEmpty(), s?.let { "${it.sampleRate / 1000} kHz" }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "),
            "Ön yükleme" to "%.1f sn".format(Metin.TR, x.totalBufferedDuration / 1000f), "Atlanan kare" to "${x.videoDecoderCounters?.droppedBufferCount ?: 0}", "Çözücü" to (if (v == null) "" else "donanım/sistem"), "Tür" to (if (hls) "HLS" else oge?.uzanti?.uppercase().orEmpty())).filter { it.second.isNotEmpty() && it.first != "Çözücü" } }
    fun gec(yon: Int): Boolean { val k = komsu(yon) ?: return false; oynat(k, baslangic = if (k.tur == BOLUM) null else 0, ekran = acik); return true }
    private fun bitti() {
        val o = oge ?: return; kaydet(true)
        when { canli -> ana.postDelayed({ if (geride) { Durak.bitir(); geride = false }; if (oge?.anahtar == o.anahtar && canli) hazirla(0) }, 800); o.tur == BOLUM && Merkez.ayar("sonraki", "1") == "1" && gec(1) -> {}; else -> {} }
    }
    fun kaydet(son: Boolean = false) {
        val o = oge ?: return; val e = oynatici ?: return; if (o.tur == CANLI || gecmis != null || sure <= 0) return
        val k = if (son) sure else e.currentPosition; if (k < 15_000) return
        sonKayit = System.currentTimeMillis(); Merkez.sonYaz(o, k, sure)
    }
    private val tik = object : Runnable { override fun run() {
        val e = oynatici ?: return
        konum = e.currentPosition.coerceAtLeast(0); sure = if (canli) 0 else e.duration.let { if (it == C.TIME_UNSET) 0 else it }
        if (e.isPlaying && System.currentTimeMillis() - sonKayit > 30_000) { sonKayit = System.currentTimeMillis(); kaydet() }
        if (oge?.tur == CANLI && !kareGeldi && !sinirBul && !yalnizSes && hazirAn > 0 && e.playWhenReady && hata == null && System.currentTimeMillis() - hazirAn > 10_000) { sinirBul = true; hazirla(0) }
        if (e.isPlaying && ++dakika >= 240) { dakika = 0; oge?.let { o -> Merkez.havuz.execute { runCatching { Merkez.izlendi(o) }; ana.post { sureBak() } } } }
        if (uykuBitis > 0 && System.currentTimeMillis() > uykuBitis) { uykuBitis = 0; e.pause() }
        Yazi.zaman(konum); ana.postDelayed(this, 250)
    } }
    private fun sayac() { ana.removeCallbacks(tik); ana.post(tik) }

    private fun birakOynatici() { istek++; Durak.bitir(); geride = false; ana.removeCallbacks(tik); oturum?.release(); oturum = null; oynatici?.release(); oynatici = null; oynuyor = false }
    fun kapat() { sureDoldu = false; yalnizSes = false; runCatching { esit?.release() }; runCatching { guc?.release() }; esit = null; guc = null; kaydet(); birakOynatici(); oge = null; gecmis = null; acik = false; hata = null; yukleniyor = false; uykuBitis = 0; Yazi.sifirla(); ctx.stopService(Intent(ctx, OynatServis::class.java)) }

    /** Öteki cihazdan gelen kumanda. */
    fun komut(j: JSONObject): JSONObject {
        when (j.optString("t")) {
            "oynat" -> { val o = ogeden(j.getJSONObject("oge")); val p = j.optJSONObject("p")?.let { Program(o.epg, it.optLong("b"), it.optLong("s"), it.optString("a")) }
                oynat(Merkez.kat.bul(o.anahtar) ?: o, listOf(), j.optLong("ko").takeIf { it > 0 }, p); if (o.tur == CANLI) Merkez.havuz.execute { val l = Merkez.kat.getir(CANLI, o.grup, adet = 2000); ana.post { if (oge?.anahtar == o.anahtar) { kuyruk = l; kuyrukSurum++ } } } }
            "tus" -> when (j.optString("c")) { "oynat" -> durdurDevam(); "ileri" -> atla(10_000); "geri" -> atla(-10_000); "sonra" -> gec(1); "once" -> gec(-1); "kapat" -> kapat()
                "ses+", "ses-" -> (ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager).adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, if (j.optString("c") == "ses+") 1 else -1, android.media.AudioManager.FLAG_SHOW_UI) }
        }
        val o = oge; return JSONObject().put("oynuyor", oynuyor).put("ko", konum).put("su", sure).put("canli", canli).apply { if (o != null) put("oge", o.json()); gecmis?.let { put("p", JSONObject().put("b", it.bas).put("s", it.bit).put("a", it.ad)) } }
    }
}

/** Arka planda çalma ve bildirim/kilit ekranı kumandası. */
class OynatServis : MediaSessionService() {
    override fun onGetSession(c: MediaSession.ControllerInfo) = Motor.oturum
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { Motor.oturum?.let { if (!isSessionAdded(it)) addSession(it) }; return super.onStartCommand(i, f, id) }
    override fun onTaskRemoved(i: Intent?) { Motor.kapat(); stopSelf() }
}

/** Altyazı: gömülü ya da dosyadan; istenirse cihazda Türkçeye (ya da seçilen dile) çevrilir. */
object Yazi {
    /** Ekrana bizim çizeceğimiz yazı; null ise oynatıcının kendi altyazısı görünür. */
    var metin by mutableStateOf<String?>(null); private set
    /** Çift altyazıda çevirinin üstünde görünen özgün satır. */
    var ozgun by mutableStateOf(""); private set
    val cift get() = Merkez.ayar("cift", "0") == "1"
    var dis by mutableStateOf<List<Satir>?>(null); private set
    var disAd by mutableStateOf(""); private set
    var kayma by mutableLongStateOf(0L)
    var durum by mutableStateOf(""); private set
    var dil = ""
    val ceviri get() = Merkez.ayar("ceviri", "0") == "1"
    val hedef get() = Merkez.ayar("cevdil", "tr")
    private val bellek = object : LinkedHashMap<String, String>(200, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>) = size > 600 }
    private var son = ""; private var tanim: String? = null; private var cevirmen: com.google.mlkit.nl.translate.Translator? = null; private var cevDil = ""; private var hazir = false; private var sonHam = ""

    fun sifirla() { metin = null; dis = null; disAd = ""; kayma = 0; son = ""; tanim = null; durum = ""; sonHam = ""; dil = "" }
    fun disSil() { dis = null; disAd = ""; metin = null; son = "" }
    fun disYukle(ad: String, b: ByteArray): Boolean { val l = Altyazi.coz(Altyazi.yaziya(b)); if (l.isEmpty()) return false; dis = l; disAd = ad; tanim = null; dil = ""; son = ""; Motor.oynatici?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build() }; return true }
    fun ceviriYap(v: Boolean) { Merkez.ayarYaz("ceviri", if (v) "1" else "0"); tanim = null; durum = ""; son = ""; if (v) Motor.altyaziSec(); if (!v && dis == null) metin = null else if (v && dis == null) gelen(sonHam) }

    /** Yayının içindeki altyazı. */
    fun gelen(s: String) { sonHam = s; if (dis == null) { if (ceviri) goster(s) else metin = null } }
    fun zaman(ms: Long) { val l = dis ?: return; val s = Altyazi.simdi(l, ms - kayma); if (s != son || metin == null) goster(s) }

    private fun goster(s: String) {
        son = s; ozgun = s; if (s.isEmpty()) { metin = ""; return }
        if (!ceviri) { metin = s; return }
        val k = dil.take(2).lowercase().takeIf { it.length == 2 && it != "un" } ?: tanim
        if (k == null) { com.google.mlkit.nl.languageid.LanguageIdentification.getClient().identifyLanguage(s.replace('\n', ' ')).addOnSuccessListener { d -> if (d != "und" && s.length > 12) tanim = d.take(2); if (son == s) cevir(s, if (d == "und") "en" else d.take(2)) }.addOnFailureListener { if (son == s) metin = s }; return }
        cevir(s, k)
    }
    private fun cevir(s: String, k: String) {
        val a = "$k>$hedef:$s"; if (k == hedef) { metin = s; return }
        bellek[a]?.let { metin = it; return }
        val kd = com.google.mlkit.nl.translate.TranslateLanguage.fromLanguageTag(k); val hd = com.google.mlkit.nl.translate.TranslateLanguage.fromLanguageTag(hedef)
        if (kd == null || hd == null) { metin = s; durum = "Bu dil çevrilemiyor"; return }
        if (cevDil != "$k>$hedef") { cevirmen?.close(); hazir = false; cevDil = "$k>$hedef"
            val c = com.google.mlkit.nl.translate.Translation.getClient(com.google.mlkit.nl.translate.TranslatorOptions.Builder().setSourceLanguage(kd).setTargetLanguage(hd).build()); cevirmen = c; durum = "Çeviri dili indiriliyor (bir kez)…"; val benim = cevDil
            c.downloadModelIfNeeded().addOnSuccessListener { if (cevDil == benim) { hazir = true; durum = "" } }.addOnFailureListener { if (cevDil == benim) { durum = "Çeviri dili indirilemedi"; cevDil = "" } } }
        if (!hazir) { metin = s; return }
        // Tire ile başlayan konuşmalar ayrı, bölünmüş cümle tek parça çevrilir
        val konusma = s.lines().count { it.trimStart().startsWith("-") } > 1; val girdi = if (konusma) s else s.replace('\n', ' ')
        cevirmen?.translate(girdi)?.addOnSuccessListener { t -> bellek[a] = t; if (son == s) metin = t }?.addOnFailureListener { if (son == s) metin = s }
    }
}
