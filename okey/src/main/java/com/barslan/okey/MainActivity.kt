package com.barslan.okey

import android.content.pm.ActivityInfo
import android.graphics.Color as AC
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Kontrol.hazirla(this)
        enableEdgeToEdge(SystemBarStyle.dark(AC.TRANSPARENT), SystemBarStyle.dark(AC.TRANSPARENT))
        setContent {
            val masa = Kontrol.ekran == Ekran.MASA && Kontrol.oyun != null
            LaunchedEffect(masa, Kontrol.tema) {
                requestedOrientation = if (masa) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                val c = WindowCompat.getInsetsController(window, window.decorView)
                c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.isAppearanceLightStatusBars = Kontrol.tema == 2; c.isAppearanceLightNavigationBars = Kontrol.tema == 2
                if (masa) { c.hide(WindowInsetsCompat.Type.systemBars()); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                else { c.show(WindowInsetsCompat.Type.systemBars()); if (Kontrol.ekran != Ekran.LOBI) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            val t = TEMALAR[Kontrol.tema]
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(t.ic, t.dis)))) {
                if (masa) MasaEkrani() else {
                    when (Kontrol.ekran) { Ekran.LOBI -> Lobi(t); Ekran.AYAR -> Ayarlar(t); Ekran.KURAL -> Kurallar(t); else -> Ana(t) }
                    Kontrol.mesaj?.let { m ->
                        LaunchedEffect(m) { delay(3500); Kontrol.mesaj = null }
                        Text(m, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF22262E)).padding(18.dp, 12.dp), color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
    override fun onStart() { super.onStart(); Kontrol.surdur() }
    override fun onStop() { super.onStop(); Kontrol.durdur() }
}

/** Seçilen oyun ayarları; son seçim hatırlanır. */
class Secim {
    private val a = Kontrol.ayar
    var yuzbir by mutableStateOf(a.getBoolean("s_101", true))
    var esli by mutableStateOf(a.getBoolean("s_esli", false))
    var el by mutableIntStateOf(a.getInt("s_el", 5))
    var katla by mutableStateOf(a.getBoolean("s_kat", false))
    var zorluk by mutableIntStateOf(a.getInt("s_zor", 1))
    fun sakla() = a.edit().putBoolean("s_101", yuzbir).putBoolean("s_esli", esli).putInt("s_el", el).putBoolean("s_kat", katla).putInt("s_zor", zorluk).apply()
}

@Composable
private fun Sayfa(t: Tema, baslik: String, geri: (() -> Unit)?, sag: @Composable () -> Unit = {}, ic: @Composable ColumnScope.() -> Unit) {
    if (geri != null) BackHandler { geri() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (geri != null) Text("‹", Modifier.clip(RoundedCornerShape(50)).clickable { geri() }.padding(horizontal = 14.dp), color = t.yazi, fontSize = 32.sp, lineHeight = 40.sp)
            Text(baslik, Modifier.weight(1f), color = t.yazi, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            sag()
        }
        ic(); Spacer(Modifier.height(24.dp))
    }
}

@Composable private fun Altbaslik(s: String, t: Tema) = Text(s, Modifier.padding(top = 16.dp, bottom = 8.dp), color = t.yazi.copy(alpha = .8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Secenek(l: List<String>, secili: Int, t: Tema, sec: (Int) -> Unit) {
    val cam = rememberSiviCam()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(t.dugme).padding(4.dp).siviCam(cam, secili, t.vurgu, t.yazi.red > .5f)) {
        l.forEachIndexed { i, s -> Text(s, Modifier.weight(1f).camYer(cam, i).clip(RoundedCornerShape(50)).clickable { sec(i) }.padding(vertical = 11.dp), color = if (i == secili) t.vurgu else t.yazi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1) }
    }
}

@Composable
private fun Kart(ad: String, acik: String, taslar: List<Int>, secili: Boolean, t: Tema, bas: () -> Unit) {
    val en = with(LocalDensity.current) { 34.dp.roundToPx() }
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(26.dp)).background(t.dugme).border(if (secili) 2.dp else 1.dp, if (secili) t.vurgu else t.dugmeCizgi, RoundedCornerShape(26.dp)).clickable { bas() }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(ad, color = t.yazi, fontSize = 21.sp, fontWeight = FontWeight.Bold); Text(acik, Modifier.padding(top = 4.dp, end = 8.dp), color = t.yazi.copy(alpha = .8f), fontSize = 14.sp, lineHeight = 19.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { taslar.forEach { Image(TasResim.al(it, en).asImageBitmap(), null) } }
    }
}

@Composable
private fun Buyuk(s: String, t: Tema, ana: Boolean = true, bas: () -> Unit) = Text(s, Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(50)).background(if (ana) t.vurgu else t.dugme).clickable { bas() }.padding(vertical = 16.dp), color = if (ana) t.vurguYazi else t.yazi, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

@Composable
private fun OyunSecimi(s: Secim, t: Tema) {
    Kart("101 Okey", "21 taş, 101 ile açılır", listOf(0, 22, 26), s.yuzbir, t) { s.yuzbir = true; s.sakla() }
    Kart("Okey", "14 taş, 20 puandan düşer", listOf(43, 44, 104), !s.yuzbir, t) { s.yuzbir = false; s.sakla() }
    Altbaslik("Nasıl?", t); Secenek(listOf("Tekli", "Eşli"), if (s.esli) 1 else 0, t) { s.esli = it == 1; s.sakla() }
    if (s.yuzbir) {
        val el = listOf(3, 5, 7, 11)
        Altbaslik("Kaç el?", t); Secenek(el.map { "$it" }, el.indexOf(s.el), t) { s.el = el[it]; s.sakla() }
        Altbaslik("Açma sınırı", t); Secenek(listOf("Hep 101", "Katlamalı"), if (s.katla) 1 else 0, t) { s.katla = it == 1; s.sakla() }
    }
    Altbaslik("Bilgisayar", t); Secenek(listOf("Kolay", "Orta", "Zor"), s.zorluk, t) { s.zorluk = it; s.sakla() }
}

@Composable
private fun Ana(t: Tema) {
    val s = remember { Secim() }
    val c = LocalContext.current
    Sayfa(t, "Okey", null, { Text("Ayarlar", Modifier.clip(RoundedCornerShape(50)).background(t.dugme).clickable { Kontrol.ekran = Ekran.AYAR }.padding(16.dp, 9.dp), color = t.yazi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }) {
        Kontrol.yarim?.let { y ->
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(22.dp)).background(t.vurgu).clickable { Kontrol.devam() }.padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Yarım kalan oyun: $y", Modifier.weight(1f), color = t.vurguYazi, fontSize = 15.sp); Text("Devam et", color = t.vurguYazi, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        OyunSecimi(s, t)
        Buyuk("Oyuna başla", t) { Kontrol.yeniYerel(s.yuzbir, s.esli, s.el, s.katla, s.zorluk) }
        Buyuk("Aynı Wi-Fi'da oyna", t, false) { Kontrol.ekran = Ekran.LOBI; Ag.ara(c) }
        Text("Nasıl oynanır?", Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).clip(RoundedCornerShape(50)).clickable { Kontrol.ekran = Ekran.KURAL }.padding(16.dp, 10.dp), color = t.yazi, fontSize = 15.sp)
    }
}

@Composable
private fun Yazi(deger: String, ipucu: String, t: Tema, sayi: Boolean = false, degis: (String) -> Unit) {
    BasicTextField(deger, degis, Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(t.dugme).padding(18.dp, 15.dp), singleLine = true, textStyle = TextStyle(color = t.yazi, fontSize = 16.sp), cursorBrush = SolidColor(t.yazi),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (sayi) androidx.compose.ui.text.input.KeyboardType.Uri else androidx.compose.ui.text.input.KeyboardType.Text),
        decorationBox = { i -> if (deger.isEmpty()) Text(ipucu, color = t.yazi.copy(alpha = .5f), fontSize = 16.sp); i() })
}

@Composable
private fun Lobi(t: Tema) {
    val c = LocalContext.current
    val s = remember { Secim() }
    var adr by remember { mutableStateOf("") }
    val cik = { Kontrol.cik() }
    if (Kontrol.mod == Mod.EV) Sayfa(t, "Masan", cik) {
        Text("Diğer telefonda Okey › Aynı Wi-Fi'da oyna'yı aç, masan orada görünür.", color = t.yazi, fontSize = 15.sp, lineHeight = 21.sp)
        if (Ag.adres.isNotEmpty()) Text("Görünmezse şu adresi yazsın: ${Ag.adres}", Modifier.padding(top = 6.dp), color = t.yazi.copy(alpha = .8f), fontSize = 14.sp)
        Altbaslik("Masadakiler", t)
        Ag.lobi.forEach { Text(it, Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(16.dp)).background(t.dugme).padding(16.dp, 12.dp), color = t.yazi, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
        Text(if (Ag.lobi.size < 2) "Bekleniyor…" else "Boş yerlere bilgisayar oturur.", color = t.yazi.copy(alpha = .75f), fontSize = 13.sp)
        Spacer(Modifier.height(16.dp)); OyunSecimi(s, t)
        Buyuk("Oyuna başla", t) { if (Ag.lobi.size < 2) Kontrol.soyle("Önce diğer telefon katılsın") else Ag.baslat(s.yuzbir, s.esli, s.el, s.katla, s.zorluk) }
    } else if (Ag.bagli) Sayfa(t, "Masadasın", cik) {
        Text("Masayı kuran oyunu başlatınca kendiliğinden açılır.", color = t.yazi, fontSize = 15.sp, lineHeight = 21.sp)
        Altbaslik("Masadakiler", t)
        Ag.lobi.forEach { Text(it, Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(16.dp)).background(t.dugme).padding(16.dp, 12.dp), color = t.yazi, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
    } else Sayfa(t, "Aynı Wi-Fi", cik) {
        Altbaslik("Masada görünecek adın", t); Yazi(Kontrol.ad, "Adın", t) { Kontrol.ad = it.take(14); Kontrol.ayar.edit().putString("ad", Kontrol.ad).apply() }
        Buyuk("Masa kur", t) { Ag.kur(c) }
        Altbaslik("Bulunan masalar", t)
        if (Ag.bulunan.isEmpty()) Text("Aranıyor… Önce diğer telefonda masa kurulmalı.", color = t.yazi.copy(alpha = .75f), fontSize = 14.sp)
        Ag.bulunan.forEach { m -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(t.dugme).clickable { Ag.katil(m.ip, m.kapi) }.padding(18.dp, 15.dp)) { Text(m.ad, Modifier.weight(1f), color = t.yazi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text("Katıl", color = t.vurgu, fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
        Altbaslik("Masa görünmüyorsa", t); Yazi(adr, "Adres, örnek 192.168.1.20", t, true) { adr = it }
        Buyuk(if (Ag.baglaniyor) "Bağlanıyor…" else "Adresle katıl", t, false) { Ag.katil(adr) }
    }
}

@Composable
private fun Ayarlar(t: Tema) = Sayfa(t, "Ayarlar", { Kontrol.ekran = Ekran.ANA }) {
    val e = Kontrol.ayar
    Altbaslik("Masa", t); Secenek(TEMALAR.map { it.ad }, Kontrol.tema, t) { Kontrol.tema = it; e.edit().putInt("tema", it).apply() }
    Altbaslik("Bilgisayarın hızı", t); Secenek(listOf("Yavaş", "Normal", "Hızlı"), Kontrol.hiz, t) { Kontrol.hiz = it; e.edit().putInt("hiz", it).apply() }
    Altbaslik("Taş sesi", t); Secenek(listOf("Kapalı", "Açık"), if (Kontrol.sesli) 1 else 0, t) { Kontrol.sesli = it == 1; e.edit().putBoolean("ses", it == 1).apply(); Kontrol.cal(0) }
    Altbaslik("Titreşim", t); Secenek(listOf("Kapalı", "Açık"), if (Kontrol.titrek) 1 else 0, t) { Kontrol.titrek = it == 1; e.edit().putBoolean("titre", it == 1).apply(); Kontrol.titre() }
    Altbaslik("101: işlek taşı kendisi eklesin", t); Secenek(listOf("Kapalı", "Açık"), if (Kontrol.oto) 1 else 0, t) { Kontrol.oto = it == 1; e.edit().putBoolean("oto", it == 1).apply(); Kontrol.titre() }
    Altbaslik("Adın", t); Yazi(Kontrol.ad, "Adın", t) { Kontrol.ad = it.take(14); e.edit().putString("ad", Kontrol.ad).apply() }
    Altbaslik("İstatistik", t)
    Kontrol.istatistik
    for ((k, a) in listOf("101" to "101 Okey", "okey" to "Okey")) Text("$a: ${e.getInt("oynanan_$k", 0)} oyun, ${e.getInt("kazanilan_$k", 0)} galibiyet", Modifier.padding(vertical = 3.dp), color = t.yazi, fontSize = 15.sp)
}

@Composable
private fun Kurallar(t: Tema) = Sayfa(t, "Nasıl oynanır?", { Kontrol.ekran = Ekran.ANA }) {
    val b = listOf(
        "Masada" to "Sıran gelince ortadan ya da soldakinin attığından bir taş çek: dokun ya da ıstakana sürükle. Sonra bir taşını sağdaki boş yere sürükleyip at. Taşa dokunup sonra yere dokunmak da olur.",
        "Okey" to "Göstergenin bir büyüğü okeydir ve her taşın yerine geçer; elinde ve yerde ters durur, arkası altın rengidir. Yıldızlı sahte okey, okeyin kendi değerini taşır.",
        "Normal okey" to "Bütün taşların seri (aynı renk, ardışık) ya da grup (aynı sayı, farklı renk) olunca ya da yedi çift yapınca “Eli bitir” yanar. 12-13-1 geçerlidir. Biten herkesten 2 puan düşürür; okey atarak ya da çiftten bitince 4, ikisi birden 8. Göstergeyi ilk sırasında gösteren rakiplerden 1 puan düşürür. Biri sıfıra inince oyun biter, en çok puanı kalan kazanır.",
        "101" to "Perlerinin toplamı 101 olunca ya da 5 çiftin olunca elini açarsın. Açtıktan sonra yerdeki perlere taş işlersin; işlenebilen taşların köşesinde yeşil artı görünür ve sıran gelince kendiliğinden yerine gider (Ayarlar'dan kapatılır); ıstakanda per oluşturan taşlar yerinde kalır. Yerdeki bir perde okey, sendeki taşın yerini tutuyorsa o taşta turuncu artı çıkar: taşı o pere sürükle, okey eline gelsin. Üç taşlı grupta okeyin rengi belli olmadığı için önce eksik renk işlenir; grup dört olunca kalan renkle okey alınır. Biri çiftle açtıysa, sen seriyle açmış olsan da ıstakanda yan yana dizdiğin çiftleri “Çift işle” ile onun önüne koyabilirsin. Bir sırada aynı pere en çok 2 taş işleyebilirsin, devamı için sıranın yeniden gelmesini beklersin. Soldan taş almak için elini açmış olman gerekir; aldığın taşı kullanırsın ya da geri koyarsın. Ortadaki taş bitince atılanlar karıştırılıp yeniden konur, el biri bitirene kadar sürer. 12-13-1 geçersizdir.",
        "101 puanları" to "Biten −101 alır. Açanlara elinde kalan taşların toplamı, açmayanlara 202 yazılır. Çift açana kalan taşlar iki katıdır. Okey atarak, çiftten ya da elden bitmek hepsini ikiye katlar. Eldeki okey 101 sayılır. Okey ya da işlek taş atmak 101 cezadır. En az puan kazanır.",
        "Eşli" to "Karşındaki eşindir, puanlar birlikte sayılır. Eşin bitince sana puan yazılmaz.")
    for ((x, y) in b) { Altbaslik(x, t); Text(y, color = t.yazi, fontSize = 15.sp, lineHeight = 22.sp) }
}
