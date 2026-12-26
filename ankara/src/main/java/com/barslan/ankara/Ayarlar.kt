package com.barslan.ankara

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AyarEkrani(geri: () -> Unit, ac: (Sayfa) -> Unit) {
    val p = LocalPal.current; val c = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.width(12.dp)); Title("Ayarlar") }
        Label("Kartın"); KartSecici()
        Spacer(Modifier.height(6.dp)); YerKarti(Line.CARD, "Başkent Kart", "Bakiye takibi, yükleme ve yükleme noktaları") { ac(Sayfa.KartS) }
        Spacer(Modifier.height(4.dp)); YerKarti(Line.CHART, "Ücret hesabı", "Günlük ve aylık yol paran") { ac(Sayfa.UcretS(0)) }
        Label("Görünüm")
        Column(Modifier.fillMaxWidth().glass(p).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Sistem", "Açık", "Koyu").forEachIndexed { i, a -> Hap(a, Depo.tema == i) { Depo.temaYap(i) } } }
            Text("Arka plan", Modifier.padding(top = 14.dp, bottom = 8.dp), color = p.ink, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ARKALAR.forEachIndexed { i, a -> Hap(a, Depo.arka == i) { Depo.arkaYap(i) } } }
            Spacer(Modifier.height(8.dp)); Anahtar("3B harita", "Binalar ve otobüsler üç boyutlu", Depo.harita3b) { Depo.harita3bYap(it) }
        }
        Label("Uyarılar")
        Column(Modifier.fillMaxWidth().glass(p).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Sayac("İnmeden önce uyar", Depo.uyariDurak, 1..4, { "$it durak" }) { Depo.uyariYap(it) }
            Sayac("Son seferden önce çıkış", Depo.sonDk / 5, 1..12, { "${it * 5} dk" }) { Depo.sonDkYap(it * 5) }
        }
        Label("Ana ekran"); YerKarti(Line.GRID, "Widget'lar", "Durak, hat, rota ve yakındaki duraklar ana ekranında") { ac(Sayfa.WidgetS) }
        Label("Uygulama simgesi"); SimgeSecici()
        Label("Gizlilik ve kaynaklar")
        Column(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Reklam, üyelik ve izleme yok. Favorilerin yalnızca telefonunda durur.", color = p.ink, fontSize = 14.sp, lineHeight = 20.sp)
            Hint("Yakındaki durakları ve rotayı bulmak için konumun EGO'ya, yürüyüş tarifi için OpenStreetMap yol tarifi sunucusuna (FOSSGIS), adres araması için telefonunun adres servisine sorulur.")
            Hint("Bağımsız bir uygulamadır, EGO'nun resmî uygulaması değildir. \"~\" işaretli saatler tahmindir.")
            Hint("Harita: OpenFreeMap © OpenMapTiles, veri © OpenStreetMap katkıcıları. Servis notları: egomac (MIT).")
            Hint("Sürüm " + runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull().orEmpty())
        }
    }
}
