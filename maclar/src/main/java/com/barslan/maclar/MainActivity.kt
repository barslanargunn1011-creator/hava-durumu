package com.barslan.maclar

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Logolar ve fotoğraflar telefonda saklanır; her açılışta yeniden inmez. */
class Uygulama : Application(), coil.ImageLoaderFactory {
    override fun newImageLoader() = coil.ImageLoader.Builder(this).components { add(coil.decode.SvgDecoder.Factory()) }
        .okHttpClient { okhttp3.OkHttpClient.Builder().addInterceptor { z -> z.proceed(z.request().newBuilder().header("User-Agent", KIMLIK).build()) }.build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("resim")).maxSizeBytes(80L shl 20).build() }.respectCacheHeaders(false).crossfade(true).build()
}

sealed interface Sayfa {
    data class MacS(val id: Int, val ev: Int, val dep: Int, val ilk: Mac? = null) : Sayfa
    data class LigS(val lig: Lig, val sekme: Int = 0) : Sayfa
    data class TakimS(val takim: Takim) : Sayfa
    data class OyuncuS(val slug: String, val ad: String) : Sayfa
    data object TakimSec : Sayfa
    data object AraS : Sayfa
    data object TransferS : Sayfa
    data class TffS(val l: TffLig, val grup: Int = 0) : Sayfa
    data class TffTakimS(val t: Takim) : Sayfa
    data class BMacS(val m: BMac) : Sayfa
    data class BLigS(val l: BLig) : Sayfa
    data class BTakimS(val t: BTakim) : Sayfa
}
object Yol {
    var spor by mutableIntStateOf(0) // 0 futbol, 1 basketbol
    var sekme by mutableIntStateOf(0); val yigin = mutableStateListOf<Sayfa>()
    fun git(s: Sayfa) { if (yigin.lastOrNull() != s) yigin.add(s) }
    fun geri() { if (yigin.isNotEmpty()) yigin.removeAt(yigin.lastIndex) }
    fun mac(m: Mac) { if (m.lig?.basket != true) git(Sayfa.MacS(m.id, m.ev.id, m.dep.id, m)) }
    fun takim(t: Takim) { if (t.slug.isNotEmpty()) git(if (t.id < 0) Sayfa.TffTakimS(t) else Sayfa.TakimS(t)) }
    fun oyuncu(k: Kisi) { if (k.slug.isNotEmpty()) git(Sayfa.OyuncuS(k.slug, k.ad)) }
    fun lig(l: Lig, sekme: Int = 0) { if (l.slug.startsWith("tff:")) { val p = l.slug.split(":"); TFF_LIGLER.firstOrNull { it.sayfa == p[1].toInt() }?.let { git(Sayfa.TffS(it, p[2].toInt())) } } else if (l.slug.isNotEmpty()) git(Sayfa.LigS(l, sekme)) }
}

class MainActivity : ComponentActivity() {
    private val izin = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Depo.kur(this); Depo.temizle(); enableEdgeToEdge(); if (b == null) al(intent)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && Depo.favoriler.isNotEmpty() && !Depo.izinSoruldu()) izin.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val koyu = when (Depo.tema) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(koyu) { val s = if (koyu) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0); enableEdgeToEdge(s, s) }
            LaunchedEffect(Unit) { Dizin.baslat() }
            Tema(koyu) { Kok() }
        }
    }
    override fun onStart() { super.onStart(); Planci.simdi(this) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); al(i) }
    private fun al(i: Intent?) {
        i?.getStringExtra("b")?.let { k -> Yol.spor = 1; Yol.sekme = 0; Depo.bMacOku(k)?.let { Yol.git(Sayfa.BMacS(it)) } }
        i?.getIntArrayExtra("m")?.let { Yol.git(Sayfa.MacS(it[0], it[1], it[2], i.getStringExtra("t")?.let { s -> Tff.bos(it[0], s) })) } }
}

@Composable
private fun TabelaSeridi(sayfa: SayfaBasligi? = null) { val r = R_; val g = Gun.veri?.takeIf { it.first == gunBasi(System.currentTimeMillis()) }?.second?.flatMap { it.maclar }; val canli = g?.count { it.canli } ?: 0
    val renk = if (r.koyu) listOf(Color(0xFF0E5A34), Color(0xFF17824B), Color(0xFF24B566)) else listOf(Color(0xFFC40E28), Color(0xFFE30B2C), Color(0xFFFF5A50)); val m = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp)
    if (sayfa != null) Serit(sayfa.ad, "", renk, Color(0xFF12161B), m, sayfa.geri) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (sayfa.ara) SeritDugme(Ik.ARA) { Yol.git(Sayfa.AraS) }; sayfa.sag(this) } }
    else Serit("Tabela", if (canli > 0) "$canli canlı maç" else if (!g.isNullOrEmpty()) "Bugün ${g.size} maç var" else "Canlı skor ve istatistik", renk, Color(0xFF12161B), m) { SeritDugme(Ik.ARA) { Yol.git(Sayfa.AraS) } } }

private val SEKME = listOf(Ik.TOP to "Maçlar", Ik.LIG to "Ligler", Ik.YILDIZ to "Favoriler", Ik.AYAR to "Ayarlar")

@Composable
fun Kok() {
    val tut = rememberSaveableStateHolder(); val ust = Yol.yigin.lastOrNull()
    BackHandler(Yol.yigin.isNotEmpty() || Yol.sekme != 0) { if (Yol.yigin.isNotEmpty()) { tut.removeState("s${Yol.yigin.lastIndex}"); Yol.geri() } else Yol.sekme = 0 }
    val geri = { if (Yol.yigin.isNotEmpty()) { tut.removeState("s${Yol.yigin.lastIndex}"); Yol.geri() } }
    if (ust != null) tut.SaveableStateProvider("s${Yol.yigin.lastIndex}") {
        key(ust) {
            // Şerit her sayfada üstte sabit; içerik altında kayar
            Column(Modifier.fillMaxSize().statusBarsPadding()) { TabelaSeridi(Baslik.su ?: SayfaBasligi("Tabela", geri, true) {}); Box(Modifier.weight(1f)) {
                when (ust) {
                    is Sayfa.MacS -> MacEkrani(ust, geri); is Sayfa.LigS -> LigEkrani(ust, geri); is Sayfa.TakimS -> TakimEkrani(ust.takim, geri)
                    is Sayfa.OyuncuS -> OyuncuEkrani(ust, geri); Sayfa.TakimSec -> TakimSecEkrani(geri); Sayfa.AraS -> AraEkrani(geri); Sayfa.TransferS -> TransferEkrani(geri); is Sayfa.TffS -> TffEkrani(ust, geri); is Sayfa.TffTakimS -> TffTakimEkrani(ust.t, geri)
                    is Sayfa.BMacS -> BMacEkrani(ust.m, geri); is Sayfa.BLigS -> BLigEkrani(ust.l, geri); is Sayfa.BTakimS -> BTakimEkrani(ust.t, geri)
                }
            } }
        }
    } else Box(Modifier.fillMaxSize()) {
        tut.SaveableStateProvider("k${Yol.sekme}") {
            Column(Modifier.fillMaxSize().statusBarsPadding()) { TabelaSeridi(); Box(Modifier.weight(1f)) { when (Yol.sekme) { 0 -> MaclarEkrani(); 1 -> LiglerEkrani(); 2 -> FavorilerEkrani(); else -> AyarlarEkrani() } } }
        }
        val r = R_
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(if (r.koyu) Color(0xF5222A30) else Color(0xF7FFFFFF)).padding(6.dp)) {
            SEKME.forEachIndexed { i, (ik, ad) ->
                val s = i == Yol.sekme
                Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (s) r.vurgu.copy(alpha = .14f) else Color.Transparent).clickable { Yol.sekme = i }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Ikon(ik, if (s) r.vurgu else r.soluk); Yazi(ad, Modifier.padding(top = 2.dp), if (s) r.vurgu else r.soluk, 11.sp, FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AyarlarEkrani() {
    val r = R_; val c = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Yazi("Ayarlar", Modifier.padding(start = 4.dp, top = 12.dp, bottom = 14.dp), boy = 27.sp, kalin = FontWeight.ExtraBold)
        Yazi("Görünüm", Modifier.padding(start = 6.dp, bottom = 8.dp), r.soluk, 13.sp, FontWeight.SemiBold)
        Sekmeler(listOf("Telefona göre", "Açık", "Koyu"), Depo.tema) { Depo.temaSec(it) }
        Yazi("Favori takımların bildirimleri", Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp), r.soluk, 13.sp, FontWeight.SemiBold)
        Column(Modifier.kart(r).padding(horizontal = 16.dp, vertical = 4.dp)) {
            for ((k, ad, v) in listOf(Triple("bGol", "Gol ve çeyrek sonu", Depo.bGol), Triple("bKart", "Kırmızı kart", Depo.bKart), Triple("bBasla", "Maç başladı", Depo.bBasla), Triple("bBitti", "Maç bitti", Depo.bBitti)))
                Row(Modifier.fillMaxWidth().clickable { Depo.bildirim(k, !v); Planci.simdi(c) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Yazi(ad, Modifier.weight(1f)); Switch(v, { Depo.bildirim(k, it); Planci.simdi(c) }, colors = SwitchDefaults.colors(checkedTrackColor = r.vurgu, checkedThumbColor = r.vurguUstu))
                }
        }
        Yazi("Maç sürerken bildirim çubuğunda canlı skor da görünür.", Modifier.padding(6.dp, 10.dp), r.soluk, 13.sp, satir = 3)
        Yazi("Ek istatistik: Football API anahtarı", Modifier.padding(start = 6.dp, top = 14.dp, bottom = 8.dp), r.soluk, 13.sp, FontWeight.SemiBold)
        var anahtar by remember { mutableStateOf(Depo.ekAnahtar) }
        Column(Modifier.kart(r).padding(16.dp, 12.dp)) {
            androidx.compose.foundation.text.BasicTextField(anahtar, { anahtar = it }, Modifier.fillMaxWidth().padding(vertical = 6.dp), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(r.yazi, 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(r.vurgu),
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                decorationBox = { ic -> Box { if (anahtar.isEmpty()) Yazi("Anahtarı buraya yapıştır", renk = r.soluk); ic() } })
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Yazi(if (Depo.ekAnahtar.isEmpty()) "Anahtar yok" else if (Depo.ekKredi >= 0) "Kalan kredi: ${Depo.ekKredi}" else "Kayıtlı", Modifier.weight(1f), r.soluk, 13.sp)
                if (Depo.ekAnahtar.isNotEmpty()) Yazi("Sil", Modifier.clip(RoundedCornerShape(12.dp)).clickable { anahtar = ""; Depo.ekAnahtarYaz("") }.padding(14.dp, 8.dp), r.kirmizi, 14.sp, FontWeight.Bold)
                if (anahtar.trim() != Depo.ekAnahtar) Yazi("Kaydet", Modifier.clip(RoundedCornerShape(12.dp)).background(r.vurgu).clickable { Depo.ekAnahtarYaz(anahtar) }.padding(14.dp, 8.dp), r.vurguUstu, 14.sp, FontWeight.Bold)
            }
        }
        Yazi("Yalnızca beIN'de istatistiği olmayan bir maçın İstatistik sekmesini açınca kullanılır; maç başına en fazla 2 kredi gider. Anahtar telefonunda durur, yalnızca live-football-api.com'a gönderilir.", Modifier.padding(6.dp, 8.dp), r.soluk, 13.sp, satir = 5)
        Yazi("Futbol verileri beinsports.com.tr ve tff.org'dan; basketbol nba.com, euroleague.net, championsleague.basketball, tbf.org.tr ve beinsports.com.tr'den gelir. Oyuncu bilgileri: Wikidata, tff.org ve Transfermarkt'tan derlenen açık veri (Haziran 2026). Skorlar yaklaşık yarım dakikada bir yenilenir.", Modifier.padding(6.dp, 8.dp), r.soluk, 13.sp, satir = 8)
        Spacer(Modifier.height(130.dp))
    }
}
