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


fun newExpense(st: Settings) = Expense(id = System.currentTimeMillis(), amount = 0.0, category = "Market", owner = st.members.first())

/** Seçili ayda bir kişinin (ya da herkesin) harcamaları, TL karşılığıyla. */
fun monthSpend(list: List<Expense>, st: Settings, ym: YearMonth): Double =
    list.filter { YearMonth.from(it.day) == ym }.sumOf { st.toTry(it.amount, it.currency) }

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
