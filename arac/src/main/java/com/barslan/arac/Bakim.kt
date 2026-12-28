package com.barslan.arac

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** Hazır bakım adları ve başlangıç aralıkları (km, ay). Kullanıcı aracının kitapçığına göre değiştirir. */
private val PRESETS = listOf(Triple("Motor yağı ve filtresi", 10000, 12), Triple("Hava filtresi", 20000, 12), Triple("Polen filtresi", 15000, 12), Triple("Triger seti", 90000, 60),
    Triple("Akü", 0, 48), Triple("Lastik", 40000, 0), Triple("Fren balatası", 30000, 0), Triple("Antifriz", 0, 24), Triple("LPG filtresi", 10000, 12), Triple("LPG tankı", 0, 120))
private val DATE_NAMES = listOf("Muayene", "Trafik sigortası", "Kasko", "Egzoz ölçümü", "LPG sızdırmazlık", "Ehliyet")

@Composable
fun MaintScreen(ui: Ui) {
    val car = ui.car; val dues = Hesap.dues(car, LocalDate.now()).associateBy { it.page }
    Page("Bakım", kmText(car.curKm), trailing = { Round(Icons.Outlined.Speed, "Kilometre yaz") { ui.open("km") } }) {
        Glass {
            car.maints.forEach { m ->
                val d = dues["yapildi:${m.id}"]
                Line(Icons.Outlined.Build, if (d == null) Muted else if (d.late) Danger else if (d.soon) Orange else Accent, m.name, d?.text ?: "Son yapıldığı zamanı gir") { ui.open(if (d == null) "bakim:${m.id}" else "yapildi:${m.id}") }
            }
            if (car.maints.isEmpty()) Hint("Yağ, filtre, triger, akü… Aralığını yaz, yaklaşınca haber vereyim.")
            Spacer(Modifier.height(8.dp)); SmallBtn("Bakım ekle") { ui.open("bakim") }
        }
        Section("Muayene ve sigorta")
        Glass {
            car.dates.sortedBy { it.date }.forEach { x -> val d = dues["tarih:${x.id}"]!!
                Line(Icons.Outlined.Event, if (d.late) Danger else if (d.soon) Orange else Accent, x.name, day(x.date) + " · " + d.text) { ui.open("tarih:${x.id}") } }
            if (car.dates.isEmpty()) Hint("Bitiş tarihini yaz; 30, 15, 7, 3 ve 1 gün kala bildirim gelir.")
            Spacer(Modifier.height(8.dp)); SmallBtn("Tarih ekle") { ui.open("tarih") }
        }
        Hesap.mtv(car, LocalDate.now())?.let { m ->
            Section("Vergi"); Glass { Line(Icons.Outlined.Payments, Violet, m.title, "Son gün ${m.due.format(trFmt)}", if (car.mtv > 0) money(car.mtv) else "") { ui.open("mtv") } }
        }
    }
}

@Composable
fun MaintForm(ui: Ui, id: Long, back: () -> Unit) {
    val car = ui.car; val old = car.maints.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var ek by rememberSaveable { mutableStateOf(num((old?.everyKm ?: 0).toDouble())) }; var em by rememberSaveable { mutableStateOf(num((old?.everyMonths ?: 0).toDouble())) }
    var lk by rememberSaveable { mutableStateOf(num((old?.lastKm ?: 0).toDouble())) }; var ld by rememberSaveable { mutableLongStateOf(old?.lastDate ?: 0) }
    var err by remember { mutableStateOf<String?>(null) }
    Page(if (old == null) "Bakım ekle" else "Bakımı düzenle", onBack = back) {
        Glass {
            if (old == null) Chips(PRESETS.filter { it.first.startsWith("LPG").not() || Fuel.LPG in car.fuels }.map { it.first }, -1) { i ->
                val p = PRESETS.filter { it.first.startsWith("LPG").not() || Fuel.LPG in car.fuels }[i]; name = p.first; ek = num(p.second.toDouble()); em = num(p.third.toDouble()) }
            Field("Bakımın adı", name, number = false) { name = it }
            Field("Kaç km'de bir (boş olabilir)", ek) { ek = it }
            Field("Kaç ayda bir (boş olabilir)", em) { em = it }
            Hint("Hazır aralıklar yaklaşıktır; aracının kitapçığında yazanı gir.", Modifier.padding(vertical = 6.dp))
            Field("Son yapıldığı kilometre", lk) { lk = it }
            DateRow("Son yapıldığı tarih", ld) { ld = it }
        }
        ErrorText(err)
        SaveRow(if (old == null) null else ({ ui.put(car.copy(maints = car.maints - old)); back() })) {
            val k = parseNum(ek)?.toInt() ?: 0; val m = parseNum(em)?.toInt() ?: 0; val l = parseNum(lk)?.toInt() ?: 0
            err = when { name.isBlank() -> "Bakımın adını yaz."; k == 0 && m == 0 -> "Km ya da ay aralığından birini yaz."
                !((k > 0 && l > 0) || (m > 0 && ld > 0)) -> if (k > 0) "Son yapıldığı kilometreyi yaz." else "Son yapıldığı tarihi seç."; else -> null }
            if (err == null) { val x = Maint(old?.id ?: newId(), name.trim(), k, minOf(m, 600), l, ld); ui.put(car.copy(maints = car.maints.filter { it.id != x.id } + x)); back() }
        }
    }
}

@Composable
fun DoneForm(ui: Ui, id: Long, back: () -> Unit) {
    val car = ui.car; val m = car.maints.firstOrNull { it.id == id }
    if (m == null) { LaunchedEffect(Unit) { back() }; return }
    var km by rememberSaveable { mutableStateOf(if (car.curKm > 0) "${car.curKm}" else "") }; var date by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var amount by rememberSaveable { mutableStateOf("") }; var shop by rememberSaveable { mutableStateOf("") }; var note by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    Page(m.name, onBack = back, trailing = { Round(Icons.Outlined.Edit, "Aralığı düzenle") { ui.open("bakim:${m.id}") } }) {
        Glass {
            Hesap.dues(car, LocalDate.now()).firstOrNull { it.page == "yapildi:${m.id}" }?.let { Info("Sıradaki", it.text, if (it.late) Danger else Accent) }
            Info("Son yapılan", listOfNotNull(if (m.lastKm > 0) kmText(m.lastKm) else null, if (m.lastDate > 0) day(m.lastDate) else null).joinToString(" · "))
        }
        Section("Şimdi yapıldı")
        Glass {
            DateRow("Tarih", date) { date = it }
            Field("Kilometre", km) { km = it }; Field("Tutar (₺)", amount) { amount = it }
            Field("Usta ya da servis", shop, number = false) { shop = it }; Field("Not", note, number = false) { note = it }
        }
        ErrorText(err)
        SaveRow(text = "Yapıldı olarak kaydet") {
            val k = parseNum(km)?.toInt() ?: 0
            if (m.everyKm > 0 && k <= 0) err = "Kilometreyi yaz."
            else {
                ui.put(car.copy(maints = car.maints.map { if (it.id == m.id) it.copy(lastKm = k, lastDate = date) else it },
                    expenses = car.expenses + Expense(newId(), date, if (m.name == "Lastik") "Lastik" else "Bakım", parseNum(amount) ?: 0.0, k, shop.trim(), listOf(m.name, note.trim()).filter { it.isNotEmpty() }.joinToString(" · "))))
                back()
            }
        }
    }
}

@Composable
fun DateForm(ui: Ui, id: Long, back: () -> Unit) {
    val car = ui.car; val old = car.dates.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }; var date by rememberSaveable { mutableLongStateOf(old?.date ?: 0) }; var err by remember { mutableStateOf<String?>(null) }
    Page(if (old == null) "Tarih ekle" else old.name, onBack = back) {
        Glass {
            Chips(DATE_NAMES, DATE_NAMES.indexOf(name)) { name = DATE_NAMES[it] }
            Field("Adı", name, number = false) { name = it }; DateRow("Son gün", date) { date = it }
            if (old != null) Hint("Yenilediysen yeni bitiş tarihini seçip kaydet.")
        }
        ErrorText(err)
        SaveRow(if (old == null) null else ({ ui.put(car.copy(dates = car.dates - old)); back() })) {
            err = if (name.isBlank()) "Adını yaz." else if (date == 0L) "Tarihi seç." else null
            if (err == null) { val x = DateItem(old?.id ?: newId(), name.trim(), date); ui.put(car.copy(dates = car.dates.filter { it.id != x.id } + x)); back() }
        }
    }
}

fun catIcon(cat: String) = when (cat) { "Bakım", "Tamir" -> Icons.Outlined.Build; "Lastik" -> Icons.Outlined.TireRepair; "Yıkama" -> Icons.Outlined.LocalCarWash; "Otopark" -> Icons.Outlined.LocalParking
    "HGS" -> Icons.Outlined.Toll; "Vergi" -> Icons.Outlined.AccountBalance; "Sigorta" -> Icons.Outlined.Shield; "Muayene" -> Icons.Outlined.FactCheck; "Ceza" -> Icons.Outlined.WarningAmber; else -> Icons.Outlined.ReceiptLong }

@Composable
fun ExpenseScreen(ui: Ui) {
    val car = ui.car; var yearly by rememberSaveable { mutableStateOf(false) }; var off by rememberSaveable { mutableIntStateOf(0) }
    Page("Masraf", trailing = { Round(Icons.Outlined.Add, "Masraf ekle") { ui.open("masraf") } }) {
        val ym = YearMonth.now().plusMonths(if (yearly) 0 else off.toLong()); val y = LocalDate.now().year + off
        fun inside(d: Long) = if (yearly) LocalDate.ofEpochDay(d).year == y else Hesap.inMonth(d, ym)
        val ex = car.expenses.filter { inside(it.date) }.sortedByDescending { it.date }; val fu = car.fills.filter { inside(it.date) }
        Glass {
            Chips(listOf("Aylık", "Yıllık"), if (yearly) 1 else 0) { yearly = it == 1; off = 0 }
            Stepper(if (yearly) "$y" else ymText(ym), { off-- }) { if (off < 0) off++ }
            Spacer(Modifier.height(8.dp))
            (fu.groupBy { it.fuel.ad }.map { g -> g.key to g.value.sumOf { it.total } } + ex.groupBy { it.cat }.map { g -> g.key to g.value.sumOf { it.amount } }).filter { it.second > 0 }.sortedByDescending { it.second }
                .forEach { Info(it.first, money(it.second)) }
            Info("Toplam", money(fu.sumOf { it.total } + ex.sumOf { it.amount }), Accent, true)
        }
        Section("Kayıtlar")
        if (ex.isEmpty()) Hint("Bu dönemde yakıt dışında masraf yok. + ile ekle.", Modifier.padding(horizontal = 24.dp))
        else Glass { ex.forEach { x -> Line(catIcon(x.cat), Accent, x.cat, listOf(day(x.date), x.shop, x.note).filter { it.isNotEmpty() }.joinToString(" · "), money(x.amount)) { ui.open("masraf:${x.id}") } } }
    }
}

@Composable
fun ExpenseForm(ui: Ui, id: Long, back: () -> Unit) {
    val car = ui.car; val old = car.expenses.firstOrNull { it.id == id }
    var cat by rememberSaveable { mutableStateOf(old?.cat ?: "Yıkama") }; var amount by rememberSaveable { mutableStateOf(num(old?.amount ?: 0.0)) }
    var date by rememberSaveable { mutableLongStateOf(old?.date ?: LocalDate.now().toEpochDay()) }; var km by rememberSaveable { mutableStateOf(num((old?.km ?: 0).toDouble())) }
    var shop by rememberSaveable { mutableStateOf(old?.shop ?: "") }; var note by rememberSaveable { mutableStateOf(old?.note ?: "") }; var err by remember { mutableStateOf<String?>(null) }
    Page(if (old == null) "Masraf ekle" else "Masrafı düzenle", onBack = back) {
        Glass {
            Chips(EXPENSE_CATS, EXPENSE_CATS.indexOf(cat)) { cat = EXPENSE_CATS[it] }
            Field("Tutar (₺)", amount) { amount = it }; DateRow("Tarih", date) { date = it }
            if (cat in SERVICE_CATS) { Field("Usta ya da servis", shop, number = false) { shop = it }; Field("Kilometre", km) { km = it } }
            Field(if (cat in SERVICE_CATS) "Ne yapıldı?" else "Not", note, number = false) { note = it }
        }
        ErrorText(err)
        SaveRow(if (old == null) null else ({ ui.put(car.copy(expenses = car.expenses - old)); back() })) {
            val a = parseNum(amount)
            if (a == null || (a == 0.0 && cat !in SERVICE_CATS)) err = "Tutarı yaz."
            else { val s = cat in SERVICE_CATS; val x = Expense(old?.id ?: newId(), date, cat, a, if (s) parseNum(km)?.toInt() ?: 0 else 0, if (s) shop.trim() else "", note.trim()); ui.put(car.copy(expenses = car.expenses.filter { it.id != x.id } + x)); back() }
        }
    }
}

@Composable
fun MtvScreen(ui: Ui, back: () -> Unit) {
    val car = ui.car; val c = LocalContext.current; val m = Hesap.mtv(car, LocalDate.now())
    var amount by rememberSaveable { mutableStateOf(num(car.mtv)) }
    Page("MTV", onBack = back) {
        Glass {
            SwitchRow("MTV'yi hatırlat", car.mtvOn) { ui.put(car.copy(mtvOn = it)) }
            Field("Bir taksit tutarı (₺)", amount) { amount = it; ui.put(car.copy(mtv = parseNum(it) ?: 0.0)) }
            Hint("Tutarı Gelir İdaresi'nin sitesinden ya da e-Devlet'ten öğrenebilirsin. Her yıl değişir.")
        }
        if (m != null) {
            Spacer(Modifier.height(12.dp))
            Glass { Info(m.title, "Son gün ${m.due.format(trFmt)}", bold = false); Spacer(Modifier.height(10.dp))
                BigBtn("Ödedim", modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.Check) {
                    ui.put(car.copy(mtvPaid = car.mtvPaid + m.key, expenses = if (car.mtv > 0) car.expenses + Expense(newId(), LocalDate.now().toEpochDay(), "Vergi", car.mtv, note = m.title) else car.expenses)) }
                Spacer(Modifier.height(10.dp))
                SmallBtn("Ödemeler uygulamasına da ekle") { toast(c, Odemeler.add(c, car, m)) } }
        }
    }
}

/** Ödemeler uygulamasına yılda iki kez ödenen bir fatura ekler (yalnızca aynı imzalı uygulamalar yapabilir). */
object Odemeler {
    fun add(c: Context, car: Car, m: Hesap.Mtv): String {
        if (runCatching { c.packageManager.getPackageInfo("com.barslan.abonelik", 0) }.exceptionOrNull() is PackageManager.NameNotFoundException) return "Ödemeler kurulu değil"
        val r = runCatching { c.contentResolver.call(Uri.parse("content://com.barslan.abonelik.ekle"), "fatura", null, Bundle().apply {
            putString("name", "MTV " + car.plate.ifBlank { car.name }); putDouble("amount", car.mtv); putLong("start", m.nominal.toEpochDay()); putInt("months", 6) }) }.getOrNull()
        return when (r?.getString("sonuc")) { "eklendi" -> "Ödemeler'e eklendi"; "guncellendi" -> "Ödemeler'deki tutar güncellendi"; else -> "Eklenemedi. Ödemeler'i Prizma Store'dan güncelle." }
    }
}

@Composable
fun HistoryScreen(ui: Ui, back: () -> Unit) {
    val car = ui.car; val c = LocalContext.current; val l = car.expenses.filter { it.cat in SERVICE_CATS }.sortedByDescending { it.date }
    Page("Usta geçmişi", onBack = back) {
        Glass {
            if (l.isEmpty()) Hint("Bakım, tamir ve lastik kayıtların burada birikir.")
            l.forEach { x -> Line(catIcon(x.cat), Accent, x.note.ifEmpty { x.cat }, listOf(day(x.date), if (x.km > 0) kmText(x.km) else "", x.shop).filter { it.isNotEmpty() }.joinToString(" · "), if (x.amount > 0) money(x.amount) else "") { ui.open("masraf:${x.id}") } }
            if (l.isNotEmpty()) Info("Toplam", money(l.sumOf { it.amount }), Accent, true)
        }
        if (l.isNotEmpty()) Column(Modifier.padding(16.dp)) {
            BigBtn("PDF olarak paylaş", Danger, Modifier.fillMaxWidth(), Icons.Outlined.PictureAsPdf) { runCatching { Rapor.pdf(c, car, l) }.onSuccess { share(c, it, "application/pdf") }.onFailure { toast(c, "PDF hazırlanamadı") } }
        }
    }
}

object Rapor {
    fun pdf(c: Context, car: Car, l: List<Expense>): File {
        val doc = PdfDocument(); val p = Paint(Paint.ANTI_ALIAS_FLAG); var no = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, no).create()); var y = 60f
        fun line(a: String, r: String = "", size: Float = 11f, bold: Boolean = false) {
            if (y > 800) { doc.finishPage(page); page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++no).create()); y = 50f }
            p.textSize = size; p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; p.textAlign = Paint.Align.LEFT
            var t = a; while (p.measureText(t) > 505 - p.measureText(r) && t.length > 4) t = t.dropLast(2)
            page.canvas.drawText(if (t == a) t else "$t…", 40f, y, p)
            if (r.isNotEmpty()) { p.textAlign = Paint.Align.RIGHT; page.canvas.drawText(r, 555f, y, p) }
            y += size * 1.7f
        }
        line("Araç bakım geçmişi", size = 22f, bold = true)
        line(listOf(car.name, car.plate, kmText(car.curKm)).filter { it.isNotBlank() }.joinToString(" · "), size = 13f)
        line(LocalDate.now().format(trFmt)); y += 14
        l.forEach { x ->
            line(x.note.ifEmpty { x.cat }, if (x.amount > 0) money(x.amount) else "", 12f, true)
            line(listOf(x.cat, day(x.date), if (x.km > 0) kmText(x.km) else "", x.shop).filter { it.isNotEmpty() }.joinToString(" · ")); y += 6
        }
        y += 8; line("Toplam", money(l.sumOf { it.amount }), 13f, true)
        doc.finishPage(page)
        val f = File(File(c.cacheDir, "rapor").apply { mkdirs() }, "Araç bakım geçmişi.pdf"); f.outputStream().use { doc.writeTo(it) }; doc.close(); return f
    }
}
