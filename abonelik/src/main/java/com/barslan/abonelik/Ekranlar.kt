package com.barslan.abonelik

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** Vadesi [d] olan ödeme. */
private class Vade(val s: Sub, val d: LocalDate) { val odendi get() = s.isPaid(d); fun tutar(st: Settings) = st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency) }
private fun vadeler(l: List<Sub>, ym: YearMonth) = l.filter { it.active || it.paid.isNotEmpty() }.flatMap { s -> s.dues(ym.atDay(1), ym.atEndOfMonth()).map { Vade(s, it) } }.filter { it.s.active || it.odendi }.sortedBy { it.d }
private val GRI = Color(0xFF6B7280); private val ZEMIN = Color(0xFFEDEEF3); private val SOLUK = Color(0xFFE6E5FA)

@Composable
fun Kart(m: Modifier = Modifier, ic: @Composable ColumnScope.() -> Unit) = Column(m.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(16.dp), content = ic)
@Composable
private fun Cizgi() = Box(Modifier.fillMaxWidth().height(1.dp).background(ZEMIN))
@Composable
fun Section(t: String, color: Color = Ink, sag: String = "") = Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(t, Modifier.weight(1f), color = color, fontWeight = FontWeight.Bold, fontSize = 17.sp); if (sag.isNotEmpty()) Text(sag, color = Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
@Composable
private fun AySecici(ym: YearMonth, sec: (YearMonth) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    @Composable fun ok(i: androidx.compose.ui.graphics.vector.ImageVector, ad: String, f: () -> Unit) = Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = f), contentAlignment = Alignment.Center) { Icon(i, ad, tint = Muted) }
    ok(Icons.Rounded.ChevronLeft, "Önceki ay") { sec(ym.minusMonths(1)) }; Text(monthTitle(ym), Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center); ok(Icons.Rounded.ChevronRight, "Sonraki ay") { sec(ym.plusMonths(1)) } }

/** Ödeme satırı: logo, ad, gün, tutar; [ode] açıksa Öde düğmesi. Ödenen satır soluk durur, dokununca yine ayrıntısı açılır. */
@Composable
private fun VadeSatiri(v: Vade, st: Settings, ops: Ops, today: LocalDate, ode: Boolean) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { ops.open(v.s) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    val gec = !v.odendi && v.d.isBefore(today)
    Box(Modifier.alpha(if (v.odendi) .5f else 1f)) { BrandLogo(v.s.name, 42.dp) { IconTile(subIcon(v.s), GRI, 42) } }; Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
        Text(v.s.name, color = if (v.odendi) Muted else Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text((if (v.odendi) "Ödendi, " + v.d.format(trShort) else if (gec) "${v.d.format(trShort)}, ${daysText(v.d, today)}" else "${v.d.format(trShort)}, ${daysText(v.d, today).lowercase(Locale("tr"))}") + if (st.members.size > 1) " · ${v.s.owner}" else "", color = if (gec) Danger else Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text(money(v.s.paid[v.d.toEpochDay()] ?: v.s.amount, v.s.currency), Modifier.padding(start = 8.dp), color = if (v.odendi) Muted else Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
    if (v.odendi) Box(Modifier.padding(start = 8.dp).size(32.dp).clip(CircleShape).background(SOLUK).clickable { ops.unpaid(v.s, v.d) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Ödendi, geri al", Modifier.size(19.dp), tint = Accent) }
    else if (ode) Text("Öde", Modifier.padding(start = 9.dp).clip(RoundedCornerShape(18.dp)).background(Accent).clickable { ops.paid(v.s, v.d, null) }.padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
}
@Composable
private fun VadeKarti(l: List<Vade>, st: Settings, ops: Ops, today: LocalDate, ode: (Vade) -> Boolean) = Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 4.dp)) { l.forEachIndexed { i, v -> if (i > 0) Cizgi(); VadeSatiri(v, st, ops, today, ode(v)) } }

/** Oranlı çubuklar; tek renk. */
@Composable
fun Breakdown(map: Map<String, Double>, total: Double, secili: String = "", sec: ((String) -> Unit)? = null) = Kart {
    map.entries.sortedByDescending { it.value }.forEach { (k, v) ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (sec != null) Modifier.clickable { sec(k) } else Modifier).alpha(if (secili.isEmpty() || secili == k) 1f else .4f).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(k, Modifier.width(104.dp), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(5.dp)).background(ZEMIN)) { Box(Modifier.fillMaxHeight().fillMaxWidth(if (total > 0) (v / total).toFloat().coerceIn(.02f, 1f) else 0f).clip(RoundedCornerShape(5.dp)).background(Accent)) }
            Text(money(v), Modifier.width(98.dp), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1)
        } } }

/** Özet: ödeme günleri işaretli takvim, kalan ve ödenen, sıradaki ödemeler. Bir güne dokununca o günün ödemeleri görünür. */
@Composable
fun Summary(subs: List<Sub>, st: Settings, ops: Ops, spent: Double = 0.0) {
    val today = LocalDate.now(); var ym by remember { mutableStateOf(YearMonth.now()) }; var gun by remember { mutableStateOf<LocalDate?>(null) }
    val active = subs.filter { it.active }; val ay = vadeler(subs, ym); val gunluk = (ay + vadeler(subs, ym.plusMonths(1))).groupBy { it.d }; val odenen = ay.filter { it.odendi }.sumOf { it.tutar(st) }; val kalan = ay.filter { !it.odendi }.sumOf { it.tutar(st) }
    val gec = active.flatMap { s -> s.overdue(today).map { Vade(s, it) } }.sortedBy { it.d }; val gelen = active.flatMap { s -> s.dues(today, today.plusDays(30)).map { Vade(s, it) } }.filter { !it.odendi }.sortedBy { it.d }
    val aylik = active.sumOf { st.toTry(it.monthly, it.currency) }; val deneme = active.filter { it.trialEnd >= today.toEpochDay() && it.trialEnd != 0L }.sortedBy { it.trialEnd }; val birakilan = subs.filter { !it.active && !it.bill }.sumOf { st.toTry(it.monthly, it.currency) }
    SeritBaslik("Ödemeler", if (gec.isNotEmpty()) "${gec.size} gecikmiş ödeme" else gelen.firstOrNull()?.let { "Sıradaki: ${it.s.name}, ${daysText(it.d).lowercase(Locale("tr"))}" } ?: monthTitle(ym))
    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 180.dp)) {
        item { Kart {
            AySecici(ym) { ym = it; gun = null }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp)) { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach { Text(it, Modifier.weight(1f), color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) } }
            val bos = ym.atDay(1).dayOfWeek.value - 1
            // Ay sonunda önümüzdeki iki hafta da görünsün diye takvim gelecek aya taşar
            val son = if (ym == YearMonth.now()) maxOf(ym.lengthOfMonth(), today.dayOfMonth + 14) else ym.lengthOfMonth()
            (0 until (bos + son + 6) / 7 * 7).chunked(7).forEach { h -> Row(Modifier.fillMaxWidth()) {
                h.forEach { n -> Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) { if (n >= bos) { val d = ym.atDay(1).plusDays((n - bos).toLong()); val disi = d.month != ym.month; val v = gunluk[d].orEmpty(); val acik = v.any { !it.odendi }; val sec = d == gun
                    Box(Modifier.size(39.dp).clip(CircleShape).background(if (sec) Accent else if (d == today) Color(0xFF15151C) else if (acik) SOLUK else Color.Transparent).clickable(enabled = v.isNotEmpty()) { gun = if (sec) null else d }, contentAlignment = Alignment.Center) {
                        Text("${d.dayOfMonth}", color = if (sec || d == today) Color.White else if (acik) (if (d.isBefore(today)) Danger else Accent) else if (v.isNotEmpty() || disi) Muted else Ink, fontSize = 16.sp, fontWeight = if (v.isNotEmpty() || d == today) FontWeight.Bold else FontWeight.Medium)
                        if (d == today && acik && !sec) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(4.dp).clip(CircleShape).background(Color.White)) } } } }
                repeat(7 - h.size) { Spacer(Modifier.weight(1f)) } } }
        } }
        item { Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf("Kalan" to kalan, "Ödenen" to odenen).forEach { (a, t) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(16.dp, 13.dp)) { Text(a, color = Muted, fontSize = 13.sp); Text(money(t), color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1) } } } }
        val g = gun
        if (g != null) { item { Section(g.format(trFmt), sag = money(gunluk[g].orEmpty().sumOf { it.tutar(st) })) }; item { VadeKarti(gunluk[g].orEmpty(), st, ops, today) { true } } }
        else {
            if (gec.isNotEmpty()) { item { Section("Geciken", Danger, "${gec.size}") }; item { VadeKarti(gec, st, ops, today) { true } } }
            item { Section("Yaklaşan", sag = if (gelen.isEmpty()) "" else money(gelen.sumOf { it.tutar(st) })) }
            item { if (gelen.isEmpty()) Kart { Text("30 gün içinde ödeme yok. + ile abonelik ya da fatura ekle.", color = Muted, fontSize = 14.sp) } else VadeKarti(gelen.take(12), st, ops, today) { it === gelen[0] || it.d <= today.plusDays(3) } }
            if (deneme.isNotEmpty()) { item { Section("Ücretsiz denemeler") }; item { Kart { deneme.forEach { s -> val d = LocalDate.ofEpochDay(s.trialEnd); SubRow(s, st, ops, sub = "${d.format(trShort)} bitiyor, ${daysText(d, today).lowercase(Locale("tr"))}") } } } }
            if (active.isNotEmpty()) {
                item { Section("Her ay", sag = money(aylik)) }
                item { Kart { listOf("Faturalar" to active.filter { it.bill }.sumOf { st.toTry(it.monthly, it.currency) }, "Abonelikler" to active.filter { !it.bill }.sumOf { st.toTry(it.monthly, it.currency) }, "Bu ayki harcamalar" to spent, "Yıllık toplam" to aylik * 12).forEachIndexed { i, (a, t) -> if (i > 0) Cizgi(); Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) { Text(a, Modifier.weight(1f), color = Ink, fontSize = 15.sp); Text(money(t), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold) } }
                    if (st.budget > 0) { Cizgi(); Text(if (aylik > st.budget) "Bütçe aşıldı: ${money(aylik - st.budget)} fazla" else "Bütçe ${money(st.budget)}, kalan ${money(st.budget - aylik)}", Modifier.padding(top = 10.dp), color = if (aylik > st.budget) Danger else Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) } } }
                item { Section("Kategoriler") }; item { Breakdown(active.groupBy { it.category }.mapValues { e -> e.value.sumOf { st.toTry(it.monthly, it.currency) } }, aylik) }
                if (st.members.size > 1) { item { Section("Kişiler") }; item { Breakdown(active.groupBy { it.owner }.mapValues { e -> e.value.sumOf { st.toTry(it.monthly, it.currency) } }, aylik) } }
            }
            if (birakilan > 0) item { Text("İptal ettiklerinle ayda ${money(birakilan)} tasarruf ediyorsun.", Modifier.padding(22.dp, 16.dp), color = Muted, fontSize = 14.sp) }
        }
    }
}

/** Fatura ve abonelikler tek sayfada; ay ay gezilir. */
@Composable
fun OdemelerEkrani(subs: List<Sub>, st: Settings, ops: Ops, ekle: () -> Unit) {
    var tur by remember { mutableIntStateOf(0) }; var ym by remember { mutableStateOf(YearMonth.now()) }; var kisi by remember { mutableStateOf("Hepsi") }; val today = LocalDate.now(); val cam = rememberSiviCam()
    val l = subs.filter { (tur == 0 || (tur == 1) == it.bill) && (kisi == "Hepsi" || it.owner == kisi) }; val v = vadeler(l, ym); val acik = v.filter { !it.odendi }
    val gec = acik.filter { it.d.isBefore(today) }; val hafta = acik.filter { !it.d.isBefore(today) && it.d <= today.plusDays(7) }; val sonra = acik.filter { it.d > today.plusDays(7) }; val odendi = v.filter { it.odendi }
    val buAyYok = l.filter { s -> s.active && v.none { it.s.id == s.id } }.sortedBy { it.name.lowercase(Locale("tr")) }; val iptal = l.filter { !it.active }
    SeritBaslik("Ödemeler", "Faturalar ve abonelikler")
    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 180.dp)) {
        item { Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(4.dp).siviCam(cam, tur, Accent, false)) { listOf("Hepsi", "Fatura", "Abonelik").forEachIndexed { i, t -> Text(t, Modifier.weight(1f).camYer(cam, i).clip(RoundedCornerShape(20.dp)).clickable { tur = i }.padding(vertical = 10.dp), color = if (tur == i) Accent else Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) } } }
        if (st.members.size > 1) item { Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 12.dp)) { (listOf("Hepsi") + st.members).forEach { Chip(it, kisi == it) { kisi = it } } } }
        item { Kart(Modifier.padding(top = 12.dp)) { AySecici(ym) { ym = it }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { listOf("Kalan" to acik, "Ödenen" to odendi, "Toplam" to v).forEach { (a, x) -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(a, color = Muted, fontSize = 12.sp); Text(money(x.sumOf { it.tutar(st) }), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1) } } } } }
        if (l.isEmpty()) item { Spacer(Modifier.height(14.dp)); EmptyState(Icons.Rounded.Receipt, Accent, "Henüz kayıt yok", "Elektrik, su, internet, Netflix… tek dokunuşla ekle.", "Ekle", ekle) }
        listOf(Triple("Gecikti", gec, true), Triple("Bu hafta", hafta, true), Triple(if (ym == YearMonth.now()) "Sonra" else "Bekleyen", sonra, false), Triple("Ödendi", odendi, false)).forEach { (a, x, ode) -> if (x.isNotEmpty()) { item { Section(a, if (a == "Gecikti") Danger else Ink, money(x.sumOf { it.tutar(st) })) }; item { VadeKarti(x, st, ops, today) { ode } } } }
        if (buAyYok.isNotEmpty()) { item { Section("Bu ay ödemesi yok") }; item { Kart { buAyYok.forEach { s -> SubRow(s, st, ops, sub = s.nextDue(today)?.let { "Sıradaki ${it.format(trFmt)}" } ?: "Bitti") } } } }
        if (iptal.isNotEmpty()) { item { Section("İptal edilenler") }; item { Kart(Modifier.alpha(.6f)) { iptal.forEach { SubRow(it, st, ops, sub = "İptal edildi · ${it.owner}") } } } }
    }
}

/** Harcama: ayın toplamı, son altı ay ve nereye gittiği. Kategoriye dokununca liste süzülür. */
@Composable
fun ExpensesScreen(list: List<Expense>, subs: List<Sub>, st: Settings, onEdit: (Expense) -> Unit) {
    var ym by remember { mutableStateOf(YearMonth.now()) }; var kisi by remember { mutableStateOf("Hepsi") }; var cat by remember { mutableStateOf("") }; val today = LocalDate.now()
    val benim = list.filter { kisi == "Hepsi" || it.owner == kisi }; val ay = benim.filter { YearMonth.from(it.day) == ym }; val top = ay.sumOf { st.toTry(it.amount, it.currency) }; val once = monthSpend(benim, st, ym.minusMonths(1))
    val goster = ay.filter { cat.isEmpty() || it.category == cat }.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.id }); val sabit = vadeler(subs.filter { kisi == "Hepsi" || it.owner == kisi }, ym).sumOf { it.tutar(st) }
    val son = (5 downTo 0).map { ym.minusMonths(it.toLong()) }.map { it to monthSpend(benim, st, it) }; val enb = son.maxOf { it.second }.coerceAtLeast(1.0)
    SeritBaslik("Harcama", monthTitle(ym))
    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 180.dp)) {
        item { Kart { AySecici(ym) { ym = it; cat = "" }
            Text(money(top), Modifier.fillMaxWidth().padding(top = 4.dp), color = Ink, fontSize = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            val gun = if (ym == YearMonth.now()) today.dayOfMonth else ym.lengthOfMonth(); val f = top - once
            Text("Günde ${money(top / gun)}" + if (once > 0) ", geçen aydan ${money(kotlin.math.abs(f))} ${if (f >= 0) "fazla" else "az"}" else "", Modifier.fillMaxWidth(), color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp).height(128.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) { son.forEach { (a, t) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { ym = a; cat = "" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height((6 + 96 * (t / enb)).dp).clip(RoundedCornerShape(10.dp)).background(if (a == ym) Accent else SOLUK)); Text(a.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale("tr")), Modifier.padding(top = 5.dp), color = if (a == ym) Accent else Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) } } }
            if (st.spendBudget > 0) Text(if (top > st.spendBudget) "Bütçe aşıldı: ${money(top - st.spendBudget)} fazla" else "Bütçe ${money(st.spendBudget)}, kalan ${money(st.spendBudget - top)}", Modifier.padding(top = 12.dp), color = if (top > st.spendBudget) Danger else Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Fatura ve aboneliklerle bu ay ${money(top + sabit)}", Modifier.padding(top = 10.dp), color = Muted, fontSize = 13.sp) } }
        if (st.members.size > 1) item { Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 12.dp)) { (listOf("Hepsi") + st.members).forEach { Chip(it, kisi == it) { kisi = it } } } }
        if (ay.isEmpty()) item { Spacer(Modifier.height(14.dp)); EmptyState(Icons.Rounded.ShoppingCart, Accent, "Bu ay harcama yok", "Market, yemek, akaryakıt… + ile ekle.") }
        else { item { Section("Nereye gitti") }; item { Breakdown(ay.groupBy { it.category }.mapValues { e -> e.value.sumOf { st.toTry(it.amount, it.currency) } }, top, cat) { cat = if (cat == it) "" else it } } }
        goster.groupBy { it.date }.forEach { (d, x) -> val g = LocalDate.ofEpochDay(d)
            item { Section(when (g) { today -> "Bugün"; today.minusDays(1) -> "Dün"; else -> g.format(dayLabelFmt) }, sag = money(x.sumOf { st.toTry(it.amount, it.currency) })) }
            item { Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 4.dp)) { x.forEachIndexed { i, e -> if (i > 0) Cizgi()
                Row(Modifier.fillMaxWidth().clickable { onEdit(e) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { IconTile(expenseVector(e.category), GRI, 42); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(e.note.ifBlank { e.category }, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); listOf(if (e.note.isBlank()) "" else e.category, if (st.members.size > 1) e.owner else "").filter { it.isNotEmpty() }.joinToString(" · ").let { if (it.isNotEmpty()) Text(it, color = Muted, fontSize = 13.sp, maxLines = 1) } }
                    Column(horizontalAlignment = Alignment.End) { Text(money(e.amount, e.currency), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp); if (e.currency != "TRY") Text("≈ " + money(st.toTry(e.amount, e.currency)), color = Muted, fontSize = 11.sp) } } } } } }
    }
}

/** Gerçek kart gibi: banka, son dört hane, borç ve son ödeme günü. */
@Composable
fun BuyukKart(k: PayCardInfo, s: Sub?, borc: Double, durum: Pair<String, Color>?, renk: Color, onClick: () -> Unit) = Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).fillMaxWidth().height(if (s != null) 178.dp else 116.dp).clip(RoundedCornerShape(26.dp)).background(renk).clickable(onClick = onClick).padding(18.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(k.title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(listOf(if (k.last4.isEmpty()) "" else "•••• ${k.last4}", k.network, k.owner).filter { it.isNotEmpty() }.joinToString("  "), color = Color(0xD9FFFFFF), fontSize = 14.sp, maxLines = 1) }; BrandLogo(k.issuer, 42.dp) { Icon(Icons.Rounded.CreditCard, null, Modifier.size(30.dp), tint = Color.White) } }
    Spacer(Modifier.weight(1f)); val sure = k.monthsLeft()
    if (sure != null && sure <= 2) Text(if (sure < 0) "Kartın süresi doldu" else "Kartın süresi doluyor, ${k.expText}", Modifier.padding(bottom = 6.dp), color = Color(0xFFFFD9A0), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    if (s != null) Row { Column(Modifier.weight(1f)) { Text("Borç", color = Color(0xCCFFFFFF), fontSize = 13.sp); Text(if (borc > 0) money(borc) else "Yok", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        Column(horizontalAlignment = Alignment.End) { Text("Son ödeme", color = Color(0xCCFFFFFF), fontSize = 13.sp); Text(durum?.first?.removePrefix("Son ödeme ") ?: s.nextDue()?.format(trShort).orEmpty(), color = Color.White, fontSize = if ((durum?.first?.length ?: 0) > 14) 14.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 1) } }
}
