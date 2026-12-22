package com.barslan.abonelik

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import java.time.format.TextStyle
import java.util.Locale

private val dayHead: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM EEEE", Locale("tr"))

fun newExpense(st: Settings) = Expense(id = System.currentTimeMillis(), amount = 0.0, category = "Market", owner = st.members.first())

/** Seçili ayda bir kişinin (ya da herkesin) harcamaları, TL karşılığıyla. */
fun monthSpend(list: List<Expense>, st: Settings, ym: YearMonth): Double =
    list.filter { YearMonth.from(it.day) == ym }.sumOf { st.toTry(it.amount, it.currency) }

@Composable
fun ExpensesScreen(list: List<Expense>, subs: List<Sub>, st: Settings, onEdit: (Expense) -> Unit) {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    var owner by remember { mutableStateOf("Hepsi") }
    var cat by remember { mutableStateOf("Hepsi") }
    val mine = list.filter { owner == "Hepsi" || it.owner == owner }
    val month = mine.filter { YearMonth.from(it.day) == ym }
    val shown = month.filter { cat == "Hepsi" || it.category == cat }.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.id })
    val total = month.sumOf { st.toTry(it.amount, it.currency) }
    val prev = monthSpend(mine, st, ym.minusMonths(1))
    val today = LocalDate.now()
    val daysGone = if (ym == YearMonth.now()) today.dayOfMonth else ym.lengthOfMonth()
    val fixed = subs.filter { it.active || it.paid.isNotEmpty() }
        .flatMap { s -> s.dues(ym.atDay(1), ym.atEndOfMonth()).map { s to it } }
        .filter { owner == "Hepsi" || it.first.owner == owner }
        .sumOf { (s, d) -> st.toTry(s.paid[d.toEpochDay()] ?: s.amount, s.currency) }
    val title = ym.month.getDisplayName(TextStyle.FULL, Locale("tr")).replaceFirstChar { it.uppercase() } + " " + ym.year

    LazyColumn(contentPadding = PaddingValues(bottom = 170.dp)) {
        item { Header("Harcamalar", "Günlük harcama takibi") }
        item {
            Glass(Modifier.padding(horizontal = 16.dp), pad = 18) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallBtn("‹") { ym = ym.minusMonths(1) }
                    Text(title, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, textAlign = TextAlign.Center)
                    SmallBtn("›") { ym = ym.plusMonths(1) }
                }
                Spacer(Modifier.height(14.dp))
                Text("Bu ay harcanan", color = Muted, fontSize = 13.sp)
                Text(money(total), color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                val diff = total - prev
                Text(
                    buildString {
                        append("Günlük ort. ${money(if (daysGone > 0) total / daysGone else 0.0)}")
                        if (prev > 0) append(" · geçen aya göre ${if (diff >= 0) "+" else "−"}${money(kotlin.math.abs(diff))}")
                    },
                    color = Muted, fontSize = 12.sp
                )
                if (st.spendBudget > 0) {
                    Spacer(Modifier.height(12.dp))
                    val r = (total / st.spendBudget).toFloat()
                    Text(
                        if (r > 1f) "Harcama bütçesi aşıldı: ${money(total - st.spendBudget)} fazla"
                        else "Bütçe ${money(st.spendBudget)} · kalan ${money(st.spendBudget - total)}",
                        color = if (r > 1f) Danger else Ink, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { r.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (r > 1f) Danger else if (r > 0.85f) Color(0xFFFF9F1C) else Ok, trackColor = Color(0x1416192B)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    Stat("Harcama", money(total), Ink, Modifier.weight(1f))
                    Stat("Abonelik+Fatura", money(fixed), Ink, Modifier.weight(1f))
                    Stat("Toplam çıkış", money(total + fixed), Accent, Modifier.weight(1f))
                }
            }
        }
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                if (st.members.size > 1) Chips(listOf("Hepsi") + st.members, owner) { owner = it }
            }
        }
        if (month.isNotEmpty()) {
            item { Section("Kategoriye göre") }
            item {
                Breakdown(month.groupBy { it.category }.mapKeys { "${expenseIcon(it.key)}  ${it.key}" }
                    .mapValues { e -> e.value.sumOf { st.toTry(it.amount, it.currency) } }, total)
            }
            item {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                    Chips(listOf("Hepsi") + month.map { it.category }.distinct(), cat) { cat = it }
                }
            }
        }
        if (shown.isEmpty()) {
            item {
                Glass(Modifier.padding(16.dp)) {
                    Text("Bu ay harcama yok. + ile market, yemek, akaryakıt… ekle.", color = Muted)
                }
            }
        }
        shown.groupBy { it.date }.forEach { (d, items) ->
            item {
                val day = LocalDate.ofEpochDay(d)
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 6.dp)) {
                    Text(
                        when (day) { today -> "Bugün"; today.minusDays(1) -> "Dün"; else -> day.format(dayHead) },
                        color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                    )
                    Text(money(items.sumOf { st.toTry(it.amount, it.currency) }), color = Muted, fontSize = 13.sp)
                }
            }
            item {
                Glass(Modifier.padding(horizontal = 16.dp), pad = 10) {
                    items.forEach { e -> ExpenseRow(e, st, multi = st.members.size > 1) { onEdit(e) } }
                }
            }
        }
    }
}

@Composable
private fun ExpenseRow(e: Expense, st: Settings, multi: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Accent.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
            IconTile(expenseVector(e.category), PALETTE[EXPENSE_CATS.indexOf(e.category).coerceAtLeast(0) % PALETTE.size], 40)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.note.ifBlank { e.category }, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.category + if (multi) " · ${e.owner}" else "", color = Muted, fontSize = 12.sp, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("−" + money(e.amount, e.currency), color = Ink, fontWeight = FontWeight.SemiBold)
            if (e.currency != "TRY") Text("≈ " + money(st.toTry(e.amount, e.currency)), color = Muted, fontSize = 11.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditor(orig: Expense, isNew: Boolean, st: Settings, onCancel: () -> Unit, onDelete: () -> Unit, onSave: (Expense) -> Unit) {
    val c = LocalContext.current
    var e by remember { mutableStateOf(orig) }
    var amount by remember { mutableStateOf(fmtNum(orig.amount)) }
    var askDelete by remember { mutableStateOf(false) }

    fun save() {
        val a = parseNum(amount)
        if (a == null || a <= 0) Toast.makeText(c, "Tutar gir", Toast.LENGTH_SHORT).show()
        else onSave(e.copy(amount = a, note = e.note.trim()))
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header(if (isNew) "Yeni harcama" else "Harcamayı düzenle", onBack = onCancel) { SmallBtn("Kaydet") { save() } }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            Glass {
                OutlinedTextField(
                    amount, { amount = it }, label = { Text("Tutar") }, singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Chips(CURRENCIES, e.currency) { e = e.copy(currency = it) }
                OutlinedTextField(e.note, { e = e.copy(note = it) }, label = { Text("Açıklama (Migros, öğle yemeği…)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
            }
            Label("Kategori")
            FlowRow { EXPENSE_CATS.forEach { k -> Chip("${expenseIcon(k)} $k", e.category == k) { e = e.copy(category = k) } } }
            Label("Tarih")
            Glass {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val today = LocalDate.now()
                    Chip("Bugün", e.date == today.toEpochDay()) { e = e.copy(date = today.toEpochDay()) }
                    Chip("Dün", e.date == today.minusDays(1).toEpochDay()) { e = e.copy(date = today.minusDays(1).toEpochDay()) }
                }
                DateRow("Gün", e.date) {
                    val d = e.day
                    DatePickerDialog(c, { _, y, m, day -> e = e.copy(date = LocalDate.of(y, m + 1, day).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                }
            }
            if (st.members.size > 1) {
                Label("Kimin")
                Chips(st.members, e.owner) { e = e.copy(owner = it) }
            }
            Spacer(Modifier.height(16.dp))
            Wide("Kaydet", Accent) { save() }
            if (!isNew) Wide("Sil", Danger) { askDelete = true }
        }
    }
    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("Harcama silinsin mi?") },
        confirmButton = { TextButton({ askDelete = false; onDelete() }) { Text("Sil", color = Danger) } },
        dismissButton = { TextButton({ askDelete = false }) { Text("Vazgeç") } }
    )
}
