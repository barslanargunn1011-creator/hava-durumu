package com.barslan.abonelik

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dayLabelFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM EEEE", Locale("tr"))

private fun monthTitle(ym: YearMonth): String =
    ym.month.getDisplayName(java.time.format.TextStyle.FULL, Locale("tr")).replaceFirstChar { it.uppercase() } + " " + ym.year

@Composable
private fun RowDivider() = Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(1.dp).background(Color(0x1416192B)))

/** Bölüm başlığı: solda ad, sağda sayı. */
@Composable
fun GroupTitle(text: String, count: Int? = null, color: Color = Ink) {
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, Modifier.weight(1f), color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (count != null) Text("$count", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Renkli küçük durum etiketi. */
@Composable
fun StatusPill(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Boş liste: büyük ikon, açıklama ve isteğe bağlı buton. */
@Composable
fun EmptyState(icon: ImageVector, color: Color, title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Glass(Modifier.padding(horizontal = 16.dp), pad = 24) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconTile(icon, color, 68)
            Spacer(Modifier.height(14.dp))
            Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(4.dp))
            Text(text, color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                SmallBtn(action, color = color, onClick = onAction)
            }
        }
    }
}

/** Ödeme sıklığı: Hafta / Ay / Yıl tek satırlık segment kontrolü. */
@Composable
fun CycleSegments(selected: Cycle, onPick: (Cycle) -> Unit) {
    val cam = rememberSiviCam()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x1216192B)).padding(4.dp).siviCam(cam, selected.ordinal, Accent, false)) {
        Cycle.values().forEach { cy ->
            val on = selected == cy
            Box(
                Modifier.weight(1f).camYer(cam, cy.ordinal).clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(cy) }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(cy.label, color = if (on) Accent else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

// ---------- Faturalar ----------

private fun billStatus(s: Sub, today: LocalDate): Pair<String, Color> {
    val warn = Color(0xFFFF9F1C)
    if (!s.active) return "İptal edildi" to Muted
    if (s.overdue(today).isNotEmpty()) return "Gecikti" to Danger
    val n = s.nextDue(today) ?: return "Bitti" to Muted
    val days = today.until(n, ChronoUnit.DAYS)
    return when {
        days == 0L -> "Bugün" to warn
        days <= 7L -> "$days gün kaldı" to warn
        else -> "${n.format(trShort)} · ${s.cycleText}" to Ok
    }
}

@Composable
fun BillScreen(bills: List<Sub>, st: Settings, ops: Ops, onAdd: () -> Unit) {
    var owner by remember { mutableStateOf("Hepsi") }
    val today = LocalDate.now()
    val shown = bills.filter { owner == "Hepsi" || it.owner == owner }
    val active = shown.filter { it.active }
    val late = active.filter { it.overdue(today).isNotEmpty() }.sortedBy { it.name }
    val rest = active.filter { it !in late }
    val soon = rest.filter { s -> s.nextDue(today)?.let { today.until(it, ChronoUnit.DAYS) <= 7L } == true }
        .sortedBy { it.nextDue(today)?.toEpochDay() ?: Long.MAX_VALUE }
    val later = rest.filter { it !in soon }.sortedBy { it.nextDue(today)?.toEpochDay() ?: Long.MAX_VALUE }
    val passive = shown.filter { !it.active }
    val monthly = active.sumOf { st.toTry(it.monthly, it.currency) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 170.dp)) {
        Header("Faturalar", "${active.size} aktif fatura")
        Hero(Modifier.padding(horizontal = 16.dp)) {
            Text("Aylık fatura yükü", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Text(money(monthly), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Row {
                HeroStat("Toplam fatura", "${active.size}", Modifier.weight(1f))
                HeroStat("Yaklaşan", "${soon.size}", Modifier.weight(1f))
                HeroStat("Gecikmiş", "${late.size}", Modifier.weight(1f))
            }
        }
        if (st.members.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 14.dp)) {
                (listOf("Hepsi") + st.members).forEach { Chip(it, owner == it) { owner = it } }
            }
        }
        if (shown.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            EmptyState(Icons.Rounded.Receipt, Accent, "Henüz fatura yok",
                "Elektrik, su, doğalgaz, internet… tek dokunuşla ekle.", "Fatura ekle", onAdd)
        }
        if (late.isNotEmpty()) {
            GroupTitle("Gecikmiş", late.size, Danger)
            BillCard(late, ops, today)
        }
        if (soon.isNotEmpty()) {
            GroupTitle("Yaklaşan · 7 gün", soon.size)
            BillCard(soon, ops, today)
        }
        if (later.isNotEmpty()) {
            GroupTitle("Diğer faturalar", later.size)
            BillCard(later, ops, today)
        }
        if (passive.isNotEmpty()) {
            GroupTitle("İptal edilenler", passive.size)
            BillCard(passive, ops, today)
        }
    }
}

@Composable
private fun BillCard(list: List<Sub>, ops: Ops, today: LocalDate) {
    Glass(Modifier.padding(horizontal = 16.dp), pad = 6) {
        list.forEachIndexed { i, s ->
            if (i > 0) RowDivider()
            BillRow(s, ops, today)
        }
    }
}

@Composable
private fun BillRow(s: Sub, ops: Ops, today: LocalDate) {
    val (label, tone) = billStatus(s, today)
    val tile = PALETTE[s.color % PALETTE.size]
    Row(
        Modifier.fillMaxWidth().clickable { ops.open(s) }.padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandLogo(s.name, 44.dp) { IconTile(subIcon(s), tile, 44) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.owner, color = Muted, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            StatusPill(label, tone)
        }
        Text(money(s.amount, s.currency), color = Ink, fontWeight = FontWeight.Bold)
    }
}

// ---------- Ödemeler ----------

@Composable
fun Payments(subs: List<Sub>, st: Settings, ops: Ops) {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val today = LocalDate.now()
    val rows = subs.filter { it.active || it.paid.isNotEmpty() }
        .flatMap { s -> s.dues(ym.atDay(1), ym.atEndOfMonth()).map { s to it } }
        .sortedBy { it.second }
    fun amt(s: Sub, d: LocalDate): Double = st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency)
    val total = rows.sumOf { (s, d) -> amt(s, d) }
    val paidRows = rows.filter { (s, d) -> s.isPaid(d) }
    val paid = paidRows.sumOf { (s, d) -> amt(s, d) }
    val lateRows = rows.filter { (s, d) -> !s.isPaid(d) && d.isBefore(today) }
    val openRows = rows.filter { (s, d) -> !s.isPaid(d) && !d.isBefore(today) }
    val pct = if (total > 0) (paid / total).toFloat().coerceIn(0f, 1f) else 0f

    LazyColumn(contentPadding = PaddingValues(bottom = 170.dp)) {
        item { Header("Ödemeler", "Ay ay ödeme takibi") }
        item {
            Hero(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeroBtn("‹") { ym = ym.minusMonths(1) }
                    Text(monthTitle(ym), Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp, textAlign = TextAlign.Center)
                    HeroBtn("›") { ym = ym.plusMonths(1) }
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { pct }, modifier = Modifier.size(108.dp), color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.28f), strokeWidth = 10.dp
                        )
                        Text("${(pct * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    }
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(
                            when { rows.isEmpty() -> "Ödeme yok"; total - paid > 0 -> "Kalan"; else -> "Hepsi ödendi" },
                            color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp
                        )
                        Text(money(total - paid), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("Toplam ${money(total)}", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                        Text("Ödendi ${money(paid)}", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                    }
                }
            }
        }
        if (rows.isEmpty()) item {
            EmptyState(Icons.Rounded.Payments, Accent, "Bu ay ödeme yok", "Abonelik ve faturaların ödeme günleri burada listelenir.")
        }
        if (lateRows.isNotEmpty()) {
            item { GroupTitle("Gecikmiş", lateRows.size, Danger) }
            item { PayCard(lateRows, ops, today) }
        }
        if (openRows.isNotEmpty()) {
            item { GroupTitle("Bekleyen", openRows.size) }
            item { PayCard(openRows, ops, today) }
        }
        if (paidRows.isNotEmpty()) {
            item { GroupTitle("Ödenenler", paidRows.size, Ok) }
            item { PayCard(paidRows, ops, today) }
        }
    }
}

@Composable
private fun PayCard(rows: List<Pair<Sub, LocalDate>>, ops: Ops, today: LocalDate) {
    Glass(Modifier.padding(horizontal = 16.dp), pad = 6) {
        rows.forEachIndexed { i, (s, d) ->
            if (i > 0) RowDivider()
            PayRow(s, d, ops, today)
        }
    }
}

@Composable
private fun PayRow(s: Sub, d: LocalDate, ops: Ops, today: LocalDate) {
    val isPaid = s.isPaid(d)
    val late = !isPaid && d.isBefore(today)
    Row(
        Modifier.fillMaxWidth().clickable { ops.open(s) }.padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(if (isPaid) Ok else Color.Transparent)
                .border(2.dp, if (isPaid) Ok else if (late) Danger else Color(0x4016192B), CircleShape)
                .clickable { if (isPaid) ops.unpaid(s, d) else ops.paid(s, d, null) },
            contentAlignment = Alignment.Center
        ) {
            if (isPaid) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        BrandLogo(s.name, 40.dp) { IconTile(subIcon(s), PALETTE[s.color % PALETTE.size], 40) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            StatusPill(
                when { isPaid -> "Ödendi · ${d.format(trShort)}"; late -> "Gecikti · ${d.format(trShort)}"; else -> "${d.format(trShort)} · ${s.owner}" },
                when { isPaid -> Ok; late -> Danger; else -> Muted }
            )
        }
        Text(money(s.paid[d.toEpochDay()] ?: s.amount, s.currency), color = if (isPaid) Ok else Ink, fontWeight = FontWeight.Bold)
    }
}

// ---------- Harcamalar ----------

@Composable
fun ExpensesScreen(list: List<Expense>, subs: List<Sub>, st: Settings, onEdit: (Expense) -> Unit) {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    var owner by remember { mutableStateOf("Hepsi") }
    var cat by remember { mutableStateOf("") }
    val mine = list.filter { owner == "Hepsi" || it.owner == owner }
    val month = mine.filter { YearMonth.from(it.day) == ym }
    val shown = month.filter { cat.isEmpty() || it.category == cat }
        .sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.id })
    val total = month.sumOf { st.toTry(it.amount, it.currency) }
    val prev = monthSpend(mine, st, ym.minusMonths(1))
    val today = LocalDate.now()
    val daysGone = if (ym == YearMonth.now()) today.dayOfMonth else ym.lengthOfMonth()
    val fixed = subs.filter { it.active || it.paid.isNotEmpty() }
        .flatMap { s -> s.dues(ym.atDay(1), ym.atEndOfMonth()).map { s to it } }
        .filter { owner == "Hepsi" || it.first.owner == owner }
        .sumOf { (s, d) -> st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency) }
    val cats = month.groupBy { it.category }
        .map { (k, v) -> k to v.sumOf { st.toTry(it.amount, it.currency) } }
        .sortedByDescending { it.second }

    LazyColumn(contentPadding = PaddingValues(bottom = 170.dp)) {
        item { Header("Harcamalar", "Günlük harcama takibi") }
        item {
            Hero(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeroBtn("‹") { ym = ym.minusMonths(1) }
                    Text(monthTitle(ym), Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp, textAlign = TextAlign.Center)
                    HeroBtn("›") { ym = ym.plusMonths(1) }
                }
                Spacer(Modifier.height(14.dp))
                Text("Bu ay harcanan", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                Text(money(total), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                val diff = total - prev
                Text(
                    buildString {
                        append("Günlük ort. ${money(if (daysGone > 0) total / daysGone else 0.0)}")
                        if (prev > 0) append(" · geçen aya göre ${if (diff >= 0) "+" else "−"}${money(kotlin.math.abs(diff))}")
                    },
                    color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp
                )
                if (st.spendBudget > 0) {
                    Spacer(Modifier.height(14.dp))
                    val r = (total / st.spendBudget).toFloat()
                    Text(
                        if (r > 1f) "Bütçe aşıldı: ${money(total - st.spendBudget)} fazla"
                        else "Bütçe ${money(st.spendBudget)} · kalan ${money(st.spendBudget - total)}",
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { r.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (r > 1f) Color(0xFFFFD166) else Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row {
                    HeroStat("Harcama", money(total), Modifier.weight(1f))
                    HeroStat("Abonelik+Fatura", money(fixed), Modifier.weight(1f))
                    HeroStat("Toplam çıkış", money(total + fixed), Modifier.weight(1f))
                }
            }
        }
        if (st.members.size > 1) item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 14.dp)) {
                (listOf("Hepsi") + st.members).forEach { Chip(it, owner == it) { owner = it } }
            }
        }
        if (cats.isNotEmpty()) {
            item { GroupTitle("Kategoriler", cats.size) }
            items(cats.chunked(2)) { pair ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { (k, v) ->
                        CatCard(Modifier.weight(1f), k, v, if (total > 0) (v / total).toFloat() else 0f, cat == k) {
                            cat = if (cat == k) "" else k
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (shown.isEmpty()) item {
            EmptyState(Icons.Rounded.ShoppingCart, Color(0xFFFF9F1C), "Bu ay harcama yok",
                "Market, yemek, akaryakıt… + ile hızlıca ekle.")
        }
        shown.groupBy { it.date }.forEach { (d, dayItems) ->
            item {
                val day = LocalDate.ofEpochDay(d)
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when (day) { today -> "Bugün"; today.minusDays(1) -> "Dün"; else -> day.format(dayLabelFmt) },
                        color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                    )
                    Text(money(dayItems.sumOf { st.toTry(it.amount, it.currency) }), color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            item {
                Glass(Modifier.padding(horizontal = 16.dp), pad = 6) {
                    dayItems.forEachIndexed { i, e ->
                        if (i > 0) RowDivider()
                        ExpRow(e, st, multi = st.members.size > 1) { onEdit(e) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatCard(modifier: Modifier, cat: String, amount: Double, share: Float, selected: Boolean, onClick: () -> Unit) {
    val col = PALETTE[EXPENSE_CATS.indexOf(cat).coerceAtLeast(0) % PALETTE.size]
    Column(
        modifier.clip(RoundedCornerShape(22.dp))
            .background(if (selected) col.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.8f))
            .border(if (selected) 2.dp else 1.dp, if (selected) col else Color(0x1416192B), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick).padding(14.dp)
    ) {
        IconTile(expenseVector(cat), col, 38)
        Spacer(Modifier.height(10.dp))
        Text(cat, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(money(amount), color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { share.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
            color = col, trackColor = Color(0x1416192B)
        )
        Spacer(Modifier.height(4.dp))
        Text("%${(share * 100).toInt()}", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun ExpRow(e: Expense, st: Settings, multi: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(expenseVector(e.category), PALETTE[EXPENSE_CATS.indexOf(e.category).coerceAtLeast(0) % PALETTE.size], 42)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.note.ifBlank { e.category }, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.category + if (multi) " · ${e.owner}" else "", color = Muted, fontSize = 12.sp, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("−" + money(e.amount, e.currency), color = Ink, fontWeight = FontWeight.Bold)
            if (e.currency != "TRY") Text("≈ " + money(st.toTry(e.amount, e.currency)), color = Muted, fontSize = 11.sp)
        }
    }
}

// ---------- Ayarlar ----------

@Composable
private fun SettingsGroup(title: String, icon: ImageVector, color: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(start = 4.dp, top = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, color, 30)
            Spacer(Modifier.width(10.dp))
            Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Glass(pad = 14, content = content)
    }
}

@Composable
private fun ActionRow(icon: ImageVector, color: Color, title: String, sub: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, color, 38)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, color = Muted, fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

@Composable
fun SettingsScreen(st: Settings, save: (Settings) -> Unit, reloaded: () -> Unit) {
    val c = LocalContext.current
    // Ödeme takvimini .ics dosyası olarak kaydeder
    val icsSave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                c.contentResolver.openOutputStream(uri)?.use { it.write(paymentsIcs(Store.subs(c)).toByteArray(Charsets.UTF_8)) }
            }.isSuccess
            Toast.makeText(c, if (ok) "Ödeme takvimi kaydedildi" else "Kaydedilemedi", Toast.LENGTH_SHORT).show()
        }
    }
    var budget by remember(st) { mutableStateOf(fmtNum(st.budget)) }
    var spendBudget by remember(st) { mutableStateOf(fmtNum(st.spendBudget)) }
    var usd by remember(st) { mutableStateOf(fmtNum(st.usd)) }
    var eur by remember(st) { mutableStateOf(fmtNum(st.eur)) }
    var gbp by remember(st) { mutableStateOf(fmtNum(st.gbp)) }
    var member by remember { mutableStateOf("") }
    var importOpen by remember { mutableStateOf(false) }
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    fun commit() = save(st.copy(
        budget = parseNum(budget) ?: 0.0,
        spendBudget = parseNum(spendBudget) ?: 0.0,
        usd = parseNum(usd) ?: st.usd,
        eur = parseNum(eur) ?: st.eur,
        gbp = parseNum(gbp) ?: st.gbp
    ))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 170.dp)) {
        Header("Ayarlar", "Bütçe, kurlar, aile ve yedek")
        Hero(Modifier.padding(horizontal = 16.dp)) {
            Text("Aylık bütçe", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Text(if (st.budget > 0) money(st.budget) else "Kapalı", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Row {
                HeroStat("Harcama bütçesi", if (st.spendBudget > 0) money(st.spendBudget) else "Kapalı", Modifier.weight(1f))
                HeroStat("Hatırlatma", "%02d:00".format(st.hour), Modifier.weight(1f))
                HeroStat("Kişi", "${st.members.size}", Modifier.weight(1f))
            }
        }

        SettingsGroup("Bütçe", Icons.Rounded.AccountBalanceWallet, Accent) {
            OutlinedTextField(budget, { budget = it }, singleLine = true, label = { Text("Aylık bütçe (₺, 0 = kapalı)") },
                keyboardOptions = decimal, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(spendBudget, { spendBudget = it }, singleLine = true, label = { Text("Aylık harcama bütçesi (₺, 0 = kapalı)") },
                keyboardOptions = decimal, modifier = Modifier.fillMaxWidth())
        }

        SettingsGroup("Döviz kurları", Icons.Rounded.CurrencyExchange, Color(0xFF8B5CF6)) {
            Text("Kurları kendin güncelle (1 birim = ₺)", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Row {
                OutlinedTextField(usd, { usd = it }, singleLine = true, label = { Text("USD") }, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(eur, { eur = it }, singleLine = true, label = { Text("EUR") }, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(gbp, { gbp = it }, singleLine = true, label = { Text("GBP") }, keyboardOptions = decimal, modifier = Modifier.weight(1f))
            }
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Wide("Bütçe ve kurları kaydet", Accent) { commit(); Toast.makeText(c, "Kaydedildi", Toast.LENGTH_SHORT).show() }
        }

        SettingsGroup("Hatırlatma", Icons.Rounded.Notifications, Color(0xFFFF9F1C)) {
            Text("Ödeme günü bildirimi bu saatte gelir.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Chips(listOf(8, 9, 10, 12, 14, 18, 20).map { "%02d:00".format(it) }, "%02d:00".format(st.hour)) {
                save(st.copy(hour = it.take(2).toInt()))
            }
            Spacer(Modifier.height(4.dp))
            ActionRow(Icons.Rounded.Notifications, Color(0xFFFF9F1C), "Bildirimi şimdi dene", "Bugünkü ödemeler için bildirim gönderir") {
                Reminders.check(c)
            }
        }

        SettingsGroup("Aile üyeleri", Icons.Rounded.People, Color(0xFF14B8A6)) {
            st.members.forEachIndexed { i, m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(PALETTE[i % PALETTE.size]), contentAlignment = Alignment.Center) {
                        Text(m.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(m, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (st.members.size > 1) SmallBtn("Kaldır", Danger) { save(st.copy(members = st.members - m)) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(member, { member = it }, singleLine = true, label = { Text("Yeni kişi (Annem, Eşim…)") },
                    modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                SmallBtn("Ekle") {
                    val n = member.trim()
                    if (n.isNotEmpty() && n !in st.members) save(st.copy(members = st.members + n))
                    member = ""
                }
            }
        }

        SettingsGroup("Yedek ve veri", Icons.Rounded.Backup, Accent) {
            ActionRow(Icons.Rounded.Share, Accent, "Yedeği paylaş", "JSON metni; kartların yalnız son 4 hanesi gider") {
                val text = Store.exportAll(c)
                c.startActivity(Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Ödemeler yedeği").putExtra(Intent.EXTRA_TEXT, text),
                    "Yedeği gönder"
                ))
            }
            ActionRow(Icons.Rounded.ContentCopy, Color(0xFF3D7BF0), "Yedeği panoya kopyala") {
                c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("yedek", Store.exportAll(c)))
                Toast.makeText(c, "Kopyalandı", Toast.LENGTH_SHORT).show()
            }
            ActionRow(Icons.Rounded.Share, Color(0xFF30B0C7), "Ödeme takvimini dışa aktar", ".ics dosyası, önümüzdeki 12 ay") {
                icsSave.launch("odemeler.ics")
            }
            ActionRow(Icons.Rounded.Restore, Color(0xFFFF9F1C), "Yedekten geri yükle", "Mevcut kayıtların yerine geçer") { importOpen = true }
        }
        Text(
            "Veriler yalnızca telefonda saklanır. İnternet, hesap ve reklam yok.",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 26.dp, vertical = 14.dp)
        )
    }

    if (importOpen) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importOpen = false },
            title = { Text("Yedekten geri yükle") },
            text = {
                Column {
                    Text("Yedek metnini yapıştır. Mevcut kayıtların yerine geçer.", fontSize = 13.sp, color = Muted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().height(160.dp))
                }
            },
            confirmButton = {
                TextButton({
                    val ok = Store.importAll(c, text)
                    Toast.makeText(c, if (ok) "Geri yüklendi" else "Yedek okunamadı", Toast.LENGTH_SHORT).show()
                    if (ok) { importOpen = false; reloaded() }
                }) { Text("Geri yükle") }
            },
            dismissButton = { TextButton({ importOpen = false }) { Text("Vazgeç") } }
        )
    }
}
