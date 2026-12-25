package com.barslan.ankara

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/** Karttaki bir hareket; biniş eksi, yükleme artı. */
data class Hareket(val ad: String, val tutar: Double, val zaman: Long)
/** Kart satış ve yükleme noktası. */
data class Bayi(val ad: String, val adres: String, val nokta: Nokta, val mesafe: Int)

/**
 * EGO gerçek bakiyeyi yalnızca giriş yapılmış oturuma veriyor. Bu yüzden buradaki bakiye kullanıcının yazdığı
 * tutardan binişler düşülerek bulunan tahmindir; ödeme de her zaman resmî sayfada yapılır.
 * Uygulama kart numarası ve ödeme bilgisi sormaz, saklamaz.
 */
object KartIsleri {
    private const val YUKLEME = "https://baskentulasim.com/"
    private const val VIZE = "https://baskentulasim.com/guest-visa"
    private const val EGO = "com.ego.android"

    fun bakiyeli(k: Kart) = k == Kart.TAM || k == Kart.INDIRIMLI || k == Kart.OGRETMEN
    fun binis() = Depo.ozelBinis ?: Depo.kart.binis
    fun kacBinis(bakiye: Double, binis: Double) = if (binis <= 0) 0 else (bakiye / binis + 1e-9).toInt()
    /** İki binişten azı kaldıysa. */
    fun az(bakiye: Double, binis: Double) = binis > 0 && bakiye < binis * 2

    fun yukle(c: Context) = sayfa(c, YUKLEME)
    fun vize(c: Context) = sayfa(c, VIZE)

    /** Resmî sayfa tarayıcının kendi sekmesinde açılır: adres çubuğu görünür, girilen bilgiyi uygulama göremez. */
    private fun sayfa(c: Context, adres: String) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(adres)).putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) }).putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
        runCatching { c.startActivity(i) }.onFailure { Toast.makeText(c, "Tarayıcı bulunamadı: $adres", Toast.LENGTH_LONG).show() }
    }

    fun ego(c: Context) {
        val i = c.packageManager.getLaunchIntentForPackage(EGO) ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$EGO"))
        runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Ana sayfadaki kart şeridi. */
@Composable
fun KartSeridi(modifier: Modifier, tikla: () -> Unit) {
    val p = LocalPal.current; val b = Depo.bakiye; val binis = KartIsleri.binis(); val varMi = b != null && KartIsleri.bakiyeli(Depo.kart)
    Row(modifier.fillMaxWidth().glass(p, RoundedCornerShape(22.dp)).clickable(onClick = tikla).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp, 31.dp).clip(RoundedCornerShape(7.dp)).background(Brush.linearGradient(listOf(Color(0xFFEF4A62), Color(0xFFA8123A)))), contentAlignment = Alignment.BottomCenter) { Box(Modifier.padding(bottom = 6.dp).fillMaxWidth().height(4.dp).background(Color(0xFFFFC83D))) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("Başkent Kart", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (varMi) Text(if (KartIsleri.az(b!!, binis)) "Bakiye azaldı" else "Yaklaşık ${KartIsleri.kacBinis(b, binis)} biniş", color = if (KartIsleri.az(b, binis)) p.red else p.muted, fontSize = 13.sp)
            else Hint(abonmanYazi() ?: "Bakiye, yükleme ve yükleme noktaları")
        }
        if (varMi) Text("~" + Ucret.yaz(b!!), color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) else LineIcon(Line.NEXT, p.muted, 16.dp)
    }
}

private fun abonmanYazi(): String? {
    if (Depo.kart != Kart.ABONMAN && Depo.kart != Kart.OGRETMEN) return null
    val s = Depo.abonmanSon?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    val g = ChronoUnit.DAYS.between(LocalDate.now(), s)
    return if (g < 0) "Abonman süresi doldu" else if (g == 0L) "Abonman bugün bitiyor" else "Abonman bitişine $g gün"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KartEkrani(izin: Boolean, geri: () -> Unit, ac: (Sayfa) -> Unit, git: (Yer) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val k = Depo.kart; val b = Depo.bakiye; val binis = KartIsleri.binis()
    var yaz by remember { mutableStateOf(false) }; var hepsi by remember { mutableStateOf(false) }
    var ben by remember { mutableStateOf<Nokta?>(null) }; var bayi by remember { mutableStateOf<List<Bayi>?>(null) }
    var hata by remember { mutableStateOf(false) }; var tur by remember { mutableIntStateOf(0) }
    LaunchedEffect(izin, tur) {
        hata = false; ben = Konum.al(c)?.takeIf { it.metre(KIZILAY) < 90_000 }; val n = ben ?: KIZILAY
        val x = denet { Ego.bayiler(n, 1500).ifEmpty { Ego.bayiler(n, 6000) } }; hata = x == null; bayi = x
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.width(12.dp)); Title("Başkent Kart") }
        // Uygulamaya özel kart çizimi
        Box(Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFFF0506A), Color(0xFF9E1038))))) {
            SiluetBandi(Modifier.align(Alignment.BottomCenter), Color.White.copy(alpha = .2f))
            Column(Modifier.fillMaxSize().padding(22.dp)) {
                Text(k.ad, color = Color.White.copy(alpha = .9f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                if (!KartIsleri.bakiyeli(k)) Text(when (k) { Kart.ABONMAN -> "Sınırsız biniş"; Kart.UCRETSIZ -> "Ücretsiz biniş"; else -> "Biniş ${Ucret.yaz(binis)}" }, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                else if (b == null) Text("Bakiyeni yaz", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                else {
                    Text("Tahmini bakiye", color = Color.White.copy(alpha = .85f), fontSize = 13.sp); Text("~" + Ucret.yaz(b), color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                    Text(if (KartIsleri.az(b, binis)) "Yüklemeyi unutma, ${KartIsleri.kacBinis(b, binis)} biniş kaldı" else "Yaklaşık ${KartIsleri.kacBinis(b, binis)} biniş", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                abonmanYazi()?.let { Text(it, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        Btn("Bakiye yükle", Modifier.fillMaxWidth()) { KartIsleri.yukle(c) }
        Hint("Ödeme, EGO'nun yükleme sitesi baskentulasim.com'da yapılır. Kart ve ödeme bilgini bu uygulama görmez.", Modifier.padding(horizontal = 6.dp))
        if (KartIsleri.bakiyeli(k)) {
            if (yaz || b == null) TutarYaz(if (b == null) "Kartındaki bakiye" else "Doğru bakiye") { Depo.bakiyeYap(it); yaz = false }
            if (b != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hap("Biniş ekle −${Ucret.yaz(binis)}", false) { Depo.hareketEkle("Biniş", -binis) }
                    (Depo.ozelAktarma ?: k.aktarma)?.let { a -> Hap("Aktarma −${Ucret.yaz(a)}", false) { Depo.hareketEkle("Aktarma", -a) } }
                    if (!yaz) Hap("Bakiyeyi düzelt", false) { yaz = true }
                }
                Label("Yükleme yaptıysan ekle")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(100.0, 200.0, 500.0).forEach { t -> Hap("+${Ucret.yaz(t)}", false) { Depo.hareketEkle("Yükleme", t) } } }
                Column(Modifier.fillMaxWidth().glass(p).padding(horizontal = 16.dp, vertical = 8.dp)) { Anahtar("Yolculuktan sonra otomatik düş", "Takip ettiğin yolculuk bitince ücreti bakiyeden iner", Depo.otoDus) { Depo.otoDusYap(it) } }
            }
        }
        if (k == Kart.ABONMAN || k == Kart.OGRETMEN) YerKarti(Line.CALENDAR, "Abonman bitiş tarihi", Depo.abonmanSon?.let { runCatching { LocalDate.parse(it).let { t -> "%02d.%02d.%d".format(t.dayOfMonth, t.monthValue, t.year) } }.getOrNull() } ?: "Dokunup tarihi seç") {
            val t = Depo.abonmanSon?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now().plusDays(30)
            DatePickerDialog(c, { _, y, m, g -> Depo.abonmanYap(LocalDate.of(y, m + 1, g).toString()) }, t.year, t.monthValue - 1, t.dayOfMonth).show()
        }
        if (KartIsleri.bakiyeli(k) && Depo.hareketler.isNotEmpty()) {
            Label("Hareketler"); val tarih = remember { SimpleDateFormat("d MMM HH:mm", Locale("tr", "TR")) }
            Column(Modifier.fillMaxWidth().glass(p).padding(horizontal = 16.dp, vertical = 6.dp)) {
                Depo.hareketler.take(if (hepsi) 60 else 5).forEach { h ->
                    Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(h.ad, color = p.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Hint(tarih.format(Date(h.zaman))) }
                        Text((if (h.tutar > 0) "+" else "−") + Ucret.yaz(Math.abs(h.tutar)), color = if (h.tutar > 0) canliRenk() else p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("Sonuncuyu geri al", Modifier.clip(CircleShape).clickable { Depo.hareketGeriAl() }.padding(vertical = 9.dp), color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (Depo.hareketler.size > 5) Text(if (hepsi) "Azalt" else "Tümü", Modifier.clip(CircleShape).clickable { hepsi = !hepsi }.padding(vertical = 9.dp), color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Label("Kart türün"); KartSecici()
        Label("Resmî işlemler")
        YerKarti(Line.CARD, "Gerçek bakiye ve kullanım geçmişi", "EGO CEP'TE uygulamasında açılır") { KartIsleri.ego(c) }
        YerKarti(Line.CHECK, "Öğrenci ve öğretmen vizesi", "baskentulasim.com") { KartIsleri.vize(c) }
        YerKarti(Line.CHART, "Ücret hesabı", "Günlük ve aylık yol paran") { ac(Sayfa.UcretS(0)) }
        Label(if (ben == null) "Kızılay'daki yükleme noktaları" else "Yakınındaki yükleme noktaları")
        val l = bayi
        if (hata) BosKart("Yükleme noktaları alınamadı.", "Yeniden dene") { tur++ } else if (l == null) Bekle("Yükleniyor") else if (l.isEmpty()) BosKart("Yakında yükleme noktası bulunamadı.")
        else {
            val yakin = l.take(12); val isaret = remember(l) { yakin.map { Isaret(it.nokta, Color(0xFFF2A31B), buyuk = true) } }
            val sigdir = remember(l, ben) { (listOfNotNull(ben) + yakin.take(6).map { it.nokta }).distinct() }
            Harita(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(26.dp)), isaret, sigdir = sigdir, ben = ben, etkilesim = false)
            yakin.forEach { x -> YerKarti(Line.PIN, x.ad, listOf(uzaklik(x.mesafe), x.adres).filter { it.isNotBlank() }.joinToString(" · ")) { git(Yer(x.ad, x.nokta)) } }
        }
        Hint("Buradaki bakiye senin yazdığın tutardan hesaplanan bir tahmindir. EGO gerçek bakiyeyi yalnızca kendi uygulamasında ve sitesinde gösteriyor. İnternetten yüklediğin tutarın karta geçmesi için kartını bir kiosk ya da biletmatiğe okutman gerekebilir.", Modifier.padding(horizontal = 6.dp))
    }
}

@Composable
private fun TutarYaz(ad: String, tamam: (Double) -> Unit) {
    val p = LocalPal.current; var t by remember { mutableStateOf("") }; val d = t.replace(',', '.').toDoubleOrNull()
    Row(Modifier.fillMaxWidth().glass(p).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            if (t.isEmpty()) Text("$ad (TL)", color = p.muted, fontSize = 16.sp)
            BasicTextField(t, { x -> t = x.filter { it.isDigit() || it == ',' || it == '.' }.take(8) }, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(p.accent))
        }
        Btn("Kaydet", enabled = d != null) { d?.let(tamam) }
    }
}
