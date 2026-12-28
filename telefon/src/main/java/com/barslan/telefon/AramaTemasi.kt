package com.barslan.telefon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hazır arama ekranı renkleri. */
class Tema(val ad: String, vararg r: Long) {
    val renkler = r.map { Color(it) }
    val brush get() = Brush.verticalGradient(renkler)
}

val TEMALAR = listOf(
    Tema("Gün batımı", 0xFFC2703A, 0xFFB44A57, 0xFF3B2B57, 0xFF17102A),
    Tema("Okyanus", 0xFF1C7FA6, 0xFF14527F, 0xFF0A1E38),
    Tema("Orman", 0xFF2E8060, 0xFF175040, 0xFF08201A),
    Tema("Mor", 0xFF7A55C7, 0xFF4A2F8C, 0xFF180F33),
    Tema("Siyah beyaz", 0xFF6B6E73, 0xFF26282B, 0xFF000000),
    Tema("Koyu", 0xFF1F2A3A, 0xFF0B0F16),
)

/**
 * Kişiye özel arama ekranı. Kayıt, kişinin her numarası için tutulur: "t:2" hazır tema, "f:ad.jpg" seçilen fotoğraf, "r" rehberdeki fotoğraf.
 * Seçim yoksa herkes için seçilen ekran kullanılır.
 */
object AramaTemasi {
    const val GENEL = "herkes"
    /** Herkes için başlangıç rengi: Siyah beyaz */
    const val ILK = "t:4"
    const val REHBER = "r"
    private fun p(c: Context) = c.getSharedPreferences("arama_ekrani", Context.MODE_PRIVATE)
    private fun klasor(c: Context) = File(c.filesDir, "arama").apply { mkdirs() }

    fun oku(c: Context, numara: String): String? = canonNumber(numara).ifBlank { null }?.let { p(c).getString(it, null) }
    fun genel(c: Context): String? = p(c).getString(GENEL, null) ?: ILK
    fun kaydir(c: Context) = p(c).getBoolean("kaydirarak", true)
    fun kaydirYaz(c: Context, v: Boolean) = p(c).edit().putBoolean("kaydirarak", v).apply()

    fun yaz(c: Context, anahtarlar: List<String>, deger: String?) {
        val e = p(c).edit()
        anahtarlar.filter { it.isNotBlank() }.forEach { if (deger == null) e.remove(it) else e.putString(it, deger) }
        e.commit()
        // Artık kullanılmayan fotoğrafları sil
        val duran = p(c).all.values.filterIsInstance<String>().toSet()
        klasor(c).listFiles()?.forEach { if ("f:" + it.name !in duran) it.delete() }
    }

    fun tema(deger: String?): Tema? = deger?.removePrefix("t:")?.toIntOrNull()?.let { TEMALAR.getOrNull(it) }
    fun resim(c: Context, deger: String?): Bitmap? =
        if (deger?.startsWith("f:") == true) runCatching { BitmapFactory.decodeFile(File(klasor(c), deger.drop(2)).path) }.getOrNull() else null

    /** Seçilen fotoğrafı ekran boyuna küçültüp uygulamanın içine kopyalar (yönü de düzelir). */
    fun kopyala(c: Context, uri: Uri): String? = runCatching {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = maxOf(info.size.width, info.size.height) / 2400f
            if (k > 1f) d.setTargetSize((info.size.width / k).toInt().coerceAtLeast(1), (info.size.height / k).toInt().coerceAtLeast(1))
        }
        val f = File(klasor(c), "${System.currentTimeMillis()}.jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        "f:" + f.name
    }.getOrNull()
}

/** Kişi kartından açılan seçim ekranı: canlı önizleme, temalar, fotoğraf ve cevaplama biçimi. */
@Composable
fun AramaEkraniSec(ad: String, numaralar: List<String>, kisiFoto: Bitmap?, herkes: Boolean = false, onClose: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onClose)
    val anahtarlar = remember(numaralar) { if (herkes) listOf(AramaTemasi.GENEL) else numaralar.map { canonNumber(it) }.filter { it.isNotBlank() }.distinct() }
    var secili by remember { mutableStateOf(if (herkes) AramaTemasi.genel(c) else numaralar.firstNotNullOfOrNull { AramaTemasi.oku(c, it) }) }
    var genel by remember { mutableStateOf(AramaTemasi.genel(c)) }
    var kaydir by remember { mutableStateOf(AramaTemasi.kaydir(c)) }
    val ozel by produceState<Bitmap?>(null, secili) { value = withContext(Dispatchers.IO) { AramaTemasi.resim(c, secili) } }
    val herkesFoto by produceState<Bitmap?>(null, genel) { value = withContext(Dispatchers.IO) { AramaTemasi.resim(c, genel) } }
    val resim = ozel ?: when { secili == AramaTemasi.REHBER -> kisiFoto; secili == null && !herkes -> herkesFoto; else -> null }
    val zemin = AramaTemasi.tema(secili) ?: (if (herkes) null else AramaTemasi.tema(genel)) ?: TEMALAR[4]
    fun sec(v: String?) { AramaTemasi.yaz(c, anahtarlar, v); secili = v }
    val fotograf = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { AramaTemasi.kopyala(c, uri) }?.let { sec(it) } }
    }

    Column(Modifier.fillMaxSize().background(Look.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Look.field).clickable(onClickLabel = "Geri", onClick = onClose), contentAlignment = Alignment.Center) { LineIcon(Line.BACK, Look.ink, 22.dp) }
            Text("Arama ekranı", Modifier.padding(start = 14.dp), color = Look.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        // Önizleme
        Box(Modifier.padding(top = 16.dp).align(Alignment.CenterHorizontally).size(196.dp, 392.dp).clip(RoundedCornerShape(28.dp)).background(zemin.brush)) {
            resim?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(PERDE))
            }
            Column(Modifier.fillMaxWidth().padding(top = 36.dp, start = 10.dp, end = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Gelen arama", color = Color.White, fontSize = 12.sp)
                Text(ad, color = Color.White, fontSize = 23.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (kaydir) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 22.dp)) {
                Box(Modifier.fillMaxWidth().height(38.dp).clip(CircleShape).background(Color(0x44FFFFFF)), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.padding(start = 3.dp).size(32.dp).clip(CircleShape).background(Color(0xFF34C77B)))
                    Text("Cevaplamak için kaydır", Modifier.fillMaxWidth().padding(start = 36.dp), color = Color.White, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1)
                }
                Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(27.dp).clip(CircleShape).background(Color(0xFFD9363C)), contentAlignment = Alignment.Center) { Text("Reddet", color = Color.White, fontSize = 10.sp) }
            } else Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 26.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFFE0383E)))
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF1F9D57)))
            }
        }
        Baslik(if (herkes) "Herkes için" else "$ad için")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dugme(if (herkes) "Varsayılan" else "Herkesle aynı", secili == null, Modifier.weight(1f)) { sec(null) }
            Dugme("Fotoğraf seç", secili?.startsWith("f:") == true, Modifier.weight(1f)) {
                fotograf.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        if (!herkes && kisiFoto != null) Dugme("Rehberdeki fotoğrafı tam ekran yap", secili == AramaTemasi.REHBER, Modifier.padding(top = 10.dp).fillMaxWidth()) { sec(AramaTemasi.REHBER) }
        TEMALAR.withIndex().chunked(3).forEach { satir ->
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                satir.forEach { (i, t) ->
                    val on = secili == "t:$i"
                    Column(Modifier.weight(1f).clickable(onClickLabel = "Seç") { sec("t:$i") }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(18.dp)).background(t.brush)
                            .border(if (on) 3.dp else 0.dp, if (on) Color(0xFF0A84FF) else Color.Transparent, RoundedCornerShape(18.dp)))
                        Text(t.ad, Modifier.padding(top = 5.dp), color = Look.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
        }
        Baslik("Aramayı açma")
        if (!herkes) AramaTemasi.tema(secili)?.let { t ->
            Dugme(if (genel == secili) "${t.ad} herkeste kullanılıyor" else "Bu rengi herkeste kullan", genel == secili, Modifier.fillMaxWidth()) {
                genel = if (genel == secili) null else secili
                AramaTemasi.yaz(c, listOf(AramaTemasi.GENEL), genel)
            }
            Spacer(Modifier.height(10.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dugme("Düğmeyle aç", !kaydir, Modifier.weight(1f)) { kaydir = false; AramaTemasi.kaydirYaz(c, false) }
            Dugme("Kaydırarak aç", kaydir, Modifier.weight(1f)) { kaydir = true; AramaTemasi.kaydirYaz(c, true) }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** Kimin arama ekranının değişeceği: herkes ya da rehberden biri. */
@Composable
fun AramaEkraniListe(kisiler: List<Contact>, onClose: () -> Unit) {
    val c = LocalContext.current
    var ara by remember { mutableStateOf("") }
    var herkes by remember { mutableStateOf(false) }
    var kisi by remember { mutableStateOf<Contact?>(null) }
    if (herkes) { AramaEkraniSec("Arayan kişi", emptyList(), null, true) { herkes = false }; return }
    kisi?.let { k ->
        val veri by produceState<Pair<List<String>, Bitmap?>?>(null, k.id) {
            value = withContext(Dispatchers.IO) { (contactInfo(c, k.id).numbers.map { it.first } + k.number).distinct() to photoForId(c, k.id, true) }
        }
        val v = veri
        if (v == null) Box(Modifier.fillMaxSize().background(Look.bg)) else AramaEkraniSec(k.name, v.first, v.second) { kisi = null }
        return
    }
    BackHandler(onBack = onClose)
    val liste = remember(kisiler, ara) { kisiler.distinctBy { it.id }.filter { ara.isBlank() || it.name.contains(ara.trim(), true) } }
    Column(Modifier.fillMaxSize().background(Look.bg).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Look.field).clickable(onClickLabel = "Geri", onClick = onClose), contentAlignment = Alignment.Center) { LineIcon(Line.BACK, Look.ink, 22.dp) }
            Text("Arama ekranı", Modifier.padding(start = 14.dp), color = Look.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Dugme("Herkes için seç", true, Modifier.fillMaxWidth()) { herkes = true }
        Baslik("Kişiye özel fotoğraf ya da renk")
        androidx.compose.material3.OutlinedTextField(ara, { ara = it }, Modifier.fillMaxWidth(), placeholder = { Text("Kişi ara") }, singleLine = true, shape = RoundedCornerShape(16.dp))
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            items(liste.size, key = { liste[it].id }) { i ->
                val k = liste[i]
                Row(Modifier.fillMaxWidth().clickable { kisi = k }.padding(vertical = 13.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(avatarColor(k.name)), contentAlignment = Alignment.Center) { Text(initials(k.name), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                    Text(k.name, Modifier.weight(1f).padding(horizontal = 14.dp), color = Look.ink, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (AramaTemasi.oku(c, k.number) != null) Text("Seçili", Modifier.padding(end = 10.dp), color = Look.muted, fontSize = 14.sp)
                    LineIcon(Line.NEXT, Look.muted, 18.dp)
                }
            }
        }
        if (kisiler.isEmpty()) Text("Kişiler görünmüyorsa Telefon'a rehber izni ver.", Modifier.padding(bottom = 24.dp), color = Look.muted, fontSize = 15.sp)
    }
}

/** Yazılar okunsun diye fotoğrafın üstünü ve altını karartır. */
val PERDE = Brush.verticalGradient(0f to Color(0x80000000), 0.4f to Color.Transparent, 0.52f to Color.Transparent, 1f to Color(0xB8000000))

@Composable
private fun Baslik(t: String) = Text(t, Modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp), color = Look.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Dugme(t: String, on: Boolean, m: Modifier, onClick: () -> Unit) =
    Box(m.heightIn(min = 50.dp).clip(RoundedCornerShape(25.dp)).background(if (on) Color(0xFF0A6CE0) else Look.field).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(t, color = if (on) Color.White else Look.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
