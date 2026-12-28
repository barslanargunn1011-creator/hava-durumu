package com.barslan.iptv

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val izin = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); if (intent.hasExtra("tv")) Merkez.tvYap(intent.getStringExtra("tv") == "1")
        Pencere.etkinlik = this; Hatirlat.kanal(this); enableEdgeToEdge(); Ag.komut = Motor::komut
        setContent { val sis = isSystemInDarkTheme(); Merkez.surum; val koyu = TV || when (Merkez.yerel("tema", "0")) { "1" -> false; "2" -> true; else -> sis }
            SideEffect { if (Renk.koyu != koyu) Renk.koyu = koyu }
            LaunchedEffect(koyu, Motor.acik) { val s = if (koyu || Motor.acik) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0); enableEdgeToEdge(s, s) }
            MaterialTheme(if (koyu) darkColorScheme(primary = Renk.vurgu) else lightColorScheme(primary = Renk.vurgu)) { Kok() } }
        if (Build.VERSION.SDK_INT >= 33 && !TV) izin.launch(Manifest.permission.POST_NOTIFICATIONS)
        Merkez.gerekeniYenile(); Hatirlat.kur(this); EsitIs.kur(this)
        if (savedInstanceState == null && Merkez.ayar("sonkanal", "0") == "1" && Motor.oge == null && intent.data == null && !intent.hasExtra("ac")) Merkez.sonlar().firstOrNull { it.oge.tur == CANLI }?.let { Motor.oynat(it.oge) }
        isle(intent)
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); isle(i) }
    private fun isle(i: Intent) {
        if (i.getBooleanExtra("oynatici", false) && Motor.oge != null) Motor.acik = true
        i.getStringExtra("ac")?.let { k -> i.removeExtra("ac"); Merkez.havuz.execute { (Merkez.kat.bul(k) ?: Merkez.favoriler().firstOrNull { it.anahtar == k })?.let { o -> Merkez.ana.post { if (o.tur == CANLI) Motor.oynat(o, Merkez.favoriler(CANLI).takeIf { f -> f.any { it.anahtar == o.anahtar } }) } } } }
        i.data?.let { u -> if (u.scheme == "bariptv") kareIsle(u.toString()) { _, s -> Merkez.ileti(s) } else if (u.scheme == "http" || u.scheme == "https") { i.data = null; Merkez.kaynakEkle(Kaynak(Merkez.yeniId(), u.host.orEmpty(), "m3u", u.toString())) { Merkez.ileti(it ?: "Liste eklendi") } } }
    }
    override fun onStart() { super.onStart(); Ag.baslat() }
    override fun onStop() { super.onStop(); Ag.birak(); if (TV) Motor.kapat() else if (!isInPictureInPictureMode && Merkez.ayar("arka", "1") != "1") Motor.oynatici?.pause(); Motor.kaydet() }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (Build.VERSION.SDK_INT < 31 && Pencere.istenir()) Pencere.gir() }
    override fun onPictureInPictureModeChanged(b: Boolean, c: Configuration) { super.onPictureInPictureModeChanged(b, c); Pencere.acik = b; if (!b && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) Motor.kapat() }
    override fun onDestroy() { if (Pencere.etkinlik === this) Pencere.etkinlik = null; super.onDestroy() }
}

private val SEKME = listOf("Ana sayfa" to Icons.Outlined.Home, "Canlı" to Icons.Outlined.LiveTv, "Filmler" to Icons.Outlined.Movie, "Diziler" to Icons.Outlined.VideoLibrary, "Ara" to Icons.Outlined.Search, "Ayarlar" to Icons.Outlined.Settings)
/** Yalnızca TV'nin yan menüsünde. */
private val TV_SEKME = SEKME.dropLast(1) + listOf("Ayarlar" to Icons.Outlined.Settings, "Yayın akışı" to Icons.Outlined.CalendarViewWeek, "Kitaplığım" to Icons.Outlined.Folder)

private data class Sayfa(val ust: Ekran?, val rehber: Boolean, val sek: Int) { val anahtar get() = ust?.ad ?: if (rehber) "rehber" else "s$sek" }

@Composable
fun Kok() {
    var sek by rememberSaveable { mutableIntStateOf(0) }; val yigin = remember { mutableStateListOf<Pair<Ekran, String?>>() }; val tut = rememberSaveableStateHolder(); var rehber by rememberSaveable { mutableStateOf(false) }
    val git: (Ekran) -> Unit = { e -> if (yigin.lastOrNull()?.first != e) { yigin.add(e to Odak.son) }; if (Motor.acik) Motor.acik = false }
    val geri: () -> Unit = { yigin.removeLastOrNull()?.let { (e, o) -> tut.removeState(e.ad); Odak.istek = o } }
    var oncekiOdak by remember { mutableStateOf<String?>(null) }; LaunchedEffect(Motor.acik) { if (Motor.acik) oncekiOdak = Odak.son else if (oncekiOdak != null) { Odak.istek = oncekiOdak; oncekiOdak = null } }
    val u = Hatirlat.uyari; LaunchedEffect(u) { if (u != null) { delay(15_000); Hatirlat.uyari = null } }
    Box(Modifier.fillMaxSize().background(Renk.sayfa)) {
        if (!(Motor.acik && Motor.oge != null)) {
            BackHandler(yigin.isNotEmpty() || rehber || sek != 0) { if (yigin.isNotEmpty()) geri() else if (rehber) rehber = false else sek = 0 }
            val ust = yigin.lastOrNull()?.first; val tam = ust is Coklu
            Row(Modifier.fillMaxSize()) {
                if (TV && ust == null) YanMenu(sek) { sek = it; rehber = false }
                val m = Modifier.weight(1f).fillMaxHeight().then(if (tam || ust is Detay) Modifier else Modifier.statusBarsPadding())
                val hedef = Sayfa(ust, rehber, sek)
                val ciz: @Composable (Sayfa) -> Unit = { h -> tut.SaveableStateProvider(h.anahtar) { when (val ust = h.ust) {
                    null -> if (h.rehber) RehberSayfa(git) { rehber = false } else when (h.sek) { 0 -> AnaSayfa(git) { sek = it }; 1 -> CanliSayfa(git) { if (TV) sek = 6 else rehber = true }; 2 -> ArsivSayfa(FILM, git); 3 -> ArsivSayfa(DIZI, git); 4 -> AraSayfa(git); 6 -> RehberSayfa(git, null); 7 -> KutuphaneSayfa(git, null); else -> AyarlarSayfa(git) }
                    is Detay -> DetaySayfa(ust.o, git, geri); is Akis -> AkisSayfa(ust.o, geri); KaynakEkle -> KaynakEkleSayfa(geri); Esles -> EslesSayfa(geri); Kumanda -> KumandaSayfa(git, geri); Coklu -> CokluSayfa(geri); Kutuphane -> KutuphaneSayfa(git, geri); SuAn -> SuAnSayfa(git, geri); is Oyuncu -> OyuncuSayfa(ust.kisi, git, geri); is Grupla -> GruplaSayfa(ust.tur, geri) } } }
                if (TV) Box(m) { ciz(hedef) } else androidx.compose.animation.AnimatedContent(hedef, m, { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) }, label = "sayfa", contentKey = { it.anahtar }) { ciz(it) }
            }
            if (!TV && !tam) Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { MiniOynatici(Modifier); if (ust == null) AltMenu(if (rehber) 1 else sek) { sek = it; rehber = false } }
        } else OynaticiEkran(git)
        if (u != null && !Pencere.acik) Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp).widthIn(max = 520.dp).shadow(16.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp)).background(Renk.panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(28.dp), tint = Renk.sari); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Yazi1(u.p.ad, 16.sp, kalin = FontWeight.Bold, satir = 1); Yazi1("${Merkez.ad(u.oge)} · ${saat(u.p.bas)}", 13.sp, Renk.soluk, satir = 1) }; Dugme("Aç", dolu = true, ilk = true) { Hatirlat.uyari = null; Motor.oynat(u.oge) } }
        MenuKat(); YeniGrupPaneli()
    }
}

@Composable
private fun AltMenu(sek: Int, sec: (Int) -> Unit) { val cam = rememberSiviCam(); Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().shadow(14.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp)).background(Renk.panel.copy(alpha = 0.97f)).border(1.dp, Renk.kenar, RoundedCornerShape(30.dp)).padding(5.dp).siviCam(cam, sek, Renk.vurgu, Renk.koyu)) {
    SEKME.forEachIndexed { i, (a, ik) -> Column(Modifier.weight(1f).camYer(cam, i).clip(RoundedCornerShape(25.dp)).clickable { sec(i) }.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(ik, null, Modifier.size(25.dp), tint = if (i == sek) Renk.vurgu else Renk.yazi); Yazi1(if (i == 0) "Ana" else a, 11.sp, if (i == sek) Renk.vurgu else Renk.yazi, if (i == sek) FontWeight.Bold else FontWeight.Medium, satir = 1) } } } }

/** TV yan menüsü: odak içerikteyken yalnız ikonlar, menüye gelince adlarıyla açılır ve içeriğin üstüne taşar. */
@Composable
private fun YanMenu(sek: Int, sec: (Int) -> Unit) { val sira = listOf(0, 1, 6, 2, 3, 4, 7, 5); var acik by remember { mutableStateOf(false) }; val en by androidx.compose.animation.core.animateDpAsState(if (acik) 190.dp else 64.dp, label = "en")
    Box(Modifier.width(92.dp).fillMaxHeight().zIndex(2f)) {
        Column(Modifier.wrapContentWidth(Alignment.Start, true).padding(start = 18.dp, top = 22.dp, bottom = 22.dp).requiredWidth(en).fillMaxHeight().onFocusChanged { acik = it.hasFocus }.shadow(if (acik) 20.dp else 0.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(if (acik) Renk.panel else Color(0xFF1B2138)).border(1.dp, Renk.kenar, RoundedCornerShape(28.dp)).padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_koyu_foreground), null, Modifier.requiredSize(46.dp).scale(1.35f)); if (acik) Yazi1(AD, 17.sp, kalin = FontWeight.Bold, m = Modifier.padding(start = 8.dp), satir = 1) }
            sira.forEach { i -> val (a, ik) = TV_SEKME[i]; Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(19.dp), if (i == sek) Renk.dolu else Color.Transparent, "m$i", ilk = i == sek && Odak.son == null, buyume = 1.02f, tik = { sec(i) }) { Row(Modifier.padding(horizontal = 11.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(ik, a, Modifier.requiredSize(24.dp), tint = Color.White); if (acik) Yazi1(a, 15.sp, Color.White, if (i == sek) FontWeight.SemiBold else FontWeight.Normal, Modifier.padding(start = 12.dp), 1) } } }
            Spacer(Modifier.weight(1f)); if (Ag.esler.isNotEmpty()) Row(Modifier.padding(start = 13.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.PhoneAndroid, "Telefon bağlı", Modifier.requiredSize(18.dp), tint = Renk.canliYesil); if (acik) Yazi1("Telefon bağlı", 12.sp, Renk.soluk, m = Modifier.padding(start = 6.dp), satir = 1) } } } }
