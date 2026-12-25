package com.barslan.mesai

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(ui: Ui) {
    val st = ui.st
    val now by rememberUpdatedState(st)
    Page("Ayarlar") {
        Section("Ücret")
        Glass {
            Chips(listOf("Aylık maaş", "Saat ücreti"), if (st.hourly) 1 else 0) { ui.saveSt(st.copy(hourly = it == 1)) }
            Chips(listOf("Net", "Brüt"), if (st.net) 0 else 1) { ui.saveSt(st.copy(net = it == 0)) }
            NumField(if (st.hourly) "Saat ücretin (₺)" else "Aylık maaşın (₺)", st.salary) { ui.saveSt(now.copy(salary = it)) }
            Spacer(Modifier.height(8.dp))
            NumField("Aylık çalışma saati", st.hoursMonth) { ui.saveSt(now.copy(hoursMonth = it)) }
            Hint("Tam zamanlı işte yasal değer 225'tir.", Modifier.padding(top = 6.dp))
        }
        Section("Mesai çarpanları")
        Glass {
            TYPE_NAMES.forEachIndexed { i, n -> NumField(n, st.rates[i]) { v -> ui.saveSt(now.copy(rates = now.rates.mapIndexed { j, r -> if (i == j) v else r })) }; Spacer(Modifier.height(8.dp)) }
            Hint("Maaşının üstüne eklenen payı gösterir. Gelen değerler yasal alt sınırdır: resmî tatilde günlük ücretin zaten maaşında olduğu için üstüne 1 kat eklenir. İş yerin daha fazla ödüyorsa (ör. pazar 2 kat) değiştir.")
        }
        Section("Çalışma düzeni")
        Glass {
            Label("Hafta tatilin")
            FlowRow { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEachIndexed { i, n -> val k = i + 1
                Chip(n, k in st.restDays) { ui.saveSt(st.copy(restDays = if (k in st.restDays) st.restDays - k else st.restDays + k)) } } }
            Label("Puantaj dönemi ayın kaçında başlıyor?")
            Stepper("${st.cutDay}", { ui.saveSt(st.copy(cutDay = if (st.cutDay <= 1) 28 else st.cutDay - 1)) }) { ui.saveSt(st.copy(cutDay = if (st.cutDay >= 28) 1 else st.cutDay + 1)) }
            Spacer(Modifier.height(8.dp))
            SwitchRow("Saatlik izinler ücretten kesilsin", st.cutHourly) { ui.saveSt(st.copy(cutHourly = it)) }
            SmallBtn(if (st.rota.isEmpty()) "Vardiya düzeni kur" else "Vardiya düzenini değiştir") { ui.open("vardiya") }
        }
        Section("Hatırlatıcı")
        Glass {
            SwitchRow("Akşam mesaimi sor", st.remind) { ui.saveSt(st.copy(remind = it)) }
            if (st.remind) Stepper("%02d:00".format(st.remindHour), { ui.saveSt(st.copy(remindHour = Math.floorMod(st.remindHour - 1, 24))) }) { ui.saveSt(st.copy(remindHour = (st.remindHour + 1) % 24)) }
            Hint("O gün kayıt yoksa bildirim gelir; saati bildirimden seçebilirsin.")
        }
        Section("Katsayılar")
        Glass {
            var year by remember { mutableIntStateOf(LocalDate.now().year.coerceIn(2026, 2027)) }; var rev by remember { mutableIntStateOf(0) }
            val ys = Bordro.DEFAULTS.map { it.year }; Chips(ys.map { "$it" }, ys.indexOf(year)) { year = ys[it] }
            val p = st.p(year)
            fun put(f: (Params) -> Params) { val n = f(now.p(year)).copy(pending = ""); ui.saveSt(now.copy(params = now.params.filter { it.year != year } + n)) }
            key(year, rev) {
                NumField("Brüt asgari ücret", p.minGross) { v -> put { it.copy(minGross = v) } }
                Spacer(Modifier.height(8.dp)); NumField("Kıdem tavanı (Oca–Haz)", p.kidem1) { v -> put { it.copy(kidem1 = v) } }
                Spacer(Modifier.height(8.dp)); NumField("Kıdem tavanı (Tem–Ara)", p.kidem2) { v -> put { it.copy(kidem2 = v) } }
                p.limits.forEachIndexed { i, l -> Spacer(Modifier.height(8.dp)); NumField("%${Math.round(Bordro.RATES[i] * 100)} dilimi üst sınırı", l) { v -> put { q -> q.copy(limits = q.limits.mapIndexed { j, x -> if (i == j) v else x }) } } }
            }
            if (p.pending.isNotEmpty()) Hint(p.pending, Modifier.padding(top = 8.dp))
            if (st.params.any { it.year == year }) { Spacer(Modifier.height(10.dp)); SmallBtn("Varsayılana dön") { ui.saveSt(st.copy(params = st.params.filter { it.year != year })); rev++ } }
        }
        Hint("Kayıtların yalnızca telefonunda durur; uygulamanın internet izni yoktur. Yedek almak için Yedekle uygulamasını kullan.", Modifier.padding(24.dp))
    }
}
