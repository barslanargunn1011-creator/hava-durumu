package com.barslan.market

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

val VURGU = Color(0xFF0E8F74)
private val HAZIR = listOf("Bebek bezi", "Bebek maması", "Islak mendil", "Süt", "Yumurta", "Ayçiçek yağı", "Çay", "Pirinç", "Deterjan", "Tuvalet kağıdı", "Peynir", "Tavuk")
private fun renk(m: String) = Color(when (m) { "bim" -> 0xFFD8232A; "a101" -> 0xFF0099B8; "sok" -> 0xFFB98200; "migros" -> 0xFFE06F00; "carrefour" -> 0xFF1E5AA8; "tarim_kredi" -> 0xFF2E8B57; else -> 0xFF6B7280 })
private fun de(c: Context, t: String) = Toast.makeText(c, t, Toast.LENGTH_LONG).show()

/** Resimler de fiyat servisiyle aynı kimlikle istenir, telefonda saklanır. */
class Uygulama : android.app.Application(), coil.ImageLoaderFactory {
    override fun newImageLoader() = coil.ImageLoader.Builder(this).okHttpClient { okhttp3.OkHttpClient.Builder().addInterceptor { z -> z.proceed(z.request().newBuilder().header("User-Agent", TARAYICI).build()) }.build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("resim")).maxSizeBytes(60L shl 20).build() }.respectCacheHeaders(false).crossfade(true).build()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Depo.kur(this); Gunluk.kur(this); enableEdgeToEdge(); if (b == null) al(intent)
        setContent { AppTheme(VURGU) { Kok() } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); al(i) }
    private fun al(i: Intent?) { i?.getStringExtra("urun")?.let { id -> Depo.takipte(id)?.let { Ekran.ac(it.urun); Ekran.sekme = 1 } } }
}

/** Arama ve açık ürün; ekran dönse de durur. */
object Ekran {
    private val is_ = MainScope(); private var isi: Job? = null
    var sekme by mutableIntStateOf(0); var urun by mutableStateOf<Urun?>(null); private set
    var q by mutableStateOf(""); var sonuc by mutableStateOf<List<Urun>?>(null); private set
    var toplam by mutableIntStateOf(0); private set; var hata by mutableStateOf<String?>(null); private set; var yukleniyor by mutableStateOf(false); private set
    var tazeleniyor by mutableStateOf(false); private set
    private var sayfa = 0; private var aranan = ""; private var sonGelen = 0
    fun ac(u: Urun?) { urun = u }
    fun ara(t: String) { val s = t.trim(); if (s.length < 2) return; q = s; aranan = s; sayfa = 0; sonuc = null; Depo.arandi(s); getir() }
    fun dahasi() { if (!yukleniyor && hata == null && sonGelen > 0 && (sonuc?.size ?: 0) < toplam) { sayfa++; getir() } }
    fun tekrar() { if (aranan.isNotEmpty()) getir() }
    fun temizle() { isi?.cancel(); q = ""; aranan = ""; sonuc = null; hata = null; yukleniyor = false }
    private fun getir() { isi?.cancel(); hata = null; yukleniyor = true; val s = aranan; val n = sayfa
        isi = is_.launch { val r = withContext(Dispatchers.IO) { runCatching { Depo.ara(s, n) } }; if (s != aranan) return@launch
            r.onSuccess { (l, t) -> sonGelen = l.size; toplam = t; sonuc = ((if (n == 0) emptyList() else sonuc.orEmpty()) + l.filter { it.enUcuz != null }).distinctBy { it.id } }.onFailure { hata = it.message; if (n > 0) sayfa-- }
            yukleniyor = false } }
    /** Takip ve sepet fiyatları yarım günden eskiyse tazelenir. */
    fun tazele(c: Context, zorla: Boolean = false) { if (tazeleniyor || Depo.takip.isEmpty() && Depo.sepet.isEmpty() || !zorla && System.currentTimeMillis() - Depo.yenilendi < 8 * 3_600_000L) return; tazeleniyor = true
        is_.launch { val r = withContext(Dispatchers.IO) { runCatching { Depo.yenile() } }; tazeleniyor = false; if (zorla) de(c, r.exceptionOrNull()?.message ?: "Fiyatlar güncel") } }
    fun konumDegisti(c: Context) { if (aranan.isNotEmpty()) { sayfa = 0; sonuc = null; getir() }; tazele(c) }
}

@Composable
private fun Kok() {
    val c = LocalContext.current; val u = Ekran.urun
    LaunchedEffect(Unit) { Ekran.tazele(c) }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        if (u != null) { BackHandler { Ekran.ac(null) }; UrunEkrani(u); return@Box }
        when (Ekran.sekme) { 0 -> Ara(); 1 -> TakipEkrani(); 2 -> SepetEkrani(); else -> Ayarlar() }
        PillNav(listOf(Line.SEARCH to "Ara", Line.CHART to "Takip", Line.LIST_CHECK to "Sepet", Line.GEAR to "Ayarlar"), Ekran.sekme, Modifier.align(Alignment.BottomCenter)) { Ekran.sekme = it }
    }
}

@Composable
private fun Cip(t: String, on: Boolean = false, m: Modifier = Modifier, tik: () -> Unit) { val p = LocalPal.current
    Text(t, m.clip(RoundedCornerShape(18.dp)).background(if (on) p.accent else p.glass).clickable(onClick = tik).padding(horizontal = 14.dp, vertical = 9.dp), color = if (on) Color.White else p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
@Composable
private fun Market(m: String, buyuk: Boolean = false) = Text(marketAdi(m), Modifier.clip(RoundedCornerShape(8.dp)).background(renk(m)).padding(horizontal = if (buyuk) 10.dp else 7.dp, vertical = if (buyuk) 5.dp else 2.dp), color = Color.White, fontSize = if (buyuk) 14.sp else 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
@Composable
private fun Resim(u: Urun, boy: Int) = Box(Modifier.size(boy.dp).clip(RoundedCornerShape((boy / 5).dp)).background(Color.White), contentAlignment = Alignment.Center) { var geldi by remember(u.resim) { mutableStateOf(false) }
    if (!geldi) LineIcon(Line.PHOTO, Color(0xFFB6BCC8), (boy / 3).dp)
    if (u.resim.startsWith("https://")) AsyncImage(u.resim, null, Modifier.fillMaxSize().padding((boy / 16).dp), contentScale = ContentScale.Fit, onSuccess = { geldi = true }) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ara() {
    val p = LocalPal.current; val odak = LocalFocusManager.current; var sira by remember { mutableIntStateOf(0) }; var indirimli by remember { mutableStateOf(false) }; var coklu by remember { mutableStateOf(false) }; val liste = rememberLazyListState(); var yer by remember { mutableStateOf(false) }
    val s = Ekran.sonuc; if (s != null || Ekran.yukleniyor || Ekran.hata != null) BackHandler { Ekran.temizle() }
    val gor = remember(s, sira, indirimli, coklu) { s?.filter { (!indirimli || it.marketler.any { f -> f.eski > 0 }) && (!coklu || it.marketler.size > 1) }?.let { l -> when (sira) { 1 -> l.sortedBy { it.enUcuz!!.fiyat }; 2 -> l.sortedBy { it.marketler.minOf { f -> if (f.birimDeger > 0) f.birimDeger else Double.MAX_VALUE } }; else -> l } } }
    LaunchedEffect(liste, gor?.size) { snapshotFlow { liste.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { if (gor != null && it >= gor.size - 4) Ekran.dahasi() } }
    if (yer) YerSec { yer = false }
    LazyColumn(Modifier.fillMaxSize().imePadding(), liste, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.padding(top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Title("Market Fiyatları", Modifier.weight(1f))
                Row(Modifier.glass(p, RoundedCornerShape(18.dp)).clickable { yer = true }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.LOCATION, p.accent, 16.dp); Text(Depo.konum?.ad ?: "Konum", Modifier.padding(start = 6.dp).widthIn(max = 110.dp), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            OutlinedTextField(Ekran.q, { Ekran.q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Ürün ara: bez, süt, çay") }, singleLine = true, shape = RoundedCornerShape(24.dp), leadingIcon = { LineIcon(Line.SEARCH, p.muted, 20.dp) },
                trailingIcon = if (Ekran.q.isNotEmpty()) ({ Box(Modifier.size(44.dp).clip(CircleShape).clickable { Ekran.temizle() }, contentAlignment = Alignment.Center) { LineIcon(Line.CLOSE, p.muted, 18.dp) } }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { odak.clearFocus(); Ekran.ara(Ekran.q) }))
        }
        if (gor == null && !Ekran.yukleniyor && Ekran.hata == null) {
            if (Depo.aranan.isNotEmpty()) item { Row(verticalAlignment = Alignment.CenterVertically) { Label("Son aramalar", Modifier.weight(1f)); TextButton({ Depo.arananSil() }) { Text("Temizle") } }; FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Depo.aranan.forEach { x -> Cip(x) { Ekran.ara(x) } } } }
            item { Label("Sık bakılanlar"); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { HAZIR.forEach { x -> Cip(x) { Ekran.ara(x) } } } }
            item { Hint("A101, BİM, ŞOK, Migros, CarrefourSA ve Tarım Kredi'nin sana yakın şubelerindeki fiyatlar. Her gün yenilenir.", Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) }
        }
        if (gor != null) {
            item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Önerilen", "En ucuz", "Kilo/adet fiyatı").forEachIndexed { i, x -> Cip(x, sira == i) { sira = i } }; Cip("İndirimli", indirimli) { indirimli = !indirimli }; Cip("Birden çok markette", coklu) { coklu = !coklu } } }
            if (gor.isEmpty() && !Ekran.yukleniyor) item { Text(if (indirimli || coklu) "Gelen sonuçlarda bu süzgece uyan ürün yok." else "\"${Ekran.q}\" yakınındaki marketlerde bulunamadı. Daha kısa yaz ya da Ayarlar'dan mesafeyi artır.", Modifier.padding(12.dp), color = p.ink) }
            items(gor, key = { it.id }) { UrunSatiri(it) }
        }
        Ekran.hata?.let { h -> item { Column(Modifier.fillMaxWidth().glass(p).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(h, color = p.ink); Btn("Yeniden dene", icon = Line.REFRESH) { Ekran.tekrar() } } } }
        if (Ekran.yukleniyor) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
    }
}

@Composable
private fun UrunSatiri(u: Urun, alt: @Composable () -> Unit = {}) {
    val p = LocalPal.current; val l = u.marketler; val e = l.firstOrNull()
    Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(22.dp)).clickable { Ekran.ac(u) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Resim(u, 74)
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(u.ad, color = p.ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (e != null) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(lira(e.fiyat), color = p.accent, fontSize = 19.sp, fontWeight = FontWeight.Bold); Market(e.market); if (e.eski > 0) Text(lira(e.eski), color = p.muted, fontSize = 13.sp, textDecoration = TextDecoration.LineThrough, maxLines = 1) }
                Text(listOfNotNull(e.birim.ifEmpty { null }, if (l.size > 1) "${l.size} markette, en pahalı ${lira(l.last().fiyat)}" else null).joinToString(" · "), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            else Text("Yakında satan market yok", color = p.muted, fontSize = 13.sp)
            alt()
        }
    }
}

@Composable
private fun UrunEkrani(u0: Urun) {
    val c = LocalContext.current; val p = LocalPal.current; val t = Depo.takipte(u0.id); val u = t?.urun ?: u0; val l = u.marketler; val adet = Depo.sepet.firstOrNull { it.urun.id == u.id }?.adet ?: 0
    var benzer by remember(u0.id) { mutableStateOf<List<Urun>>(emptyList()) }; LaunchedEffect(u0.id) { benzer = withContext(Dispatchers.IO) { runCatching { Depo.benzer(u0) }.getOrDefault(emptyList()) } }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (!it) de(c, "Bildirim kapalı. Fiyat düşünce yalnızca uygulamada görürsün.") }
    var hedefSor by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK) { Ekran.ac(null) }; Spacer(Modifier.weight(1f)); RoundIcon(Line.SHARE) { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, u.ad + "\n" + l.joinToString("\n") { "${marketAdi(it.market)}: ${lira(it.fiyat)}" }), null)) } }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { Resim(u, 190); Text(u.ad, color = p.ink, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn(if (t == null) "Takip et" else "Takipte", Modifier.weight(1f), if (t == null) Line.CHART else Line.CHECK, filled = t == null) { if (t == null) { Depo.takipEt(u); if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) izin.launch(Manifest.permission.POST_NOTIFICATIONS) else de(c, "Fiyat düşünce haber veririm") } else Depo.takipBirak(u.id) }
            if (adet == 0) Btn("Sepete ekle", Modifier.weight(1f), Line.PLUS, filled = false) { Depo.adet(u, 1) } else Adet(adet, Modifier.weight(1f)) { Depo.adet(u, it) }
        }
        Column(Modifier.fillMaxWidth().glass(p).padding(vertical = 6.dp)) {
            if (l.isEmpty()) Text("Yakınında satan market bulunamadı.", Modifier.padding(16.dp), color = p.ink)
            l.forEachIndexed { i, f -> val m = Depo.mesafe(f.subeId)
                Row(Modifier.fillMaxWidth().clickable { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${f.lat},${f.lon}?q=${f.lat},${f.lon}(${Uri.encode(marketAdi(f.market) + " " + f.sube)})"))) }.onFailure { de(c, "Harita uygulaması bulunamadı") } }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Market(f.market, true); Text(listOfNotNull(f.sube.ifEmpty { null }, m?.let { if (it < 1000) "${(it / 10).toInt() * 10} m" else String.format(Locale("tr"), "%.1f km", it / 1000) }).joinToString(" · "), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Column(horizontalAlignment = Alignment.End) { Text(lira(f.fiyat), color = if (i == 0) p.accent else p.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold); Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { if (f.eski > 0) Text(lira(f.eski), color = p.muted, fontSize = 12.sp, textDecoration = TextDecoration.LineThrough); Text(if (i == 0) f.birim else "+" + lira(f.fiyat - l[0].fiyat), color = p.muted, fontSize = 12.sp) } }
                }
            }
        }
        l.firstOrNull()?.zaman?.takeIf { it.isNotEmpty() }?.let { Hint("Fiyat zamanı: $it. Kasadaki fiyat farklı olabilir. Markete dokununca haritada açılır.", Modifier.padding(horizontal = 6.dp)) }
        if (t != null) {
            Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { hedefSor = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Haber ver", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text(if (t.hedef > 0) "${lira(t.hedef)} ya da altına inince" else "Fiyat düşünce", color = p.muted, fontSize = 13.sp) }; LineIcon(Line.NEXT, p.muted, 16.dp) }
            Gecmis(t)
        }
        if (benzer.isNotEmpty()) { Label("Benzerleri"); LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(benzer, key = { it.id }) { b -> Column(Modifier.width(140.dp).glass(p, RoundedCornerShape(20.dp)).clickable { Ekran.ac(b) }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Resim(b, 90) }; Text(b.ad, color = p.ink, fontSize = 13.sp, lineHeight = 17.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(lira(b.enUcuz!!.fiyat), color = p.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold); Market(b.enUcuz!!.market) } } } }
        Spacer(Modifier.height(20.dp))
    }
    if (hedefSor && t != null) { var x by remember { mutableStateOf(if (t.hedef > 0) lira(t.hedef).removeSuffix(" ₺") else "") }; val n = x.replace(".", "").replace(',', '.').toDoubleOrNull()
        AlertDialog({ hedefSor = false }, title = { Text("Hangi fiyata inince haber vereyim?") }, text = { OutlinedTextField(x, { x = it }, singleLine = true, suffix = { Text("₺") }, placeholder = { Text("Şimdi ${lira(t.son)}") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) },
            confirmButton = { TextButton({ Depo.hedef(u.id, n!!); hedefSor = false }, enabled = n != null && n > 0) { Text("Kaydet") } }, dismissButton = { TextButton({ Depo.hedef(u.id, 0.0); hedefSor = false }) { Text("Her düşüşte") } }) }
}

@Composable
private fun Adet(n: Int, m: Modifier = Modifier, f: (Int) -> Unit) { val p = LocalPal.current
    Row(m.glass(p, RoundedCornerShape(24.dp)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.size(48.dp).clickable { f(n - 1) }, contentAlignment = Alignment.Center) { if (n == 1) LineIcon(Line.TRASH, p.red, 19.dp) else Text("−", color = p.ink, fontSize = 24.sp) }
        Text("$n", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold); Box(Modifier.size(48.dp).clickable { f(n + 1) }, contentAlignment = Alignment.Center) { LineIcon(Line.PLUS, p.ink, 18.dp) } } }

/** En ucuz fiyatın günlere göre çizgisi. */
@Composable
private fun Gecmis(t: Takip) { val p = LocalPal.current; val g = t.gecmis
    Column(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Fiyat geçmişi", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (g.size < 2) { Hint("Bugün başladı. Yarından itibaren çizgi burada oluşur."); return@Column }
        val az = g.minOf { it.second }; val cok = g.maxOf { it.second }
        Canvas(Modifier.fillMaxWidth().height(110.dp)) { val a = g.first().first; val s = (g.last().first - a).coerceAtLeast(1).toFloat(); val r = (cok - az).coerceAtLeast(cok * .02).toFloat(); val yol = Path()
            g.forEachIndexed { i, (d, f) -> val x = (d - a) / s * size.width; val y = size.height - 8.dp.toPx() - ((f - az).toFloat() / r) * (size.height - 16.dp.toPx()); if (i == 0) yol.moveTo(x, y) else yol.lineTo(x, y); if (i == g.size - 1) drawCircle(p.accent, 5.dp.toPx(), Offset(x.coerceAtMost(size.width - 5.dp.toPx()), y)) }
            drawPath(yol, p.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        Row { Text("En düşük ${lira(az)}", Modifier.weight(1f), color = p.muted, fontSize = 13.sp); Text("En yüksek ${lira(cok)}", color = p.muted, fontSize = 13.sp) }
    } }

private fun once(ms: Long): String { if (ms == 0L) return ""; val d = (System.currentTimeMillis() - ms) / 60_000; return when { d < 2 -> "Az önce yenilendi"; d < 60 -> "$d dakika önce yenilendi"; d < 1440 -> "${d / 60} saat önce yenilendi"; else -> "${d / 1440} gün önce yenilendi" } }
@Composable
private fun Ust(t: String, dolu: Boolean) { val c = LocalContext.current; Row(Modifier.padding(top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Title(t); if (dolu) Hint(if (Ekran.tazeleniyor) "Fiyatlar yenileniyor…" else once(Depo.yenilendi)) }; if (dolu) { if (Ekran.tazeleniyor) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) else RoundIcon(Line.REFRESH) { Ekran.tazele(c, true) } } } }
@Composable
private fun Bos(b: String, t: String) { val p = LocalPal.current; Column(Modifier.fillMaxWidth().glass(p).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(b, color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold); Hint(t); Btn("Ürün ara", Modifier.fillMaxWidth(), Line.SEARCH) { Ekran.sekme = 0 } } }

@Composable
private fun TakipEkrani() { val p = LocalPal.current; val l = Depo.takip
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Ust("Takip", l.isNotEmpty()) }
        if (l.isEmpty()) item { Bos("Takip ettiğin ürün yok", "Bir ürünü açıp \"Takip et\"e dokun. Fiyatı düşünce bildirim gelir, geçmişi de çizgi olarak birikir.") }
        items(l, key = { it.urun.id }) { t -> UrunSatiri(t.urun) { val f = t.son - t.ilk; Text(if (Math.abs(f) < .01) "Eklediğinden beri aynı" else "Eklediğinden beri ${lira(Math.abs(f))} ${if (f < 0) "ucuzladı" else "pahalandı"}", color = if (f < -.01) p.accent else if (f > .01) p.red else p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) } }
    } }

@Composable
private fun SepetEkrani() { val p = LocalPal.current; val c = LocalContext.current; val l = Depo.sepet; val m = remember(l) { Sepet.marketler(l) }; val (en, yer) = remember(l) { Sepet.karma(l) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Ust("Sepet", l.isNotEmpty()) }
        if (l.isEmpty()) { item { Bos("Sepetin boş", "Alacaklarını ekle, hepsi hangi markette daha ucuza geliyor gör.") }; return@LazyColumn }
        item { Column(Modifier.fillMaxWidth().glass(p).padding(vertical = 8.dp)) {
            m.take(6).forEachIndexed { i, t -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Market(t.market, true); Text(if (t.eksik.isEmpty()) "Hepsi var" else "${t.eksik.size} ürün yok: ${t.eksik.joinToString(", ")}", color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Text(lira(t.tutar), Modifier.padding(start = 10.dp), color = if (i == 0) p.accent else p.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold) } }
            if (yer.size > 1) Text("Her birini en ucuz yerinden alırsan ${lira(en)} (${yer.joinToString(", ") { marketAdi(it) }})", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = p.ink, fontSize = 14.sp, lineHeight = 20.sp)
        } }
        items(l, key = { it.urun.id }) { k -> UrunSatiri(k.urun) { Adet(k.adet, Modifier.width(150.dp)) { Depo.adet(k.urun, it) } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Paylaş", Modifier.weight(1f), Line.SHARE, filled = false) { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, l.joinToString("\n") { k -> "${k.adet} × ${k.urun.ad}" + (k.urun.enUcuz?.let { " (${marketAdi(it.market)} ${lira(it.fiyat)})" } ?: "") }), null)) }; Btn("Boşalt", Modifier.weight(1f), Line.TRASH, filled = false) { Depo.sepetBosalt() } } }
    } }

@Composable
private fun Ayarlar() { val p = LocalPal.current; val c = LocalContext.current; var yer by remember { mutableStateOf(false) }; if (yer) YerSec { yer = false }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Title("Ayarlar", Modifier.padding(top = 14.dp)); Label("Konum")
        Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { yer = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.LOCATION, p.accent, 24.dp); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(Depo.konum?.ad ?: "Seçilmedi", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text("Fiyatlar bu yerin yakınındaki şubelerden gelir", color = p.muted, fontSize = 13.sp) }; LineIcon(Line.NEXT, p.muted, 16.dp) }
        Label("Ne kadar uzaktaki marketler?"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 3, 5, 10).forEach { n -> Cip("$n km", Depo.km == n) { Depo.kmYaz(n); Ekran.konumDegisti(c) } } }
        Label("Hakkında"); Hint("Veri: marketfiyati.org.tr (Sanayi ve Teknoloji Bakanlığı, TÜBİTAK BİLGEM). Bu uygulama onların resmî uygulaması değildir. Marketler fiyatlarını günde bir gönderir; şubeye ve kampanyaya göre kasada farklı olabilir.\n\nTakip ettiklerin günde iki kez denetlenir. Listen ve konumun telefonda durur; fiyat sorulurken yalnızca konum ve aranan ürün o servise gider.", Modifier.padding(horizontal = 6.dp))
    } }

/** Semt seçme: hazır liste, telefonun konumu ya da yazarak. */
@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("MissingPermission")
@Composable
private fun YerSec(kapat: () -> Unit) { val c = LocalContext.current; val p = LocalPal.current; var t by remember { mutableStateOf("") }; var h by remember { mutableStateOf<String?>(null) }; var bekle by remember { mutableStateOf(false) }; val is_ = rememberCoroutineScope()
    fun sec(k: Konum) { Depo.konumYaz(k); Ekran.konumDegisti(c); kapat() }
    @Suppress("DEPRECATION") fun geo(f: (Geocoder) -> List<android.location.Address>?) = runCatching { f(Geocoder(c, Locale("tr"))) }.getOrNull()?.firstOrNull()
    fun konumdan() { val lm = c.getSystemService(LocationManager::class.java); val son = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        fun al(x: android.location.Location?) { if (x == null) { bekle = false; h = "Konum alınamadı. Telefonun konumunu aç ya da semtini seç."; return }
            is_.launch { @Suppress("DEPRECATION") val a = withContext(Dispatchers.IO) { geo { it.getFromLocation(x.latitude, x.longitude, 1) } }; sec(Konum(a?.subLocality ?: a?.subAdminArea ?: "Bulunduğum yer", x.latitude, x.longitude)) } }
        bekle = true
        if (son != null && System.currentTimeMillis() - son.time < 30 * 60_000) al(son)
        else if (Build.VERSION.SDK_INT >= 30) runCatching { lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, c.mainExecutor) { al(it ?: son) } }.onFailure { al(son) } else al(son) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) konumdan() else h = "Konum izni verilmedi. Semtini listeden seçebilirsin." }
    fun yaz() { if (t.isBlank()) return; bekle = true; h = null; is_.launch { @Suppress("DEPRECATION") val a = withContext(Dispatchers.IO) { geo { it.getFromLocationName(if ("ankara" in t.lowercase(Locale("tr"))) t else "$t, Türkiye", 1) } }; bekle = false; if (a == null) h = "Bu yer bulunamadı. İlçeyi de ekleyip dene." else sec(Konum(t.trim(), a.latitude, a.longitude)) } }
    AlertDialog(kapat, title = { Text("Nerenin fiyatları?") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { SEMTLER.forEach { k -> Cip(k.ad, Depo.konum?.ad == k.ad) { sec(k) } } }
        Btn(if (bekle) "Aranıyor…" else "Bulunduğum yeri kullan", Modifier.fillMaxWidth(), Line.LOCATION, filled = false, enabled = !bekle) { h = null; if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) konumdan() else izin.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
        OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), label = { Text("Ya da mahalle yaz") }, singleLine = true, shape = RoundedCornerShape(18.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { yaz() }))
        h?.let { Text(it, color = p.red, fontSize = 14.sp) }
    } }, confirmButton = { TextButton({ if (t.isNotBlank()) yaz() else kapat() }) { Text(if (t.isNotBlank()) "Bul" else "Kapat") } }) }
