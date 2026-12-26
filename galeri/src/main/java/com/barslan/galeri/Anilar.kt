package com.barslan.galeri

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

class Ani(val ust: String, val ad: String, val fotolar: List<Media>)

private val TRK = Locale("tr", "TR")

/** Geçmiş yıllarda bugün, bu hafta, mevsimler ve kalabalık günler. Yalnızca telefondaki tarihlere bakar. */
fun anilariBul(hepsi: List<Media>): List<Ani> {
    val z = ZoneId.systemDefault(); val bugun = LocalDate.now(z)
    val uygun = hepsi.filter { !it.video && !it.trashed && it.date > 0 && listOf("screenshot", "ekran", "whatsapp", "download", "indir", "telegram", "çıkartma").none { k -> k in (it.folder + "/" + it.album).lowercase() } }
        .map { it to Instant.ofEpochMilli(it.date).atZone(z).toLocalDate() }
    val out = ArrayList<Ani>(); val kullanilan = HashSet<LocalDate>()
    fun ekle(ust: String, ad: String, l: List<Pair<Media, LocalDate>>, az: Int) {
        // Art arda çekilen aynı kareleri ele, sonra döneme eşit yayılmış en çok 24 fotoğraf al
        val s = ArrayList<Media>(); l.map { it.first }.sortedBy { it.date }.forEach { if (s.isEmpty() || it.date - s.last().date > 8_000 || it.favorite) s.add(it) }
        if (s.size < az) return
        out.add(Ani(ust, ad, if (s.size <= 24) s else (0 until 24).map { s[it * (s.size - 1) / 23] }))
    }
    val gunYil = DateTimeFormatter.ofPattern("d MMMM yyyy", TRK)
    uygun.filter { it.second.year < bugun.year && it.second.dayOfMonth == bugun.dayOfMonth && it.second.month == bugun.month }.groupBy { it.second }.toSortedMap(reverseOrder()).forEach { (d, l) -> kullanilan += d; ekle("${bugun.year - d.year} yıl önce bugün", d.format(gunYil), l, 2) }
    for (y in 1..10) { val m = bugun.minusYears(y.toLong())
        ekle("$y yıl önce bu hafta", m.format(DateTimeFormatter.ofPattern("MMMM yyyy", TRK)).replaceFirstChar { it.titlecase(TRK) }, uygun.filter { it.second in m.minusDays(3)..m.plusDays(3) && it.second !in kullanilan }, 5) }
    // Mevsimler: aralık, ertesi yılın kışına sayılır
    uygun.groupBy { (_, d) -> val m = d.monthValue; Pair(if (m == 12) d.year + 1 else d.year, m % 12 / 3) }.entries.sortedByDescending { it.key.first * 4 + it.key.second }.forEach { (k, l) ->
        val son = LocalDate.of(k.first, k.second * 3 + 2, 28)
        if (son.isBefore(bugun)) ekle("${l.size} fotoğraf", listOf("Kış", "İlkbahar", "Yaz", "Sonbahar")[k.second] + " " + k.first, l, 10) }
    uygun.groupBy { it.second }.filter { it.key.isBefore(bugun.minusDays(20)) && it.value.size >= 15 }.entries.sortedByDescending { it.value.size }.take(8).sortedByDescending { it.key }.forEach { (d, l) -> ekle("Dolu dolu bir gün", d.format(gunYil), l, 10) }
    return out.take(40)
}

// ---------- Kareler: ekranda oynatma da video da aynı çizimi kullanır ----------

private const val FOTO_SN = 2.0f
private const val GECIS = 0.5f
fun aniSure(n: Int) = n * FOTO_SN + 1f

class Sahne(private val c: Context, val ani: Ani) {
    private val bellek = object : LinkedHashMap<Int, Bitmap?>(8, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Bitmap?>) = size > 4 }
    private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val n = ani.fotolar.size
    /** Fotoğrafı ve bulanık zeminini hazırlar; ağır iş, arka planda çağrılır. */
    @Synchronized fun hazirla(i: Int) {
        if (i !in 0 until n || bellek.containsKey(i)) return
        bellek[i] = runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, ani.fotolar[i].uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = maxOf(info.size.width, info.size.height) / 1400f
            if (k > 1) d.setTargetSize((info.size.width / k).toInt().coerceAtLeast(1), (info.size.height / k).toInt().coerceAtLeast(1))
        } }.getOrNull()
    }
    @Synchronized private fun bak(i: Int) = bellek[i]
    fun sira(t: Float) = (t / FOTO_SN).toInt().coerceIn(0, n - 1)

    private fun foto(cv: Canvas, w: Int, h: Int, i: Int, t: Float, saydam: Float) {
        val b = bak(i) ?: return
        p.alpha = (255 * saydam).toInt().coerceIn(0, 255)
        val k = maxOf(w / b.width.toFloat(), h / b.height.toFloat())
        val ilerle = ((t - i * FOTO_SN + GECIS) / (FOTO_SN + GECIS)).coerceIn(0f, 1f)
        val yakin = if (i % 2 == 0) 1f + 0.09f * ilerle else 1.09f - 0.09f * ilerle
        // Yatay fotoğraf dikey ekranda çok kırpılacaksa: arkada büyütülmüş hâli, önde tamamı
        val gorunen = minOf(w / (b.width * k), h / (b.height * k))
        fun ciz(o: Float) { val bw = b.width * o; val bh = b.height * o; cv.drawBitmap(b, null, RectF((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2), p) }
        if (gorunen > 0.62f) ciz(k * yakin) else {
            ciz(k * 1.3f)
            val karart = Paint().apply { color = android.graphics.Color.BLACK; alpha = (165 * saydam).toInt() }
            cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), karart)
            ciz(minOf(w / b.width.toFloat(), h / b.height.toFloat()) * yakin)
        }
    }
    fun ciz(cv: Canvas, w: Int, h: Int, t: Float) {
        cv.drawColor(android.graphics.Color.BLACK)
        val i = sira(t); foto(cv, w, h, i, t, 1f)
        val kalan = (i + 1) * FOTO_SN - t
        if (i < n - 1 && kalan < GECIS) foto(cv, w, h, i + 1, t, 1f - kalan / GECIS)
        // Açılış yazısı ilk 2,6 saniye
        val yazi = ((2.6f - t) / 0.5f).coerceIn(0f, 1f)
        if (yazi > 0f) {
            val a = (255 * yazi).toInt()
            cv.drawRect(0f, h * 0.5f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, h * 0.5f, 0f, h.toFloat(), 0, 0xDD000000.toInt(), Shader.TileMode.CLAMP); alpha = a })
            val y = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = w * 0.05f; alpha = a; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
            cv.drawText(ani.ust, w * 0.07f, h * 0.84f, y)
            y.textSize = w * 0.095f; y.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            while (y.measureText(ani.ad) > w * 0.86f) y.textSize *= 0.94f
            cv.drawText(ani.ad, w * 0.07f, h * 0.84f + w * 0.115f, y)
        }
        // Son saniyede karar
        val son = aniSure(n) - t
        if (son < 0.8f) cv.drawColor(android.graphics.Color.argb((255 * (1 - son / 0.8f)).toInt().coerceIn(0, 255), 0, 0, 0))
    }
}

// ---------- Müzik ----------

class Ses(val pcm: ShortArray, val hiz: Int, val kanal: Int)

/** Telif sorunu olmasın diye müzik telefonda üretilir: yumuşak akorlar ve arpej. */
fun muzikUret(sn: Float, tarz: Int): Ses {
    val hiz = 44100; val n = (sn * hiz).toInt(); val sol = FloatArray(n); val sag = FloatArray(n)
    val akorlar = when (tarz) {   // MIDI notaları
        1 -> listOf(intArrayOf(48, 60, 64, 67, 72), intArrayOf(55, 59, 62, 67, 74), intArrayOf(57, 60, 64, 69, 76), intArrayOf(53, 60, 65, 69, 72))
        2 -> listOf(intArrayOf(45, 57, 60, 64, 71), intArrayOf(41, 57, 60, 65, 69), intArrayOf(48, 55, 60, 64, 67), intArrayOf(43, 55, 59, 62, 69))
        else -> listOf(intArrayOf(53, 60, 65, 69, 76), intArrayOf(48, 60, 64, 67, 74), intArrayOf(50, 62, 65, 69, 72), intArrayOf(46, 58, 62, 65, 72))
    }
    val vurus = when (tarz) { 1 -> 0.25f; 2 -> 0.42f; else -> 0.34f }
    val desen = if (tarz == 1) intArrayOf(1, 3, 2, 4, 3, 2, 4, 3) else intArrayOf(1, 2, 3, 4, 3, 2, 3, 2)
    fun nota(m: Int, bas: Float, uzun: Float, guc: Float, yon: Float) {
        val f = 440.0 * 2.0.pow((m - 69) / 12.0); val b = (bas * hiz).toInt(); val u = (uzun * hiz).toInt()
        val w = 2 * PI * f / hiz
        for (i in 0 until minOf(u, n - b)) {
            if (b + i < 0) continue
            val t = i.toFloat() / hiz
            val zarf = minOf(1f, t / 0.008f) * exp(-t * 2.2f / uzun * 1.6f) * minOf(1f, (u - i) / (0.05f * hiz))
            val x = (sin(w * i) + 0.35 * sin(2 * w * i) * exp(-t * 3.0) + 0.12 * sin(3 * w * i) * exp(-t * 6.0)).toFloat() * zarf * guc
            sol[b + i] += x * (1 - yon); sag[b + i] += x * yon
        }
    }
    val olcu = vurus * 8; var t = 0f; var k = 0
    while (t < sn) {
        val a = akorlar[k % 4]
        nota(a[0] - 12, t, olcu * 1.1f, 0.30f, 0.5f)
        for (j in 0 until 8) nota(a[desen[j]] + if (tarz == 1 || k % 8 >= 4 && j % 4 == 3) 12 else 0, t + j * vurus, 1.6f, if (j == 0) 0.22f else 0.15f, 0.3f + 0.4f * (j % 2))
        t += olcu; k++
    }
    // Basit yankı
    val g = (0.31f * hiz).toInt()
    for (i in g until n) { val s = sol[i - g]; sol[i] += sag[i - g] * 0.28f; sag[i] += s * 0.28f }
    val tepe = maxOf(0.01f, sol.maxOf { kotlin.math.abs(it) }, sag.maxOf { kotlin.math.abs(it) })
    val out = ShortArray(n * 2); val kis = 2.2f * hiz
    for (i in 0 until n) { val z = minOf(1f, i / (0.3f * hiz), (n - i) / kis) * 0.82f / tepe * 32767; out[i * 2] = (sol[i] * z).toInt().toShort(); out[i * 2 + 1] = (sag[i] * z).toInt().toShort() }
    return Ses(out, hiz, 2)
}

/** Telefondaki bir şarkının ilk [sn] saniyesini açar. */
fun muzikOku(c: Context, uri: Uri, sn: Float): Ses? = runCatching {
    val ex = MediaExtractor(); ex.setDataSource(c, uri, null)
    val iz = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
    ex.selectTrack(iz); var f = ex.getTrackFormat(iz)
    val d = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); d.configure(f, null, null, 0); d.start()
    val out = ByteArrayOutputStream(); val info = MediaCodec.BufferInfo(); var bitti = false
    var hiz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var kanal = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    try {
        while (true) {
            if (!bitti) { val i = d.dequeueInputBuffer(5000)
                if (i >= 0) { val s = ex.readSampleData(d.getInputBuffer(i)!!, 0)
                    if (s < 0) { d.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); bitti = true } else { d.queueInputBuffer(i, 0, s, ex.sampleTime, 0); ex.advance() } } }
            val o = d.dequeueOutputBuffer(info, 5000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { f = d.outputFormat; hiz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); kanal = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }
            else if (o >= 0) { val b = ByteArray(info.size); d.getOutputBuffer(o)!!.apply { position(info.offset); get(b) }; out.write(b); d.releaseOutputBuffer(o, false) }
            if (o >= 0 && info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || out.size() >= sn * hiz * kanal * 2) break
        }
    } finally { runCatching { d.stop() }; d.release(); ex.release() }
    val n = minOf(out.size() / 2, (sn * hiz).toInt() * kanal) / kanal * kanal
    val pcm = ShortArray(n); ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer().get(pcm, 0, n)
    val kis = 2 * hiz * kanal
    for (i in maxOf(0, n - kis) until n) pcm[i] = (pcm[i] * ((n - i).toFloat() / kis)).toInt().toShort()
    require(n > 0 && kanal <= 2)
    Ses(pcm, hiz, kanal)
}.getOrNull()

fun wavYaz(s: Ses, f: File) {
    val n = s.pcm.size * 2; val b = ByteBuffer.allocate(44 + n).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + n).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(s.kanal.toShort()).putInt(s.hiz).putInt(s.hiz * s.kanal * 2).putShort((s.kanal * 2).toShort()).putShort(16).put("data".toByteArray()).putInt(n)
    b.asShortBuffer().put(s.pcm); f.writeBytes(b.array())
}

// ---------- Video ----------

/** 720×1280, 30 kare/sn MP4 üretir ve Movies/Anılar klasörüne kaydeder. */
fun videoYap(c: Context, sahne: Sahne, ses: Ses, ilerleme: (Float) -> Unit): Uri? {
    val gecici = File(File(c.cacheDir, "paylas").apply { mkdirs() }, "ani_${System.currentTimeMillis()}.mp4")
    return runCatching {
        // Önce ses: parçalar bellekte bekler
        class Parca(val b: ByteArray, val t: Long, val f: Int)
        val sesler = ArrayList<Parca>(); var sesF: MediaFormat? = null; val info = MediaCodec.BufferInfo()
        val a = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        a.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, ses.hiz, ses.kanal).apply { setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
            setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        a.start()
        try {
            var yer = 0; var bitti = false
            while (true) {
                if (!bitti) { val i = a.dequeueInputBuffer(5000)
                    if (i >= 0) { val b = a.getInputBuffer(i)!!; b.clear(); val s = minOf(b.capacity() / 2, ses.pcm.size - yer) / ses.kanal * ses.kanal
                        val t = yer / ses.kanal * 1_000_000L / ses.hiz
                        if (s <= 0) { a.queueInputBuffer(i, 0, 0, t, MediaCodec.BUFFER_FLAG_END_OF_STREAM); bitti = true }
                        else { b.order(ByteOrder.nativeOrder()).asShortBuffer().put(ses.pcm, yer, s); a.queueInputBuffer(i, 0, s * 2, t, 0); yer += s } } }
                val o = a.dequeueOutputBuffer(info, 5000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) sesF = a.outputFormat
                else if (o >= 0) { if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) { val x = ByteArray(info.size); a.getOutputBuffer(o)!!.apply { position(info.offset); get(x) }; sesler += Parca(x, info.presentationTimeUs, info.flags) }
                    a.releaseOutputBuffer(o, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break }
            }
        } finally { runCatching { a.stop() }; a.release() }

        val w = 720; val h = 1280; val fps = 30
        val v = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        v.configure(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply { setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface); setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1) }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val yuzey = v.createInputSurface(); v.start()
        val m = MediaMuxer(gecici.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); var vi = -1; var ai = -1; var yazilan = 0
        // Kodlayıcı kareleri sırayla verir; zaman, kare numarasından hesaplanır
        fun bosalt(son: Boolean) {
            if (son) v.signalEndOfInputStream()
            while (true) {
                val o = v.dequeueOutputBuffer(info, if (son) 10_000 else 0)
                if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!son) return }
                else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { vi = m.addTrack(v.outputFormat); sesF?.let { ai = m.addTrack(it) }; m.start() }
                else if (o >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) { info.presentationTimeUs = yazilan * 1_000_000L / fps; m.writeSampleData(vi, v.getOutputBuffer(o)!!, info); yazilan++ }
                    v.releaseOutputBuffer(o, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
        try {
            val kare = (aniSure(sahne.n) * fps).toInt()
            for (k in 0 until kare) {
                val t = k / fps.toFloat(); val i = sahne.sira(t); sahne.hazirla(i); sahne.hazirla(i + 1)
                val cv = yuzey.lockHardwareCanvas()
                try { sahne.ciz(cv, w, h, t) } finally { yuzey.unlockCanvasAndPost(cv) }
                bosalt(false)
                // Yüzey kuyruğu dolup kare düşmesin
                var bekle = 0
                while (k + 1 - yazilan > 8 && bekle++ < 200) { Thread.sleep(2); bosalt(false) }
                if (k % 10 == 0) ilerleme(k / kare.toFloat())
            }
            bosalt(true)
            val sonT = yazilan * 1_000_000L / fps
            if (ai >= 0) sesler.filter { it.t < sonT }.forEach { x -> info.set(0, x.b.size, x.t, x.f and MediaCodec.BUFFER_FLAG_KEY_FRAME); m.writeSampleData(ai, ByteBuffer.wrap(x.b), info) }
            m.stop()
        } finally { runCatching { m.release() }; runCatching { v.stop() }; v.release(); yuzey.release() }

        val r = c.contentResolver
        val u = r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, gecici.name); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Anılar"); put(MediaStore.Video.Media.IS_PENDING, 1) })!!
        r.openOutputStream(u)!!.use { o -> gecici.inputStream().use { it.copyTo(o) } }
        r.update(u, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        u
    }.also { gecici.delete() }.getOrNull()
}

// ---------- Ekranlar ----------

private val MOR = Color(0xFF1D1828)
private val GRI = Color(0xFF5C5468)

@Composable
fun AnilarEkrani(medya: List<Media>, kapat: () -> Unit) {
    val l by produceState<List<Ani>?>(null, medya) { value = withContext(Dispatchers.Default) { anilariBul(medya) } }
    var acik by remember { mutableStateOf<Ani?>(null) }
    acik?.let { a -> AniOynat(a) { acik = null }; return }
    BackHandler(onBack = kapat)
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFFFE6CF), Color(0xFFF4F2F6), Color(0xFFE2DAFF))))) {
        val v = l
        if (v == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = MOR)
        else LazyVerticalGrid(GridCells.Fixed(2), Modifier.statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item(span = { GridItemSpan(2) }) { Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xB3FFFFFF)).clickable(onClickLabel = "Geri", onClick = kapat), contentAlignment = Alignment.Center) { LineIcon(Line.BACK, MOR, 22.dp) }
                Text("Anılar", Modifier.padding(start = 14.dp), color = MOR, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            } }
            if (v.isEmpty()) item(span = { GridItemSpan(2) }) { Text("Henüz anı oluşturacak kadar eski fotoğraf yok.", Modifier.padding(top = 30.dp), color = GRI, fontSize = 18.sp) }
            v.firstOrNull()?.let { a -> item(span = { GridItemSpan(2) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(0.86f).clip(RoundedCornerShape(32.dp)).clickable { acik = a }) {
                    Kapak(a, 1000, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xCC140C23))))
                    Box(Modifier.align(Alignment.Center).size(80.dp).clip(CircleShape).background(Color(0x59000000)), contentAlignment = Alignment.Center) { LineIcon(Line.PLAY, Color.White, 38.dp) }
                    Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
                        Text(a.ust, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(a.ad, color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                        Text("${a.fotolar.size} fotoğraf, ${aniSure(a.fotolar.size).toInt()} saniye, müzikli", color = Color.White, fontSize = 15.sp)
                    }
                }
            } }
            if (v.size > 1) item(span = { GridItemSpan(2) }) { Text("Diğer anılar", color = MOR, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
            items(v.drop(1)) { a -> Column(Modifier.clickable { acik = a }) {
                Kapak(a, 480, Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(22.dp)))
                Text(a.ad, Modifier.padding(top = 8.dp), color = MOR, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(a.ust, color = GRI, fontSize = 14.sp, maxLines = 1)
            } }
        }
    }
}

@Composable
private fun Kapak(a: Ani, boy: Int, m: Modifier) {
    val c = LocalContext.current; val f = remember(a) { a.fotolar.firstOrNull { it.favorite } ?: a.fotolar[a.fotolar.size / 2] }
    val b by produceState<Bitmap?>(null, f.uri) { value = withContext(Dispatchers.IO) { runCatching { c.contentResolver.loadThumbnail(f.uri, android.util.Size(boy, boy), null) }.getOrNull() } }
    Box(m.background(Color(0x33000000))) { b?.let { Image(it.asImageBitmap(), a.ad, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

@Composable
private fun AniOynat(a: Ani, kapat: () -> Unit) {
    val c = LocalContext.current; val kapsam = rememberCoroutineScope()
    val sahne = remember(a) { Sahne(c, a) }; val toplam = aniSure(sahne.n)
    var tarz by remember { mutableIntStateOf(0) }; var sarki by remember { mutableStateOf<Uri?>(null) }
    var ses by remember { mutableStateOf<Ses?>(null) }
    var t by remember { mutableFloatStateOf(0f) }; var oynuyor by remember { mutableStateOf(true) }
    var calar by remember { mutableStateOf<MediaPlayer?>(null) }
    var yapim by remember { mutableStateOf<Float?>(null) }
    BackHandler { if (yapim == null) kapat() }
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) sarki = it }

    LaunchedEffect(tarz, sarki) {
        val s = withContext(Dispatchers.Default) { sarki?.let { muzikOku(c, it, toplam) } ?: muzikUret(toplam, tarz) }
        val f = File(c.cacheDir, "ani_ses.wav"); val p = withContext(Dispatchers.IO) { wavYaz(s, f); runCatching { MediaPlayer().apply { setDataSource(f.path); prepare() } }.getOrNull() }
        calar?.release(); calar = p; ses = s
        t = 0f; if (oynuyor) p?.start()
    }
    DisposableEffect(Unit) { onDispose { calar?.release() } }
    val yasam = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(yasam) {
        val g = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { oynuyor = false; runCatching { calar?.pause() } } }
        yasam.addObserver(g); onDispose { yasam.removeObserver(g) }
    }
    val sirada = sahne.sira(t); var hazir by remember { mutableIntStateOf(-1) }
    LaunchedEffect(sirada) { withContext(Dispatchers.IO) { sahne.hazirla(sirada); sahne.hazirla(sirada + 1) }; hazir = sirada }
    LaunchedEffect(oynuyor, ses, yapim == null) {
        if (!oynuyor || ses == null || yapim != null) return@LaunchedEffect
        var once = withFrameNanos { it }
        while (true) { val s = withFrameNanos { it }; if (hazir >= 0) t += (s - once) / 1e9f; once = s
            if (t >= toplam) { t = toplam; oynuyor = false; runCatching { calar?.pause(); calar?.seekTo(0) }; break } }
    }
    fun gec() { if (oynuyor) { oynuyor = false; runCatching { calar?.pause() } } else { if (t >= toplam - 0.05f) t = 0f; runCatching { calar?.seekTo((t * 1000).toInt()); calar?.start() }; oynuyor = true } }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxHeight().aspectRatio(9f / 16, true).clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = "Oynat ya da duraklat") { gec() }) {
                hazir.let { }; sahne.ciz(drawContext.canvas.nativeCanvas, size.width.toInt(), size.height.toInt(), t)
            }
            if (!oynuyor) Box(Modifier.size(80.dp).clip(CircleShape).background(Color(0x80000000)), contentAlignment = Alignment.Center) { LineIcon(Line.PLAY, Color.White, 38.dp) }
            Box(Modifier.align(Alignment.TopStart).padding(14.dp).size(46.dp).clip(CircleShape).background(Color(0x80000000)).clickable(onClickLabel = "Kapat") { if (yapim == null) kapat() }, contentAlignment = Alignment.Center) { LineIcon(Line.CLOSE, Color.White, 22.dp) }
        }
        LinearProgressIndicator({ (yapim ?: (t / toplam)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), color = Color.White, trackColor = Color(0x40FFFFFF))
        if (yapim != null) Text("Video hazırlanıyor, %${((yapim ?: 0f) * 100).toInt()}. Uygulamadan çıkma.", Modifier.fillMaxWidth().padding(vertical = 26.dp), color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center)
        else {
            Row(Modifier.padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Sakin", "Neşeli", "Duygulu").forEachIndexed { i, ad -> Hapcik(ad, sarki == null && tarz == i, Modifier.weight(1f)) { sarki = null; tarz = i; oynuyor = true } }
                Hapcik("Şarkım", sarki != null, Modifier.weight(1f)) { sec.launch("audio/*") }
            }
            Box(Modifier.padding(18.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(Color.White).clickable {
                val s = ses ?: return@clickable
                oynuyor = false; runCatching { calar?.pause() }; yapim = 0f
                kapsam.launch {
                    val u = withContext(Dispatchers.Default) { videoYap(c, sahne, s) { yapim = it } }
                    yapim = null
                    if (u == null) Toast.makeText(c, "Video hazırlanamadı", Toast.LENGTH_LONG).show()
                    else { Toast.makeText(c, "Galeriye kaydedildi", Toast.LENGTH_SHORT).show()
                        runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Videoyu paylaş")) } }
                }
            }, contentAlignment = Alignment.Center) { Text("Videoyu kaydet ve paylaş", color = MOR, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Hapcik(t: String, on: Boolean, m: Modifier, tikla: () -> Unit) = Box(m.height(46.dp).clip(RoundedCornerShape(23.dp)).background(if (on) Color.White else Color(0x33FFFFFF)).clickable(onClick = tikla), contentAlignment = Alignment.Center) {
    Text(t, color = if (on) MOR else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }

/** Fotoğraflar sayfasının başındaki kart. */
@Composable
fun AnilarKarti(medya: List<Media>, ac: () -> Unit) {
    val a by produceState<Ani?>(null, medya.size) { value = withContext(Dispatchers.Default) { anilariBul(medya).firstOrNull() } }
    val v = a ?: return
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(132.dp).clip(RoundedCornerShape(26.dp)).clickable(onClick = ac)) {
        Kapak(v, 800, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xCC140C23), Color(0x33140C23)))))
        Column(Modifier.align(Alignment.CenterStart).padding(20.dp)) {
            Text("Anılar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(v.ad, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(v.ust, color = Color.White, fontSize = 15.sp)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(52.dp).clip(CircleShape).background(Color(0x66000000)), contentAlignment = Alignment.Center) { LineIcon(Line.PLAY, Color.White, 26.dp) }
    }
}
