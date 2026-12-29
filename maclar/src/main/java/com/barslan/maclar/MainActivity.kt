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
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
    data class HaberS(val h: Haber) : Sayfa
    data object TarihS : Sayfa
    data object AnmaS : Sayfa
    data class KupaS(val yil: Int) : Sayfa
    data class KisiS(val q: String, val anma: Boolean) : Sayfa
    data class TffS(val l: TffLig, val grup: Int = 0) : Sayfa
    data class TffTakimS(val t: Takim) : Sayfa
    data class BMacS(val m: BMac) : Sayfa
    data class BLigS(val l: BLig) : Sayfa
    data class VLigS(val l: VLig) : Sayfa
    data class BTakimS(val t: BTakim) : Sayfa
}
object Yol {
    var spor by mutableIntStateOf(0) // SPORLAR sırası
    var sekme by mutableIntStateOf(0); val yigin = mutableStateListOf<Sayfa>()
    fun git(s: Sayfa) { if (yigin.lastOrNull() != s) yigin.add(s) }
    fun geri() { if (yigin.isNotEmpty()) yigin.removeAt(yigin.lastIndex) }
    fun mac(m: Mac) { if (m.lig?.basket != true && m.id > 0) git(Sayfa.MacS(m.id, m.ev.id, m.dep.id, m)) }
    fun takim(t0: Takim) { if (t0.id > Hesap.TAKIMSIZ) return; val t = if (t0.slug.isEmpty() && t0.id > 0) t0.copy(slug = "ek:${t0.id}") else t0; if (t.slug.isNotEmpty()) git(if (t.id < 0) Sayfa.TffTakimS(t) else Sayfa.TakimS(t)) }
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
            Tema(koyu) { var acilis by remember { mutableStateOf(true) }; if (acilis) AcilisEkrani { acilis = false } else Kok() }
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
    val renk = if (r.koyu) listOf(Color(0xFF161D25), Color(0xFF232C36), Color(0xFF323D49)) else listOf(Color.White, Color(0xFFF4F6F9)); val m = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp)
    if (sayfa != null) Serit(sayfa.ad, "", renk, !r.koyu, m, sayfa.geri, sayfa.logo, sayfa.ara && sayfa.sag != null) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (sayfa.ara) SeritDugme(Ik.ARA) { Yol.git(Sayfa.AraS) }; sayfa.sag?.invoke(this) } }
    else if (Yol.sekme > 0) { val (ad, alt, ik) = listOf(Triple("Ligler", "Puan, fikstür, krallık", Ik.KUPA), Triple("Haberler", "Türk ve Avrupa spor basını", Ik.HABER), Triple("Favoriler", "Yıldızladıkların", Ik.YILDIZ_DOLU), Triple("Ayarlar", "Görünüm ve bildirimler", Ik.AYAR))[Yol.sekme - 1]
        Serit(ad, alt, renk, !r.koyu, m, null, { SeritSimge(ik) }, Yol.sekme == 3) { if (Yol.sekme == 3) SeritDugme(Ik.ARTI) { Yol.git(Sayfa.TakimSec) }; SeritDugme(Ik.ARA) { Yol.git(Sayfa.AraS) } } }
    else Serit("Tabela", if (canli > 0) "$canli canlı maç" else if (!g.isNullOrEmpty()) "Bugün ${g.size} maç var" else "Canlı skor ve istatistik", renk, !r.koyu, m) { SeritDugme(Ik.ARA) { Yol.git(Sayfa.AraS) } } }

private val SEKME = listOf(Ik.TOP to "Maçlar", Ik.KUPA to "Ligler", Ik.HABER to "Haberler", Ik.YILDIZ to "Favoriler", Ik.AYAR to "Ayarlar")

@Composable
fun Kok() {
    val tut = rememberSaveableStateHolder(); val ust = Yol.yigin.lastOrNull()
    BackHandler(Yol.yigin.isNotEmpty() || Yol.sekme != 0) { if (Yol.yigin.isNotEmpty()) { tut.removeState("s${Yol.yigin.lastIndex}"); Yol.geri() } else Yol.sekme = 0 }
    val geri = { if (Yol.yigin.isNotEmpty()) { tut.removeState("s${Yol.yigin.lastIndex}"); Yol.geri() } }
    if (ust != null) tut.SaveableStateProvider("s${Yol.yigin.lastIndex}") {
        key(ust) {
            // Şerit her sayfada üstte sabit; içerik altında kayar
            val siyah = ust == Sayfa.AnmaS || (ust as? Sayfa.KisiS)?.anma == true
            val hal = kapakHali(); val kp = Baslik.su?.kapak?.takeIf { ust != Sayfa.AraS && !siyah }; hal.acik = kp != null
            Column(Modifier.fillMaxSize().background(if (siyah) Color.Black else Color.Transparent).statusBarsPadding().nestedScroll(hal)) { if (kp != null) KapakSeridi(Baslik.su!!, kp, hal, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp)) else if (ust != Sayfa.AraS && !siyah) TabelaSeridi(Baslik.su ?: SayfaBasligi("Tabela", geri, true, sag = null)); Box(Modifier.weight(1f)) {
                when (ust) {
                    is Sayfa.MacS -> MacEkrani(ust, geri); is Sayfa.LigS -> LigEkrani(ust, geri); is Sayfa.TakimS -> TakimEkrani(ust.takim, geri)
                    is Sayfa.OyuncuS -> OyuncuEkrani(ust, geri); Sayfa.TakimSec -> TakimSecEkrani(geri); Sayfa.AraS -> AraEkrani(geri); Sayfa.TransferS -> TransferEkrani(geri); Sayfa.TarihS -> TarihEkrani(geri); Sayfa.AnmaS -> AnmaEkrani(geri); is Sayfa.KupaS -> KupaEkrani(ust.yil, geri); is Sayfa.KisiS -> KisiEkrani(ust.q, ust.anma, geri); is Sayfa.HaberS -> HaberEkrani(ust.h, geri); is Sayfa.TffS -> TffEkrani(ust, geri); is Sayfa.TffTakimS -> TffTakimEkrani(ust.t, geri)
                    is Sayfa.BMacS -> BMacEkrani(ust.m, geri); is Sayfa.BLigS -> BLigEkrani(ust.l, geri); is Sayfa.VLigS -> VLigEkrani(ust.l, geri); is Sayfa.BTakimS -> BTakimEkrani(ust.t, geri)
                }
            } }
        }
    } else Box(Modifier.fillMaxSize()) {
        tut.SaveableStateProvider("k${Yol.sekme}") {
            Column(Modifier.fillMaxSize().statusBarsPadding()) { TabelaSeridi(); Box(Modifier.weight(1f)) { when (Yol.sekme) { 0 -> MaclarEkrani(); 1 -> LiglerEkrani(); 2 -> HaberlerEkrani(); 3 -> FavorilerEkrani(); else -> AyarlarEkrani() } } }
        }
        val r = R_; val cam = rememberSiviCam()
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(if (r.koyu) Color(0xD9222A30) else Color(0xE0FFFFFF)).padding(6.dp).siviCam(cam, Yol.sekme, r.vurgu, r.koyu)) {
            SEKME.forEachIndexed { i, (ik, ad) ->
                val s = i == Yol.sekme
                Column(Modifier.weight(1f).camYer(cam, i).clip(RoundedCornerShape(24.dp)).clickable { Yol.sekme = i }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
        Spacer(Modifier.height(10.dp))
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
        Yazi("Futbol verileri beinsports.com.tr ve tff.org'dan; basketbol nba.com, euroleague.net, championsleague.basketball, tbf.org.tr ve beinsports.com.tr'den gelir. Oyuncu bilgileri: Wikidata, Wikipedia (CC BY-SA), tff.org ve Transfermarkt'tan derlenen açık veri (Haziran 2026). Dünya Kupası tarihi: The Fjelstul World Cup Database, © Joshua C. Fjelstul, CC BY-SA 4.0 (Türkçeleştirildi) ve martj42/international_results. Spor simgeleri: Microsoft Fluent Emoji (MIT). Skorlar yaklaşık yarım dakikada bir yenilenir.", Modifier.padding(6.dp, 8.dp), r.soluk, 13.sp, satir = 12)
        Spacer(Modifier.height(130.dp))
    }
}
