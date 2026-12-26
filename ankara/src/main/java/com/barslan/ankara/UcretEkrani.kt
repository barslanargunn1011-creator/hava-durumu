package com.barslan.ankara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Rota ayrıntısındaki ücret; dokununca binişlere ayrılır. */
@Composable
fun UcretBolumu(s: Secenek, aylik: () -> Unit) {
    val p = LocalPal.current; val k = Depo.kart; val l = Ucret.parcalar(s); val t = l.sumOf { it.tutar }
    var acik by remember { mutableStateOf(true) }; var kartlar by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().glass(p)) {
        Row(Modifier.fillMaxWidth().clickable { acik = !acik }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ücret", Modifier.weight(1f), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            LineIcon(Line.CARD, p.muted, 20.dp); Text(if (k == Kart.ABONMAN) "Abonmana dahil" else Ucret.yaz(t), Modifier.padding(horizontal = 8.dp), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold); LineIcon(if (acik) Line.UP else Line.DOWN, p.muted, 16.dp)
        }
        if (acik) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            if (k != Kart.ABONMAN) l.forEach { x ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    HatEtiketi(x.hat); Text(if (x.aktarma > 0) "${x.aktarma}. aktarma" else "Binişte çekilir", Modifier.weight(1f).padding(start = 12.dp), color = p.muted, fontSize = 14.sp); Text(Ucret.yaz(x.tutar), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (k in listOf(Kart.TAM, Kart.INDIRIMLI, Kart.OGRETMEN)) Text("Kartında en az ${Ucret.yaz(t)} olsun" + (Depo.bakiye?.let { " · tahmini bakiyen ${Ucret.yaz(it)}" } ?: ""), Modifier.padding(vertical = 8.dp), color = if ((Depo.bakiye ?: t) < t) p.red else p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Ayirici()
            Row(Modifier.fillMaxWidth().clickable { kartlar = !kartlar }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) { Text("Kart türüm", Modifier.weight(1f), color = p.ink, fontSize = 15.sp); Text(k.ad, Modifier.padding(end = 6.dp), color = p.muted, fontSize = 15.sp); LineIcon(if (kartlar) Line.UP else Line.NEXT, p.muted, 14.dp) }
            if (kartlar) { KartSecici(); Spacer(Modifier.height(12.dp)) }
            Ayirici()
            Row(Modifier.fillMaxWidth().clickable(onClick = aylik).padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) { Text("Aylık yol parasını hesapla", Modifier.weight(1f), color = p.ink, fontSize = 15.sp); LineIcon(Line.NEXT, p.muted, 14.dp) }
            Hint("${Ucret.TARIFE} tarifesi")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KartSecici() = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Kart.entries.forEach { k -> Hap(k.ad, Depo.kart == k) { Depo.kartYap(k) } }
}

@Composable
fun Sayac(ad: String, deger: Int, aralik: IntRange, yaz: (Int) -> String = { "$it" }, degis: (Int) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ad, Modifier.weight(1f), color = p.ink, fontSize = 15.sp)
        @Composable fun dugme(t: String, adim: Int) { val y = deger + adim; Box(Modifier.size(40.dp).clip(CircleShape).background(p.press).clickable(enabled = y in aralik) { degis(y) }, contentAlignment = Alignment.Center) { Text(t, color = if (y in aralik) p.ink else p.muted.copy(alpha = .4f), fontSize = 20.sp, fontWeight = FontWeight.Bold) } }
        dugme("−", -1); Text(yaz(deger), Modifier.width(64.dp), color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center); dugme("+", 1)
    }
}

@Composable
fun Anahtar(ad: String, alt: String?, acik: Boolean, degis: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clickable { degis(!acik) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(ad, color = p.ink, fontSize = 15.sp); if (alt != null) Hint(alt) }
        Switch(acik, degis, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = Color.White))
    }
}

@Composable
private fun FiyatAlani(ad: String, deger: Double, degis: (Double?) -> Unit) {
    val p = LocalPal.current; var t by remember(Depo.kart) { mutableStateOf(Ucret.yaz(deger).removeSuffix(" TL")) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ad, Modifier.weight(1f), color = p.ink, fontSize = 15.sp)
        BasicTextField(t, { x -> t = x.filter { it.isDigit() || it == ',' || it == '.' }.take(7); degis(t.replace(',', '.').toDoubleOrNull()) },
            Modifier.width(84.dp).clip(RoundedCornerShape(12.dp)).background(p.press).padding(horizontal = 12.dp, vertical = 10.dp), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), textStyle = TextStyle(color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End), cursorBrush = SolidColor(p.accent))
        Text(" TL", color = p.muted, fontSize = 15.sp)
    }
}

/** Günlük ve aylık yol parası. */
@Composable
fun UcretEkrani(aktarma0: Int, geri: () -> Unit) {
    val p = LocalPal.current; val k = Depo.kart
    var yolculuk by remember { mutableIntStateOf(2) }; var gun by remember { mutableIntStateOf(22) }
    var aktarma by remember { mutableIntStateOf(aktarma0) }; var sabah by remember { mutableStateOf(false) }
    val binis = Depo.ozelBinis ?: k.binis; val akt = Depo.ozelAktarma ?: k.aktarma
    val sabahVar = k == Kart.TAM && Depo.ozelBinis == null
    fun ay(x: Kart, ozel: Boolean) = Ucret.aylik(x, yolculuk, aktarma, gun, sabah && sabahVar, if (ozel) Depo.ozelBinis else null, if (ozel) Depo.ozelAktarma else null)
    val aylik = ay(k, true)
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.width(12.dp)); Title("Ücret hesabı") }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.accent).padding(20.dp)) {
            Text("Aylık yol parası", color = Color.White.copy(alpha = .85f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(Ucret.yaz(aylik), color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Text(if (k == Kart.ABONMAN) "30 gün sınırsız biniş" else "Günde ${Ucret.yaz(aylik / gun)} · $gun gün", color = Color.White.copy(alpha = .9f), fontSize = 14.sp)
        }
        Label("Kartın"); KartSecici()
        Column(Modifier.fillMaxWidth().glass(p).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Sayac("Günde yolculuk", yolculuk, 1..8) { yolculuk = it }
            Sayac("Yolculukta aktarma", aktarma, 0..2) { aktarma = it }
            Sayac("Ayda gün", gun, 1..31) { gun = it }
            if (sabahVar) Anahtar("İlk binişim 06.00-07.00 arası", "Tam kartta 30 TL", sabah) { sabah = it }
        }
        val abonmanli = listOf(Kart.INDIRIMLI, Kart.ABONMAN)
        if (k == Kart.INDIRIMLI) BosKart(if (aylik > Ucret.ABONMAN_OGRENCI) "Öğrenci abonmanı (${Ucret.yaz(Ucret.ABONMAN_OGRENCI)}) ile ayda ${Ucret.yaz(aylik - Ucret.ABONMAN_OGRENCI)} az ödersin." else "Bu kullanımda biniş başına ödemek daha ucuz. Abonman, aktarmasız ${Ucret.basabas(binis)}. binişten sonra kâra geçer.")
        if (k == Kart.OGRETMEN) BosKart("Öğretmen abonmanı 30 gün ve ${Ucret.ABONMAN_OGRETMEN_BINIS} biniş için ${Ucret.yaz(Ucret.ABONMAN_OGRETMEN)}. Senin kullanımın ayda ${gun * yolculuk * (aktarma + 1)} biniş.")
        if (k in abonmanli) Hint("Abonman Başkentray'da ve bazı dış ilçe hatlarında geçmeyebilir.", Modifier.padding(horizontal = 6.dp))
        Label("Aynı kullanım, öbür kartlarla")
        Column(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Kart.entries.filter { it != k && it != Kart.UCRETSIZ }.forEach { x -> Row { Text(x.ad, Modifier.weight(1f), color = p.ink, fontSize = 15.sp); Text(Ucret.yaz(ay(x, false)), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold) } }
        }
        if (k != Kart.ABONMAN && k != Kart.UCRETSIZ) {
            Label("Ücretler")
            key(k) { Column(Modifier.fillMaxWidth().glass(p).padding(horizontal = 16.dp, vertical = 8.dp)) {
                FiyatAlani("Biniş", binis) { v -> Depo.ucretYap(v?.takeIf { it != k.binis }, Depo.ozelAktarma) }
                if (akt != null) FiyatAlani("Aktarma", akt) { v -> Depo.ucretYap(Depo.ozelBinis, v?.takeIf { it != k.aktarma }) }
            } }
        }
        Hint("EGO'nun ${Ucret.TARIFE} tarifesi. Zam gelirse ücreti yukarıdan değiştirebilirsin. İndirimli aktarma ilk binişten sonraki ${Ucret.AKTARMA_DK} dakikada en çok ${Ucret.AKTARMA_EN_COK} kez geçerli. Havalimanı hattı (442) ayrı tarifededir: 150 TL. Bazı ring hatlarında ilk aktarma ücretsizdir, bu hesaba katılmaz.", Modifier.padding(horizontal = 6.dp))
    }
}
