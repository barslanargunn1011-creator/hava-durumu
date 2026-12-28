package com.barslan.duvar

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private val gelen = mutableStateOf<Kagit?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) al(intent) else savedInstanceState.getString("acik")?.let { gelen.value = Kagit.of(org.json.JSONObject(it)) }
        setContent { AppTheme(Color(0xFF7C5CFF)) { App(gelen) } }
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); gelen.value?.let { o.putString("acik", it.json().toString()) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); al(i) }
    private fun al(i: Intent) {
        @Suppress("DEPRECATION")
        val u = if (i.action == Intent.ACTION_SEND) i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) else if (i.action == Intent.ACTION_ATTACH_DATA) i.data else null
        if (u != null) gelen.value = Kagit(uri = u.toString())
    }
}

@Composable
private fun App(gelen: MutableState<Kagit?>) {
    // Duvar kâğıdı değişince Android renkleri yenilemek için ekranı baştan kurar; yer kaybolmasın
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var acik by gelen
    val c = LocalContext.current
    var fav by remember { mutableStateOf(Depo.favoriler(c)) }
    val cizimler = Cizilen
    val cizGrid = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            when (tab) {
                0 -> Cizimler(cizimler, cizGrid) { acik = it }
                1 -> Fotograflar { acik = it }
                2 -> Favoriler(fav) { acik = it }
                else -> Otomatik()
            }
        }
        PillNav(listOf(Line.SPARKLE to "Çizim", Line.PHOTO to "Fotoğraf", Line.HEART to "Favoriler", Line.REFRESH to "Otomatik"), tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
        acik?.let { k ->
            Onizleme(k, fav.any { it.id == k.id }, onFav = { fav = if (fav.any { it.id == k.id }) fav.filter { it.id != k.id } else listOf(k) + fav; Depo.favYaz(c, fav) }) { acik = null }
        }
    }
}

private val Cizilen by lazy { mutableStateListOf<Kagit>().apply { addAll(yeniCizimler(24)) } }

private fun yeniCizimler(n: Int) = List(n) { Kagit(it % Cizim.TURLER.size, Random.nextInt(1, 1_000_000)) }

@Composable
private fun Kart(k: Kagit, onClick: () -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current
    val b by produceState<Bitmap?>(null, k.id) { value = withContext(Dispatchers.IO) { Depo.kucuk(c, k) } }
    Box(Modifier.aspectRatio(0.52f).glass(p, RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

private val pad = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp)

@Composable
private fun Izgara(l: List<Kagit>, state: LazyGridState = rememberLazyGridState(), son: (() -> Unit)? = null, alt: @Composable () -> Unit = {}, onClick: (Kagit) -> Unit) {
    LazyVerticalGrid(GridCells.Fixed(3), state = state, contentPadding = pad, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        items(l, key = { it.id }) { Kart(it) { onClick(it) } }
        item(span = { GridItemSpan(maxLineSpan) }) { if (son != null) LaunchedEffect(l.size) { son() }; alt() }
    }
}

@Composable
private fun Cizimler(l: MutableList<Kagit>, state: LazyGridState, onClick: (Kagit) -> Unit) {
    val scope = rememberCoroutineScope()
    IsimSeridi("Duvar Kâğıdı", "Çizimler", 0xFF5B5FE0, 0xFFA98BFF, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) { SeritDugme({ l.clear(); l.addAll(yeniCizimler(24)); scope.launch { state.scrollToItem(0) } }) { LineIcon(Line.REFRESH, Color.White, 21.dp) } }
    Izgara(l, state, son = { if (l.size < 600) l.addAll(yeniCizimler(12).filter { y -> l.none { it.id == y.id } }) }, onClick = onClick)
}

@Composable
private fun Fotograflar(onClick: (Kagit) -> Unit) {
    val c = LocalContext.current; val scope = rememberCoroutineScope(); val state = rememberLazyGridState()
    var konu by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Depo.KONULAR[0]) }
    val l by produceState(emptyList<Kagit>(), konu) { value = withContext(Dispatchers.IO) { Depo.fotolar(c, konu) } }
    IsimSeridi("Fotoğraf", konu, 0xFF5B5FE0, 0xFFA98BFF, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Depo.KONULAR.forEach { k -> Secim(k, k == konu) { konu = k; scope.launch { state.scrollToItem(0) } } }
    }
    Izgara(l, state, alt = { Hint("Fotoğraflar Wikimedia Commons'tan, internet gerekir.", Modifier.padding(12.dp)) }, onClick = onClick)
}

@Composable
private fun Secim(t: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Text(t, Modifier.glass(p, RoundedCornerShape(20.dp)).background(if (on) p.accent else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        color = if (on) Color.White else p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Favoriler(fav: List<Kagit>, onClick: (Kagit) -> Unit) {
    val c = LocalContext.current
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) { runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; onClick(Kagit(uri = u.toString())) }
    }
    IsimSeridi("Favoriler", "${fav.size} duvar kâğıdı", 0xFF5B5FE0, 0xFFA98BFF, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) { SeritDugme({ sec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { LineIcon(Line.PLUS, Color.White, 21.dp) } }
    Izgara(fav, alt = { if (fav.isEmpty()) Hint("Beğendiğin duvar kâğıdını açıp kalbe dokun, burada birikir. Kendi fotoğrafını da yukarıdan seçebilirsin.", Modifier.padding(12.dp)) }, onClick = onClick)
}

@Composable
private fun Onizleme(k: Kagit, fav: Boolean, onFav: () -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    var b by remember(k.id) { mutableStateOf<Bitmap?>(null) }
    var hata by remember(k.id) { mutableStateOf(false) }
    var deneme by remember(k.id) { mutableIntStateOf(0) }
    var x by remember(k.id) { mutableFloatStateOf(0.5f) }
    var is_ by remember { mutableStateOf(false) }
    val on by produceState<Bitmap?>(null, k.id) { value = withContext(Dispatchers.IO) { Depo.kucuk(c, k) } }
    LaunchedEffect(k.id, deneme) { hata = false; b = withContext(Dispatchers.IO) { runCatching { Depo.buyuk(c, k) }.onFailure { android.util.Log.w("Duvar", "buyuk ${k.id}", it) }.getOrNull() }; hata = b == null }
    fun koy(yer: Int) {
        val bmp = b ?: return
        is_ = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Depo.uygula(c, k, yer, x, bmp) } }
            is_ = false
            Toast.makeText(c, r.fold({ "Duvar kâğıdı değişti" }, { it.message ?: "Ayarlanamadı" }), Toast.LENGTH_SHORT).show()
        }
    }
    fun ata(gece: Boolean) {
        val bmp = b ?: return
        is_ = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { GunGece.ata(c, gece, bmp, x) } }
            is_ = false
            Toast.makeText(c, if (r.isFailure) "Kaydedilemedi" else (if (gece) "Gece" else "Gündüz") + " için ayarlandı" + if (GunGece.acik(c)) "" else ". Otomatik sekmesinden aç", Toast.LENGTH_LONG).show()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(k.id) { detectHorizontalDragGestures { ch, dx -> ch.consume(); x = (x - dx / size.width * 0.8f).coerceIn(0f, 1f) } }) {
        (b ?: on)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), alignment = BiasAlignment(x * 2 - 1, 0f), contentScale = ContentScale.Crop) }
        Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0x80000000), Color.Transparent))).statusBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Line.BACK, onClick = onBack); Spacer(Modifier.weight(1f)); RoundIcon(if (fav) Line.HEART_ON else Line.HEART, tint = if (fav) p.red else p.ink, onClick = onFav)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))).navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (k.foto) Text(listOf(k.yapan, k.lisans, "Wikimedia Commons").filter { it.isNotEmpty() }.joinToString(" · "), color = Color(0xE6FFFFFF), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (hata) Btn("Yüklenemedi, yeniden dene", filled = false) { deneme++ }
            else if (b == null || is_) CircularProgressIndicator(Modifier.size(30.dp), color = Color.White, strokeWidth = 2.dp)
            else {
                if (b!!.width.toFloat() / b!!.height > 0.6f) Text("Konumu ayarlamak için kaydır", color = Color(0xE6FFFFFF), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Gündüze ata", Modifier.weight(1f), filled = false) { ata(false) }; Btn("Geceye ata", Modifier.weight(1f), filled = false) { ata(true) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Ana ekran", Modifier.weight(1f), filled = false) { koy(1) }; Btn("Kilit", Modifier.weight(0.75f), filled = false) { koy(2) }; Btn("İkisi", Modifier.weight(0.75f)) { koy(3) }
                }
            }
        }
    }
}

@Composable
private fun Otomatik() {
    val c = LocalContext.current; val p = LocalPal.current; val scope = rememberCoroutineScope()
    val pr = remember { Depo.prefs(c) }
    var saat by remember { mutableIntStateOf(pr.getInt("saat", 0)) }
    var kaynak by remember { mutableStateOf(pr.getString("kaynak", "ciz")!!) }
    var yer by remember { mutableIntStateOf(pr.getInt("yer", 3)) }
    var wifi by remember { mutableStateOf(pr.getBoolean("wifi", true)) }
    var is_ by remember { mutableStateOf(false) }
    var gg by remember { mutableStateOf(GunGece.acik(c)) }
    var son by remember { mutableLongStateOf(pr.getLong("sonZaman", 0)) }
    fun kaydet() { pr.edit().putInt("saat", saat).putString("kaynak", kaynak).putInt("yer", yer).putBoolean("wifi", wifi).apply(); Depo.planla(c) }
    @OptIn(ExperimentalLayoutApi::class)
    @Composable fun <T> Grup(baslik: String, l: List<Pair<T, String>>, sec: T, on: (T) -> Unit) {
        Label(baslik)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { (v, t) -> Secim(t, v == sec) { on(v); kaydet() } } }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp)) {
        IsimSeridi("Otomatik", "Kendiliğinden değişir", 0xFF5B5FE0, 0xFFA98BFF, Modifier.padding(bottom = 10.dp))
        Hint("Duvar kâğıdı sen uğraşmadan kendiliğinden değişir.", Modifier.padding(start = 4.dp))
        Label("Gündüz ve gece")
        GunGeceKart(gg) { gg = it; if (it) saat = 0 }
        Grup("Ne sıklıkla", listOf(0 to "Kapalı", 6 to "6 saatte bir", 12 to "12 saatte bir", 24 to "Her gün"), saat) { saat = it; if (it > 0 && gg) { gg = false; GunGece.ayarla(c, false) } }
        Grup("Kaynak", listOf("ciz" to "Çizim", "fav" to "Favoriler") + Depo.KONULAR.map { it to it }, kaynak) { kaynak = it }
        Grup("Nereye", listOf(1 to "Ana ekran", 2 to "Kilit ekranı", 3 to "İkisi"), yer) { yer = it }
        if (kaynak in Depo.KONULAR) Row(Modifier.padding(top = 14.dp).fillMaxWidth().glass(p).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Yalnızca Wi-Fi'da indir", Modifier.weight(1f), color = p.ink, fontSize = 15.sp); Switch(wifi, { wifi = it; kaydet() })
        }
        Spacer(Modifier.height(20.dp))
        Btn(if (is_) "Değişiyor…" else "Şimdi değiştir", Modifier.fillMaxWidth(), Line.REFRESH, enabled = !is_) {
            is_ = true
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Depo.degistir(c) } }
                is_ = false; son = pr.getLong("sonZaman", 0)
                if (r.isFailure) Toast.makeText(c, "Değiştirilemedi: ${r.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
            }
        }
        if (son > 0) Hint("Son değişim: " + SimpleDateFormat("d MMMM HH:mm", Locale("tr")).format(Date(son)), Modifier.padding(start = 6.dp, top = 10.dp))
    }
}

@Composable
private fun GunGeceKart(acik: Boolean, onAc: (Boolean) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val scope = rememberCoroutineScope(); var t by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("İki ayrı duvar kâğıdı", Modifier.weight(1f), color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Switch(acik, { on ->
                if (on && !GunGece.hazir(c)) Toast.makeText(c, "Önce bir duvar kâğıdı açıp \"Gündüze ata\", bir başkasında \"Geceye ata\" de", Toast.LENGTH_LONG).show()
                else { GunGece.ayarla(c, on); onAc(on); if (on) scope.launch { withContext(Dispatchers.IO) { runCatching { GunGece.uygula(c) } } } }
            })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(false, true).forEach { g ->
                val f = GunGece.dosya(c, g); val m = remember(t) { GunGece.saat(c, g) }
                val b by produceState<Bitmap?>(null, f.lastModified()) { value = withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }) } }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(96.dp).aspectRatio(0.5f).clip(RoundedCornerShape(16.dp)).background(p.press), contentAlignment = Alignment.Center) {
                        val r = b; if (r != null) Image(r.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Text("Seçilmedi", color = p.muted, fontSize = 12.sp)
                    }
                    Text(if (g) "Gece" else "Gündüz", Modifier.padding(top = 8.dp), color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("%02d:%02d".format(m / 60, m % 60), Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                        android.app.TimePickerDialog(c, { _, h, d -> GunGece.saatAyarla(c, g, h * 60 + d); t++; scope.launch { withContext(Dispatchers.IO) { runCatching { GunGece.uygula(c) } } } }, m / 60, m % 60, true).show()
                    }.padding(horizontal = 12.dp, vertical = 6.dp), color = p.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
