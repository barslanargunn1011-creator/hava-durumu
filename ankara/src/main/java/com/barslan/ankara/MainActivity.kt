package com.barslan.ankara

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.core.view.WindowCompat
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val RENK = Color(0xFFE0304E)
fun hatRengi(h: String) = when { !rayli(h) -> RENK; h[0] == 'A' -> Color(0xFF2E9E5B); h[0] == 'B' -> Color(0xFFE07B1A); h.startsWith("M4") -> Color(0xFF8E5CF6); else -> Color(0xFF2F6FE0) }

/** Üstte açılan sayfalar. */
sealed interface Sayfa {
    data class DurakS(val d: Durak) : Sayfa
    data class HatS(val kod: String, val ad: String, val durak: String?) : Sayfa
    data class HaritaS(val durak: String?) : Sayfa
    data object AyarS : Sayfa
    data object KartS : Sayfa
    data object DuyuruS : Sayfa
    data object WidgetS : Sayfa
    data class UcretS(val aktarma: Int) : Sayfa
    data class YolS(val s: Secenek, val bas: Yer, val son: Yer) : Sayfa
}

/** Rota ekranının hali; sekme değişince kaybolmaz. */
class Rota {
    /** null: bulunduğum yer */
    var bas by mutableStateOf<Yer?>(null)
    var son by mutableStateOf<Yer?>(null)
    /** null: şimdi */
    var zaman by mutableStateOf<Int?>(null)
    var tur by mutableIntStateOf(0)
    var sonuc by mutableStateOf<Sonuc?>(null)
    var hata by mutableStateOf<String?>(null)
    var araniyor by mutableStateOf(false)
    var gercekBas by mutableStateOf<Yer?>(null)
    /** Haritada gösterilen seçenek; null: ilki. */
    var secili by mutableStateOf<String?>(null)
    /** Adımları açık olan seçenek. */
    var acik by mutableStateOf<String?>(null)
}

/** Açık sayfalar; tema değişimi gibi ekranın yeniden kurulduğu durumlarda kaybolmaz. */
class Durum : ViewModel() {
    val gelen = mutableStateOf<Uri?>(null)
    /** 0: ana sayfa, 1: favoriler, 2: ara */
    var sekme by mutableIntStateOf(0)
    var hatlar by mutableStateOf(false)
    val yigin = mutableStateListOf<Sayfa>()
    val rota = Rota()
}

class MainActivity : ComponentActivity() {
    private val durum by viewModels<Durum>()
    private val gelen get() = durum.gelen

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        Ego.hazirla(this); Depo.hazirla(this)
        if (savedInstanceState == null) gelen.value = adres(intent)
        setContent {
            val koyu = when (Depo.tema) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(koyu) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !koyu; isAppearanceLightNavigationBars = !koyu } }
            AppTheme(RENK, koyu) { Uygulama(durum) }
        }
    }

    override fun onStop() { super.onStop(); W.tazele(this, null, zorla = true) }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); gelen.value = adres(intent) }

    /** Haritalar'dan paylaşılan metin de bir adres gibi taşınır. */
    private fun adres(i: Intent?): Uri? = if (i?.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_TEXT)?.let { Uri.fromParts("paylas", it, null) } else i?.data
}

/** geo:39.9,32.8 ya da geo:0,0?q=39.9,32.8(Ad) ya da geo:0,0?q=adres */
fun geoOku(u: Uri): Pair<Nokta?, String?> {
    val s = u.schemeSpecificPart ?: return null to null
    val q = s.substringAfter("?", "").split('&').firstOrNull { it.startsWith("q=") }?.drop(2)?.replace('+', ' ')
    val sayi = Regex("(-?\\d+\\.\\d+)\\s*,\\s*(-?\\d+\\.\\d+)")
    fun n(t: String) = sayi.find(t)?.let { Nokta(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
    val nokta = q?.let(::n) ?: n(s.substringBefore('?'))
    val ad = q?.let { Regex("\\((.+)\\)").find(it)?.groupValues?.get(1) ?: it.takeIf { t -> n(t) == null } }
    return nokta to ad
}

@Composable
private fun Uygulama(d: Durum) {
    val c = LocalContext.current
    val gelen = d.gelen; val yigin = d.yigin; val rota = d.rota
    var sekme by d::sekme
    var izin by remember { mutableStateOf(Konum.izin(c)) }
    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { izin = Konum.izin(c) }

    fun git(y: Yer) { rota.son = y; rota.sonuc = null; Depo.sonEkle(y); rota.tur++; yigin.clear(); sekme = 0; d.hatlar = false }

    fun rotayaGit(r: FavRota) { rota.bas = r.bas; git(r.son) }

    LaunchedEffect(Unit) {
        val l = buildList {
            if (!Konum.tamIzin(c)) { add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION) }
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (l.isNotEmpty()) izinIste.launch(l.toTypedArray())
    }
    LaunchedEffect(gelen.value) {
        val u = gelen.value ?: return@LaunchedEffect
        when (u.scheme) {
            "geo" -> {
                val (n, ad) = geoOku(u)
                val y = n?.let { Yer(ad ?: Konum.adi(c, it), it) } ?: ad?.let { Konum.adresAra(c, it).firstOrNull() }
                if (y != null) git(y)
            }
            "paylas" -> {
                Toast.makeText(c, "Paylaşılan yer aranıyor", Toast.LENGTH_SHORT).show()
                val y = denet { Paylas.yer(c, u.schemeSpecificPart) }
                if (y != null) git(y) else Toast.makeText(c, "Paylaşılan yer bulunamadı", Toast.LENGTH_LONG).show()
            }
            "ankara" -> {
                val k = u.lastPathSegment.orEmpty()
                yigin.clear(); d.hatlar = false
                if (u.host == "durak") yigin += Sayfa.DurakS(denet { Ego.durakGetir(k) } ?: Durak(k, "Durak $k"))
                else if (u.host == "hat") yigin += Sayfa.HatS(k, "", null)
                else if (u.host == "harita") yigin += Sayfa.HaritaS(k.takeIf { it.length > 1 })
                else if (u.host == "ayar") yigin += Sayfa.AyarS
                else if (u.host == "kart") yigin += Sayfa.KartS
                else if (u.host == "ucret") yigin += Sayfa.UcretS(1)
                else if (u.host == "widget") yigin += Sayfa.WidgetS
                else if (u.host == "ana" || u.host == "yakin") { sekme = 0; rota.son = null; rota.sonuc = null }
                else if (u.host == "yer") (if (k == "is") Depo.isYeri?.copy(ad = "İş") else Depo.ev?.copy(ad = "Ev"))?.let(::git) ?: run { sekme = 1 }
                else if (u.host == "duyuru") yigin += Sayfa.DuyuruS
                else if (u.host == "hatlar") d.hatlar = true
                else if (u.host == "rota") geoOku(Uri.parse("geo:$k")).first?.let { n -> rota.zaman = u.getQueryParameter("saat")?.let(Saat::oku); git(Yer(Konum.adi(c, n), n)) }
            }
        }
        // En sonda: anahtar değişince bu iş iptal olur
        if (gelen.value == u) gelen.value = null
    }
    BackHandler(yigin.isNotEmpty() || sekme != 0) { if (yigin.isNotEmpty()) yigin.removeAt(yigin.lastIndex) else sekme = 0 }

    val ac: (Sayfa) -> Unit = { yigin += it }
    val geri: () -> Unit = { if (yigin.isNotEmpty()) yigin.removeAt(yigin.lastIndex) }
    when (val s = yigin.lastOrNull()) {
        is Sayfa.DurakS -> key(s.d.no) { DurakEkrani(s.d, geri, ac, ::git) }
        is Sayfa.HatS -> key(s.kod, s.durak) { HatEkrani(s, geri, ac) }
        is Sayfa.YolS -> key(s.s.kimlik) { YolEkrani(s, geri, ac) }
        is Sayfa.HaritaS -> key(s.durak) { HaritaEkrani(s.durak, izin, geri, ac) }
        Sayfa.AyarS -> SeritliSayfa("Ayarlar", geri = geri) { AyarEkrani(geri, ac) }
        Sayfa.DuyuruS -> DuyuruEkrani(geri)
        Sayfa.WidgetS -> SeritliSayfa("Widget'lar", geri = geri) { WidgetEkrani(geri) }
        Sayfa.KartS -> SeritliSayfa("Başkent Kart", geri = geri) { KartEkrani(izin, geri, ac, ::git) }
        is Sayfa.UcretS -> SeritliSayfa("Ücret hesabı", geri = geri) { UcretEkrani(s.aktarma, geri) }
        null -> Box(Modifier.fillMaxSize()) {
            when (sekme) {
                0 -> RotaEkrani(rota, izin, ac)
                1 -> SeritliSayfa("Durak", "Favoriler") { FavoriEkrani(ac, ::git, ::rotayaGit) }
                else -> SeritliSayfa("Durak", "Ara") { AraEkrani(ac) }
            }
            AltCubuk(sekme, Modifier.align(Alignment.BottomCenter), hatlar = { d.hatlar = true }) { sekme = it }
            // Bir hat açılıp geri gelince liste yerinde durur
            if (d.hatlar) HatlarPaneli({ d.hatlar = false }, ac)
        }
    }
}
