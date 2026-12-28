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
    override fun newImageLoader() = coil.ImageLoader.Builder(this)
        .okHttpClient { okhttp3.OkHttpClient.Builder().addInterceptor { z -> z.proceed(z.request().newBuilder().header("User-Agent", KIMLIK).build()) }.build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("resim")).maxSizeBytes(80L shl 20).build() }.respectCacheHeaders(false).crossfade(true).build()
}

sealed interface Sayfa {
    data class MacS(val id: Int, val ev: Int, val dep: Int, val ilk: Mac? = null) : Sayfa
    data class LigS(val lig: Lig, val sekme: Int = 0) : Sayfa
    data class TakimS(val takim: Takim) : Sayfa
    data class OyuncuS(val slug: String, val ad: String) : Sayfa
    data object TakimSec : Sayfa
}
object Yol {
    var sekme by mutableIntStateOf(0); val yigin = mutableStateListOf<Sayfa>()
    fun git(s: Sayfa) { if (yigin.lastOrNull() != s) yigin.add(s) }
    fun geri() { if (yigin.isNotEmpty()) yigin.removeAt(yigin.lastIndex) }
    fun mac(m: Mac) { if (m.lig?.basket != true) git(Sayfa.MacS(m.id, m.ev.id, m.dep.id, m)) }
    fun takim(t: Takim) { if (t.slug.isNotEmpty()) git(Sayfa.TakimS(t)) }
    fun oyuncu(k: Kisi) { if (k.slug.isNotEmpty()) git(Sayfa.OyuncuS(k.slug, k.ad)) }
    fun lig(l: Lig, sekme: Int = 0) { if (l.slug.isNotEmpty()) git(Sayfa.LigS(l, sekme)) }
}

class MainActivity : ComponentActivity() {
    private val izin = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Depo.kur(this); Depo.temizle(); enableEdgeToEdge(); if (b == null) al(intent)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && Depo.favoriler.isNotEmpty() && !Depo.izinSoruldu()) izin.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val koyu = when (Depo.tema) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(koyu) { val s = if (koyu) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0); enableEdgeToEdge(s, s) }
            Tema(koyu) { Kok() }
        }
    }
    override fun onStart() { super.onStart(); Planci.simdi(this) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); al(i) }
    private fun al(i: Intent?) { i?.getIntArrayExtra("m")?.let { Yol.git(Sayfa.MacS(it[0], it[1], it[2])) } }
}

private val SEKME = listOf(Ik.TOP to "Maçlar", Ik.LIG to "Ligler", Ik.YILDIZ to "Favoriler", Ik.AYAR to "Ayarlar")

@Composable
fun Kok() {
    val tut = rememberSaveableStateHolder(); val ust = Yol.yigin.lastOrNull()
    BackHandler(Yol.yigin.isNotEmpty() || Yol.sekme != 0) { if (Yol.yigin.isNotEmpty()) { tut.removeState("s${Yol.yigin.lastIndex}"); Yol.geri() } else Yol.sekme = 0 }
    val geri = { if (Yol.yigin.isNotEmpty()) { tut.removeState("s${Yol.yigin.lastIndex}"); Yol.geri() } }
    if (ust != null) tut.SaveableStateProvider("s${Yol.yigin.lastIndex}") {
        key(ust) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                when (ust) {
                    is Sayfa.MacS -> MacEkrani(ust, geri); is Sayfa.LigS -> LigEkrani(ust, geri); is Sayfa.TakimS -> TakimEkrani(ust.takim, geri)
                    is Sayfa.OyuncuS -> OyuncuEkrani(ust, geri); Sayfa.TakimSec -> TakimSecEkrani(geri)
                }
            }
        }
    } else Box(Modifier.fillMaxSize()) {
        tut.SaveableStateProvider("k${Yol.sekme}") {
            Box(Modifier.fillMaxSize().statusBarsPadding()) { when (Yol.sekme) { 0 -> MaclarEkrani(); 1 -> LiglerEkrani(); 2 -> FavorilerEkrani(); else -> AyarlarEkrani() } }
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
            for ((k, ad, v) in listOf(Triple("bGol", "Gol", Depo.bGol), Triple("bKart", "Kırmızı kart", Depo.bKart), Triple("bBasla", "Maç başladı", Depo.bBasla), Triple("bBitti", "Maç bitti", Depo.bBitti)))
                Row(Modifier.fillMaxWidth().clickable { Depo.bildirim(k, !v); Planci.simdi(c) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Yazi(ad, Modifier.weight(1f)); Switch(v, { Depo.bildirim(k, it); Planci.simdi(c) }, colors = SwitchDefaults.colors(checkedTrackColor = r.vurgu, checkedThumbColor = r.vurguUstu))
                }
        }
        Yazi("Maç sürerken bildirim çubuğunda canlı skor da görünür.", Modifier.padding(6.dp, 10.dp), r.soluk, 13.sp, satir = 3)
        Yazi("Veriler beinsports.com.tr sitesinden gelir. Skorlar yaklaşık yarım dakikada bir yenilenir.", Modifier.padding(6.dp, 8.dp), r.soluk, 13.sp, satir = 4)
        Spacer(Modifier.height(130.dp))
    }
}
