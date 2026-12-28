package com.barslan.spamengel

import android.Manifest
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Red = Color(0xFFE5254D)
private val Orange = Color(0xFFFF6A3D)
private val Green = Color(0xFF1F9D61)
private val Blue = Color(0xFF3D7BFF)
private val Purple = Color(0xFF8B5CF6)

fun catColor(c: Cat) = when (c) { Cat.NORMAL -> Green; Cat.SPAM -> Red; Cat.ISLEM -> Blue; Cat.PROMOSYON -> Purple }
fun listColor(l: RuleList) = when (l) { RuleList.IZINLI -> Green; RuleList.ENGELLI -> Red; RuleList.ISLEM -> Blue; RuleList.PROMOSYON -> Purple }
fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SpamDaily.ensure(this)
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (dark) darkColorScheme(primary = Orange, secondary = Red, background = Color(0xFF0E0F13), surface = Color(0xFF17181D), surfaceVariant = Color(0xFF22232A))
            else lightColorScheme(primary = Red, secondary = Orange, background = Color(0xFFF4F5F8), surface = Color.White, surfaceVariant = Color(0xFFECEDF1))
            MaterialTheme(colorScheme = scheme) { App() }
        }
    }
}

private enum class Tab(val label: String, val icon: Line) { DURUM("Durum", Line.SHIELD), KURALLAR("Kurallar", Line.LIST_CHECK), TEST("Test", Line.FLASK), ENGEL("Engellenenler", Line.BLOCK) }

@Composable
private fun App() {
    var tab by remember { mutableStateOf(Tab.DURUM) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(selected = tab == t, onClick = { tab = t },
                        icon = { LineIcon(t.icon, LocalContentColor.current, 24.dp) }, label = { Text(t.label, fontSize = 11.sp) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                Tab.DURUM -> StatusScreen()
                Tab.KURALLAR -> RulesScreen()
                Tab.TEST -> TestScreen()
                Tab.ENGEL -> LogScreen()
            }
        }
    }
}

// ---------------- Ortak parçalar ----------------

@Composable
private fun Header(title: String, sub: String? = null) {
    val kisa = sub != null && sub.length <= 24
    IsimSeridi(title, if (kisa) sub!! else "", 0xFFD9344A, 0xFFFF7A4A, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp))
    if (sub != null && !kisa) Text(sub, Modifier.padding(horizontal = 22.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
}

@Composable
private fun Section(title: String? = null, icon: Line? = null, tint: Color = Blue, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(tint), contentAlignment = Alignment.Center) { LineIcon(icon, Color.White, 16.dp) }
            Spacer(Modifier.width(10.dp))
        }
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .85f))
    }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface), content = content)
}

@Composable
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (sub != null) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NavRow(title: String, sub: String?, trailing: String = "›", color: Color = Color.Unspecified, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = color)
            if (sub != null) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
        }
        Text(trailing, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .4f))
    }
}

@Composable
private fun Sep() = HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f))

@Composable
private fun Chip(text: String, color: Color) {
    Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = .14f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

// ---------------- Durum ----------------

private fun listenerOn(c: Context): Boolean {
    val flat = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty()
    return flat.contains(ComponentName(c, SmsNotificationListener::class.java).flattenToString())
}
private fun mesajlarInstalled(c: Context) = runCatching { c.packageManager.getPackageInfo("com.barslan.mesajlar", 0); true }.getOrDefault(false)
private fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

@Composable
private fun StatusScreen() {
    val c = LocalContext.current
    val tick = changes.intValue
    var resumed by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { Engine.clearCache(); resumed++ } }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { changes.intValue++ }
    val listener = remember(resumed, tick) { listenerOn(c) }
    val mesajlar = remember(resumed) { mesajlarInstalled(c) }
    val contactsOk = remember(resumed, tick) { c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED }
    val enabled = Store.enabled(c)
    val attack = Store.attackActive(c)
    var attackDialog by remember { mutableStateOf(false) }
    var scheduleDialog by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val active = enabled && (listener || mesajlar)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Header("Spam Engel", "Cihaz içinde çalışır · internet kullanmaz · veri toplamaz")

        // Büyük durum kartı
        Box(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(if (attack) listOf(Red, Orange) else if (active) listOf(Green, Color(0xFF0EA5E9)) else listOf(Color(0xFF6B7080), Color(0xFF3A3D4A)))).padding(20.dp)) {
            Column {
                Text(if (attack) "Saldırı modu açık" else if (active) "Koruma açık" else "Koruma kapalı",
                    color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        attack -> "Bilinmeyen gönderenlerin tüm mesajları engelleniyor (" +
                            SimpleDateFormat("HH:mm", Locale("tr")).format(Date(Store.attackUntil(c))) + "'e kadar)."
                        !enabled -> "Filtreleme kapatıldı."
                        !listener && !mesajlar -> "Aşağıdan bildirim erişimini açın."
                        else -> "Bugün ${Store.statToday(c)} · toplam ${Store.statTotal(c)} mesaj engellendi."
                    }, color = Color.White.copy(alpha = .9f), fontSize = 14.sp
                )
            }
        }

        Section("Filtreler", Line.SHIELD, Blue) {
            SwitchRow("Filtreleme", "Tüm filtreleri aç/kapat", enabled) { Store.setEnabled(c, it) }
            Sep()
            SwitchRow("Akıllı Filtre", "Mesajları Normal, Spam, İşlem ve Promosyon olarak ayırır (Türkçe/İngilizce)", Store.smart(c)) { Store.setSmart(c, it) }
            Sep()
            SwitchRow("Proaktif Filtre", "Bahis, casino, sahte kargo/e-Devlet gibi en rahatsız edici spam'i doğrudan engeller", Store.proactive(c)) { Store.setProactive(c, it) }
            Sep()
            SwitchRow("Promosyonları da engelle", "Kampanya / indirim SMS'leri de susturulur", Store.blockPromo(c)) { Store.setBlockPromo(c, it) }
            Sep()
            SwitchRow("Rehberdekileri filtreleme", "Kayıtlı kişilerden gelen mesajlar hiç filtrelenmez", Store.skipContacts(c)) {
                Store.setSkipContacts(c, it)
                if (it && !contactsOk) contactsPerm.launch(Manifest.permission.READ_CONTACTS)
            }
        }

        Section("Saldırı Altındayım", Line.WARNING, Red) {
            NavRow(if (attack) "Saldırı modunu kapat" else "Saldırı modunu aç",
                if (attack) "Şu an açık" else "SMS saldırısı dalgasında rehber ve İzinli liste dışındaki her şeyi engeller; doğrulama kodları geçer.",
                trailing = if (attack) "✕" else "›", color = Red) {
                if (attack) Store.setAttack(c, 0) else attackDialog = true
            }
        }

        Section("Zaman çizelgesi", Line.CLOCK, Purple) {
            SwitchRow("Yalnızca belirli saatlerde filtrele", if (Store.scheduleOn(c)) "${hm(Store.scheduleStart(c))} – ${hm(Store.scheduleEnd(c))}" else "Kapalı: filtre her zaman çalışır", Store.scheduleOn(c)) { Store.setScheduleOn(c, it) }
            if (Store.scheduleOn(c)) { Sep(); NavRow("Saatleri ve günleri düzenle", null) { scheduleDialog = true } }
        }

        Section("Kurulum", Line.GEAR, Color(0xFF6B7080)) {
            NavRow("Bildirim erişimi", if (listener) "Açık — Xiaomi/Google/Samsung Mesajlar'daki spam bildirimleri anında kaldırılır" else "Kapalı — başka SMS uygulamasıyla çalışmak için açın",
                trailing = if (listener) "✓" else "›", color = if (listener) Green else Color.Unspecified) {
                c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            Sep()
            SwitchRow("Diğer SMS uygulamalarında sustur", "Spam bildirimini kaldırır ve Engellenenler'e kaydeder", Store.silenceOthers(c)) { Store.setSilenceOthers(c, it) }
            Sep()
            NavRow("Mesajlar uygulaması", if (mesajlar) "Bağlı — Mesajlar varsayılan SMS uygulamasıysa spam doğrudan Spam klasörüne düşer, bildirim gelmez"
                else "Kurulu değil — tam engelleme için Mesajlar'ı kurup varsayılan SMS uygulaması yapın",
                trailing = if (mesajlar) "✓" else "", color = if (mesajlar) Green else Color.Unspecified) {
                if (mesajlar) c.packageManager.getLaunchIntentForPackage("com.barslan.mesajlar")?.let { c.startActivity(it) }
            }
            Sep()
            NavRow("Rehber izni", if (contactsOk) "Verildi" else "Kayıtlı kişileri tanımak için gerekli", trailing = if (contactsOk) "✓" else "›",
                color = if (contactsOk) Green else Color.Unspecified) { if (!contactsOk) contactsPerm.launch(Manifest.permission.READ_CONTACTS) }
            Sep()
            SwitchRow("Günlük özet bildirimi", "Her akşam 21:00'de o günkü engellenen mesaj sayısını bildirir", Store.dailyOn(c)) { Store.setDailyOn(c, it) }
            Sep()
            NavRow("Sayaçları sıfırla", "Bugün ve toplam engelleme sayılarını sıfırlar (widget dahil)", trailing = "›", color = Red) { confirmReset = true }
        }

        BackupSection()

        Text("Android, yalnızca varsayılan SMS uygulamasının mesaj silmesine izin verir. Başka bir SMS uygulaması kullanıyorsanız spam mesaj o uygulamada kalır ama bildirimi gelmez.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .5f), modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp))
    }

    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Sayaçlar sıfırlansın mı?") },
        text = { Text("Bugün ve toplam engelleme sayıları sıfırlanır. Kurallar ve kayıtlar etkilenmez.") },
        confirmButton = { TextButton(onClick = { Store.resetStats(c); confirmReset = false; toast(c, "Sayaçlar sıfırlandı") }) { Text("Sıfırla", color = Red) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Vazgeç") } }
    )
    if (attackDialog) AlertDialog(
        onDismissRequest = { attackDialog = false },
        title = { Text("Saldırı Altındayım") },
        text = {
            Column {
                Text("Ne kadar süre açık kalsın?")
                listOf(1 to "1 saat", 6 to "6 saat", 24 to "24 saat", 72 to "3 gün").forEach { (h, l) ->
                    TextButton(onClick = { Store.setAttack(c, h); attackDialog = false; toast(c, "Saldırı modu $l açık") }) { Text(l) }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = { attackDialog = false }) { Text("Vazgeç") } }
    )
    if (scheduleDialog) ScheduleDialog { scheduleDialog = false }
}

@Composable
private fun ScheduleDialog(onDone: () -> Unit) {
    val c = LocalContext.current
    var start by remember { mutableIntStateOf(Store.scheduleStart(c)) }
    var end by remember { mutableIntStateOf(Store.scheduleEnd(c)) }
    var days by remember { mutableStateOf(Store.scheduleDays(c)) }
    val names = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")
    fun pick(init: Int, set: (Int) -> Unit) = TimePickerDialog(c, { _, h, m -> set(h * 60 + m) }, init / 60, init % 60, true).show()
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Zaman çizelgesi") },
        text = {
            Column {
                Text("Filtre bu saatler arasında çalışır. Bitiş başlangıçtan küçükse gece yarısını aşar.", fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row {
                    OutlinedButton(onClick = { pick(start) { start = it } }) { Text("Başlangıç ${hm(start)}") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { pick(end) { end = it } }) { Text("Bitiş ${hm(end)}") }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    names.forEachIndexed { i, n ->
                        val on = i in days
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { days = if (on) days - i else days + i }, contentAlignment = Alignment.Center) {
                            Text(n, fontSize = 12.sp, color = if (on) Color.White else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { Store.setSchedule(c, start, end, days); onDone() }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Vazgeç") } }
    )
}

@Composable
private fun BackupSection() {
    val c = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            c.contentResolver.openOutputStream(uri)?.use { it.write(Store.export(c).toByteArray()) }
            toast(c, "Kurallar dışa aktarıldı")
        }.onFailure { toast(c, "Kaydedilemedi") }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = c.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }.orEmpty()
            toast(c, "${Store.import(c, text)} yeni kural eklendi")
        }.onFailure { toast(c, "Dosya okunamadı") }
    }
    Section("Yedek", Line.ARCHIVE, Green) {
        NavRow("Kuralları dışa aktar", "Başka telefona taşımak için JSON dosyası") { save.launch("spam-engel-kurallar.json") }
        Sep()
        NavRow("Kuralları içe aktar", "Var olan kurallar korunur, yeniler eklenir") { open.launch(arrayOf("application/json", "text/plain", "*/*")) }
    }
}

// ---------------- Kurallar ----------------

@Composable
private fun RulesScreen() {
    val c = LocalContext.current
    val tick = changes.intValue
    val rules = remember(tick) { Store.rules(c) }
    var list by remember { mutableStateOf(RuleList.ENGELLI) }
    var editing by remember { mutableStateOf<Rule?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header("Kurallar", "Gönderen veya içeriğe göre; düzenli ifade (regex) desteklenir")
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp)) {
            RuleList.entries.forEach { l ->
                val sel = l == list
                val n = rules.count { it.list == l }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (sel) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { list = l }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(if (n > 0) "${l.label} $n" else l.label, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (sel) listColor(l) else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Text(list.hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
        val shown = rules.filter { it.list == list }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 90.dp)) {
            if (shown.isEmpty()) item {
                Text("Bu listede kural yok.", modifier = Modifier.fillMaxWidth().padding(40.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = .5f))
            }
            items(shown, key = { it.id }) { r ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface).clickable { editing = r }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.value, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip(r.target.label, listColor(r.list)); Chip(r.mode.label, MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
                        }
                    }
                    TextButton(onClick = { Store.removeRule(c, r.id) }) { Text("Sil", color = Red) }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        ExtendedFloatingActionButton(onClick = { editing = Rule(System.currentTimeMillis(), list, Target.ICERIK, Mode.ICERIR, "") },
            modifier = Modifier.padding(20.dp), containerColor = listColor(list), contentColor = Color.White) { Text("+  Kural ekle") }
    }
    editing?.let { r -> RuleDialog(r) { editing = null } }
}

@Composable
fun RuleDialog(initial: Rule, onDone: () -> Unit) {
    val c = LocalContext.current
    var list by remember { mutableStateOf(initial.list) }
    var target by remember { mutableStateOf(initial.target) }
    var mode by remember { mutableStateOf(initial.mode) }
    var value by remember { mutableStateOf(initial.value) }
    var cs by remember { mutableStateOf(initial.caseSensitive) }
    val regexError = mode == Mode.REGEX && value.isNotEmpty() && runCatching { Regex(value) }.isFailure
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (initial.value.isEmpty()) "Yeni kural" else "Kuralı düzenle") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Liste", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRowChips(RuleList.entries.map { it.label }, list.ordinal) { list = RuleList.entries[it] }
                Text("Neye bakılsın", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRowChips(Target.entries.map { it.label }, target.ordinal) { target = Target.entries[it] }
                Text("Eşleşme", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRowChips(Mode.entries.map { it.label }, mode.ordinal) { mode = Mode.entries[it] }
                OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), singleLine = true, isError = regexError,
                    label = { Text(if (mode == Mode.REGEX) "Düzenli ifade" else if (target == Target.GONDEREN) "Numara veya başlık (ör. 0850, BETXYZ)" else "Kelime veya ifade") },
                    supportingText = { if (regexError) Text("Geçersiz düzenli ifade") })
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { cs = !cs }) {
                    Checkbox(cs, { cs = it }); Text("Büyük/küçük harf ve Türkçe karakter duyarlı", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = value.isNotBlank() && !regexError, onClick = {
                Store.addRule(c, initial.copy(list = list, target = target, mode = mode, value = value.trim(), caseSensitive = cs)); onDone()
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Vazgeç") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowChips(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, l ->
            FilterChip(selected = i == selected, onClick = { onSelect(i) }, label = { Text(l, fontSize = 12.sp) })
        }
    }
}

// ---------------- Yapılandırma testi ----------------

@Composable
private fun TestScreen() {
    val c = LocalContext.current
    var sender by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Verdict?>(null) }
    val tick = changes.intValue
    LaunchedEffect(tick) { result = null }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Header("Yapılandırma testi", "Bir mesajın nasıl sınıflanacağını görün")
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(sender, { sender = it; result = null }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Gönderen (numara veya başlık)") })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(body, { body = it; result = null }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Mesaj metni") })
            Spacer(Modifier.height(12.dp))
            Button(onClick = { Engine.clearCache(); result = Engine.classify(c, sender.trim(), body) }, Modifier.fillMaxWidth().height(50.dp),
                enabled = body.isNotBlank() || sender.isNotBlank(), shape = RoundedCornerShape(14.dp)) { Text("Test et", fontSize = 16.sp) }
            Spacer(Modifier.height(8.dp))
            Text("Örnekler:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
            listOf(
                "05321234567" to "Hosgeldin bonusu %100! Deneme bonusu icin guncel giris: betxyz123.com",
                "PTT KARGO" to "Paketiniz teslim edilemedi, adres bilginizi guncelleyin: bit.ly/xx",
                "GARANTI BBVA" to "1234 ile biten kartinizdan 250,00 TL harcama yapildi.",
                "TRENDYOL" to "Efsane Cuma basladi! Sepette %50'ye varan indirim. Ret icin RET yaz 4609'a gonder. Mersis:...",
                "E-DEVLET" to "e-Devlet sifre dogrulama kodunuz: 482913. Kimseyle paylasmayin."
            ).forEach { (s, b) ->
                Text("• $s: $b", fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable { sender = s; body = b; result = null }.padding(vertical = 6.dp))
            }
        }
        result?.let { v ->
            val blocked = v.blocked(c)
            Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(catColor(v.cat).copy(alpha = .12f)).padding(18.dp)) {
                Text(v.cat.label, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = catColor(v.cat))
                Text(if (blocked) "Bu mesaj engellenir (bildirim gelmez)." else "Bu mesaj gelen kutusuna düşer.", fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Text(v.reason, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
            }
        }
    }
}

// ---------------- Engellenenler ----------------

@Composable
private fun LogScreen() {
    val c = LocalContext.current
    val tick = changes.intValue
    val log = remember(tick) { Store.log(c) }
    var filter by remember { mutableStateOf<Cat?>(null) }
    var detail by remember { mutableStateOf<LogEntry?>(null) }
    var newRule by remember { mutableStateOf<Rule?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("d MMM HH:mm", Locale("tr")) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Header("Engellenenler", "${log.size} mesaj") }
            if (log.isNotEmpty()) TextButton(onClick = { confirmClear = true }, Modifier.padding(end = 8.dp)) { Text("Temizle", color = Red) }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("Tümü") })
            FilterChip(selected = filter == Cat.SPAM, onClick = { filter = Cat.SPAM }, label = { Text("Spam") })
            FilterChip(selected = filter == Cat.PROMOSYON, onClick = { filter = Cat.PROMOSYON }, label = { Text("Promosyon") })
        }
        val shown = log.filter { filter == null || it.cat == filter }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (shown.isEmpty()) item {
                Text("Henüz engellenen mesaj yok.", modifier = Modifier.fillMaxWidth().padding(40.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = .5f))
            }
            items(shown) { e ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface).clickable { detail = e }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.sender.ifBlank { "Bilinmeyen" }, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(fmt.format(Date(e.time)), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .5f))
                    }
                    Text(e.body, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .8f))
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip(e.cat.label, catColor(e.cat)); if (e.source.isNotBlank()) Chip(e.source, Color.Gray) }
                }
            }
        }
    }
    detail?.let { e ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(e.sender.ifBlank { "Bilinmeyen" }) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(e.body)
                    Spacer(Modifier.height(10.dp))
                    Text(e.reason, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = {
                        newRule = Rule(System.currentTimeMillis(), RuleList.ENGELLI, Target.GONDEREN, Mode.ESIT, e.sender); detail = null
                    }) { Text("Bu göndereni her zaman engelle") }
                    TextButton(onClick = { Store.removeLog(c, e); detail = null }) { Text("Kaydı sil", color = Red) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Store.addRule(c, Rule(System.currentTimeMillis(), RuleList.IZINLI, Target.GONDEREN, Mode.ESIT, e.sender))
                    Store.removeLog(c, e); detail = null
                    toast(c, "${e.sender} İzinli listeye eklendi")
                }) { Text("Spam değil") }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("Kapat") } }
        )
    }
    newRule?.let { r -> RuleDialog(r) { newRule = null } }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Kayıtlar temizlensin mi?") },
        text = { Text("Engellenen mesaj kayıtları silinir. Kurallarınız etkilenmez.") },
        confirmButton = { TextButton(onClick = { Store.clearLog(c); confirmClear = false }) { Text("Temizle", color = Red) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Vazgeç") } }
    )
}
