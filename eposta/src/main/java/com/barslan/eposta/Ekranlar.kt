@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.barslan.eposta

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch

private val KIRMIZI = Color(0xFFE5484D)
private val RENKLER = listOf(0xFFD93A54, 0xFF2F7BF6, 0xFF0B8A7B, 0xFF8E5CF6, 0xFFE07A1F, 0xFF3B82C4, 0xFF4C9A3F).map { Color(it) }
private fun renk(s: String) = RENKLER[Math.floorMod(s.lowercase().hashCode(), RENKLER.size)]
private fun ac(c: Context, u: Uri) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, u)) } }

@Composable
fun Uygulama() {
    if (UygKilit.kilitli) { KilitEkrani(); return }
    when {
        M.taslak != null -> Yaz()
        M.acik != null -> Oku()
        M.sayfa == Sayfa.HESAP_EKLE -> HesapEkle()
        M.sayfa == Sayfa.AYAR -> Ayarlar()
        M.sayfa == Sayfa.TEMIZLIK -> Temizlik()
        else -> Liste()
    }
}

@Composable
private fun KilitEkrani() {
    val c = LocalContext.current
    LaunchedEffect(Unit) { (c as? androidx.fragment.app.FragmentActivity)?.let { UygKilit.ac(it) {} } }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Mektup kilitli", color = Look.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Button({ (c as? androidx.fragment.app.FragmentActivity)?.let { UygKilit.ac(it) {} } }) { Text("Kilidi aç") }
    }
}

@Composable
private fun Dugme(i: Im, r: Color = VURGU, acik: Boolean = true, dolu: Boolean = false, f: () -> Unit) =
    Box(Modifier.clip(CircleShape).clickable(enabled = acik, onClick = f).padding(10.dp)) { Simge(i, if (acik) r else Look.muted, 23.dp, dolu = dolu) }

@Composable
private fun Baslik(ad: String, geri: () -> Unit, sag: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Dugme(Im.GERI) { geri() }
        Text(ad, Modifier.weight(1f).padding(start = 4.dp), color = Look.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        sag()
    }

// ---------- Liste ----------

@Composable
private fun Liste() {
    var hesapMenu by remember { mutableStateOf(false) }
    var look by remember { mutableStateOf(false) }
    var sil by remember { mutableStateOf<Ileti?>(null) }
    var etiketSec by remember { mutableStateOf(false) }
    var gidenAc by remember { mutableStateOf(false) }
    var topluSor by remember { mutableStateOf(false) }
    var copSor by remember { mutableStateOf<Int?>(null) }
    val durum = rememberLazyListState()
    LaunchedEffect(M.secili, M.kutu, M.aramada, M.kategori, M.etiket) { durum.scrollToItem(0); M.secimTemizle() }
    if (M.aramada) BackHandler { M.arama = ""; M.aramada = false; M.yenile() }
    else if (M.kutu != Kutu.GELEN || M.secili != null || M.kategori != null || M.etiket != null) BackHandler { M.sec(null, Kutu.GELEN) }
    if (M.secilenler.isNotEmpty()) BackHandler { M.secimTemizle() }
    val cekmece = rememberDrawerState(DrawerValue.Closed); val is_ = rememberCoroutineScope()
    fun kapatMenu() { is_.launch { cekmece.close() } }
    LaunchedEffect(cekmece.isOpen) { if (cekmece.isOpen) M.sayilariGetir() }
    if (cekmece.isOpen) BackHandler { kapatMenu() }
    // Satırlar yana kaydırılınca siliyor; menü bu yüzden yalnızca düğmeyle açılır, açıkken kaydırarak kapanır
    ModalNavigationDrawer({ YanMenu({ kapatMenu() }, { etiketSec = true }, { look = true }) }, drawerState = cekmece, gesturesEnabled = cekmece.isOpen) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!M.aramada) { val n = M.sayilar[Kutu.GELEN]
                Serit("Mektup", if (n == null) "Bütün e-postaların tek yerde" else if (n > 0) "$n okunmamış e-posta" else "Okunmamış e-posta yok", listOf(Color(0xFF2458B8), Color(0xFF3F7DE8)), Color.White, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).glass(RoundedCornerShape(27.dp), elevation = 4.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(CircleShape).clickable { is_.launch { cekmece.open() } }.padding(13.dp)) { Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { listOf(20, 20, 13).forEach { Box(Modifier.size(it.dp, 2.dp).clip(CircleShape).background(Look.ink)) } } }
                BasicTextField(M.arama, { M.arama = it; if (it.isEmpty() && M.aramada) { M.aramada = false; M.yenile() } }, singleLine = true,
                    textStyle = TextStyle(fontSize = 16.sp, color = Look.ink), cursorBrush = SolidColor(VURGU),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (M.arama.trim().length >= 2) { M.aramada = true; M.liste = emptyList(); M.yenile(); defaultKeyboardAction(ImeAction.Done) } }),
                    modifier = Modifier.weight(1f).padding(vertical = 15.dp),
                    decorationBox = { ic -> Box { if (M.arama.isEmpty()) Text("E-postalarda ara", color = Look.muted, fontSize = 16.sp); ic() } })
                if (M.yukleniyor) CircularProgressIndicator(Modifier.padding(11.dp).size(20.dp), color = VURGU, strokeWidth = 2.dp) else Dugme(Im.YENILE) { M.yenile() }
                Box {
                    val h = M.secili?.let { M.hesap(it) } ?: M.hesaplar.firstOrNull()
                    Box(Modifier.padding(6.dp).size(34.dp).clip(CircleShape).background(if (M.secili == null && M.hesaplar.size > 1) VURGU else renk(h?.adres.orEmpty())).clickable { hesapMenu = true }, contentAlignment = Alignment.Center) {
                        if (M.secili == null && M.hesaplar.size > 1) Simge(Im.GELEN, Color.White, 18.dp) else Text(h?.adres?.take(1)?.uppercase().orEmpty(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(hesapMenu, { hesapMenu = false }) {
                        if (M.hesaplar.size > 1) DropdownMenuItem({ Text("Bütün hesaplar") }, { hesapMenu = false; M.sec(null, M.kutu) }, leadingIcon = { Simge(Im.GELEN, VURGU, 20.dp) })
                        M.hesaplar.forEach { x -> DropdownMenuItem({ Text(x.adres) }, { hesapMenu = false; M.sec(x.id, M.kutu) }, leadingIcon = { Simge(Im.KISI, renk(x.adres), 20.dp) }) }
                        DropdownMenuItem({ Text("Hesap ekle") }, { hesapMenu = false; M.sayfa = Sayfa.HESAP_EKLE }, leadingIcon = { Simge(Im.ARTI, VURGU, 20.dp) })
                    }
                }
            }
            // Gelen kutusu başlıksız; başka yerdeyken nerede olunduğu ve dönüş düğmesi görünür
            if (!M.aramada && (M.kutu != Kutu.GELEN || M.kategori != null || M.etiket != null)) Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Dugme(Im.GERI) { M.sec(M.secili, Kutu.GELEN) }
                Text(M.baslik, Modifier.weight(1f), color = Look.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val erCtx = LocalContext.current
            val akilli = !M.aramada && M.kutu == Kutu.GELEN && M.kategori == null && M.etiket == null
            // Toplu satır, içindeki en yeni e-postanın sırasında durur
            val sirali: List<Any> = remember(M.liste, M.gruplar, akilli) { (M.liste.filterNot { Erteleme.gizli(erCtx, it.anahtar) } + if (akilli) M.gruplar else emptyList()).sortedByDescending { if (it is Grup) it.son else (it as Ileti).tarih } }
            if (M.secilenler.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).glass(RoundedCornerShape(26.dp), strong = true).padding(horizontal = 10.dp, vertical = 9.dp)) {
                val hepsi = sirali.filterIsInstance<Ileti>().map { it.anahtar }.toSet(); val tamam = hepsi.isNotEmpty() && M.secilenler.containsAll(hepsi); val secili = M.liste.filter { it.anahtar in M.secilenler }
                Row(Modifier.padding(bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dugme(Im.KAPAT, Look.ink) { M.secimTemizle() }
                    Text("${M.secilenler.size} seçili", Modifier.weight(1f).padding(start = 2.dp), color = Look.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.clip(RoundedCornerShape(15.dp)).background(VURGU.copy(alpha = 0.1f)).clickable { if (tamam) M.secimTemizle() else M.hepsiniSec(hepsi) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Simge(Im.HEPSI, VURGU, 19.dp); Text(if (tamam) "Seçimi kaldır" else "Tümünü seç", Modifier.padding(start = 7.dp), color = VURGU, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    @Composable fun is_(i: Im, ad: String, renk: Color = Look.ink, f: () -> Unit) = Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (renk == KIRMIZI) KIRMIZI.copy(alpha = 0.1f) else Look.field.copy(alpha = 0.55f)).clickable(onClick = f).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) { Simge(i, renk, 23.dp); Text(ad, Modifier.padding(top = 5.dp), color = renk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    val okunmamis = secili.any { !it.okundu }; val yildizsiz = secili.any { !it.yildiz }
                    is_(if (okunmamis) Im.OKUNDU else Im.ZARF, if (okunmamis) "Okundu" else "Okunmadı") { M.topluBayrak(okundu = okunmamis) }
                    is_(Im.YILDIZ, if (yildizsiz) "Yıldız" else "Yıldızı al") { M.topluBayrak(yildiz = yildizsiz) }
                    if (M.kutu == Kutu.COP || M.kutu == Kutu.SPAM || M.kutu == Kutu.ARSIV) is_(Im.GELEN, "Gelene") { M.topluTasi(Kutu.GELEN) } else if (M.kutu == Kutu.GELEN || M.kutu == Kutu.YILDIZLI) is_(Im.ARSIV, "Arşivle") { M.topluTasi(Kutu.ARSIV) }
                    if (M.kutu == Kutu.GELEN || M.kutu == Kutu.ARSIV) is_(Im.SPAM, "Spam") { M.topluTasi(Kutu.SPAM) }
                    is_(Im.COP, "Sil", KIRMIZI) { if (M.kutu == Kutu.COP) topluSor = true else M.topluTasi(Kutu.COP) }
                }
            }
            if (M.giden.isNotEmpty()) {
                val hatali = M.giden.count { it.hata != null }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background((if (hatali > 0) KIRMIZI else Color(0xFF2F7BF6)).copy(alpha = 0.14f)).clickable { gidenAc = true }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Simge(if (hatali > 0) Im.UYARI else Im.SAAT, if (hatali > 0) KIRMIZI else Color(0xFF2F7BF6), 18.dp)
                    Text(if (hatali > 0) "$hatali e-posta gönderilemedi" else "${M.giden.size} e-posta gönderilmeyi bekliyor", Modifier.weight(1f).padding(start = 8.dp), color = Look.ink, fontSize = 14.sp)
                    Text("Göster ›", color = VURGU, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            M.hata?.let { h ->
                Text(h, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(KIRMIZI.copy(alpha = 0.14f)).clickable { M.yenile() }.padding(12.dp), color = Look.ink, fontSize = 14.sp)
            }
            if (M.kutu == Kutu.COP && !M.aramada && M.etiket == null && M.liste.isNotEmpty() && M.secilenler.isEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass(RoundedCornerShape(18.dp), elevation = 2.dp).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("30 gün sonra kendiliğinden silinir", Modifier.weight(1f), color = Look.muted, fontSize = 13.sp)
                if (M.bosaltiliyor) CircularProgressIndicator(Modifier.padding(10.dp).size(20.dp), color = KIRMIZI, strokeWidth = 2.dp)
                else Row(Modifier.clip(RoundedCornerShape(14.dp)).background(KIRMIZI.copy(alpha = 0.14f)).clickable { M.copSay { copSor = it } }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Simge(Im.COP, KIRMIZI, 17.dp); Text("Tümünü sil", Modifier.padding(start = 6.dp), color = KIRMIZI, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            LazyColumn(Modifier.weight(1f), state = durum, contentPadding = PaddingValues(top = 4.dp, bottom = 100.dp)) {
                if (M.liste.isEmpty() && !M.yukleniyor && (M.kutu != Kutu.GELEN || M.kategori != null || M.etiket != null || M.aramada || M.gruplar.isEmpty())) item { Text(if (M.aramada) "Sonuç bulunamadı." else "Burada e-posta yok.", Modifier.padding(20.dp), color = Look.muted) }
                items(sirali, key = { if (it is Grup) "grup-${it.kategori}" else (it as Ileti).anahtar }, contentType = { it is Grup }) { x ->
                    if (x is Grup) { GrupSatiri(x); return@items }
                    val i = x as Ileti
                    SwipeRow(listMoving = { durum.isScrollInProgress }, threshold = 0.45f,
                        onRight = { if (M.kutu == Kutu.COP) sil = i else M.tasi(i, Kutu.COP, "Çöp kutusuna taşındı") },
                        onLeft = { if (M.kutu == Kutu.GELEN) M.tasi(i, Kutu.ARSIV, "Arşivlendi") else if (M.kutu == Kutu.ARSIV || M.kutu == Kutu.COP || M.kutu == Kutu.SPAM) M.tasi(i, Kutu.GELEN, "Gelen kutusuna taşındı") else M.bayrak(i, okundu = !i.okundu) },
                        background = { sag ->
                            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(22.dp)).background(if (sag) KIRMIZI else Color(0xFF2F7BF6)).padding(horizontal = 22.dp),
                                horizontalArrangement = if (sag) Arrangement.Start else Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                Simge(if (sag) Im.COP else if (M.kutu == Kutu.GELEN) Im.ARSIV else Im.GENEAL, Color.White, 22.dp)
                                Text(if (sag) "Sil" else when (M.kutu) { Kutu.GELEN -> "Arşivle"; Kutu.ARSIV, Kutu.COP, Kutu.SPAM -> "Gelene taşı"; else -> "Okundu / okunmadı" }, Modifier.padding(start = 8.dp), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }) { Satir(i) }
                }
                if (M.liste.size >= M.adet && !M.aramada) item {
                    Text(if (M.yukleniyor) "Yükleniyor…" else "Daha eskileri göster", Modifier.fillMaxWidth().clickable { M.dahaFazla() }.padding(18.dp), color = VURGU, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        M.geriAlinir?.let { id ->
            Row(Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 84.dp).fillMaxWidth().glass(RoundedCornerShape(20.dp), strong = true).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Gönderiliyor…", Modifier.weight(1f), color = Look.ink, fontSize = 15.sp)
                TextButton({ M.geriAl(id) }) { Text("Geri al", color = VURGU, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(18.dp).shadow(14.dp, RoundedCornerShape(22.dp), ambientColor = VURGU, spotColor = VURGU).clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(VURGU, Color(0xFFF0705F)))).clickable { M.yeni() }.size(60.dp), contentAlignment = Alignment.Center) { Simge(Im.KALEM, Color.White, 25.dp) }
    }
    }
    if (look) LookDialog { look = false }
    sil?.let { KaliciSor(it) { sil = null } }
    if (topluSor) AlertDialog(onDismissRequest = { topluSor = false }, title = { Text("Kalıcı olarak silinsin mi?") },
        text = { Text("${M.secilenler.size} e-posta geri getirilemez.") },
        confirmButton = { TextButton({ topluSor = false; M.topluSil() }) { Text("Sil", color = KIRMIZI) } }, dismissButton = { TextButton({ topluSor = false }) { Text("Vazgeç") } })
    copSor?.let { n -> AlertDialog(onDismissRequest = { copSor = null }, title = { Text("Çöp kutusu boşaltılsın mı?") }, text = { Text("$n e-posta kalıcı olarak silinir, geri getirilemez.") },
        confirmButton = { TextButton({ copSor = null; M.copBosalt() }) { Text("Tümünü sil", color = KIRMIZI) } }, dismissButton = { TextButton({ copSor = null }) { Text("Vazgeç") } }) }
    if (etiketSec) EtiketSec("Etiketler ve klasörler", { true }, { etiketSec = false }) { e -> M.sec(M.secili, Kutu.GELEN, null, e) }
    if (gidenAc) AlertDialog(onDismissRequest = { gidenAc = false }, title = { Text("Bekleyen e-postalar") }, confirmButton = { TextButton({ gidenAc = false }) { Text("Kapat") } }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            M.giden.forEach { b ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(b.taslak.konu.ifBlank { "(konu yok)" }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.taslak.kime, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.hata ?: tamTarih(b.zaman), color = if (b.hata != null) KIRMIZI else Look.muted, fontSize = 13.sp)
                    Text(if (b.hata != null) "Aç ve düzelt" else "Göndermeyi iptal et ve düzenle", Modifier.clickable { gidenAc = false; M.geriAl(b.id) }.padding(vertical = 6.dp), color = VURGU, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    })
}

/** Soldan açılan menü: bütün kutular, Gmail kategorileri ve ayarlar. */
@Composable
private fun YanMenu(kapat: () -> Unit, etiket: () -> Unit, gorunum: () -> Unit) = ModalDrawerSheet(Modifier.width(300.dp), drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp), drawerContainerColor = Look.card) {
    @Composable fun satir(i: Im, ad: String, on: Boolean = false, sayi: Int = 0, f: () -> Unit) =
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)).background(if (on) VURGU.copy(alpha = 0.14f) else Color.Transparent).clickable { kapat(); f() }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Simge(i, if (on) VURGU else Look.ink, 21.dp)
            Text(ad, Modifier.weight(1f).padding(start = 14.dp), color = if (on) VURGU else Look.ink, fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            if (sayi > 0) Text(if (sayi > 999) "999+" else "$sayi", color = if (on) VURGU else Look.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    @Composable fun cizgi() = Box(Modifier.padding(horizontal = 24.dp, vertical = 7.dp).fillMaxWidth().height(1.dp).background(Look.line))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) {
        Text("Mektup", Modifier.padding(horizontal = 26.dp), color = Look.ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(M.secili?.let { M.hesap(it)?.adres } ?: if (M.hesaplar.size > 1) "Bütün hesaplar" else M.hesaplar.firstOrNull()?.adres.orEmpty(), Modifier.padding(start = 26.dp, end = 16.dp, bottom = 10.dp), color = Look.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Kutu.entries.forEach { k ->
            satir(when (k) { Kutu.GELEN -> Im.GELEN; Kutu.YILDIZLI -> Im.YILDIZ; Kutu.GONDERILEN -> Im.GONDER; Kutu.TASLAK -> Im.TASLAK; Kutu.ARSIV -> Im.ARSIV; Kutu.SPAM -> Im.SPAM; Kutu.COP -> Im.COP },
                k.ad, M.kutu == k && M.etiket == null && M.kategori == null, M.sayilar[k] ?: 0) { M.sec(M.secili, k) }
        }
        if (M.gmailVar()) { cizgi(); Kategori.entries.forEach { k ->
            satir(kategoriIkon(k), k.ad, M.kategori == k, M.gruplar.firstOrNull { it.kategori == k }?.yeni ?: 0) { M.sec(M.secili, Kutu.GELEN, k) } } }
        cizgi()
        satir(Im.KLASOR, "Etiketler ve klasörler", M.etiket != null, f = etiket)
        satir(Im.SUPURGE, "Temizlik ve abonelikler") { M.sayfa = Sayfa.TEMIZLIK }
        satir(Im.AYAR, "Hesaplar ve imza") { M.sayfa = Sayfa.AYAR }
        satir(Im.GORUNUM, "Görünüm", f = gorunum)
    }
}

private fun kategoriIkon(k: Kategori) = when (k) { Kategori.BIRINCIL -> Im.KISI; Kategori.TANITIM -> Im.TANITIM; Kategori.SOSYAL -> Im.SOSYAL; Kategori.GUNCEL -> Im.BILGI; Kategori.FORUM -> Im.FORUM }

/** Tanıtım ya da sosyal e-postaların hepsi tek satırda. */
@Composable
private fun GrupSatiri(g: Grup) {
    val r = if (g.kategori == Kategori.TANITIM) Color(0xFF2E9E66) else Color(0xFF3F7DE8)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).satirCam().clickable { M.sec(M.secili, Kutu.GELEN, g.kategori) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(r.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Simge(kategoriIkon(g.kategori), r, 22.dp) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(g.kategori.ad, color = Look.ink, fontSize = 16.sp, fontWeight = if (g.yeni > 0) FontWeight.Bold else FontWeight.Medium)
            Text(g.kimden.joinToString(", "), Modifier.padding(top = 3.dp), color = Look.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (g.yeni > 0) Text("${g.yeni} yeni", Modifier.clip(RoundedCornerShape(11.dp)).background(r).padding(horizontal = 9.dp, vertical = 4.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        else Simge(Im.ILERI, Look.muted, 18.dp)
    }
}

/** Etiket ya da klasör seçtirir; [uygun] hangi hesapların gösterileceğini belirler. */
@Composable
private fun EtiketSec(baslik: String, uygun: (String) -> Boolean, kapat: () -> Unit, sec: (Triple<String, String, String>) -> Unit) {
    LaunchedEffect(Unit) { M.etiketleriGetir() }
    AlertDialog(onDismissRequest = kapat, title = { Text(baslik) }, confirmButton = { TextButton(kapat) { Text("Kapat") } }, text = {
        val l = M.etiketler?.filter { uygun(it.first) }
        when {
            l == null -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = VURGU) }
            l.isEmpty() -> Text("Oluşturduğun etiket ya da klasör yok.")
            else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                l.forEach { e ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { kapat(); sec(e) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Simge(Im.KLASOR, VURGU, 20.dp)
                        Column(Modifier.padding(start = 12.dp)) { Text(e.third, fontSize = 16.sp); if (M.hesaplar.size > 1) Text(M.hesap(e.first)?.adres.orEmpty(), color = Look.muted, fontSize = 12.sp) }
                    }
                }
            }
        }
    })
}

@Composable
private fun KaliciSor(i: Ileti, bitti: () -> Unit) = AlertDialog(onDismissRequest = bitti, title = { Text("Kalıcı olarak silinsin mi?") },
    text = { Text("“${i.konu}” geri getirilemez.") },
    confirmButton = { TextButton({ bitti(); M.kaliciSil(i) }) { Text("Sil", color = KIRMIZI) } }, dismissButton = { TextButton(bitti) { Text("Vazgeç") } })

@Composable
private fun Satir(i: Ileti) {
    val giden = M.kutu == Kutu.GONDERILEN
    val ad = if (giden) i.kime.ifEmpty { "(alıcı yok)" } else i.kimden
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).satirCam(i.anahtar in M.secilenler)
        .combinedClickable(onClick = { if (M.secilenler.isNotEmpty()) M.secimDegistir(i) else M.ac(i) }, onLongClick = { M.secimAc(i) }).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        val secili = i.anahtar in M.secilenler
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (secili) VURGU else renk(if (giden) ad else i.kimdenAdres)), contentAlignment = Alignment.Center) {
            if (secili) Simge(Im.TIK, Color.White, 23.dp) else Text(ad.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!i.okundu) Box(Modifier.padding(end = 6.dp).size(8.dp).clip(CircleShape).background(VURGU))
                Text(ad, Modifier.weight(1f), color = Look.ink, fontSize = 16.sp, fontWeight = if (i.okundu) FontWeight.Medium else FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(kisaTarih(i.tarih), Modifier.padding(start = 8.dp), color = if (i.okundu) Look.muted else VURGU, fontSize = 12.sp)
            }
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(i.konu, Modifier.weight(1f), color = if (i.okundu) Look.muted else Look.ink, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (i.ek) Simge(Im.EK, Look.muted, 16.dp, Modifier.padding(start = 6.dp))
                Box(Modifier.clip(CircleShape).clickable { M.bayrak(i, yildiz = !i.yildiz) }.padding(6.dp)) { Simge(Im.YILDIZ, if (i.yildiz) Color(0xFFF5B301) else Look.muted, 19.dp, dolu = i.yildiz) }
            }
            if (M.secili == null && M.hesaplar.size > 1) M.hesap(i.hesap)?.let { Text(it.adres, color = renk(it.adres), fontSize = 11.sp, maxLines = 1) }
        }
    }
}

// ---------- Okuma ----------

@Composable
private fun Oku() {
    val i = M.acik ?: return
    val g = M.govde
    var menu by remember { mutableStateOf(false) }
    var resim by remember(i.anahtar) { mutableStateOf(false) }
    var ayrinti by remember(i.anahtar) { mutableStateOf(false) }
    var sil by remember { mutableStateOf(false) }
    var etiketSec by remember { mutableStateOf(false) }
    var temizle by remember { mutableStateOf(false) }
    val erteleAc = remember { mutableStateOf(false) }
    val erCtx = LocalContext.current
    var cik by remember { mutableStateOf<Cikis?>(null) }
    val copte = M.kutu == Kutu.COP
    BackHandler { M.kapat() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Dugme(Im.GERI) { M.kapat() }
            Spacer(Modifier.weight(1f))
            Dugme(Im.YILDIZ, if (i.yildiz) Color(0xFFF5B301) else Look.ink, dolu = i.yildiz) { M.bayrak(i, yildiz = !i.yildiz) }
            Dugme(Im.ARSIV, Look.ink) { M.tasi(i, Kutu.ARSIV, "Arşivlendi") }
            Dugme(Im.COP, KIRMIZI) { if (copte) sil = true else M.tasi(i, Kutu.COP, "Çöp kutusuna taşındı") }
            Box {
                Dugme(Im.NOKTA3) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Okunmadı yap") }, { menu = false; M.bayrak(i, okundu = false); M.kapat() }, leadingIcon = { Simge(Im.ZARF, VURGU, 20.dp) })
                    if (M.kutu != Kutu.GELEN) DropdownMenuItem({ Text("Gelen kutusuna taşı") }, { menu = false; M.tasi(i, Kutu.GELEN, "Gelen kutusuna taşındı") }, leadingIcon = { Simge(Im.GENEAL, VURGU, 20.dp) })
                    DropdownMenuItem({ Text("Ertele") }, { menu = false; erteleAc.value = true }, leadingIcon = { Simge(Im.SAAT, VURGU, 20.dp) })
                    DropdownMenuItem({ Text("Bu gönderenin hepsini sil") }, { menu = false; temizle = true }, leadingIcon = { Simge(Im.SUPURGE, KIRMIZI, 20.dp) })
                    DropdownMenuItem({ Text(if (M.hesap(i.hesap)?.gmail == true) "Etiket ekle" else "Klasöre taşı") }, { menu = false; etiketSec = true }, leadingIcon = { Simge(Im.KLASOR, VURGU, 20.dp) })
                    if (M.kutu != Kutu.SPAM) DropdownMenuItem({ Text("Spam olarak bildir") }, { menu = false; M.tasi(i, Kutu.SPAM, "Spam'e taşındı") }, leadingIcon = { Simge(Im.SPAM, KIRMIZI, 20.dp) })
                }
            }
        }
        Text(i.konu, Modifier.padding(horizontal = 18.dp), color = Look.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().clickable { ayrinti = !ayrinti }.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(i.kimden, color = Look.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Gerçek adres her zaman görünür: ada bakıp aldanılmasın
                Text(i.kimdenAdres, color = Look.muted, fontSize = 13.sp, maxLines = if (ayrinti) 3 else 1, overflow = TextOverflow.Ellipsis)
                if (ayrinti && g != null) {
                    Text("Kime: ${g.kime.joinToString(", ")}", color = Look.muted, fontSize = 13.sp)
                    if (g.bilgi.isNotEmpty()) Text("Bilgi: ${g.bilgi.joinToString(", ")}", color = Look.muted, fontSize = 13.sp)
                    Text(tamTarih(i.tarih), color = Look.muted, fontSize = 13.sp)
                }
            }
            Text(kisaTarih(i.tarih), color = Look.muted, fontSize = 13.sp)
        }
        g?.cikis?.let { x ->
            val cikildi = i.kimdenAdres.lowercase() in M.cikilan
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Look.field).clickable(enabled = !cikildi) { cik = x }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                Text("Bülten ya da reklam", Modifier.weight(1f), color = Look.muted, fontSize = 13.sp)
                Text(if (cikildi) "Çıkıldı" else "Abonelikten çık", color = if (cikildi) Look.muted else VURGU, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (g != null && g.ekler.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            g.ekler.forEach { e ->
                Row(Modifier.glass(RoundedCornerShape(16.dp), elevation = 2.dp).clickable { M.ekAc(i, e) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Simge(Im.INDIR, VURGU, 18.dp)
                    Column(Modifier.padding(start = 8.dp).widthIn(max = 190.dp)) {
                        Text(e.ad, color = Look.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(boyut(e.boyut), color = Look.muted, fontSize = 11.sp)
                    }
                }
            }
        }
        val uzakResim = remember(g) { g?.html?.contains(Regex("(?i)(src|background)\\s*=\\s*[\"']?https?:|url\\(\\s*[\"']?https?:")) == true }
        if (uzakResim && !resim) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Look.field).clickable { resim = true }.padding(horizontal = 14.dp, vertical = 9.dp)) {
            Text("Resimler kapalı: gönderen açtığını göremez", Modifier.weight(1f), color = Look.muted, fontSize = 13.sp)
            Text("Göster", color = VURGU, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp))) {
            when {
                g != null -> Icerik(g, resim, erteleAc, i)
                M.govdeHata != null -> Text(M.govdeHata + "\nYeniden denemek için dokun.", Modifier.clickable { M.ac(i) }.padding(20.dp), color = Look.ink)
                else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = VURGU)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cok = g != null && (g.kime + g.bilgi).size > 1
            Eylem(Im.YANIT, "Yanıtla", Modifier.weight(1f), g != null) { M.yanitla(i, g!!, false) }
            if (cok) Eylem(Im.SOSYAL, "Tümüne", Modifier.weight(1f), true) { M.yanitla(i, g!!, true) }
            Eylem(Im.ILET, "İlet", Modifier.weight(1f), g != null && !M.ekMesgul) { M.ilet(i, g!!) }
        }
    }
    if (sil) KaliciSor(i) { sil = false }
    if (temizle) TemizleSor(i.hesap, i.kimden, i.kimdenAdres) { temizle = false }
    cik?.let { x -> CikSor(i.hesap, i.kimden, i.kimdenAdres, x) { cik = null } }
    if (etiketSec) EtiketSec("Etiket seç", { it == i.hesap }, { etiketSec = false }) { e -> M.etiketle(i, e.second, e.third) }
}

@Composable
private fun Eylem(i: Im, ad: String, m: Modifier, acik: Boolean, f: () -> Unit) =
    Row(m.glass(RoundedCornerShape(22.dp), elevation = 4.dp).clickable(enabled = acik, onClick = f).padding(vertical = 13.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Simge(i, if (acik) VURGU else Look.muted, 19.dp); Text(ad, Modifier.padding(start = 8.dp), color = if (acik) VURGU else Look.muted, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }

/** İletinin kendisi. JavaScript, dosya erişimi ve (izin verilmedikçe) ağ kapalıdır; bağlantılar tarayıcıda açılır. */
@SuppressLint("ClickableViewAccessibility")
@Composable
private fun Icerik(g: Govde, resim: Boolean, erteleAc: MutableState<Boolean>, i: Ileti) {
    val erCtx = LocalContext.current
    val koyu = Look.dark
    val sayfa = remember(g, koyu) {
        val ust = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><style>img{max-width:100%;height:auto}body{word-wrap:break-word;overflow-wrap:break-word;margin:14px;font-family:sans-serif;"
        if (g.html != null) "$ust}</style>${g.html}"
        else "$ust font-size:16px;line-height:1.5;color:${if (koyu) "#fff" else "#111"};background:${if (koyu) "#1c1c21" else "#fff"}}a{color:#e0566d}</style><div style=\"white-space:pre-wrap\">" +
            baglantila(g.duz.ifEmpty { "(boş ileti)" }) + "</div>"
    }
    val ctx = LocalContext.current
    val baglanti = remember { mutableStateOf<Uri?>(null) }
    AndroidView(factory = { c ->
        WebView(c).apply {
            settings.javaScriptEnabled = false; settings.allowFileAccess = false; settings.allowContentAccess = false
            settings.useWideViewPort = true; settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true; settings.displayZoomControls = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (r.hasGesture() || r.isForMainFrame) if (r.url.scheme in setOf("http", "https", "mailto", "tel")) baglanti.value = r.url
                    return true
                }
            }
        }
    }, update = { w ->
        val anahtar = "${sayfa.hashCode()}-$resim"
        if (w.tag != anahtar) {
            w.tag = anahtar
            w.settings.blockNetworkLoads = !resim
            w.loadDataWithBaseURL(null, sayfa, "text/html", "UTF-8", null)
        }
    }, onRelease = { it.destroy() }, modifier = Modifier.fillMaxSize())
    if (erteleAc.value) AlertDialog(onDismissRequest = { erteleAc.value = false }, title = { Text("Ertele") },
        text = { Column {
            listOf("1 saat sonra" to 1, "Yarın sabah 09:00" to 2, "Bir hafta sonra" to 3).forEach { (ad, tur) ->
                TextButton({ erteleAc.value = false; Erteleme.ertele(erCtx, i.anahtar, Erteleme.zaman(tur)); M.mesaj("Ertelendi: $ad"); M.kapat() }, Modifier.fillMaxWidth()) { Text(ad, Modifier.fillMaxWidth()) }
            }
        } },
        confirmButton = {}, dismissButton = { TextButton({ erteleAc.value = false }) { Text("Vazgeç") } })
    baglanti.value?.let { u ->
        val temiz = Gizlilik.temizle(u)
        AlertDialog(onDismissRequest = { baglanti.value = null }, title = { Text("Bağlantı") },
            text = { Column {
                Text(u.host.orEmpty(), fontWeight = FontWeight.Bold)
                Text(u.toString(), fontSize = 13.sp, color = Look.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (temiz != u) Text("İzleyici parametreler çıkarıldı. Açılacak adres:\n$temiz", fontSize = 13.sp, color = Look.muted)
            } },
            confirmButton = { TextButton({ ac(ctx, temiz); baglanti.value = null }) { Text("Aç") } },
            dismissButton = { TextButton({ baglanti.value = null }) { Text("Vazgeç") } })
    }
}

private fun baglantila(s: String) = android.text.TextUtils.htmlEncode(s).replace(Regex("https?://[^\\s<>\"']+")) { "<a href=\"${it.value}\">${it.value}</a>" }

// ---------- Yazma ----------

@Composable
private fun Yaz() {
    val t = M.taslak ?: return
    var bilgiAcik by remember { mutableStateOf(t.bilgi.isNotEmpty() || t.gizli.isNotEmpty()) }
    var hesapMenu by remember { mutableStateOf(false) }
    var vazgec by remember { mutableStateOf(false) }
    val ilk = remember { t }
    var zamanMenu by remember { mutableStateOf(false) }
    val c = LocalContext.current
    // Uygulama kapanırsa yazılan kaybolmasın diye kısa aralıkla telefona yazılır
    LaunchedEffect(t) { if (t != ilk) { kotlinx.coroutines.delay(700); M.sakla(t) } }
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) M.ekEkle(it) }
    fun kapat() { if (M.gonderiliyor) return; if (M.taslak == ilk && ilk.ekler.isEmpty()) M.birak() else vazgec = true }
    BackHandler { kapat() }
    Column(Modifier.fillMaxSize()) {
        Baslik("Yeni e-posta", { kapat() }) {
            Dugme(Im.TASLAK, acik = !M.gonderiliyor && !M.ekMesgul) { sec.launch(arrayOf("*/*")) }
            val hazir = t.kime.contains('@') && !M.ekMesgul && !M.gonderiliyor
            Box {
                Dugme(Im.SAAT, acik = hazir) { zamanMenu = true }
                DropdownMenu(zamanMenu, { zamanMenu = false }) {
                    val simdi = java.time.ZonedDateTime.now()
                    val aksam = simdi.withHour(20).withMinute(0).withSecond(0)
                    val sabah = simdi.plusDays(1).withHour(8).withMinute(0).withSecond(0)
                    (listOf("1 saat sonra" to simdi.plusHours(1)) + (if (simdi.hour < 19) listOf("Bu akşam 20:00" to aksam) else emptyList()) + listOf("Yarın 08:00" to sabah)).forEach { (ad, z) ->
                        DropdownMenuItem({ Text(ad) }, { zamanMenu = false; M.gonder(t, z.toInstant().toEpochMilli()) })
                    }
                    DropdownMenuItem({ Text("Gün ve saat seç") }, { zamanMenu = false; zamanSec(c) { z -> M.gonder(t, z) } })
                }
            }
            if (M.gonderiliyor) CircularProgressIndicator(Modifier.padding(10.dp).size(22.dp), color = VURGU, strokeWidth = 2.dp)
            else Text("Gönder", Modifier.clip(RoundedCornerShape(20.dp)).background(if (t.kime.contains('@') && !M.ekMesgul) VURGU else Look.muted)
                .clickable(enabled = t.kime.contains('@') && !M.ekMesgul) { M.gonder(t) }.padding(horizontal = 18.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), elevation = 4.dp).padding(horizontal = 16.dp, vertical = 6.dp)) {
                if (M.hesaplar.size > 1) Box {
                    Text("Kimden: ${M.hesap(t.hesap)?.adres}  ▾", Modifier.fillMaxWidth().clickable { hesapMenu = true }.padding(vertical = 12.dp), color = Look.ink, fontSize = 15.sp)
                    DropdownMenu(hesapMenu, { hesapMenu = false }) { M.hesaplar.forEach { h -> DropdownMenuItem({ Text(h.adres) }, { hesapMenu = false; M.taslak = t.copy(hesap = h.id) }) } }
                }
                Alan("Kime", t.kime, KeyboardType.Email) { M.taslak = t.copy(kime = it) }
                // Son iletilerdeki adreslerden öneri
                val yazilan = t.kime.substringAfterLast(',').trim()
                val oneri = remember(yazilan, M.liste) {
                    if (yazilan.length < 2 || yazilan.contains(' ')) emptyList() else M.liste.map { it.kimden to it.kimdenAdres }.distinctBy { it.second }
                        .filter { (a, e) -> e.contains('@') && !e.equals(yazilan, true) && (a.contains(yazilan, true) || e.contains(yazilan, true)) }.take(4)
                }
                oneri.forEach { (a, e) ->
                    Text("$a · $e", Modifier.fillMaxWidth().clickable { M.taslak = t.copy(kime = (t.kime.substringBeforeLast(',', "").trim() + ", $e").trimStart(',', ' ') + ", ") }.padding(vertical = 9.dp), color = VURGU, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (bilgiAcik) {
                    Alan("Bilgi", t.bilgi, KeyboardType.Email) { M.taslak = t.copy(bilgi = it) }
                    Alan("Gizli", t.gizli, KeyboardType.Email) { M.taslak = t.copy(gizli = it) }
                } else Text("Bilgi / Gizli ekle", Modifier.clickable { bilgiAcik = true }.padding(vertical = 8.dp), color = VURGU, fontSize = 13.sp)
                Alan("Konu", t.konu) { M.taslak = t.copy(konu = it) }
            }
            t.ekler.forEach { f ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).glass(RoundedCornerShape(16.dp), elevation = 2.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Simge(Im.TASLAK, VURGU, 18.dp)
                    Text("${f.name} · ${boyut(f.length())}", Modifier.weight(1f).padding(start = 8.dp), color = Look.ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Dugme(Im.KAPAT, Look.muted) { M.taslak = t.copy(ekler = t.ekler - f) }
                }
            }
            if (t.ekler.sumOf { it.length() } > 18_000_000) Text("Ekler büyük. Çoğu servis 25 MB'tan büyük e-postayı kabul etmez.", Modifier.padding(8.dp), color = KIRMIZI, fontSize = 13.sp)
            BasicTextField(t.metin, { M.taslak = t.copy(metin = it) }, textStyle = TextStyle(fontSize = 16.sp, color = Look.ink, lineHeight = 23.sp), cursorBrush = SolidColor(VURGU),
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).glass(RoundedCornerShape(22.dp), elevation = 4.dp).padding(16.dp).heightIn(min = 260.dp),
                decorationBox = { ic -> Box { if (t.metin.isEmpty()) Text("Mesajını yaz", color = Look.muted, fontSize = 16.sp); ic() } })
        }
    }
    if (vazgec) AlertDialog(onDismissRequest = { vazgec = false }, title = { Text("Taslak olarak kaydedilsin mi?") }, text = { Text("Taslaklar kutusunda durur, Gmail'de de görünür.") },
        confirmButton = { TextButton({ vazgec = false; M.taslakKaydet(t) }) { Text("Kaydet", fontWeight = FontWeight.Bold) } },
        dismissButton = { Row { TextButton({ vazgec = false; M.birak() }) { Text(if (t.taslakUid > 0) "Değişikliği at" else "Sil", color = KIRMIZI) }; TextButton({ vazgec = false }) { Text("Devam et") } } })
}

private fun zamanSec(c: Context, f: (Long) -> Unit) {
    val s = java.util.Calendar.getInstance()
    android.app.DatePickerDialog(c, { _, y, ay, g ->
        android.app.TimePickerDialog(c, { _, sa, dk ->
            val z = java.util.Calendar.getInstance().apply { set(y, ay, g, sa, dk, 0) }.timeInMillis
            if (z <= System.currentTimeMillis()) M.mesaj("Geçmiş bir saat seçtin") else f(z)
        }, s.get(java.util.Calendar.HOUR_OF_DAY), 0, true).show()
    }, s.get(java.util.Calendar.YEAR), s.get(java.util.Calendar.MONTH), s.get(java.util.Calendar.DAY_OF_MONTH)).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
}

@Composable
private fun Alan(ad: String, deger: String, tur: KeyboardType = KeyboardType.Text, f: (String) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ad, Modifier.width(52.dp), color = Look.muted, fontSize = 15.sp)
        BasicTextField(deger, f, Modifier.weight(1f), textStyle = TextStyle(fontSize = 16.sp, color = Look.ink), cursorBrush = SolidColor(VURGU), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = tur, imeAction = ImeAction.Next))
    }

// ---------- Temizlik ----------

@Composable
private fun TemizleSor(hesap: String, ad: String, adres: String, bitti: () -> Unit) {
    var sayi by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { M.gonderenSay(hesap, adres) { n -> if (n == null) bitti() else sayi = n } }
    AlertDialog(onDismissRequest = bitti, title = { Text("Hepsi silinsin mi?") },
        text = { Text(sayi?.let { if (it == 0) "Gelen kutusunda bu adresten e-posta yok." else "$ad ($adres) adresinden gelen $it e-posta çöp kutusuna taşınır. Bir süre oradan geri alabilirsin." } ?: "Sayılıyor…") },
        confirmButton = { TextButton({ bitti(); M.gonderenTemizle(hesap, adres) }, enabled = (sayi ?: 0) > 0) { Text("Hepsini sil", color = if ((sayi ?: 0) > 0) KIRMIZI else Look.muted) } },
        dismissButton = { TextButton(bitti) { Text("Vazgeç") } })
}

@Composable
private fun CikSor(hesap: String, ad: String, adres: String, x: Cikis, bitti: () -> Unit) = AlertDialog(onDismissRequest = bitti, title = { Text("Abonelikten çıkılsın mı?") },
    text = { Text("$ad ($adres) listesinden çıkma isteği gönderilir. Tanımadığın bir göndericiyse çıkmak yerine Spam olarak bildir: istek, adresinin kullanıldığını gösterir.") },
    confirmButton = { TextButton({ bitti(); M.abonelikBitir(hesap, adres, x) }) { Text("Çık", fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton(bitti) { Text("Vazgeç") } })

/** En çok e-posta gönderenler: hepsini birden silme ve abonelikten çıkma. */
@Composable
private fun Temizlik() {
    var sil by remember { mutableStateOf<Gonderen?>(null) }
    var cik by remember { mutableStateOf<Gonderen?>(null) }
    var bulten by remember { mutableStateOf(false) }
    BackHandler { M.sayfa = Sayfa.LISTE }
    LaunchedEffect(Unit) { M.gonderenleriGetir() }
    Column(Modifier.fillMaxSize()) {
        Baslik("Temizlik", { M.sayfa = Sayfa.LISTE })
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "Herkes", true to "Bültenler").forEach { (b, ad) ->
                Text(ad, Modifier.clip(RoundedCornerShape(18.dp)).background(if (bulten == b) VURGU else Look.field.copy(alpha = 0.7f)).clickable { bulten = b }.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = if (bulten == b) Color.White else Look.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        val hepsi = M.gonderenler
        if (hepsi == null) Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = VURGU); Text("Gelen kutun sayılıyor…", Modifier.padding(top = 14.dp), color = Look.muted)
        } else {
            val l = hepsi.filter { !bulten || it.cikis != null }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)) {
                if (l.isEmpty()) item { Text("Burada temizlenecek bir şey yok.", Modifier.padding(20.dp), color = Look.muted) }
                items(l, key = { it.hesap + it.adres.lowercase() }) { g ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).satirCam().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(g.ad, color = Look.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${g.adres} · son ${kisaTarih(g.son)}", color = Look.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${g.sayi}", Modifier.padding(start = 10.dp), color = VURGU, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            if (M.temizleniyor == g.adres) CircularProgressIndicator(Modifier.size(20.dp), color = VURGU, strokeWidth = 2.dp)
                            else Text("Hepsini sil", Modifier.clickable(enabled = M.temizleniyor == null) { sil = g }.padding(vertical = 6.dp), color = KIRMIZI, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if (g.cikis != null) { val oldu = g.adres.lowercase() in M.cikilan
                                Text(if (oldu) "Çıkıldı" else "Abonelikten çık", Modifier.clickable(enabled = !oldu) { cik = g }.padding(vertical = 6.dp), color = if (oldu) Look.muted else VURGU, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
                        }
                    }
                }
            }
        }
    }
    sil?.let { g -> TemizleSor(g.hesap, g.ad, g.adres) { sil = null } }
    cik?.let { g -> CikSor(g.hesap, g.ad, g.adres, g.cikis!!) { cik = null } }
}

// ---------- Hesaplar ----------

@Composable
private fun HesapEkle() {
    val c = LocalContext.current
    var ad by remember { mutableStateOf("") }
    var adres by remember { mutableStateOf("") }
    var sifre by remember { mutableStateOf("") }
    var goster by remember { mutableStateOf(false) }
    var imap by remember { mutableStateOf("") }
    var smtp by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("465") }
    var bekle by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }
    val temiz = adres.trim()
    val s = servis(temiz)
    val ms = temiz.contains('@') && microsoftMu(temiz)
    val elle = temiz.substringAfter('@', "").contains('.') && s == null && !ms
    if (M.hesaplar.isNotEmpty()) BackHandler { if (!bekle) M.sayfa = Sayfa.LISTE }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Hesap ekle", Modifier.padding(top = 20.dp), color = Look.ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Gmail, Yahoo, iCloud, Yandex ve IMAP kullanan diğer hesaplar. Bilgilerin yalnızca bu telefonda, şifreli durur.", color = Look.muted, fontSize = 14.sp)
        OutlinedTextField(ad, { ad = it }, Modifier.fillMaxWidth(), label = { Text("Adın (karşı taraf görür)") }, singleLine = true, shape = RoundedCornerShape(18.dp))
        OutlinedTextField(adres, { adres = it; hata = null }, Modifier.fillMaxWidth(), label = { Text("E-posta adresi") }, singleLine = true, shape = RoundedCornerShape(18.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        if (ms) Uyari("Hotmail ve Outlook hesapları şimdilik eklenemiyor: Microsoft, bu hesaplara şifreyle bağlanmayı kapattı.")
        else {
            if (s?.sifreSayfasi != null) Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), elevation = 3.dp).padding(16.dp)) {
                Text("${s.ad} için uygulama şifresi gerekir", color = Look.ink, fontWeight = FontWeight.Bold)
                Text(if (s.ad == "Gmail") "1. Google hesabında iki adımlı doğrulama açık olmalı.\n2. Aşağıdaki sayfada E-posta adıyla bir şifre oluştur.\n3. Verilen 16 harfi aşağıya yapıştır. Normal Gmail şifren çalışmaz."
                    else "Hesap sayfasında bir uygulama şifresi oluşturup aşağıya yapıştır. Normal şifren çalışmaz.", Modifier.padding(top = 6.dp), color = Look.muted, fontSize = 14.sp, lineHeight = 20.sp)
                if (s.ad == "Gmail") {
                    Text("Önce iki adımlı doğrulamayı aç ›", Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable { ac(c, Uri.parse("https://myaccount.google.com/signinoptions/two-step-verification")) }.padding(vertical = 6.dp), color = VURGU, fontWeight = FontWeight.Bold)
                    Text("Şifre sayfasında “Aradığınız ayar kullanılamıyor” yazıyorsa iki adımlı doğrulama kapalıdır.", color = Look.muted, fontSize = 13.sp)
                }
                Text("Şifre sayfasını aç ›", Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable { ac(c, Uri.parse(s.sifreSayfasi)) }.padding(vertical = 6.dp), color = VURGU, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(sifre, { sifre = it; hata = null }, Modifier.fillMaxWidth(), label = { Text(if (s != null) "Uygulama şifresi" else "Şifre") }, singleLine = true, shape = RoundedCornerShape(18.dp),
                visualTransformation = if (goster) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = { TextButton({ goster = !goster }) { Text(if (goster) "Gizle" else "Göster") } })
            if (elle) {
                val alan = temiz.substringAfter('@')
                OutlinedTextField(imap, { imap = it }, Modifier.fillMaxWidth(), label = { Text("Gelen sunucu (IMAP)") }, placeholder = { Text("imap.$alan") }, singleLine = true, shape = RoundedCornerShape(18.dp))
                OutlinedTextField(smtp, { smtp = it }, Modifier.fillMaxWidth(), label = { Text("Giden sunucu (SMTP)") }, placeholder = { Text("smtp.$alan") }, singleLine = true, shape = RoundedCornerShape(18.dp))
                OutlinedTextField(port, { p -> port = p.filter { it.isDigit() }.take(5) }, Modifier.fillMaxWidth(), label = { Text("Giden port (465 ya da 587)") }, singleLine = true, shape = RoundedCornerShape(18.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            hata?.let { Uyari(it) }
            Button({
                bekle = true; hata = null
                val alan = temiz.substringAfter('@')
                val duz = if (s != null) sifre.filterNot { it.isWhitespace() } else sifre
                M.hesapEkle(Hesap(ad = ad.trim().ifEmpty { temiz.substringBefore('@') }, adres = temiz, imap = s?.imap ?: imap.trim().ifEmpty { "imap.$alan" },
                    smtp = s?.smtp ?: smtp.trim().ifEmpty { "smtp.$alan" }, smtpPort = s?.smtpPort ?: port.toIntOrNull() ?: 465, sifre = Kilit.kapat(duz))) { h -> bekle = false; hata = h }
            }, Modifier.fillMaxWidth().height(52.dp), enabled = !bekle && sifre.isNotBlank() && (s != null || elle), shape = RoundedCornerShape(26.dp)) {
                if (bekle) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp) else Text("Bağlan", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (M.hesaplar.isNotEmpty()) TextButton({ M.sayfa = Sayfa.LISTE }, Modifier.align(Alignment.CenterHorizontally), enabled = !bekle) { Text("Vazgeç") }
    }
}

@Composable
private fun Uyari(s: String) = Text(s, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KIRMIZI.copy(alpha = 0.14f)).padding(14.dp), color = Look.ink, fontSize = 14.sp)

@Composable
private fun Ayarlar() {
    var sil by remember { mutableStateOf<Hesap?>(null) }
    BackHandler { M.sayfa = Sayfa.LISTE }
    Column(Modifier.fillMaxSize()) {
        Baslik("Hesaplar ve imza", { M.sayfa = Sayfa.LISTE })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            M.hesaplar.forEach { h ->
                key(h.id) {
                    var ad by remember { mutableStateOf(h.ad) }
                    var imza by remember { mutableStateOf(h.imza) }
                    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), elevation = 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(h.adres, Modifier.weight(1f), color = Look.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Dugme(Im.COP, KIRMIZI) { sil = h }
                        }
                        if (h.adres.endsWith("@gmail.com") || h.adres.endsWith("@googlemail.com")) {
                            val kopCtx = LocalContext.current
                            TextButton({
                                val kod = (1..6).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
                                val takma = h.adres.substringBefore('@') + "+" + kod + "@" + h.adres.substringAfter('@')
                                kopCtx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("takma adres", takma))
                                M.mesaj("Takma adres kopyalandı: $takma")
                            }) { Text("Takma adres kopyala (siteye özel)") }
                        }
                        OutlinedTextField(ad, { ad = it }, Modifier.fillMaxWidth(), label = { Text("Adın") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                        OutlinedTextField(imza, { imza = it }, Modifier.fillMaxWidth(), label = { Text("İmza") }, minLines = 2, shape = RoundedCornerShape(16.dp))
                        if (ad != h.ad || imza != h.imza) TextButton({ M.kaydet(M.hesaplar.map { if (it.id == h.id) it.copy(ad = ad.trim().ifEmpty { h.ad }, imza = imza.trim()) else it }); M.mesaj("Kaydedildi") }, Modifier.align(Alignment.End)) { Text("Kaydet") }
                    }
                }
            }
            Text("+ Hesap ekle", Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), elevation = 4.dp).clickable { M.sayfa = Sayfa.HESAP_EKLE }.padding(16.dp), color = VURGU, fontWeight = FontWeight.Bold)
            val c = LocalContext.current
            var aninda by remember { mutableStateOf(Dinle.acikMi(c)) }
            var pil by remember { mutableStateOf(c.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)) }
            val pilIste = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { pil = c.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), elevation = 4.dp).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Anında bildirim", color = Look.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Sunucuya bağlı kalır; bildirim çubuğunda sessiz bir satır durur. Kapatırsan 15 dakikada bir bakılır.", color = Look.muted, fontSize = 13.sp)
                    }
                    Switch(aninda, { aninda = it; Dinle.ayarla(c, it) })
                }
                if (aninda && !pil) Text("Ekran kapalıyken de gelsin: pil kısıtlamasını kaldır ›", Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).clickable {
                    runCatching { pilIste.launch(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}"))) }
                }.padding(vertical = 8.dp), color = VURGU, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Xiaomi'de ayrıca Uygulama bilgisi sayfasında Otomatik başlatma'yı aç.", Modifier.padding(top = 4.dp), color = Look.muted, fontSize = 13.sp)
            }
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), elevation = 4.dp).padding(16.dp)) {
                var kilit by remember { mutableStateOf(UygKilit.acik(c)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Uygulama kilidi", color = Look.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Uygulamaya dönünce parmak izi ya da ekran kilidi istenir.", color = Look.muted, fontSize = 13.sp)
                    }
                    Switch(kilit, { on ->
                        if (on && !UygKilit.kullanilabilir(c)) M.mesaj("Telefonda parmak izi ya da ekran kilidi kurulu değil")
                        else { kilit = on; UygKilit.ayarla(c, on) }
                    })
                }
            }
        }
    }
    sil?.let { h -> AlertDialog(onDismissRequest = { sil = null }, title = { Text("Hesap kaldırılsın mı?") }, text = { Text("${h.adres} bu telefondan kaldırılır. E-postaların sunucuda kalır.") },
        confirmButton = { TextButton({ sil = null; M.hesapSil(h) }) { Text("Kaldır", color = KIRMIZI) } }, dismissButton = { TextButton({ sil = null }) { Text("Vazgeç") } }) }
}
