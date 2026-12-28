package com.barslan.mesai

import android.app.TimePickerDialog
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay

@Composable
fun MonthBar(ym: YearMonth, sub: String?, onChange: (YearMonth) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Round(Icons.Outlined.ChevronLeft, "Önceki ay") { onChange(ym.minusMonths(1)) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ymText(ym), color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        if (sub != null) Hint(sub)
    }
    Round(Icons.Outlined.ChevronRight, "Sonraki ay") { onChange(ym.plusMonths(1)) }
}

fun periodText(st: Settings, ym: YearMonth): String? = if (st.cutDay <= 1) null else st.period(ym).let { "${it.first.format(trShort)} – ${it.second.format(trShort)}" }

@Composable
fun CalendarScreen(ui: Ui) {
    val st = ui.st; val today = LocalDate.now()
    var ymKey by rememberSaveable { mutableStateOf(st.periodOf(today).toString()) }
    val ym = YearMonth.parse(ymKey)
    val (a, b) = st.period(ym); val s = Sum(ui.days, st, a, b, ym)
    Page("Mesailerim", serit = { IsimSeridi("Mesailerim", today.format(trDay), 0xFF08766A, 0xFF16A896) }) {
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().shadow(10.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(HeroBrush).padding(20.dp)) {
            Text("${ymText(ym)} mesaisi", color = Color.White, fontSize = 15.sp)
            Text(hm(s.minutes), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            if (st.salary > 0) {
                Text("+ ${money(s.pay)} mesai ücreti", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = 0.35f))
                Text("Toplam alacağın" + if (st.net) "" else " (brüt)", color = Color.White, fontSize = 15.sp)
                Text(money(s.total), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text("Maaş ${money(st.monthly)} + mesai ${money(s.pay)}" + if (s.cut > 0) " − kesinti ${money(s.cut)}" else "", color = Color.White, fontSize = 15.sp)
                s.net?.let { Text("Eline geçecek yaklaşık net ${money(it)}", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
            } else {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { ui.tab(4) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Ücreti görmek için maaşını gir", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Glass(pad = 12) {
            MonthBar(ym, periodText(st, ym)) { ymKey = it.toString() }
            Spacer(Modifier.height(8.dp))
            Row { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach { Text(it, Modifier.weight(1f), color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold) } }
            Spacer(Modifier.height(4.dp))
            // Dönem ayın 1'inde başlamıyorsa takvim de dönemi gösterir
            var d = a.minusDays((a.dayOfWeek.value - 1).toLong())
            while (!d.isAfter(b)) {
                Row(Modifier.fillMaxWidth()) {
                    for (i in 0..6) { val day = d.plusDays(i.toLong()); Box(Modifier.weight(1f)) { if (day in a..b) Cell(day, ui.days[day.toEpochDay()], st, day == today) { ui.day(day.toEpochDay()) } } }
                }
                d = d.plusDays(7)
            }
            Hint("Güne dokun; mesai, izin, vardiya, gider ya da not ekle.", Modifier.padding(6.dp))
        }
        Section("Dönem özeti")
        Glass {
            TYPE_NAMES.forEachIndexed { i, n -> if (s.byType[i] > 0 || i == 0) Info("$n mesaisi (×${num(st.rates[i])})", hm(s.byType[i]), icon = Icons.Outlined.MoreTime) }
            Info("Ücretli izin", "${s.leave(Leave.YILLIK) + s.leave(Leave.MAZERET)} gün", icon = Icons.Outlined.BeachAccess, iconColor = Blue)
            Info("Ücretsiz izin", "${s.leave(Leave.UCRETSIZ)} gün", icon = Icons.Outlined.EventBusy, iconColor = Danger)
            Info("Rapor", "${s.leave(Leave.RAPOR)} gün", icon = Icons.Outlined.LocalHospital, iconColor = Violet)
            Info("Saatlik izin", hm(s.hourlyLeave), icon = Icons.Outlined.HourglassBottom, iconColor = Color(0xFF8A6D1D))
            Info("Giderler", money(s.expense), icon = Icons.Outlined.ReceiptLong, iconColor = Orange)
        }
        Spacer(Modifier.height(14.dp))
        Tiles(listOf(
            Tile(Icons.Outlined.Timer, Accent, "Sayaç", if (Store.timer(LocalContext.current) != 0L) "Şu an çalışıyor" else "Mesaiyi başlat, bitir", "sayac"),
            Tile(Icons.Outlined.Autorenew, Violet, "Vardiya düzeni", if (st.rota.isEmpty()) "Bir kez kur, takvim dolsun" else "${st.rota.length} günlük döngü", "vardiya"),
            Tile(Icons.Outlined.ReceiptLong, Orange, "Giderler", "Yol, yemek, konaklama", "gider"),
            Tile(Icons.Outlined.List, Blue, "Kayıt listesi", "Hepsini gör, toplu sil", "kayit")), ui.open)
    }
}

@Composable
private fun Cell(d: LocalDate, x: Day?, st: Settings, today: Boolean, onClick: () -> Unit) {
    val off = Holidays.on(d) != null || st.isRest(d, x)
    val shift = st.shiftOf(d, x)
    Column(Modifier.fillMaxWidth().height(66.dp).padding(2.dp).clip(RoundedCornerShape(14.dp))
        .background(when { x != null && x.leave.isNotEmpty() -> leaveColor(x.leave).copy(alpha = 0.15f); x != null && x.ot > 0 -> Accent.copy(alpha = 0.15f); else -> Color.Transparent })
        .then(if (today) Modifier.border(2.dp, Accent, RoundedCornerShape(14.dp)) else Modifier)
        .clickable(onClickLabel = d.format(trDay), onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(5.dp))
        Text("${d.dayOfMonth}", color = if (off) Danger else Ink, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Medium)
        if (x != null && x.ot > 0) Text(if (x.ot % 60 == 0) "${x.ot / 60} sa" else "%d:%02d".format(x.ot / 60, x.ot % 60), color = Accent, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
        else if (x != null && x.leave.isNotEmpty()) Text(if (x.leave == "R") "rapor" else "izin", color = leaveColor(x.leave), fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (shift != null && shift != 'I') Text(SHIFT_NAMES[shift]!!.take(3), color = Violet, fontSize = 11.sp, lineHeight = 13.sp)
            if (x != null && (x.expenses.isNotEmpty() || x.note.isNotEmpty())) Box(Modifier.size(5.dp).clip(CircleShape).background(Orange))
        }
    }
}

private fun clock(m: Int) = if (m < 0) "Seç" else "%02d:%02d".format(m / 60, m % 60)
private fun pickTime(c: Context, v: Int, set: (Int) -> Unit) = TimePickerDialog(c, { _, h, m -> set(h * 60 + m) }, if (v < 0) 18 else v / 60, if (v < 0) 0 else v % 60, true).show()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(key: Long, ui: Ui, onClose: () -> Unit) {
    val c = LocalContext.current; val st = ui.st
    val date = LocalDate.ofEpochDay(key); val x = ui.days[key] ?: Day(); val type = st.typeOf(date, x)
    fun set(d: Day) = ui.put(key, d)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFFF3F9FA)) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 36.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(date.format(trDay), Modifier.weight(1f), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (!x.empty) SmallBtn("Temizle", Danger) { set(Day()) }
            }
            Holidays.on(date)?.let { Text(it + if (Holidays.half(date)) " (13.00'ten sonra tatil)" else "", color = Danger, fontSize = 13.sp) }

            Label("Fazla mesai")
            Stepper(hm(x.ot), { set(x.copy(ot = maxOf(0, x.ot - 30), from = -1, to = -1)) }) { set(x.copy(ot = minOf(1440, x.ot + 30), from = -1, to = -1)) }
            Spacer(Modifier.height(10.dp))
            val quick = listOf(1, 2, 3, 4, 8)
            Chips(quick.map { "$it sa" }, quick.indexOfFirst { it * 60 == x.ot }) { set(x.copy(ot = quick[it] * 60, from = -1, to = -1)) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fun times(f: Int, t: Int) = set(x.copy(from = f, to = t, ot = if (f >= 0 && t >= 0) Math.floorMod(t - f, 1440) else x.ot))
                Text("Saatle gir", Modifier.weight(1f), color = Muted, fontSize = 13.sp)
                SmallBtn("Giriş ${clock(x.from)}") { pickTime(c, x.from) { times(it, x.to) } }
                SmallBtn("Çıkış ${clock(x.to)}") { pickTime(c, x.to) { times(x.from, it) } }
            }
            if (x.ot > 0) {
                Label("Ücret türü")
                Chips(TYPE_NAMES.mapIndexed { i, n -> "$n ×${num(st.rates[i])}" }, type) { set(x.copy(type = it)) }
                if (st.salary > 0) Info("Kazanç" + if (st.net) " (yaklaşık net)" else " (brüt)", money(st.earn(date, x)), Accent, true)
            }

            Label("İzin")
            Chips(Leave.entries.map { it.title }, Leave.entries.indexOfFirst { it.code == x.leave }, if (x.leave.isEmpty()) Accent else leaveColor(x.leave)) {
                val l = Leave.entries[it]
                set(if (l.code == x.leave) x.copy(leave = "", leaveMin = 0) else x.copy(leave = l.code, leaveMin = if (l == Leave.SAATLIK) 60 else 0))
            }
            if (x.leave == "S") Stepper(hm(x.leaveMin), { set(x.copy(leaveMin = maxOf(30, x.leaveMin - 30))) }) { set(x.copy(leaveMin = minOf(720, x.leaveMin + 30))) }

            Label("Vardiya")
            val keys = SHIFT_NAMES.keys.toList(); val sh = st.shiftOf(date, x)
            Chips(SHIFT_NAMES.values.toList(), keys.indexOf(sh), Violet) { set(x.copy(shift = if (x.shift == keys[it].toString()) "" else keys[it].toString())) }

            Label("Gider")
            x.expenses.forEachIndexed { i, e -> ExpenseRow(e.cat, money(e.amount)) { set(x.copy(expenses = x.expenses.filterIndexed { j, _ -> j != i })) } }
            AddExpense { set(x.copy(expenses = x.expenses + it)) }

            Label("Not")
            var note by remember(key, x.empty) { mutableStateOf(x.note) }
            OutlinedTextField(note, { note = it; set(x.copy(note = it)) }, Modifier.fillMaxWidth(), placeholder = { Text("İsteğe bağlı") }, shape = RoundedCornerShape(16.dp))
            Spacer(Modifier.height(16.dp))
            BigBtn("Tamam", modifier = Modifier.fillMaxWidth(), onClick = onClose)
        }
    }
}

@Composable
fun ExpenseRow(title: String, value: String, onDelete: () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f), color = Ink, fontSize = 14.sp)
    Text(value, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    IconButton(onDelete) { Icon(Icons.Outlined.Close, "Sil", Modifier.size(24.dp), tint = Muted) }
}

@Composable
fun AddExpense(onAdd: (Expense) -> Unit) {
    val c = LocalContext.current
    var cat by remember { mutableIntStateOf(0) }; var amount by remember { mutableDoubleStateOf(0.0) }; var n by remember { mutableIntStateOf(0) }
    Chips(EXPENSE_CATS, cat, Orange) { cat = it }
    Row(verticalAlignment = Alignment.CenterVertically) {
        key(n) { NumField("Tutar (₺)", 0.0, Modifier.weight(1f)) { amount = it } }
        Spacer(Modifier.width(10.dp))
        SmallBtn("Ekle", Orange) { if (amount > 0) { onAdd(Expense(EXPENSE_CATS[cat], amount)); amount = 0.0; n++ } else Toast.makeText(c, "Tutar gir", Toast.LENGTH_SHORT).show() }
    }
}

// ---------- Sayaç ----------

@Composable
fun TimerScreen(ui: Ui, back: () -> Unit, tick: Int) {
    val c = LocalContext.current
    var start by remember(tick) { mutableLongStateOf(Store.timer(c)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(start) { while (start != 0L) { now = System.currentTimeMillis(); delay(1000) } }
    Page("Mesai sayacı", onBack = back) {
        Glass(pad = 24) {
            val s = if (start == 0L) 0L else maxOf(0, (now - start) / 1000)
            Text("%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), Modifier.fillMaxWidth(), color = Ink, fontSize = 48.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            if (start == 0L) BigBtn("Mesaiyi başlat", modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.PlayArrow) { Store.setTimer(c, System.currentTimeMillis()); start = Store.timer(c); Reminders.showTimer(c) }
            else {
                BigBtn("Bitir ve kaydet", modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.Stop) {
                    val m = Store.stopTimer(c); start = 0L; Reminders.showTimer(c); ui.save(Store.days(c))
                    Toast.makeText(c, if (m > 0) "${hm(m)} mesai eklendi" else "1 dakikadan kısa, eklenmedi", Toast.LENGTH_SHORT).show()
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SmallBtn("Kaydetmeden iptal et", Danger) { Store.setTimer(c, 0); start = 0L; Reminders.showTimer(c) } }
            }
        }
        Hint("Uygulamayı kapatsan da sayaç sürer; bildirimden de bitirebilirsin. Süre, başladığın günün mesaisine eklenir.", Modifier.padding(24.dp))
    }
}

// ---------- Vardiya ----------

private val ROTAS = listOf("2 gündüz, 2 akşam, 2 gece, 2 tatil" to "GGAANNII", "Haftalık gündüz / akşam / gece" to "GGGGGGIAAAAAAINNNNNNI",
    "Haftalık gündüz / gece" to "GGGGGGINNNNNNI", "12 / 24 (gündüz, gece, tatil)" to "GNI", "24 / 48" to "GII", "4 gün iş, 2 gün tatil" to "GGGGII")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShiftScreen(ui: Ui, back: () -> Unit) {
    val st = ui.st
    var rota by remember { mutableStateOf(st.rota) }
    var start by remember { mutableLongStateOf(if (st.rotaStart == 0L) LocalDate.now().toEpochDay() else st.rotaStart) }
    val c = LocalContext.current
    Page("Vardiya düzeni", "Döngüyü bir kez kur, takvim kendisi dolsun", back) {
        Glass {
            Label("Hazır düzenler")
            Chips(ROTAS.map { it.first }, ROTAS.indexOfFirst { it.second == rota }, Violet) { rota = ROTAS[it].second }
            Label("Kendin kur: gün gün ekle")
            FlowRow {
                SHIFT_NAMES.forEach { (k, n) -> Chip("+ $n", false) { if (rota.length < 60) rota += k } }
                if (rota.isNotEmpty()) Chip("Son günü sil", false) { rota = rota.dropLast(1) }
            }
            if (rota.isNotEmpty()) {
                Label("${rota.length} günlük döngü")
                Text(rota.mapIndexed { i, k -> "${i + 1}. ${SHIFT_NAMES[k]}" }.joinToString("  ·  "), color = Ink, fontSize = 13.sp, lineHeight = 20.sp)
            }
            DateRow("Döngünün 1. günü", start) { start = it }
            BigBtn("Kaydet", modifier = Modifier.fillMaxWidth()) {
                ui.saveSt(st.copy(rota = rota, rotaStart = start)); Toast.makeText(c, "Vardiya düzeni kaydedildi", Toast.LENGTH_SHORT).show(); back()
            }
            if (st.rota.isNotEmpty()) { Spacer(Modifier.height(10.dp)); SmallBtn("Düzeni kaldır", Danger) { ui.saveSt(st.copy(rota = "", rotaStart = 0)); back() } }
        }
        Hint("Düzen, seçtiğin 1. günden itibaren işler; önceki günlere dokunmaz. Vardiyan bir gün değişirse takvimde o güne dokunup değiştirebilirsin. Düzendeki tatil günlerinde yapılan mesai hafta tatili mesaisi sayılır.", Modifier.padding(24.dp))
    }
}
