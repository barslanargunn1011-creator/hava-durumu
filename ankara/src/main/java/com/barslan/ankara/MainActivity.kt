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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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
}

class MainActivity : ComponentActivity() {
    private val gelen = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        Ego.hazirla(this); Depo.hazirla(this)
        if (savedInstanceState == null) gelen.value = intent?.data
        setContent { AppTheme(RENK) { Uygulama(gelen) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); gelen.value = intent.data }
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
private fun Uygulama(gelen: MutableState<Uri?>) {
    val c = LocalContext.current
    var sekme by remember { mutableIntStateOf(0) }
    val yigin = remember { mutableStateListOf<Sayfa>() }
    val rota = remember { Rota() }
    var izin by remember { mutableStateOf(Konum.izin(c)) }
    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { izin = Konum.izin(c) }

    fun git(y: Yer) { rota.son = y; rota.sonuc = null; Depo.sonEkle(y); rota.tur++; yigin.clear(); sekme = 0 }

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
            "ankara" -> {
                val k = u.lastPathSegment.orEmpty()
                yigin.clear()
                if (u.host == "durak") yigin += Sayfa.DurakS(denet { Ego.durakGetir(k) } ?: Durak(k, "Durak $k"))
                else if (u.host == "hat") yigin += Sayfa.HatS(k, "", null)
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
        null -> Box(Modifier.fillMaxSize()) {
            when (sekme) {
                0 -> RotaEkrani(rota, izin, ac)
                1 -> YakinEkrani(izin, ac, ::git)
                2 -> AraEkrani(ac)
                else -> FavoriEkrani(ac, ::git)
            }
            PillNav(listOf(Line.ROUTE to "Rota", Line.LOCATION to "Yakınımda", Line.SEARCH to "Ara", Line.STAR to "Favoriler"), sekme, Modifier.align(Alignment.BottomCenter)) { sekme = it }
        }
    }
}
