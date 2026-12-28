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

val dayLabelFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM EEEE", Locale("tr"))

fun monthTitle(ym: YearMonth): String =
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
        SeritBaslik("Ayarlar", "Bütçe, kurlar, aile ve yedek")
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
