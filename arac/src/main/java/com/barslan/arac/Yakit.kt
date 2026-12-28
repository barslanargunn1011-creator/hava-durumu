package com.barslan.arac

import androidx.compose.material3.Icon
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(ui: Ui) {
    val car = ui.car; val today = LocalDate.now(); val ym = YearMonth.now()
    val main = car.fuels.sortedByDescending { it == Fuel.LPG }.firstOrNull { Hesap.average(car, it) != null }
    Page("Garaj", serit = { IsimSeridi("Garaj", listOf(car.name, kmText(car.curKm), car.plate).filter { it.isNotBlank() }.joinToString(" · "), 0xFF0B5F42, 0xFF169A6C) { SeritDugme({ ui.open("araclar") }) { Icon(Icons.Outlined.SwapHoriz, "Araç değiştir", Modifier.size(21.dp), Color.White) } } }) {
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(HeroBrush).padding(20.dp)) {
            val avg = main?.let { Hesap.average(car, it) }
            Text("Ortalama tüketim" + (main?.takeIf { car.dual }?.let { ", ${it.ad}" } ?: ""), color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp)
            Text(if (avg != null) "${one(avg)} lt / 100 km" else "Henüz hesap yok", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(if (avg != null) "1 lt ile ${one(100 / avg)} km" + (main?.let { Hesap.lastPrice(car, it) }?.let { " · km başına ${money(avg / 100 * it)}" } ?: "")
                else if (car.dual) "İki kez depoyu fulle, yakıt değiştirince de kaydet" else "Depoyu iki kez full doldurunca çıkar", color = Color.White.copy(alpha = 0.95f), fontSize = 15.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigBtn("Yakıt aldım", modifier = Modifier.weight(1f), icon = Icons.Outlined.LocalGasStation) { ui.open("yakit") }
            if (car.dual) BigBtn("Yakıt değişti", Blue, Modifier.weight(1f), Icons.Outlined.SwapHoriz) { ui.open("gecis") }
            else BigBtn("Km yaz", Blue, Modifier.weight(1f), Icons.Outlined.Speed) { ui.open("km") }
        }
        Hesap.abnormal(car).forEach {
            Spacer(Modifier.height(12.dp))
            Glass { Line(Icons.Outlined.WarningAmber, Danger, "Normalden %${it.percent} fazla yaktı", "Son depo ${one(it.last.per100)} lt, ortalaman ${one(it.usual)} lt (${it.fuel.ad}). Lastik havasını kontrol et.") }
        }
        Spacer(Modifier.height(12.dp))
        Glass {
            car.fuels.filter { it != main }.forEach { f -> Hesap.average(car, f)?.let { Info("${f.ad} ortalaması", "${one(it)} lt / 100 km") } }
            val y = Hesap.fuelSpend(car, ym); val o = Hesap.otherSpend(car, ym)
            Info("Bu ay yakıt", money(y)); Info("Bu ay diğer masraflar", money(o)); Info("Bu ay toplam", money(y + o), Accent, true)
            Hesap.costPerKm(car)?.let { Info("Km başına yakıt (yaklaşık)", money(it)) }
            if (Fuel.LPG in car.fuels) {
                val s = Hesap.saving(car, ym); val all = Hesap.saving(car, null)
                if (s != null) Info("LPG'nin bu ay kazancı" + if (s.estimated) " (tahminî)" else "", money(s.amount), Accent)
                if (all != null) Info("LPG'nin toplam kazancı" + if (all.estimated) " (tahminî)" else "", money(all.amount), Accent)
                else Hint("LPG kazancı için LPG ortalaman, bir benzin alımın ve benzin tüketimin gerekiyor. Benzin tüketimini araç bilgilerine tahminî yazabilirsin.", Modifier.padding(top = 6.dp))
            }
        }
        val dues = Hesap.dues(car, today)
        if (dues.isNotEmpty()) {
            Section("Yaklaşanlar")
            Glass { dues.take(5).forEach { d -> Line(dueIcon(d), if (d.late) Danger else if (d.soon) Orange else Accent, d.title, d.text) { ui.open(d.page) } } }
        }
    }
}

fun dueIcon(d: Hesap.Due) = when (d.page.substringBefore(':')) { "yapildi" -> Icons.Outlined.Build; "mtv" -> Icons.Outlined.Payments; else -> Icons.Outlined.Event }

@Composable
fun FuelScreen(ui: Ui) {
    val car = ui.car
    Page("Yakıt", trailing = { Round(Icons.Outlined.Add, "Yakıt ekle") { ui.open("yakit") } }) {
        Glass {
            car.fuels.forEach { f -> Info(f.ad, Hesap.average(car, f)?.let { "${one(it)} lt / 100 km" } ?: "Hesap için veri yok", icon = fuelIcon(f), iconColor = fuelColor(f)) }
            if (car.dual) Hint("Hangi yakıtla kaç km gidildiğini bilmek için yakıt değişince Özet'teki “Yakıt değişti” düğmesine bas.", Modifier.padding(top = 8.dp))
        }
        Section("Alımlar")
        val per = car.fuels.flatMap { Hesap.intervals(car, it) }.associateBy { it.fillId }
        class Kayit(val km: Int, val date: Long, val fill: Fill?, val sw: Gecis?)
        val rows = (car.fills.map { Kayit(it.km, it.date, it, null) } + car.switches.map { Kayit(it.km, it.date, null, it) }).sortedWith(compareByDescending<Kayit> { it.date }.thenByDescending { it.km })
        var del by remember { mutableStateOf<Gecis?>(null) }
        if (rows.isEmpty()) Hint("Henüz yakıt kaydı yok. Sağ üstteki + ile ekle.", Modifier.padding(horizontal = 24.dp))
        else Glass {
            rows.forEach { r ->
                r.fill?.let { x -> Line(fuelIcon(x.fuel), fuelColor(x.fuel), "${x.fuel.ad} · ${num(x.litre)} lt", "${day(x.date)} · ${kmText(x.km)}" + if (x.full) "" else " · yarım depo",
                    money(x.total), per[x.id]?.let { "${one(it.per100)} lt/100 km" } ?: "") { ui.open("yakit:${x.id}") } }
                r.sw?.let { x -> Line(Icons.Outlined.SwapHoriz, Muted, "${x.to.ad} ile devam", "${day(x.date)} · ${kmText(x.km)}") { del = x } }
            }
        }
        del?.let { x -> Confirm("Bu yakıt değişimi silinsin mi?", "Sil", { del = null }) { ui.put(car.copy(switches = car.switches - x)); del = null } }
    }
}

@Composable
fun FillForm(ui: Ui, id: Long, back: () -> Unit) {
    val c = LocalContext.current; val car = ui.car; val old = car.fills.firstOrNull { it.id == id }
    val first = old?.fuel ?: car.fills.maxByOrNull { it.id }?.fuel?.takeIf { it in car.fuels } ?: car.fuels.maxBy { it == Fuel.LPG }
    var fuel by rememberSaveable { mutableStateOf(first) }
    var date by rememberSaveable { mutableLongStateOf(old?.date ?: LocalDate.now().toEpochDay()) }
    var km by rememberSaveable { mutableStateOf(old?.km?.toString() ?: "") }
    var litre by rememberSaveable { mutableStateOf(old?.let { num(it.litre) } ?: "") }
    var price by rememberSaveable { mutableStateOf(num(old?.price ?: Hesap.lastPrice(car, first) ?: 0.0)) }
    var total by rememberSaveable { mutableStateOf(old?.let { num(it.total) } ?: "") }
    var full by rememberSaveable { mutableStateOf(old?.full ?: true) }
    var missed by rememberSaveable { mutableStateOf(old?.missed ?: false) }
    var goes by rememberSaveable { mutableStateOf(if (old != null) old.to != null else first == Fuel.LPG) }
    var err by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }

    fun fromLitre() { val l = parseDec(litre); val p = parseDec(price); if (l != null && p != null && l > 0 && p > 0) total = num(Math.round(l * p * 100) / 100.0) }
    fun read(u: Uri) {
        reading = true; note = ""
        val fail = { reading = false; note = "Fiş okunamadı. Bilgileri elle yazabilirsin." }
        runCatching {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromFilePath(c, u))
                .addOnSuccessListener { t ->
                    val r = Fis.parse(t.text, LocalDate.now()); reading = false
                    if (r.empty) note = "Fişte yakıt bilgisi bulunamadı. Elle yazabilirsin."
                    else {
                        r.fuel?.takeIf { it in car.fuels }?.let { fuel = it; goes = it == Fuel.LPG }
                        r.litre?.let { litre = num(it) }; r.price?.let { price = num(it) }; r.total?.let { total = num(it) }; r.date?.let { date = it.toEpochDay() }
                        note = "Fişten okundu. Kaydetmeden önce rakamları kontrol et."
                    }
                }.addOnFailureListener { fail() }
        }.onFailure { fail() }
    }

    Page(if (old == null) "Yakıt ekle" else "Yakıtı düzenle", onBack = back) {
        Glass {
            Text("Fişten doldur", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Spacer(Modifier.height(10.dp))
            PhotoButtons { read(it) }
            if (reading) Hint("Fiş okunuyor…", Modifier.padding(top = 8.dp)) else if (note.isNotEmpty()) Hint(note, Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Glass {
            if (car.fuels.size > 1) Chips(car.fuels.map { it.ad }, car.fuels.indexOf(fuel)) { fuel = car.fuels[it]; goes = fuel == Fuel.LPG; if (litre.isEmpty()) price = num(Hesap.lastPrice(car, fuel) ?: 0.0) }
            DateRow("Tarih", date) { date = it }
            Field("Kilometre" + if (old == null && car.curKm > 0) " (son: ${kmText(car.curKm)})" else "", km) { km = it }
            Field("Litre", litre) { litre = it; fromLitre() }
            Field("Litre fiyatı (₺)", price) { price = it; fromLitre() }
            Field("Tutar (₺)", total) { total = it; val t = parseNum(it); val p = parseDec(price); if (t != null && p != null && p > 0) litre = num(Math.round(t / p * 1000) / 1000.0) }
            SwitchRow("Depo full doldu", full) { full = it }
            if (car.dual) SwitchRow("Dolumdan sonra ${fuel.ad} ile gidiyorum", goes) { goes = it }
            SwitchRow("Arada kaydetmediğim alım var", missed) { missed = it }
        }
        // Kaydetmeden önce sonucu göster
        val k = parseNum(km)?.toInt(); val l = parseDec(litre); val t = parseNum(total)
        val f = if (k != null && k > 0 && l != null && l > 0 && t != null) Fill(old?.id ?: Long.MAX_VALUE, date, k, fuel, l, t / l, t, full, missed, if (car.dual && goes) fuel else null) else null
        if (f != null) Hesap.intervals(car.copy(fills = car.fills.filter { it.id != f.id } + f), fuel).firstOrNull { it.fillId == f.id }?.let {
            Spacer(Modifier.height(12.dp))
            Glass { Hint("Son full depodan beri ${kmText(it.dist)}"); Text("${one(it.per100)} lt / 100 km", color = Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        }
        ErrorText(err)
        SaveRow(if (old == null) null else ({ ui.put(car.copy(fills = car.fills - old)); back() })) {
            val bad = f?.let { Hesap.kmConflict(car, date, it.km, it.id) }
            err = when { f == null -> "Kilometre, litre ve tutarı yaz."; bad != null -> "Kilometre, ${day(bad.first)} tarihli ${kmText(bad.second)} kaydıyla uyuşmuyor."; else -> null }
            if (f != null && err == null) { val x = if (old == null) f.copy(id = newId()) else f; ui.put(car.copy(fills = car.fills.filter { it.id != x.id } + x)); back() }
        }
    }
}

@Composable
fun SwitchForm(ui: Ui, back: () -> Unit) {
    val car = ui.car
    var to by rememberSaveable { mutableStateOf(car.fuels.firstOrNull { it != Fuel.LPG } ?: car.fuels[0]) }
    var date by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }; var km by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    Page("Yakıt değişti", onBack = back) {
        Glass {
            Label("Şimdi neyle gidiyorsun?")
            Chips(car.fuels.map { it.ad }, car.fuels.indexOf(to)) { to = car.fuels[it] }
            DateRow("Tarih", date) { date = it }
            Field("Kilometre (son: ${kmText(car.curKm)})", km) { km = it }
            Hint("Böylece LPG ve benzin ortalaması ayrı ayrı doğru çıkar.", Modifier.padding(top = 6.dp))
        }
        ErrorText(err)
        SaveRow {
            val k = parseNum(km)?.toInt() ?: 0; val bad = Hesap.kmConflict(car, date, k, 0)
            err = if (k <= 0) "Kilometreyi yaz." else if (bad != null) "Kilometre, ${day(bad.first)} tarihli ${kmText(bad.second)} kaydıyla uyuşmuyor." else null
            if (err == null) { ui.put(car.copy(switches = car.switches + Gecis(newId(), date, k, to))); back() }
        }
    }
}

@Composable
fun KmForm(ui: Ui, back: () -> Unit) {
    var km by rememberSaveable { mutableStateOf("") }; var err by remember { mutableStateOf<String?>(null) }
    Page("Kilometre", onBack = back) {
        Glass { Field("Gösterge (son: ${kmText(ui.car.curKm)})", km) { km = it }; Hint("Bakım hatırlatmaları bu kilometreye göre çalışır.") }
        ErrorText(err)
        SaveRow { val k = parseNum(km)?.toInt() ?: 0; if (k < ui.car.curKm) err = "Son kilometreden küçük olamaz." else { ui.put(ui.car.copy(km = k)); back() } }
    }
}

@Composable
fun TripScreen(ui: Ui, back: () -> Unit) {
    val car = ui.car
    var i by rememberSaveable { mutableIntStateOf(car.fuels.indexOfFirst { Hesap.average(car, it) != null }.coerceAtLeast(0)) }
    var km by rememberSaveable { mutableStateOf("") }; var ret by rememberSaveable { mutableStateOf(false) }; var people by rememberSaveable { mutableIntStateOf(1) }
    Page("Yol hesabı", onBack = back) {
        key(i) {
            val f = car.fuels[i]
            var avg by rememberSaveable { mutableStateOf(num(Hesap.average(car, f)?.let { Math.round(it * 10) / 10.0 } ?: if (f == Fuel.BENZIN) car.petrolGuess else 0.0)) }
            var price by rememberSaveable { mutableStateOf(num(Hesap.lastPrice(car, f) ?: 0.0)) }
            Glass {
                if (car.dual) Chips(car.fuels.map { it.ad }, i) { i = it }
                Field("Gideceğin yol (km)", km) { km = it }
                SwitchRow("Gidiş dönüş", ret) { ret = it }
                Field("100 km'de kaç litre", avg) { avg = it }
                Field("Litre fiyatı (₺)", price) { price = it }
                Label("Kaç kişi paylaşıyor?")
                Stepper("$people", { people = maxOf(1, people - 1) }) { people = minOf(9, people + 1) }
            }
            val k = (parseNum(km) ?: 0.0) * if (ret) 2 else 1; val a = parseDec(avg) ?: 0.0; val p = parseDec(price) ?: 0.0
            if (k > 0 && a > 0 && p > 0) {
                val l = k * a / 100
                Spacer(Modifier.height(12.dp))
                Glass { Info("Yakıt", "${one(l)} lt ${f.ad}"); Info("Yakıt masrafı", money(l * p), Accent, true); if (people > 1) Info("Kişi başı", money(l * p / people)); Hint("Köprü ve otoyol ücreti dahil değildir.") }
            }
        }
    }
}
