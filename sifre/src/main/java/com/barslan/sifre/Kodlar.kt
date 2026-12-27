package com.barslan.sifre

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Karekod telefonda, bu uygulamanın içinde okunur; Google hizmeti ya da internet kullanılmaz. */
object Kare {
    private val ipucu = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.CHARACTER_SET to "UTF-8")
    fun coz(s: LuminanceSource): String? = listOf(s, s.invert()).firstNotNullOfOrNull { x -> runCatching { QRCodeReader().decode(BinaryBitmap(HybridBinarizer(x)), ipucu).text }.getOrNull() }
    fun resim(c: Context, u: Uri): String? = runCatching {
        for (en in intArrayOf(1600, 900, 3000)) {
            val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, i, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = maxOf(i.size.width, i.size.height); if (k > en) d.setTargetSize(maxOf(1, i.size.width * en / k), maxOf(1, i.size.height * en / k)) }.copy(Bitmap.Config.ARGB_8888, false)
            val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
            coz(RGBLuminanceSource(b.width, b.height, p))?.let { return it }
        }
        null
    }.getOrNull()
}

/** Dışarıdan (tarayıcıdaki bağlantıdan) gelen kod; onay sorulmadan eklenmez. */
object GelenKod { var uri by mutableStateOf<String?>(null) }

/** Okunan kodları kasaya yerleştirir, sonucu yazıyla döndürür. */
fun kodEkle(t: String): String {
    val o = Otp.oku(t); val y = Otp.yerlestir(Kasa.entries, o.kodlar, Kasa::newId, System.currentTimeMillis())
    if (y.eklenen.isNotEmpty() || y.yeni.isNotEmpty()) Kasa.save(y.liste)
    return listOfNotNull(
        y.eklenen.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) "${it[0]} hesabına eklendi" else "${it.size} kod hesaplarına eklendi" },
        y.yeni.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) "${it[0]} yeni kayıt olarak eklendi" else "${it.size} kod yeni kayıt olarak eklendi" },
        if (y.zaten > 0) "${y.zaten} kod zaten vardı" else null,
        if (o.atlanan > 0) "${o.atlanan} sayaçlı kod alınamadı" else null,
        if (o.toplam > 1) "Bu ${o.parca}/${o.toplam}. kareydi, ötekileri de okut" else null).joinToString(". ")
}
fun hata(e: Throwable) = if (e is Otp.Bad) e.message!! else "Kaydedilemedi. Kasa kilitlendiyse açıp yeniden dene."

@Composable
private fun saat(): Long { val t by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(250) } }; return t }

/** Kod ve kalan süre halkası; dokununca kopyalanır. */
@Composable
fun KodSatiri(o: Otp, baslik: String, alt: String, kopya: (String) -> Unit, ac: (() -> Unit)? = null) {
    val p = LocalPal.current; val t = saat(); val k = o.code(t); val kalan = o.left(t); val r = if (kalan < 5000) p.red else p.accent
    Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { kopya(o.code()) }.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(baslik, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (alt.isNotEmpty()) Text(alt, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(k.chunked(if (k.length == 8) 4 else 3).joinToString(" "), Modifier.semantics { contentDescription = "Kod $k" }, color = r, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1)
        }
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(34.dp)) { val s = Stroke(3.dp.toPx(), cap = StrokeCap.Round); drawArc(p.press, 0f, 360f, false, style = s); drawArc(r, -90f, 360f * kalan / (o.period * 1000f), false, style = s) }
            Text("${(kalan + 999) / 1000}", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        if (ac != null) Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = ac), contentAlignment = Alignment.Center) { LineIcon(Line.NEXT, p.muted, 18.dp) }
    }
}

@Composable
fun Kodlar(l: List<Entry>, kopya: (String) -> Unit, onOpen: (Entry) -> Unit) {
    val p = LocalPal.current; val c = LocalContext.current; var ekle by remember { mutableStateOf(false) }; var q by remember { mutableStateOf("") }
    val kodlu = remember(l, q) { find(l, q).mapNotNull { e -> Otp.of(e.otp)?.let { e to it } } }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Title("Kodlar", Modifier.weight(1f)); RoundIcon(Line.PLUS) { ekle = true } } }
        if (kodlu.size > 6 || q.isNotEmpty()) item { Search(q) { q = it } }
        if (kodlu.isEmpty() && q.isEmpty()) item {
            Column(Modifier.fillMaxWidth().glass(p).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("İki adımlı giriş kodların burada", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Hint("Google Authenticator'dan taşımak için: orada menüden \"Hesapları aktar\" › \"Hesapları dışa aktar\"ı aç. Çıkan karekodu başka bir telefonla fotoğrafla, sonra o fotoğrafı buradan okut.")
                Hint("Yeni bir site için: sitenin iki adımlı doğrulama ayarındaki karekodu okut ya da altındaki anahtarı yaz.")
                Btn("Kod ekle", Modifier.fillMaxWidth(), Line.PLUS) { ekle = true }
            }
        }
        items(kodlu, key = { it.first.id }) { (e, o) -> KodSatiri(o, e.title, e.user, kopya) { onOpen(e) } }
        if (kodlu.isNotEmpty()) item { Hint("Koda dokununca kopyalanır. Kodlar yanlış çıkarsa telefonun saatini otomatiğe al.\nTelefon kaybolursa diye Ayarlar'dan şifreli yedek al; kodlar da yedeğin içindedir.", Modifier.padding(8.dp)) }
    }
    if (ekle) KodAl({ ekle = false }) { t -> runCatching { kodEkle(t) }.onSuccess { ekle = false; Toast.makeText(c, it, Toast.LENGTH_LONG).show() }.exceptionOrNull()?.let { hata(it) } }
}

/** Kod alma: kamera, resim ya da elle. [al] hata yazısı döndürürse gösterilir, null ise iş bitmiştir. */
@Composable
fun KodAl(kapat: () -> Unit, al: (String) -> String?) {
    val p = LocalPal.current; val c = LocalContext.current; val scope = rememberCoroutineScope()
    var tara by remember { mutableStateOf(false) }; var elle by remember { mutableStateOf("") }; var h by remember { mutableStateOf<String?>(null) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) tara = true else h = "Kamera izni verilmedi. Resimden de okutabilirsin." }
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { val t = withContext(Dispatchers.IO) { Kare.resim(c, u) }; h = if (t == null) "Resimde karekod bulunamadı" else al(t) } }
    if (tara) { androidx.compose.ui.window.Dialog({ tara = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) { Tara({ tara = false }) { t -> tara = false; h = al(t) } }; return }
    AlertDialog(onDismissRequest = kapat, title = { Text("Kod ekle") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Karekodu okut", Modifier.fillMaxWidth(), Line.GRID) { h = null; if (c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) tara = true else { Kasa.hold(); izin.launch(Manifest.permission.CAMERA) } }
            Btn("Resimden okut", Modifier.fillMaxWidth(), Line.PHOTO, filled = false) { h = null; Kasa.hold(); sec.launch(arrayOf("image/*")) }
            Field("Ya da anahtarı yaz", elle, ime = androidx.compose.ui.text.input.ImeAction.Done) { elle = it; h = null }
            h?.let { Text(it, color = p.red, fontSize = 14.sp) }
        }
    }, confirmButton = { TextButton({ h = al(elle) }, enabled = elle.isNotBlank()) { Text("Ekle") } }, dismissButton = { TextButton(kapat) { Text("Vazgeç") } })
}

@Suppress("DEPRECATION")
@Composable
private fun Tara(kapat: () -> Unit, bulundu: (String) -> Unit) {
    val son = rememberUpdatedState(bulundu); var h by remember { mutableStateOf<String?>(null) }
    BackHandler(onBack = kapat)
    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Karekodu çerçeveye getir", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.weight(1f, false).aspectRatio(3f / 4f).clip(RoundedCornerShape(28.dp)).background(Color(0xFF1B1D22))) {
            AndroidView({ c -> TextureView(c).apply { surfaceTextureListener = Kamera(c, { h = it }) { son.value(it) } } }, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).fillMaxWidth(0.72f).aspectRatio(1f).border(3.dp, Color.White, RoundedCornerShape(24.dp)))
        }
        h?.let { Text(it, color = Color.White) }
        TextButton(kapat) { Text("Vazgeç", color = Color.White, fontSize = 17.sp) }
    }
}

/** Arka kamera önizlemesi; kareler tek iş parçacığında çözülür. */
@Suppress("DEPRECATION")
private class Kamera(val c: Context, val hata: (String) -> Unit, val bulundu: (String) -> Unit) : TextureView.SurfaceTextureListener {
    private var k: android.hardware.Camera? = null
    private val is_ = Executors.newSingleThreadExecutor()
    @Volatile private var bitti = false
    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        runCatching {
            val bilgi = android.hardware.Camera.CameraInfo()
            val no = (0 until android.hardware.Camera.getNumberOfCameras()).firstOrNull { android.hardware.Camera.getCameraInfo(it, bilgi); bilgi.facing == android.hardware.Camera.CameraInfo.CAMERA_FACING_BACK } ?: 0
            android.hardware.Camera.getCameraInfo(no, bilgi)
            val x = android.hardware.Camera.open(no); k = x
            val a = x.parameters
            val b = a.supportedPreviewSizes.filter { it.width * 3 == it.height * 4 }.ifEmpty { a.supportedPreviewSizes }.minBy { Math.abs(it.width - 1280) }
            a.setPreviewSize(b.width, b.height)
            if (android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE in a.supportedFocusModes) a.focusMode = android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            x.parameters = a
            val don = when (c.getSystemService(android.view.WindowManager::class.java).defaultDisplay.rotation) { 1 -> 90; 2 -> 180; 3 -> 270; else -> 0 }
            x.setDisplayOrientation((bilgi.orientation - don + 360) % 360)
            x.setPreviewTexture(s)
            var son = 0L
            x.setPreviewCallback { v, _ ->
                val t = android.os.SystemClock.elapsedRealtime()
                if (bitti || v == null || t - son < 180) return@setPreviewCallback
                son = t; val d = v.copyOf()
                runCatching { is_.execute { val r = if (bitti) null else Kare.coz(PlanarYUVLuminanceSource(d, b.width, b.height, 0, 0, b.width, b.height, false)); if (r != null && !bitti) { bitti = true; android.os.Handler(android.os.Looper.getMainLooper()).post { bulundu(r) } } } }
            }
            x.startPreview()
        }.onFailure { kapat(); hata("Kamera açılamadı") }
    }
    private fun kapat() { bitti = true; k?.runCatching { setPreviewCallback(null); stopPreview() }; k?.runCatching { release() }; k = null; is_.shutdown() }
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { kapat(); return true }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
}
