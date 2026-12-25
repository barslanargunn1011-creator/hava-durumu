package com.barslan.mesai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

private val CALCS = listOf(
    Tile(Icons.Outlined.MoreTime, Accent, "Mesai ücreti", "Maaş ya da saat ücretiyle", "mesai"),
    Tile(Icons.Outlined.TrendingUp, Color2.green, "Zam hesabı", "Yüzde ya da tutarla", "zam"),
    Tile(Icons.Outlined.ArrowDownward, Blue, "Brütten nete", "12 aylık döküm", "net"),
    Tile(Icons.Outlined.ArrowUpward, Blue, "Netten brüte", "12 aylık döküm", "brut"),
    Tile(Icons.Outlined.AccountBalance, Color2.green, "Kıdem ve ihbar", "Tazminat tutarları", "kidem"),
    Tile(Icons.Outlined.Shield, Violet, "İşsizlik maaşı", "Tutar ve süre", "issizlik"),
    Tile(Icons.Outlined.LocalHospital, Danger, "Rapor parası", "SGK'nın ödediği tutar", "rapor"),
    Tile(Icons.Outlined.HourglassBottom, Orange, "Kısa çalışma", "Aylık ödenek", "kisa"))
private val INFOS = listOf(
    Tile(Icons.Outlined.Payments, Accent, "Asgari ücret ve vergi", "Net, brüt, dilimler, tavanlar", "asgari"),
    Tile(Icons.Outlined.Flag, Danger, "Resmî tatiller", "2026 ve 2027", "tatil"),
    Tile(Icons.Outlined.BeachAccess, Blue, "İzin ve ihbar süreleri", "Çalışma yılına göre", "sureler"),
    Tile(Icons.Outlined.HelpOutline, Violet, "Sorular", "İş hayatında sık sorulanlar", "soru"))

private object Color2 { val green = androidx.compose.ui.graphics.Color(0xFF2F7D46) }

@Composable
fun CalcMenu(ui: Ui) = Page("Hesapla") {
    Tiles(CALCS, ui.open); Section("Bilgiler"); Tiles(INFOS, ui.open)
}

@Composable
private fun yearChips(year: Int, set: (Int) -> Unit) = Bordro.DEFAULTS.map { it.year }.let { ys -> Chips(ys.map { "$it" }, ys.indexOf(year)) { set(ys[it]) } }

@Composable
fun CalcPage(key: String, ui: Ui, back: () -> Unit) {
    val st = ui.st; val today = LocalDate.now()
    var year by remember { mutableIntStateOf(today.year.coerceIn(2026, 2027)) }
    val p = st.p(year)
    // Hesaplar brüt ister; ayardaki maaş netse brüte çevrilip hazır gelir
    val gross0 = remember { if (st.monthly == 0.0) 0.0 else if (st.net) Math.round(Bordro.grossFor(st.monthly, 0.0, 1, st.p(today.year)) * 100) / 100.0 else st.monthly }
    var g by remember { mutableDoubleStateOf(gross0) }
    val title = (CALCS + INFOS).firstOrNull { it.key == key }?.title ?: ""
    Page(title, onBack = back) {
        when (key) {
            "mesai" -> {
                // Buraya yazılan maaş Ayarlar'a kaydolur; saatler seçili ayın takviminden gelir
                val cur by rememberUpdatedState(st)
                var ym by remember { mutableStateOf(st.periodOf(today)) }
                var hourly by remember { mutableStateOf(st.hourly) }
                val m = st.period(ym).let { Sum(ui.days, st, it.first, it.second, ym) }
                Glass {
                    Text("Maaşın", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Spacer(Modifier.height(10.dp))
                    Chips(listOf("Aylık maaş", "Saat ücreti"), if (hourly) 1 else 0) { hourly = it == 1 }
                    Chips(listOf("Net", "Brüt"), if (st.net) 0 else 1) { ui.saveSt(cur.copy(net = it == 0)) }
                    key(hourly) {
                        NumField(if (hourly) "Saat ücreti (₺)" else "Aylık maaş (₺)", if (hourly == st.hourly) st.salary else 0.0) { ui.saveSt(cur.copy(salary = it, hourly = hourly)) }
                    }
                    Hint("Bir kere yaz, kayıtlı kalır.", Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(12.dp))
                Glass {
                    MonthBar(ym, periodText(st, ym)) { ym = it }
                    key(ym, ui.days) {
                        val h = remember { mutableStateListOf(*m.byType.map { it / 60.0 }.toTypedArray()) }
                        Hint(if (m.minutes > 0) "Takvimde ${hm(m.minutes)} mesai var. İstersen saatleri burada değiştirip dene; takvim değişmez." else "Bu ay takvimde mesai yok. Takvime girince burada kendiliğinden çıkar.", Modifier.padding(vertical = 10.dp))
                        TYPE_NAMES.forEachIndexed { i, n -> NumField("$n mesaisi (saat) ×${num(st.rates[i])}", h[i]) { h[i] = it }; Spacer(Modifier.height(8.dp)) }
                        if (st.monthly > 0) {
                            val pay = h.indices.sumOf { h[it] * st.hour * st.rates[it] }
                            Info("Saat ücreti", money(st.hour)); Info("Maaş", money(st.monthly)); Info("Mesai ücreti", "+ " + money(pay))
                            if (m.cut > 0) Info("İzin kesintisi", "− " + money(m.cut), Danger)
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            Info("Toplam alacağın" + if (st.net) "" else " (brüt)", money(maxOf(0.0, st.monthly + pay - m.cut)), Accent, true)
                        } else Text("Toplamı görmek için yukarıya maaşını yaz.", color = Danger, fontSize = 14.sp)
                    }
                }
                Hint("Maaş ${num(st.hoursMonth)} saate bölünür. Net maaş yazarsan sonuç da yaklaşık net olur. Çarpanlar Ayarlar'dan değişir.", Modifier.padding(24.dp))
            }
            "zam" -> {
                var w by remember { mutableDoubleStateOf(st.salary) }; var mode by remember { mutableIntStateOf(0) }; var v by remember { mutableDoubleStateOf(0.0) }
                Glass {
                    NumField("Şimdiki maaş (₺)", w) { w = it }
                    Label("Zam"); Chips(listOf("Yüzde", "Tutar", "Yeni maaş"), mode) { mode = it }
                    NumField(listOf("Zam oranı (%)", "Zam tutarı (₺)", "Yeni maaş (₺)")[mode], v) { v = it }
                    val yeni = when (mode) { 0 -> w * (1 + v / 100); 1 -> w + v; else -> v }
                    Spacer(Modifier.height(10.dp))
                    if (w > 0 && v > 0) { Info("Zam oranı", "%" + String.format(TR, "%.2f", (yeni / w - 1) * 100)); Info("Aylık fark", money(yeni - w)); Info("Yeni maaş", money(yeni), Accent, true) }
                }
            }
            "net", "brut" -> {
                val fromNet = key == "brut"
                var v by remember { mutableDoubleStateOf(if (fromNet) (if (st.net) st.monthly else 0.0) else gross0) }
                Glass {
                    yearChips(year) { year = it }
                    NumField(if (fromNet) "Aylık net (₺)" else "Aylık brüt (₺)", v) { v = it }
                    if (v > 0) {
                        val rows = remember(v, year) { if (fromNet) Bordro.yearFromNet(v, p) else Bordro.yearFromGross(v, p) }
                        Spacer(Modifier.height(10.dp))
                        rows[0].let { Info("SGK ve işsizlik primi (Ocak)", money(it.sgk + it.unemp)); Info("Gelir vergisi (Ocak)", money(it.tax)); Info("Damga vergisi", money(it.stamp)) }
                        Info(if (fromNet) "Ocak brütü" else "Ocak neti", money(if (fromNet) rows[0].gross else rows[0].net), Accent, true)
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Row { listOf("Ay", "Vergi", if (fromNet) "Brüt" else "Net").forEachIndexed { i, t -> Text(t, Modifier.weight(if (i == 0) 0.8f else 1f), color = Muted, fontSize = 12.sp, textAlign = if (i == 0) TextAlign.Start else TextAlign.End) } }
                        rows.forEachIndexed { i, r -> Row(Modifier.padding(vertical = 4.dp)) {
                            Text(java.time.Month.of(i + 1).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, TR), Modifier.weight(0.8f), color = Ink, fontSize = 13.sp)
                            Text(money(r.tax), Modifier.weight(1f), color = Ink, fontSize = 13.sp, textAlign = TextAlign.End)
                            Text(money(if (fromNet) r.gross else r.net), Modifier.weight(1f), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                        } }
                        val t = rows.sumOf { if (fromNet) it.gross else it.net }; Info("Yıllık ortalama", money(t / 12), bold = true)
                    }
                }
                Pending(p)
            }
            "kidem" -> {
                var a by remember { mutableLongStateOf(st.start) }; var b by remember { mutableLongStateOf(today.toEpochDay()) }; var r by remember { mutableIntStateOf(0) }
                val end = LocalDate.ofEpochDay(b); val pp = st.p(end.year)
                Glass {
                    DateRow("İşe giriş", a) { a = it }; DateRow("İşten çıkış", b) { b = it }
                    NumField("Giydirilmiş aylık brüt (₺)", g) { g = it }
                    Hint("Maaşa düzenli yol, yemek ve ikramiye payını da ekle.", Modifier.padding(top = 6.dp))
                    Label("İhbarın gelir vergisi dilimi"); Chips(Bordro.RATES.map { "%${Math.round(it * 100)}" }, r) { r = it }
                    if (a != 0L && b > a && g > 0) {
                        val s = Bordro.severance(LocalDate.ofEpochDay(a), end, g, Bordro.RATES[r], pp)
                        Info("Çalışma süresi", "${s.period.years} yıl ${s.period.months} ay ${s.period.days} gün")
                        if (s.base < g) Info("Kıdem tavanı uygulandı", money(s.cap))
                        if (s.period.years < 1) Hint("Kıdem tazminatı için en az 1 yıl çalışmak gerekir.") else { Info("Kıdem (brüt)", money(s.kidemGross)); Info("Kıdem (net)", money(s.kidemNet), Accent, true) }
                        Info("İhbar süresi", "${s.noticeDays / 7} hafta"); Info("İhbar (brüt)", money(s.ihbarGross)); Info("İhbar (net)", money(s.ihbarNet), Accent, true)
                    }
                }
                Hint("Her ayrılışta ikisi birden ödenmez: istifa edene genellikle kıdem ve ihbar tazminatı verilmez. Sonuç tahmindir.", Modifier.padding(24.dp)); Pending(pp)
            }
            "issizlik" -> {
                var d by remember { mutableDoubleStateOf(1080.0) }
                Glass {
                    yearChips(year) { year = it }
                    NumField("Son 4 ayın ortalama brütü (₺)", g) { g = it }; Spacer(Modifier.height(8.dp))
                    NumField("Son 3 yıldaki prim günü", d) { d = it }
                    val m = Bordro.unemploymentMonths(d.toInt()); Spacer(Modifier.height(10.dp))
                    if (m == 0) Text("Son 3 yılda en az 600 prim günü gerekir.", color = Danger, fontSize = 14.sp)
                    else if (g > 0) { Info("Süre", "$m ay"); Info("Aylık ödeme", money(Bordro.unemployment(g, p)), Accent, true) }
                }
                Hint("Kendi isteğin ve kusurun dışında işsiz kalmış olman, son 120 gün iş sözleşmenin sürmesi ve 30 gün içinde İŞKUR'a başvurman gerekir.", Modifier.padding(24.dp))
            }
            "rapor" -> {
                var d by remember { mutableDoubleStateOf(10.0) }; var inp by remember { mutableIntStateOf(0) }; var few by remember { mutableStateOf(false) }
                Glass {
                    yearChips(year) { year = it }
                    NumField("Son 12 ayın ortalama brütü (₺)", g) { g = it }; Spacer(Modifier.height(8.dp))
                    NumField("Rapor süresi (gün)", d) { d = it }; Spacer(Modifier.height(10.dp))
                    Chips(listOf("Ayakta tedavi", "Yatarak tedavi"), inp) { inp = it }
                    SwitchRow("Son 12 ayda 180 günden az primim var", few) { few = it }
                    if (g > 0 && d >= 1) { val (day, n) = Bordro.sickPay(g, d.toInt(), inp == 1, few, p); Info("Günlük", money(day)); Info("Ödenen gün", "$n gün"); Info("Rapor parası", money(day * n), Accent, true) }
                }
                Hint("Hastalık raporu içindir; ilk 2 gün ödenmez ve son 1 yılda en az 90 prim günü gerekir. İş kazası ve doğumda kurallar farklıdır.", Modifier.padding(24.dp))
            }
            "kisa" -> {
                Glass { yearChips(year) { year = it }; NumField("Son 12 ayın ortalama brütü (₺)", g) { g = it }
                    if (g > 0) { Spacer(Modifier.height(10.dp)); Info("Tam ay ödenek", money(Bordro.shortWork(g, p)), Accent, true) } }
                Hint("İş yerinin İŞKUR'dan kısa çalışma onayı alması gerekir. Faaliyet tamamen durmadıysa yalnızca çalışılmayan süre ödenir.", Modifier.padding(24.dp))
            }
            "asgari" -> {
                Glass {
                    yearChips(year) { year = it }
                    val m = Bordro.pay(p.minGross, 0.0, 1, p)
                    Info("Net asgari ücret", money(m.net), Accent, true); Info("Brüt asgari ücret", money(p.minGross)); Info("SGK tavanı", money(p.sgkCap))
                    Info("Kıdem tavanı (Oca–Haz)", money(p.kidem1)); Info("Kıdem tavanı (Tem–Ara)", money(p.kidem2))
                    Label("Gelir vergisi dilimleri (ücretler, yıllık matrah)")
                    p.limits.forEachIndexed { i, l -> Info(String.format(TR, "%,.0f ₺'ye kadar", l), "%${Math.round(Bordro.RATES[i] * 100)}") }; Info("Üstü", "%40")
                }
                Pending(p)
            }
            "tatil" -> listOf(2026, 2027).sortedBy { it < today.year }.forEach { y ->
                Section("$y"); Glass { Holidays.year(y).forEach { (d, n) -> Info(n + if (Holidays.half(d)) " (yarım gün)" else "", d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM EEE", TR)), if (d < today) Muted else Ink) } }
            }
            "sureler" -> {
                Section("Yıllık ücretli izin"); Glass { Info("1–5 yıl (5 dahil)", "14 gün"); Info("5–15 yıl arası", "20 gün"); Info("15 yıl ve üstü", "26 gün"); Hint("18 yaş ve altı ile 50 yaş ve üstü çalışanlarda en az 20 gündür. Bunlar yasal alt sınırdır; sözleşmen daha fazlasını verebilir.") }
                Section("İhbar süresi"); Glass { Info("6 aydan az", "2 hafta"); Info("6 ay – 1,5 yıl", "4 hafta"); Info("1,5 – 3 yıl", "6 hafta"); Info("3 yıldan fazla", "8 hafta") }
            }
            "soru" -> FAQ.forEach { (q, a) ->
                var on by remember { mutableStateOf(false) }
                Glass(Modifier.padding(bottom = 10.dp)) { Column(Modifier.fillMaxWidth().clickable { on = !on }) { Text(q, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp); if (on) Text(a, Modifier.padding(top = 8.dp), color = Ink, fontSize = 14.sp, lineHeight = 20.sp) } }
            }
        }
        if (key == "soru") Hint("Genel bilgidir, hukuki görüş değildir. Kesin durum için ALO 170'e ya da bir avukata danış.", Modifier.padding(horizontal = 24.dp))
    }
}

@Composable
private fun Pending(p: Params) { if (p.pending.isNotEmpty()) Hint(p.pending + " Açıklanınca Ayarlar > Katsayılar'dan değiştirebilirsin.", Modifier.padding(24.dp)) }

private val FAQ = listOf(
    "Fazla mesai ne zaman başlar?" to "Haftalık 45 saati aşan çalışma fazla mesaidir. Günde 11 saatten fazla çalıştırılamazsın.",
    "Mesai ücreti ne kadar olmalı?" to "Her saat için normal saat ücretinin en az bir buçuk katı ödenir. Saat ücreti, aylık maaşın 225'e bölünmesiyle bulunur.",
    "Para yerine izin kullanabilir miyim?" to "Evet, istersen her fazla mesai saati için 1 saat 30 dakika serbest zaman kullanabilirsin. 6 ay içinde ve iş saatlerinde kullanılır.",
    "Fazla mesaiyi reddedebilir miyim?" to "Kural olarak fazla mesai için yazılı onayın gerekir. Yılda en fazla 270 saat yaptırılabilir.",
    "Resmî tatilde çalışırsam ne olur?" to "O günün normal ücretine ek olarak bir günlük ücret daha alırsın. Çalışmazsan ücretin kesilmez.",
    "Hafta tatilinde çalışırsam ne olur?" to "Haftada en az 24 saat kesintisiz dinlenme hakkın var. O gün çalıştırılırsan ücreti zamlı ödenir.",
    "Kıdem tazminatını kim alır?" to "En az 1 yıl çalışıp işveren tarafından haklı neden olmadan çıkarılanlar alır. Emeklilik, askerlik, haklı nedenle fesih ve kadınlarda evlilikten sonraki 1 yıl içinde ayrılma da hak kazandırır.",
    "İhbar tazminatı nedir?" to "Sözleşmeyi bildirim süresine uymadan bitiren taraf öder. İşveren kadar, süreye uymadan istifa eden çalışan da ödeyebilir.",
    "Kullanmadığım izinler yanar mı?" to "Hayır. İşten ayrılırken kullanmadığın yıllık izinlerin ücreti son brüt maaşın üzerinden ödenir.",
    "İşsizlik maaşı şartları neler?" to "Kendi isteğin ve kusurun dışında işsiz kalmak, son 120 gün iş sözleşmesiyle çalışmak, son 3 yılda en az 600 gün prim ödemek ve 30 gün içinde İŞKUR'a başvurmak gerekir.",
    "Rapor parasını kim öder?" to "SGK öder. Hastalıkta ilk 2 gün ödenmez; ayakta tedavide günlük kazancın üçte ikisi, yatarak tedavide yarısı verilir.")
