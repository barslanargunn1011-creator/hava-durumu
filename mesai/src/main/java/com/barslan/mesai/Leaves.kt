package com.barslan.mesai

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun LeaveScreen(ui: Ui) {
    val c = LocalContext.current; val st = ui.st; val today = LocalDate.now()
    val ls = leaveState(ui.days, st, today)
    var from by remember { mutableLongStateOf(today.toEpochDay()) }; var to by remember { mutableLongStateOf(today.toEpochDay()) }
    var kind by remember { mutableIntStateOf(0) }
    val kinds = Leave.entries.filter { it != Leave.SAATLIK }
    // Yıllık izinde hafta tatili ve resmî tatil günleri izinden düşmez
    val picked = if (to < from) emptyList() else (from..minOf(to, from + 365)).filter {
        val d = LocalDate.ofEpochDay(it)
        kinds[kind] == Leave.RAPOR || kinds[kind] == Leave.UCRETSIZ || !(st.isRest(d, ui.days[it]) || (Holidays.on(d) != null && !Holidays.half(d)))
    }
    Page("İzin") {
        Glass(pad = 20) {
            if (ls == null) {
                Text("Kalan iznini hesaplayayım", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Hint("Aşağıya işe giriş tarihini ya da şu anki kalan iznini yaz.")
            } else {
                Text("Kalan yıllık izin", color = Muted, fontSize = 13.sp)
                Text(gun(ls.left), color = if (ls.left < 0) Danger else Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Info("Kullanılan", "${ls.used} gün")
                if (st.start != 0L) {
                    Info("Çalışma süresi", if (ls.years == 0) "1 yıldan az" else "${ls.years} yıl")
                    Info("Yıllık hakkın", "${ls.entitled} gün")
                    ls.next?.let { Info("Yeni izin hakkı", it.format(trFmt)) }
                }
            }
        }
        Section("İzin ekle")
        Glass {
            Chips(kinds.map { it.title }, kind, leaveColor(kinds[kind].code)) { kind = it }
            DateRow("İlk gün", from) { from = it; if (to < it) to = it }
            DateRow("Son gün", to) { to = it }
            Hint(if (to < from) "Son gün, ilk günden önce olamaz." else "${picked.size} gün izin yazılacak" + if (picked.size.toLong() < to - from + 1) "; tatil günleri sayılmadı." else ".")
            Spacer(Modifier.height(10.dp))
            BigBtn("İzni takvime yaz", leaveColor(kinds[kind].code), Modifier.fillMaxWidth()) {
                if (picked.isNotEmpty()) {
                    ui.save(ui.days + picked.associateWith { (ui.days[it] ?: Day()).copy(leave = kinds[kind].code, leaveMin = 0) })
                    Toast.makeText(c, "${picked.size} gün ${kinds[kind].title.lowercase(TR)} yazıldı", Toast.LENGTH_SHORT).show()
                }
            }
        }
        Section("Hakediş")
        Glass {
            DateRow("İşe giriş tarihi", st.start) { ui.saveSt(st.copy(start = it)) }
            var left by remember { mutableDoubleStateOf(maxOf(0.0, ls?.left ?: 0.0)) }
            NumField("Bugünkü kalan iznim (gün)", left) { left = it }
            Spacer(Modifier.height(8.dp))
            Row {
                SmallBtn("Bakiyeyi kaydet") {
                    // Bugün zaten yazılmış izin bakiyeden ikinci kez düşmesin
                    val used = if (ui.days[today.toEpochDay()]?.leave == "Y") 1 else 0
                    ui.saveSt(st.copy(leaveLeft = left + used, leaveLeftOn = today.toEpochDay())); Toast.makeText(c, "Kaydedildi", Toast.LENGTH_SHORT).show()
                }
                if (st.leaveLeft >= 0) { Spacer(Modifier.width(8.dp)); SmallBtn("Kaldır", Muted) { ui.saveSt(st.copy(leaveLeft = -1.0, leaveLeftOn = 0)) } }
            }
            Hint("Önceki yıllardan devreden iznin varsa bakiyeyi yaz; yeni yılın hakkı yıl dönümünde kendiliğinden eklenir.", Modifier.padding(top = 10.dp))
        }
        val list = ui.days.entries.filter { it.value.leave.isNotEmpty() }.sortedByDescending { it.key }
        if (list.isNotEmpty()) {
            Section("İzin listesi")
            Glass(pad = 12) {
                list.take(60).forEach { (k, d) ->
                    Row(Modifier.fillMaxWidth().clickable { ui.day(k) }.padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(LocalDate.ofEpochDay(k).format(trFmt), Modifier.weight(1f), color = Ink, fontSize = 14.sp)
                        Text(Leave.of(d.leave)!!.title + if (d.leave == "S") " · ${hm(d.leaveMin)}" else "", color = leaveColor(d.leave), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
