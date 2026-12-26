package com.barslan.havadurumu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** Hava kalitesi ve polen sayfası açık mı. */
val havaAcik = mutableStateOf(false)

class PolenGun(val tarih: String, val agac: Double?, val cimen: Double?, val ot: Double?)
class HavaBilgi(val aqi: Int?, val degerler: List<Triple<String, Double?, String>>, val saatler: List<Pair<String, Int>>, val polen: List<PolenGun>)

private val AGAC = listOf("alder_pollen", "birch_pollen", "olive_pollen")
private val OT = listOf("mugwort_pollen", "ragweed_pollen")

suspend fun havaYukle(p: Place): HavaBilgi {
    val j = get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${p.lat}&longitude=${p.lon}" +
        "&current=us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide,sulphur_dioxide,dust" +
        "&hourly=us_aqi,grass_pollen,${(AGAC + OT).joinToString(",")}&timezone=auto&forecast_days=4")
    val c = j.getJSONObject("current")
    fun sayi(k: String) = if (c.isNull(k)) null else c.optDouble(k).takeIf { !it.isNaN() }
    val h = j.getJSONObject("hourly")
    val t = h.getJSONArray("time")
    val simdi = c.getString("time").take(13)
    val bas = (0 until t.length()).firstOrNull { t.getString(it).take(13) == simdi } ?: 0
    val aqi = h.getJSONArray("us_aqi")
    val saatler = (bas until minOf(bas + 24, t.length())).filter { !aqi.isNull(it) }.map { t.getString(it).substring(11, 16) to aqi.getInt(it) }
    val gunler = (0 until t.length()).groupBy { t.getString(it).take(10) }
    val polen = gunler.map { (gun, saat) ->
        // Günün en yüksek saatlik değeri; gruptaki türler toplanır. Mevsim dışında veri gelmez.
        fun enYuksek(ad: List<String>) = saat.mapNotNull { i -> ad.mapNotNull { deger(h, it, i) }.takeIf { it.isNotEmpty() }?.sum() }.maxOrNull()
        PolenGun(gun, enYuksek(AGAC), enYuksek(listOf("grass_pollen")), enYuksek(OT))
    }
    return HavaBilgi(sayi("us_aqi")?.roundToInt(), listOf(
        Triple("İnce toz (PM2.5)", sayi("pm2_5"), "µg/m³"), Triple("Kaba toz (PM10)", sayi("pm10"), "µg/m³"),
        Triple("Ozon", sayi("ozone"), "µg/m³"), Triple("Azot dioksit", sayi("nitrogen_dioxide"), "µg/m³"),
        Triple("Kükürt dioksit", sayi("sulphur_dioxide"), "µg/m³"), Triple("Çöl tozu", sayi("dust"), "µg/m³")), saatler, polen)
}

private fun deger(h: JSONObject, ad: String, i: Int): Double? {
    val a = h.optJSONArray(ad) ?: return null
    return if (a.isNull(i)) null else a.optDouble(i).takeIf { !it.isNaN() }
}

// ABD AQI ölçeği (Open-Meteo us_aqi) için Türkçe sınıflandırma
fun aqiLabel(v: Int) = when {
    v <= 50 -> "İyi"
    v <= 100 -> "Orta"
    v <= 150 -> "Hassas gruplara zararlı"
    v <= 200 -> "Sağlıksız"
    v <= 300 -> "Çok sağlıksız"
    else -> "Tehlikeli"
}

private fun aqiRenk(v: Int) = when {
    v <= 50 -> Color(0xFF5BE08A); v <= 100 -> Color(0xFFFFD95A); v <= 150 -> Color(0xFFFFA64D)
    v <= 200 -> Color(0xFFFF6B5E); v <= 300 -> Color(0xFFC58BFF); else -> Color(0xFFE0567A)
}

/** Polen düzeyi (tane/m³): 0 yok, 1 az, 2 orta, 3 çok, 4 çok fazla. */
private fun duzey(v: Double, sinir: List<Int>) = when { v < 1 -> 0; v < sinir[0] -> 1; v < sinir[1] -> 2; v < sinir[2] -> 3; else -> 4 }
private val DUZEY = listOf("Yok", "Az", "Orta", "Çok", "Çok fazla")
private val DUZEY_RENK = listOf(Color(0x55FFFFFF), Color(0xFF5BE08A), Color(0xFFFFD95A), Color(0xFFFFA64D), Color(0xFFFF6B5E))

private fun Modifier.cam() = clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.13f))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.4f), Color.White.copy(alpha = 0.06f))), RoundedCornerShape(26.dp))

/** Ana sayfadaki kart; dokununca ayrıntı açılır. */
@Composable
fun HavaKarti(aqi: Int?) {
    Row(Modifier.fillMaxWidth().cam().clickable { havaAcik.value = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("HAVA KALİTESİ VE POLEN", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            Text(aqi?.let { "$it · ${aqiLabel(it)}" } ?: "Ayrıntıyı aç", Modifier.padding(top = 6.dp), fontSize = 24.sp)
        }
        if (aqi != null) Box(Modifier.padding(end = 12.dp).size(14.dp).clip(RoundedCornerShape(7.dp)).background(aqiRenk(aqi)))
        Text("›", fontSize = 22.sp, color = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
private fun Kutu(baslik: String, icerik: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().cam().padding(16.dp)) {
    Text(baslik, Modifier.padding(bottom = 10.dp), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)); icerik()
}

@Composable
fun HavaSayfasi(place: Place, onBack: () -> Unit) {
    var b by remember(place) { mutableStateOf<HavaBilgi?>(null) }
    var hata by remember(place) { mutableStateOf(false) }
    var dene by remember { mutableIntStateOf(0) }
    LaunchedEffect(place, dene) {
        hata = false
        runCatching { havaYukle(place) }.onSuccess { b = it }.onFailure { if (it is CancellationException) throw it else hata = true }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ Geri", Modifier.cam().clickable(onClick = onBack).padding(horizontal = 16.dp, vertical = 10.dp), fontSize = 14.sp)
            Text("Hava kalitesi · ${place.name}", Modifier.padding(start = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        val v = b
        if (v != null) Icerik(v)
        else if (hata) Text("Veri alınamadı. Yeniden denemek için dokun.", Modifier.cam().clickable { dene++ }.padding(18.dp), fontSize = 15.sp)
        else CircularProgressIndicator(color = Color.White)
    }
}

@Composable
private fun Icerik(v: HavaBilgi) {
    val soluk = Color.White.copy(alpha = 0.75f)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
        item {
            Kutu("ŞU AN") {
                val a = v.aqi
                if (a == null) Text("Veri yok", fontSize = 24.sp) else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$a", fontSize = 52.sp, fontWeight = FontWeight.Light)
                        Text(aqiLabel(a), Modifier.padding(start = 12.dp, bottom = 10.dp), fontSize = 20.sp, color = aqiRenk(a), fontWeight = FontWeight.SemiBold)
                    }
                    // Ölçek 0–300; işaret bulunduğun yeri gösterir
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp).height(14.dp), contentAlignment = Alignment.CenterStart) {
                        val yer = (maxWidth - 14.dp) * (a.coerceIn(0, 300) / 300f)
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient(listOf(25, 75, 125, 175, 250).map { aqiRenk(it) })))
                        Box(Modifier.offset(x = yer).size(14.dp).clip(RoundedCornerShape(7.dp)).background(Color.White))
                    }
                }
            }
        }
        if (v.saatler.isNotEmpty()) item {
            Kutu("SAATLİK") {
                val tavan = maxOf(100, v.saatler.maxOf { it.second })
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(v.saatler) { (saat, d) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$d", fontSize = 13.sp)
                            Box(Modifier.padding(vertical = 6.dp).height(64.dp).width(10.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.width(10.dp).height((64f * d / tavan).coerceAtLeast(6f).dp).clip(RoundedCornerShape(5.dp)).background(aqiRenk(d)))
                            }
                            Text(saat, fontSize = 11.sp, color = soluk)
                        }
                    }
                }
            }
        }
        item {
            Kutu("POLEN") {
                if (v.polen.none { it.agac != null || it.cimen != null || it.ot != null })
                    Text("Bu yer için şu an polen verisi yok. Polen tahmini yalnızca mevsiminde gelir.", fontSize = 14.sp)
                else {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1.1f))
                        listOf("Ağaç", "Çimen", "Yabani ot").forEach { Text(it, Modifier.weight(1f), fontSize = 13.sp, color = soluk) }
                    }
                    v.polen.forEachIndexed { i, g ->
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (i == 0) "Bugün" else LocalDate.parse(g.tarih).dayOfWeek.getDisplayName(TextStyle.FULL, Locale("tr")), Modifier.weight(1.1f), fontSize = 15.sp)
                            listOf(g.agac to listOf(15, 90, 1500), g.cimen to listOf(5, 20, 200), g.ot to listOf(10, 50, 500)).forEach { (d, s) ->
                                val n = d?.let { duzey(it, s) }
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(DUZEY_RENK[n ?: 0]))
                                    Text(if (n == null) "–" else DUZEY[n], Modifier.padding(start = 6.dp), fontSize = 14.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    Text("Ağaç: kızılağaç, huş, zeytin. Yabani ot: pelin, kanarya otu.", Modifier.padding(top = 12.dp), fontSize = 12.sp, color = soluk)
                }
            }
        }
        item {
            Kutu("HAVADAKİ MADDELER") {
                v.degerler.forEach { (ad, d, birim) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text(ad, Modifier.weight(1f), fontSize = 15.sp)
                        Text(if (d == null) "Veri yok" else "${d.roundToInt()} $birim", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item { Text("Veri: Open-Meteo.com, CAMS. Değerler model tahminidir, ölçüm istasyonundan farklı olabilir.", fontSize = 11.sp, color = soluk) }
    }
}
