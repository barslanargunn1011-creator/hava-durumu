package com.barslan.ankara

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** Ana sayfanın üstüne açılan hat listesi; aşağı çekince kapanır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HatlarPaneli(kapat: () -> Unit, ac: (Sayfa) -> Unit) {
    val p = LocalPal.current
    ModalBottomSheet(kapat, sheetState = rememberModalBottomSheetState(), shape = PANEL_SEKLI, containerColor = p.bg, contentWindowInsets = { WindowInsets(0) }, contentColor = p.ink, tonalElevation = 0.dp, scrimColor = Color.Black.copy(alpha = .22f), dragHandle = { Tutamac() }) {
        CompositionLocalProvider(LocalPal provides p) { HatlarEkrani(ac) }
    }
}

/** Bütün hatlar, türüne göre. Raylı hatların iki yönü tek satırda. */
@Composable
private fun HatlarEkrani(ac: (Sayfa) -> Unit) {
    val p = LocalPal.current; val tr = remember { Locale("tr", "TR") }
    var hatlar by remember { mutableStateOf<List<HatBilgi>?>(null) }
    var rota by remember { mutableStateOf<Map<String, List<HatDurak>>>(emptyMap()) }
    var tur by remember { mutableStateOf<Tur?>(null) }
    var q by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf(false) }; var dene by remember { mutableIntStateOf(0) }
    LaunchedEffect(dene) {
        hata = false; val x = denet { Ego.hatlar() }; if (x == null) { hata = true; return@LaunchedEffect }
        hatlar = x.sortedWith(compareBy({ turu(it.kod).let { t -> if (t == Tur.OTOBUS) 9 else t.ordinal } }, { it.kod.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }, { it.kod }))
        rota = denet { Ego.rotalar(x.map { it.kod }.filter(::rayli)) }.orEmpty()
    }
    val liste = remember(hatlar, tur, q) {
        val t = q.trim().lowercase(tr)
        hatlar.orEmpty().filter { (tur == null || turu(it.kod) == tur) && (t.isEmpty() || it.kod.lowercase(tr).startsWith(t) || it.ad.lowercase(tr).contains(t)) }.distinctBy { hatAdi(it.kod) }
    }
    LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(.94f), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 70.dp)) {
        item { Text("Hatlar", Modifier.fillMaxWidth().padding(bottom = 8.dp), color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Kategori("Tümü", tur == null, { LineIcon(Line.GRID, if (tur == null) Color.White else p.ink, 26.dp) }) { tur = null }
                Tur.entries.forEach { t -> Kategori(t.ad, tur == t, { AracResmi(t, Modifier.width(56.dp)) }, t.c) { tur = t } }
            }
        }
        item { AramaKutusu(q, "Hat no ya da yer adı") { q = it } }
        if (hata) item { BosKart("Hat listesi alınamadı.", "Yeniden dene") { dene++ } } else if (hatlar == null) item { Bekle("Hatlar yükleniyor") }
        for (t in listOf(Tur.METRO, Tur.ANKARAY, Tur.BASKENTRAY, Tur.OTOBUS)) {
            val l = liste.filter { turu(it.kod) == t }; if (l.isEmpty()) continue
            item(key = t.name) { Label("${t.ad} · ${l.size} hat") }
            items(l, key = { it.kod }) { h ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { ac(Sayfa.HatS(h.kod, h.ad, null)) }.padding(horizontal = 4.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(78.dp)) { HatEtiketi(h.kod) }
                    Column(Modifier.weight(1f)) {
                        Text(h.ad.removePrefix("(Öta) ").removePrefix("(Öho) ").replace("-", " – ").replace(Regex(" +"), " "), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val alt = if (rayli(h.kod)) rota[h.kod]?.let { r ->
                            val nolar = r.map { it.no }.toSet(); val adlar = r.map { it.ad }.toSet()
                            val b = rota.filter { (k, x) -> hatAdi(k) != hatAdi(h.kod) && x.any { it.no in nolar || it.ad in adlar } }.keys.map(::hatAdi).distinct()
                            "${r.size} istasyon" + if (b.isEmpty()) "" else " · ${b.size} raylı hatla aktarma"
                        }.orEmpty() else h.detay.replace("Süresi ", "").replace("Hat Uzunluğu ", "").replace(", ", " · ")
                        if (alt.isNotEmpty()) Text(alt, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    LineIcon(Line.NEXT, p.muted, 16.dp)
                }
                Ayirici()
            }
        }
        if (hatlar != null && liste.isEmpty()) item { Hint("Sonuç yok.") }
    }
}

@Composable
private fun Kategori(ad: String, on: Boolean, simge: @Composable () -> Unit, renk: Color = LocalPal.current.accent, tikla: () -> Unit) {
    val p = LocalPal.current
    Column(Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = tikla).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(66.dp).clip(CircleShape).background(if (on) renk.copy(alpha = if (ad == "Tümü") 1f else .3f) else p.glass), contentAlignment = Alignment.Center) { simge() }
        Text(ad, Modifier.padding(top = 6.dp), color = if (on) p.ink else p.muted, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}
