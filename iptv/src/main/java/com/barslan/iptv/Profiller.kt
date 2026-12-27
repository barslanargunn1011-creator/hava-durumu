package com.barslan.iptv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.ByteArrayOutputStream

/** Hazır karakterler: hepsi bu uygulama için çizildi. */
private val HAZIR = listOf(R.drawable.av_01, R.drawable.av_02, R.drawable.av_03, R.drawable.av_04, R.drawable.av_05, R.drawable.av_06, R.drawable.av_07, R.drawable.av_08, R.drawable.av_09, R.drawable.av_10, R.drawable.av_11, R.drawable.av_12, R.drawable.av_13, R.drawable.av_14, R.drawable.av_15, R.drawable.av_16)
private val HAZIR_AD = listOf("Dedektif", "Astronot", "Şövalye", "Korsan", "Kovboy", "Ninja", "Vampir", "Büyücü", "Robot", "Kaptan", "Futbolcu", "DJ", "Kahraman", "Kâşif", "Uzaylı", "Kraliçe")
/** Kenar halkasının renkleri. */
private val HALKA = listOf(0xFF4C8DFF to 0xFFF06AC8, 0xFF8A5BFF to 0xFFFF6A5C, 0xFFF06AC8 to 0xFFFFB24A, 0xFFFF6A5C to 0xFFFFD36B, 0xFFFFB24A to 0xFF35D6A5, 0xFF35D6A5 to 0xFF38CDF4, 0xFF38CDF4 to 0xFF8A5BFF, 0xFFE8ECFA to 0xFF8D9BC0).map { (a, b) -> Color(a) to Color(b) }
private fun halka(i: Int): Brush { val (a, b) = HALKA[Math.floorMod(i, HALKA.size)]; return Brush.sweepGradient(listOf(a, b, a)) }

/** Renkli halkalı yuvarlak profil resmi. */
@Composable
fun ProfilResmi(p: Merkez.Profil, boy: Dp, m: Modifier = Modifier) = Box(m.size(boy).clip(CircleShape).background(halka(p.renk)).padding(boy * 0.055f).clip(CircleShape).background(Color(0xFF12172C)).padding(boy * 0.025f).clip(CircleShape), contentAlignment = Alignment.Center) {
    val r = p.resim
    when {
        r.startsWith("f:") -> { val b = remember(r) { runCatching { Base64.decode(r.substring(2), Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }.getOrNull() }; if (b != null) Image(b, p.ad, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        r.startsWith("a:") -> AsyncImage(r.substring(2), p.ad, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        else -> Image(painterResource(HAZIR[Math.floorMod((r.substringAfter(':').toIntOrNull() ?: 1) - 1, HAZIR.size)]), p.ad, Modifier.fillMaxSize())
    }
}

/** Fotoğrafı ortasından kare keser ve küçültür; TV'ye eşitlenecek kadar hafif olur. */
private fun fotograf(c: android.content.Context, u: Uri): String? = runCatching {
    val b = if (android.os.Build.VERSION.SDK_INT >= 28) android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(c.contentResolver, u)) { d, i, _ ->
        d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE; val k = maxOf(1, minOf(i.size.width, i.size.height) / 400); d.setTargetSampleSize(k) }
    else c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it) }!!
    val n = minOf(b.width, b.height); val k = Bitmap.createBitmap(b, (b.width - n) / 2, ((b.height - n) * 0.35f).toInt(), n, n); val s = Bitmap.createScaledBitmap(k, 224, 224, true)
    ByteArrayOutputStream().use { o -> s.compress(Bitmap.CompressFormat.JPEG, 82, o); "f:" + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP) }
}.getOrNull()

@Composable
fun ProfilDugmesi() {
    var acik by remember { mutableStateOf(false) }; var duzen by remember { mutableStateOf<Merkez.Profil?>(null) }; var pin by remember { mutableStateOf<(() -> Unit)?>(null) }
    val s = Merkez.surum; val p = remember(s, Merkez.profilId) { Merkez.profil }
    fun gec(x: Merkez.Profil) { acik = false; if (Merkez.cocuk && !x.cocuk && Merkez.pinVar) pin = { Merkez.profilSec(x.id) } else Merkez.profilSec(x.id) }
    Kutu(Modifier.size(48.dp), CircleShape, odakAd = "profil", buyume = 1.12f, tik = { acik = true }) { ProfilResmi(p, 48.dp) }
    if (acik) Panel({ acik = false }) { Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
        Yazi1("Kim izliyor?", 22.sp, kalin = FontWeight.Bold); Yazi1("Favoriler, geçmiş ve hatırlatmalar kişiye özeldir", 14.sp, Renk.soluk, m = Modifier.padding(top = 2.dp, bottom = 16.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Merkez.profiller.forEach { x -> Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Kutu(Modifier.size(92.dp), CircleShape, ilk = x.id == p.id, buyume = 1.08f, uzun = if (Merkez.cocuk) null else ({ acik = false; duzen = x }), tik = { gec(x) }) { ProfilResmi(x, 92.dp); if (x.id == p.id) Icon(Icons.Outlined.CheckCircle, "Seçili", Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(22.dp).clip(CircleShape).background(Renk.dolu), tint = Color.White) }
                Yazi1(x.ad, 14.sp, kalin = if (x.id == p.id) FontWeight.Bold else FontWeight.Medium, m = Modifier.padding(top = 7.dp), satir = 1); if (x.cocuk) Yazi1("Çocuk", 11.sp, Renk.soluk) } }
            if (!Merkez.cocuk) Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Yeni profile kullanılmayan bir karakter ve renk kendiliğinden gelir
                Kutu(Modifier.size(92.dp), CircleShape, Renk.cam, buyume = 1.08f, tik = { acik = false; val l = Merkez.profiller; val bos = (1..HAZIR.size).filter { n -> l.none { it.resim == "h:$n" } }.randomOrNull() ?: (1..HAZIR.size).random(); duzen = Merkez.Profil(Merkez.yeniId(), "", false, 0, "h:$bos", l.size) }) { Icon(Icons.Outlined.Add, "Profil ekle", Modifier.align(Alignment.Center).size(38.dp), tint = Renk.yazi) }
                Yazi1("Profil ekle", 14.sp, m = Modifier.padding(top = 7.dp), satir = 1) }
        }
        if (!Merkez.cocuk) { Spacer(Modifier.height(18.dp)); Dugme("${p.ad} profilini düzenle", Icons.Outlined.Edit, m = Modifier.fillMaxWidth()) { acik = false; duzen = p } } } }
    duzen?.let { d -> ProfilDuzenle(d, Merkez.profiller.none { it.id == d.id }) { duzen = null } }
    pin?.let { f -> PinPaneli("Şifre", { pin = null }) { if (Merkez.kilitAc(it)) { Merkez.kilitle(); pin = null; f(); true } else false } }
}

@Composable
private fun ProfilDuzenle(ilk: Merkez.Profil, yeni: Boolean, kapat: () -> Unit) {
    val c = LocalContext.current; var x by remember { mutableStateOf(ilk) }; var sil by remember { mutableStateOf(false) }
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) Merkez.havuz.execute { val f = fotograf(c, u); Merkez.ana.post { if (f != null) x = x.copy(resim = f) else Merkez.ileti("Fotoğraf açılamadı") } } }
    val afis by oku(emptyList<Oge>(), Merkez.katSurum) { ((Merkez.sonlar().map { it.oge } + Merkez.favoriler()).filter { it.tur == FILM || it.tur == DIZI } + Merkez.kat.getir(DIZI, null, 3, adet = 30) + Merkez.kat.getir(FILM, null, 3, adet = 30)).filter { it.logo.startsWith("http") }.distinctBy { it.logo }.take(50) }
    Panel(kapat) { Column(Modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Yazi1(if (yeni) "Yeni profil" else "Profili düzenle", 20.sp, kalin = FontWeight.Bold, m = Modifier.fillMaxWidth()); ProfilResmi(x, 124.dp, Modifier.padding(vertical = 14.dp).size(124.dp)); Alan("Ad", x.ad) { x = x.copy(ad = it) } }
        @Composable fun bas(t: String) = Yazi1(t, 15.sp, Renk.soluk, FontWeight.SemiBold, Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp))
        bas("Karakterler")
        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!TV) item { Kutu(Modifier.size(72.dp), CircleShape, Renk.cam, tik = { sec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Icon(Icons.Outlined.AddPhotoAlternate, "Galeriden fotoğraf seç", Modifier.align(Alignment.Center).size(30.dp), tint = Renk.vurgu) } }
            items(HAZIR.indices.toList()) { i -> val r = "h:${i + 1}"; Kutu(Modifier.size(72.dp), CircleShape, buyume = 1.1f, tik = { x = x.copy(resim = r) }) { if (x.resim == r) ProfilResmi(x, 72.dp) else Image(painterResource(HAZIR[i]), HAZIR_AD[i], Modifier.fillMaxSize().padding(3.dp).clip(CircleShape)) } } }
        if (afis.isNotEmpty()) { bas("Listendeki film ve diziler"); LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(afis, key = { it.logo }) { o -> val r = "a:" + o.logo; Kutu(Modifier.size(72.dp), CircleShape, Renk.cam, buyume = 1.1f, tik = { x = x.copy(resim = r) }) { if (x.resim == r) ProfilResmi(x, 72.dp) else AsyncImage(o.logo, Merkez.ad(o), Modifier.fillMaxSize().padding(3.dp).clip(CircleShape), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) } } } }
        bas("Kenar rengi")
        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(HALKA.indices.toList()) { i -> Kutu(Modifier.size(46.dp), CircleShape, buyume = 1.12f, tik = { x = x.copy(renk = i) }) { Box(Modifier.fillMaxSize().background(halka(i), CircleShape)); if (Math.floorMod(x.renk, HALKA.size) == i) Icon(Icons.Outlined.Check, "Seçili", Modifier.align(Alignment.Center).size(26.dp), tint = Color.White) } } }
        Column(Modifier.padding(horizontal = 20.dp)) {
            if (x.id.isNotEmpty()) { Spacer(Modifier.height(16.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Cip(if (x.cocuk) "✓ Çocuk profili" else "Çocuk profili", x.cocuk) { x = x.copy(cocuk = !x.cocuk) }
                if (x.cocuk) Cip(if (x.dk == 0) "Süre sınırı yok" else "Günde ${x.dk} dakika", x.dk > 0) { val l = listOf(0, 30, 45, 60, 90, 120, 180); x = x.copy(dk = l[(l.indexOf(x.dk) + 1) % l.size]) } }
                if (x.cocuk) Yazi1("Yalnızca çocuk, çizgi ve animasyon grupları görünür. Süreyi değiştirmek için üstüne bas.", 13.sp, Renk.soluk, m = Modifier.padding(top = 8.dp), sira = 18.sp) }
            Spacer(Modifier.height(18.dp)); Dugme("Kaydet", Icons.Outlined.Check, true, ilk = TV && !yeni, m = Modifier.fillMaxWidth()) { if (x.ad.isBlank()) Merkez.ileti("Profile bir ad yaz") else { Merkez.profilYaz(x.copy(ad = x.ad.trim())); if (yeni || Merkez.profilId == x.id) Merkez.profilSec(x.id); kapat() } }
            if (!yeni && x.id.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Dugme(if (sil) "Silmek için yeniden bas" else "Profili sil", Icons.Outlined.DeleteOutline, m = Modifier.fillMaxWidth()) { if (sil) { Merkez.profilSil(ilk); kapat() } else sil = true } }
            Spacer(Modifier.height(16.dp)) } } }
}
