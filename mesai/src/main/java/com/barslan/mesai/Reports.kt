package com.barslan.mesai

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** Dönem seçimi: bu ay, geçen ay, son 3 ay, bu yıl, özel. */
@Composable
fun rangePicker(st: Settings): Triple<LocalDate, LocalDate, YearMonth?> {
    val today = LocalDate.now(); val ym = st.periodOf(today)
    var i by remember { mutableIntStateOf(0) }
    var a by remember { mutableLongStateOf(today.withDayOfMonth(1).toEpochDay()) }; var b by remember { mutableLongStateOf(today.toEpochDay()) }
    Chips(listOf("Bu ay", "Geçen ay", "Son 3 ay", "Bu yıl", "Özel dönem"), i) { i = it }
    if (i == 4) { DateRow("Başlangıç", a) { a = it; if (b < it) b = it }; DateRow("Bitiş", b) { b = maxOf(it, a) } }
    return when (i) {
        0 -> st.period(ym).let { Triple(it.first, it.second, ym) }
        1 -> st.period(ym.minusMonths(1)).let { Triple(it.first, it.second, ym.minusMonths(1)) }
        2 -> Triple(st.period(ym.minusMonths(2)).first, st.period(ym).second, null)
        3 -> Triple(st.period(YearMonth.of(ym.year, 1)).first, st.period(YearMonth.of(ym.year, 12)).second, null)
        else -> Triple(LocalDate.ofEpochDay(a), LocalDate.ofEpochDay(b), null)
    }
}

@Composable
fun ReportScreen(ui: Ui) {
    val st = ui.st; val c = LocalContext.current
    var year by remember { mutableIntStateOf(st.periodOf(LocalDate.now()).year) }
    Page("Rapor") {
        var s: Sum? = null
        Glass {
            val (a, b, ym) = rangePicker(st)
            val sum = Sum(ui.days, st, a, b, ym); s = sum
            Hint("${a.format(trFmt)} – ${b.format(trFmt)}")
            Spacer(Modifier.height(6.dp))
            TYPE_NAMES.forEachIndexed { i, n -> Info("$n ×${num(st.rates[i])}", hm(sum.byType[i]) + if (st.salary > 0) " · ${money(sum.payByType[i])}" else "") }
            Info("Toplam mesai", hm(sum.minutes), Accent, true)
            if (st.salary > 0) {
                Info("Mesai ücreti" + if (st.net) " (yaklaşık net)" else " (brüt)", money(sum.pay))
                if (sum.cut > 0) Info("İzin kesintisi", "− " + money(sum.cut), Danger)
                if (ym != null) { Info("Maaş", money(st.monthly)); Info("Toplam alacağın", money(sum.total), Accent, true); sum.net?.let { Info("Yaklaşık net", money(it)) } }
            }
            Leave.entries.forEach { l -> val n = sum.leave(l); if (n > 0) Info(l.title, if (l == Leave.SAATLIK) hm(sum.hourlyLeave) else "$n gün") }
            if (sum.expense > 0) Info("Giderler", money(sum.expense))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigBtn("PDF", Danger, Modifier.weight(1f), Icons.Outlined.PictureAsPdf) { Export.pdf(c, sum) }
                BigBtn("Excel", Color(0xFF1D7A45), Modifier.weight(1f), Icons.Outlined.TableChart) { Export.csv(c, sum) }
                BigBtn("Metin", Blue, Modifier.weight(1f), Icons.Outlined.Share) { Export.text(c, sum) }
            }
        }
        Section("Aylara göre")
        Glass {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Round(Icons.Outlined.ChevronLeft, "Önceki yıl") { year-- }
                Text("$year", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Round(Icons.Outlined.ChevronRight, "Sonraki yıl") { year++ }
            }
            val months = (1..12).map { m -> st.period(YearMonth.of(year, m)).let { Sum(ui.days, st, it.first, it.second, null) } }
            val top = maxOf(1, months.maxOf { it.minutes })
            Row(Modifier.fillMaxWidth().height(150.dp).padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
                months.forEachIndexed { i, x ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (x.minutes > 0) Text("${(x.minutes + 30) / 60}", color = Ink, fontSize = 11.sp)
                        Box(Modifier.padding(horizontal = 3.dp).fillMaxWidth().height((x.minutes * 90f / top).dp.coerceAtLeast(3.dp)).clip(RoundedCornerShape(5.dp)).background(if (x.minutes > 0) Accent else Color(0x1F14202B)))
                        Text(java.time.Month.of(i + 1).getDisplayName(java.time.format.TextStyle.SHORT, TR), color = Muted, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
            Hint("Aylık mesai saati")
            Spacer(Modifier.height(10.dp))
            val yil = months.sumOf { it.minutes }
            Info("Yıl toplamı", hm(yil), Accent, true)
            if (st.salary > 0) Info("Yıllık mesai ücreti", money(months.sumOf { it.pay }))
            // Yasal sınır tatil günü çalışmasını kapsamaz
            val f = months.sumOf { it.byType[WEEKDAY] }
            Info("270 saatlik yasal sınır", "${hm(f)} / 270 sa", if (f > 270 * 60) Danger else Ink)
            LinearProgressIndicator({ (f / 16200f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), color = if (f > 16200) Danger else Accent, trackColor = Color(0x1F14202B), drawStopIndicator = {})
        }
        Spacer(Modifier.height(14.dp))
        Tiles(listOf(Tile(Icons.Outlined.List, Blue, "Kayıt listesi", "Bütün günler", "kayit"), Tile(Icons.Outlined.ReceiptLong, Orange, "Giderler", "Dönemlere göre", "gider")), ui.open)
    }
}

fun dayText(d: Day): String = listOfNotNull(if (d.ot > 0) "${hm(d.ot)} mesai" else null,
    Leave.of(d.leave)?.let { it.title + if (it == Leave.SAATLIK) " ${hm(d.leaveMin)}" else "" }, d.shift.firstOrNull()?.let { SHIFT_NAMES[it] },
    if (d.expenses.isNotEmpty()) "gider ${money(d.expenses.sumOf { it.amount })}" else null, d.note.ifBlank { null }).joinToString(" · ")

@Composable
fun RecordsScreen(ui: Ui, back: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Page("Kayıt listesi", onBack = back) {
        var s: Sum? = null
        Glass { val (a, b, ym) = rangePicker(ui.st); s = Sum(ui.days, ui.st, a, b, ym); Hint("${s!!.list.size} kayıtlı gün") }
        val list = s!!.list.reversed()
        Spacer(Modifier.height(12.dp))
        if (list.isEmpty()) Hint("Bu dönemde kayıt yok. Takvimde bir güne dokunarak ekleyebilirsin.", Modifier.padding(horizontal = 24.dp))
        else {
            Glass(pad = 12) {
                list.forEach { (d, x) ->
                    Column(Modifier.fillMaxWidth().clickable { ui.day(d.toEpochDay()) }.padding(horizontal = 6.dp, vertical = 9.dp)) {
                        Text(d.format(trDay), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Hint(dayText(x))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.padding(horizontal = 16.dp)) { SmallBtn("Bu dönemin kayıtlarını sil", Danger) { ask = true } }
        }
        if (ask) Confirm("${list.size} günün mesai, izin, gider ve notları silinecek. Geri alınamaz.", "Sil", { ask = false }) { ui.save(ui.days - list.map { it.first.toEpochDay() }.toSet()); ask = false }
    }
}

@Composable
fun ExpenseScreen(ui: Ui, back: () -> Unit) {
    val c = LocalContext.current
    var day by remember { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    Page("Giderler", onBack = back) {
        Glass {
            Text("Yeni gider", color = Ink, fontWeight = FontWeight.SemiBold)
            DateRow("Tarih", day) { day = it }
            AddExpense { val x = ui.days[day] ?: Day(); ui.put(day, x.copy(expenses = x.expenses + it)) }
        }
        Spacer(Modifier.height(12.dp))
        Glass {
            val (a, b, ym) = rangePicker(ui.st); val s = Sum(ui.days, ui.st, a, b, ym)
            val all = s.list.flatMap { (d, x) -> x.expenses.mapIndexed { i, e -> Triple(d, i, e) } }.reversed()
            if (all.isEmpty()) Hint("Bu dönemde gider yok.")
            all.forEach { (d, i, e) -> ExpenseRow("${d.format(trShort)} · ${e.cat}", money(e.amount)) {
                val k = d.toEpochDay(); ui.days[k]?.let { x -> ui.put(k, x.copy(expenses = x.expenses.filterIndexed { j, _ -> j != i })) } } }
            if (all.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                all.groupBy { it.third.cat }.mapValues { g -> g.value.sumOf { it.third.amount } }.entries.sortedByDescending { it.value }.forEach { Info(it.key, money(it.value)) }
                Info("Toplam", money(s.expense), Orange, true)
                SmallBtn("Paylaş") { Export.share(c, "Giderler ${a.format(trFmt)} – ${b.format(trFmt)}\n" + all.joinToString("\n") { "${it.first.format(trShort)} ${it.third.cat}: ${money(it.third.amount)}" } + "\nToplam: ${money(s.expense)}") }
            }
        }
    }
}

object Export {
    fun share(c: Context, t: String) = c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null))

    private fun file(c: Context, name: String, mime: String, write: (File) -> Unit) = runCatching {
        val f = File(File(c.cacheDir, "rapor").apply { mkdirs() }, name); write(f)
        val u = FileProvider.getUriForFile(c, "com.barslan.mesai.files", f)
        val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri(name, u)
        c.startActivity(Intent.createChooser(i, null))
    }.onFailure { Toast.makeText(c, "Rapor hazırlanamadı", Toast.LENGTH_LONG).show() }

    private fun name(s: Sum) = "Mesai ${s.from} ${s.to}"
    private fun summary(s: Sum): List<Pair<String, String>> = buildList {
        val unit = if (s.st.net) "yaklaşık net" else "brüt"
        TYPE_NAMES.forEachIndexed { i, n -> if (s.byType[i] > 0) add("$n (×${num(s.st.rates[i])})" to hm(s.byType[i]) + if (s.st.salary > 0) " · ${money(s.payByType[i])}" else "") }
        add("Toplam mesai" to hm(s.minutes))
        if (s.st.salary > 0) add("Mesai ücreti ($unit)" to money(s.pay))
        if (s.cut > 0) add("İzin kesintisi" to money(s.cut))
        Leave.entries.forEach { l -> val n = s.leave(l); if (n > 0) add(l.title to if (l == Leave.SAATLIK) hm(s.hourlyLeave) else "$n gün") }
        if (s.expense > 0) add("Giderler" to money(s.expense))
    }

    fun text(c: Context, s: Sum) = share(c, "Mesai raporu\n${s.from.format(trFmt)} – ${s.to.format(trFmt)}\n\n" + summary(s).joinToString("\n") { "${it.first}: ${it.second}" } +
        "\n\n" + s.list.joinToString("\n") { "${it.first.format(trShort)}: ${dayText(it.second)}" })

    /** Excel'in Türkçe sürümünün doğrudan açtığı biçim: UTF-8 BOM, noktalı virgül, ondalık virgül. */
    fun csv(c: Context, s: Sum) = file(c, name(s) + ".csv", "text/csv") { f ->
        fun q(t: String) = "\"" + t.replace("\"", "\"\"").let { if (it.firstOrNull() in listOf('=', '+', '-', '@')) "'$it" else it } + "\""
        fun n(d: Double) = String.format(TR, "%.2f", d)
        f.writeText("\uFEFFTarih;Gün;Mesai (saat);Tür;Çarpan;Mesai ücreti;İzin;Saatlik izin (saat);Vardiya;Gider;Not\r\n" + s.list.joinToString("") { (d, x) ->
            val t = s.st.typeOf(d, x); val ot = x.ot > 0
            listOf("%02d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year), q(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, TR)), if (ot) n(x.ot / 60.0) else "",
                if (ot) q(TYPE_NAMES[t]) else "", if (ot) n(s.st.rates[t]) else "", if (ot && s.st.salary > 0) n(s.st.earn(d, x)) else "", q(Leave.of(x.leave)?.title ?: ""),
                if (x.leave == "S") n(x.leaveMin / 60.0) else "", q(s.st.shiftOf(d, x)?.let { SHIFT_NAMES[it] } ?: ""),
                if (x.expenses.isEmpty()) "" else n(x.expenses.sumOf { it.amount }), q(x.note)).joinToString(";") + "\r\n"
        } + ";;;;;;;;;;\r\n" + summary(s).joinToString("") { "${q(it.first)};${q(it.second)}\r\n" })
    }

    fun pdf(c: Context, s: Sum) = file(c, name(s) + ".pdf", "application/pdf") { f ->
        val doc = PdfDocument()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var no = 1; var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, no).create()); var y = 60f
        fun line(l: String, r: String = "", size: Float = 11f, bold: Boolean = false, x: Float = 40f) {
            if (y > 800) { doc.finishPage(page); page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++no).create()); y = 50f }
            p.textSize = size; p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; p.textAlign = Paint.Align.LEFT
            var t = l; while (p.measureText(t) > 515 - p.measureText(r) && t.length > 4) t = t.dropLast(2)
            page.canvas.drawText(if (t == l) t else "$t…", x, y, p)
            if (r.isNotEmpty()) { p.textAlign = Paint.Align.RIGHT; page.canvas.drawText(r, 555f, y, p) }
            y += size * 1.7f
        }
        line("Mesai raporu", size = 22f, bold = true)
        line("${s.from.format(trFmt)} – ${s.to.format(trFmt)}", size = 12f); y += 12
        summary(s).forEach { line(it.first, it.second, 12f) }
        y += 16; line("Günlük döküm", size = 14f, bold = true)
        s.list.forEach { (d, x) -> line("${d.format(trDay)}: ${dayText(x)}", if (x.ot > 0 && s.st.salary > 0) money(s.st.earn(d, x)) else "") }
        doc.finishPage(page); f.outputStream().use { doc.writeTo(it) }; doc.close()
    }
}
