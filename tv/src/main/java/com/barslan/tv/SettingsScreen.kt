package com.barslan.tv

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsInputHdmi
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SettingsItem(val title: String, val icon: ImageVector) {
    Network("Ağ ve İnternet", Icons.Rounded.Wifi),
    Display("Ekran ve Ses", Icons.Rounded.DesktopWindows),
    AppsItem("Uygulamalar", Icons.Rounded.Apps),
    Inputs("Girişler / HDMI", Icons.Rounded.SettingsInputHdmi),
    Home("Ana Ekran", Icons.Rounded.Home),
    Look("Arka plan, gece modu, maç", Icons.Rounded.Palette),
    Parental("Ebeveyn kontrolü", Icons.Rounded.Lock),
    Transfer("Dosya aktarımı (telefon)", Icons.Rounded.SwapHoriz),
    Storage("Cihaz / Depolama ve RAM", Icons.Rounded.Memory),
    Bluetooth("Bluetooth ve Kumanda", Icons.Rounded.Bluetooth),
    Update("Güncelleme", Icons.Rounded.SystemUpdate),
    About("Hakkında", Icons.Rounded.Info),
    System("TV ayarları", Icons.Rounded.Tv),
}

/** Ayarlar ekranı açılırken hangi bölümün seçili geleceği. */
object SettingsMemory {
    var open: SettingsItem? = null
}

@Composable
fun SettingsScreen(s: LauncherState) {
    var selected by remember { mutableStateOf(SettingsMemory.open ?: SettingsItem.Network) }
    var inPanel by remember { mutableStateOf(false) }
    val itemFocus = remember { SettingsItem.values().associateWith { FocusRequester() } }
    val panelFocus = remember { FocusRequester() }
    var pinUnlocked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        SettingsMemory.open = null
        delay(80)
        runCatching { itemFocus.getValue(selected).requestFocus() }
    }
    BackHandler {
        if (inPanel) runCatching { itemFocus.getValue(selected).requestFocus() } else s.screen = Screen.Home
    }

    Row(Modifier.fillMaxSize().padding(start = 56.dp, end = 40.dp, top = 36.dp, bottom = 24.dp)) {
        Column(Modifier.width(420.dp).fillMaxHeight()) {
            Marka(modifier = Modifier.padding(bottom = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).glass(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Settings, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Ayarlar", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("  /  ${selected.title}", fontSize = 16.sp, color = Dim)
            }
            LazyColumn(
                Modifier.weight(1f).padding(top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 6.dp),
            ) {
                items(SettingsItem.values().toList()) { item ->
                    TvBox(
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp), focusScale = 1.03f, glass = false,
                        focusRequester = itemFocus.getValue(item),
                        onFocusChange = { if (it) { selected = item; inPanel = false } },
                        onClick = { runCatching { panelFocus.requestFocus() } },
                    ) { focused ->
                        Row(
                            Modifier.fillMaxWidth()
                                .then(if (focused) Modifier.background(Color(0xF2F4F6FF), RoundedCornerShape(30.dp)) else Modifier)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(34.dp).background(if (focused) Color(0xFF2A3042) else Color(0x22FFFFFF), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(item.icon, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                            Spacer(Modifier.width(14.dp))
                            Text(
                                item.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                color = if (focused) Color(0xFF3A4766) else Color.White, modifier = Modifier.weight(1f),
                            )
                            if (focused) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color(0xFF7A86A6))
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 10.dp, start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Hint("◀", "Geri"); Hint("▲▼", "gez"); Hint("OK", "seç")
            }
        }
        Spacer(Modifier.width(32.dp))
        Box(
            Modifier.weight(1f).fillMaxHeight().glass(RoundedCornerShape(36.dp))
                .onFocusChanged { inPanel = it.hasFocus }
                .padding(28.dp),
        ) {
            Column {
                Text(selected.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Panel(s, selected, panelFocus, pinUnlocked) { pinUnlocked = true }
            }
        }
    }
}

@Composable
private fun Hint(key: String, label: String) {
    Box(Modifier.border(1.5.dp, Dim, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(key, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
    Text(label, fontSize = 16.sp, color = Dim, modifier = Modifier.padding(start = 8.dp, end = 26.dp))
}

@Composable
fun Action(text: String, focusRequester: FocusRequester? = null, onClick: () -> Unit) {
    TvBox(
        Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(18.dp), focusScale = 1.02f,
        focusRequester = focusRequester, onClick = onClick,
    ) { _ ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Dim)
        }
    }
}

@Composable
fun Info(text: String) = Text(text, fontSize = 14.sp, color = Dim, modifier = Modifier.padding(bottom = 10.dp))

@Composable
private fun Panel(s: LauncherState, item: SettingsItem, first: FocusRequester, pinUnlocked: Boolean, onPinOk: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun open(action: String, fallback: String = Settings.ACTION_SETTINGS) = s.start(Intent(action), Intent(fallback))

    when (item) {
        SettingsItem.Network -> {
            LaunchedEffect(Unit) { s.refreshNet() }
            val n = s.net
            InfoLine("Bağlantı", if (!n.connected) "Yok" else if (n.ethernet) "Ethernet" else "Wi-Fi" + (n.ssid?.let { " ($it)" } ?: ""))
            if (n.wifi) InfoLine("Sinyal", signalText(n.level))
            n.linkMbps?.let { InfoLine("Bağlantı hızı", "$it Mbps") }
            InfoLine("İndirme hızı", if (s.speedRunning) "ölçülüyor…" else s.speedMbps?.let { "${it.roundToInt()} Mbps" } ?: "—")
            n.ip?.let { InfoLine("IP adresi", it) }
            Spacer(Modifier.height(12.dp))
            Action("Hız testi yap", first) { scope.launch { s.speedTest(force = true) } }
            Action("Wi-Fi ayarları") { open(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS) }
        }
        SettingsItem.Display -> {
            Info("Görüntü, ses ve ekran koruyucu ayarları.")
            Action("Ekran ayarları", first) { open(Settings.ACTION_DISPLAY_SETTINGS) }
            Action("Ses ayarları") { open(Settings.ACTION_SOUND_SETTINGS) }
            Action("Ekran koruyucu") { open(Settings.ACTION_DREAM_SETTINGS) }
        }
        SettingsItem.AppsItem -> {
            Info("Bu TV'de ${s.apps.size} uygulama var.")
            Action("Ana ekran uygulamalarını seç", first) { s.screen = Screen.Home; s.showPicker = true }
            Action("Tüm uygulamalar") { s.screen = Screen.AllApps }
            Action("Uygulama yönetimi (sistem)") { open(Settings.ACTION_APPLICATION_SETTINGS) }
        }
        SettingsItem.Inputs -> {
            val inputs = remember { Device.hdmiInputs(ctx) }
            if (inputs.isEmpty()) {
                Info("Bu TV giriş listesini uygulamalarla paylaşmıyor. Girişleri sistem ayarlarından seçebilirsin.")
                Action("TV girişleri", first) { open(Settings.ACTION_SETTINGS) }
            } else {
                Info("Geçmek istediğin girişi seç.")
                inputs.forEachIndexed { i, inp ->
                    Action(inp.label, if (i == 0) first else null) { s.start(Device.inputIntent(inp.id)) }
                }
            }
        }
        SettingsItem.Home -> HomeSettings(s, first)
        SettingsItem.Parental -> {
            if (s.pin.isNotEmpty() && !pinUnlocked) {
                Info("Ebeveyn kontrolü PIN ile korunuyor.")
                Action("PIN gir", first) { s.pinRequest = onPinOk }
            } else ParentalSettings(s, first)
        }
        SettingsItem.Storage -> {
            var ram by remember { mutableStateOf(Device.ram(ctx)) }
            val st = remember { Device.storage() }
            Text("RAM %${ram.first} · ${Device.gb(ram.second)}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Bar(ram.first / 100f, Gold, Modifier.padding(vertical = 8.dp).fillMaxWidth())
            Text("Depolama %${st.first} dolu · ${Device.gb(st.second)}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Bar(st.first / 100f, Accent, Modifier.padding(vertical = 8.dp).fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Action("RAM'i boşalt", first) {
                s.closeBackgroundApps()
                ram = Device.ram(ctx)
            }
            var autoClose by remember { mutableStateOf(s.prefs.autoClose) }
            Action(if (autoClose) "Otomatik kapatma: açık (10 dk arka planda kalınca)" else "Otomatik kapatma: kapalı") {
                s.prefs.autoClose = !autoClose
                autoClose = !autoClose
            }
            Action("Depolama ayarları") { open(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }
        }
        SettingsItem.Look -> LookSettings(s, first)
        SettingsItem.Transfer -> TransferSettings(s, first)
        SettingsItem.Update -> UpdateSettings(s, first)
        SettingsItem.Bluetooth -> {
            Info("Kumanda, kulaklık ve hoparlör eşleştir.")
            Action("Bluetooth ayarları", first) { open(Settings.ACTION_BLUETOOTH_SETTINGS) }
        }
        SettingsItem.About -> {
            InfoLine("Cihaz", Device.model)
            InfoLine("Sistem", Device.android)
            InfoLine("Prizma Home", BuildConfig.VERSION_NAME)
            InfoLine("Hava verisi", "Open-Meteo (CC BY 4.0)")
            Spacer(Modifier.height(12.dp))
            Action("Cihaz bilgisi", first) { open(Settings.ACTION_DEVICE_INFO_SETTINGS) }
        }
        SettingsItem.System -> {
            Info("TV'nin kendi ayarlar menüsü.")
            Action("Sistem ayarlarını aç", first) { open(Settings.ACTION_SETTINGS) }
        }
    }
}

@Composable
private fun TextInput(value: String, placeholder: String, onDone: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = true,
        textStyle = TextStyle(fontFamily = Inter, fontSize = 18.sp, color = Color.White),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone(text) }),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .onFocusChanged { focused = it.isFocused; if (!it.isFocused && text != value) onDone(text) }
            .glass(RoundedCornerShape(18.dp), focused)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        decorationBox = { inner ->
            if (text.isEmpty()) Text(placeholder, fontSize = 18.sp, color = Faint)
            inner()
        },
    )
}

@Composable
private fun HomeSettings(s: LauncherState, first: FocusRequester) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(4.dp)) {
        item { Text("Profil adı", fontSize = 15.sp, color = Faint) }
        item { TextInput(s.name, "Adın") { s.updateName(it) } }
        item {
            Text("Hava durumu konumu", fontSize = 15.sp, color = Faint, modifier = Modifier.padding(top = 10.dp))
            Text(
                (if (s.prefs.manualPlace == null) "Otomatik: " else "Seçilen: ") + (s.place?.address ?: "bulunamadı"),
                fontSize = 16.sp, color = Dim,
            )
        }
        item {
            Action("Konumu otomatik bul", first) { scope.launch { s.setManualPlace(null) } }
        }
        item {
            TextInput("", if (searching) "Aranıyor…" else "Konum ara (ör. Karakaya Keçiören)") { q ->
                if (q.isNotBlank()) scope.launch {
                    searching = true
                    results = searchPlaces(q)
                    searching = false
                    if (results.isEmpty()) s.toast("Sonuç bulunamadı")
                }
            }
        }
        items(results) { p ->
            Action(p.address) {
                results = emptyList()
                scope.launch { s.setManualPlace(p) }
            }
        }
        item {
            Text("İzlemeye devam et ve bildirimler", fontSize = 15.sp, color = Faint, modifier = Modifier.padding(top = 10.dp))
            Text(
                if (TvListener.enabled(ctx)) "Bildirim erişimi açık." else "Bildirim erişimi kapalı. TV'de ekran yoksa: ${TvListener.adbCommand(ctx)}",
                fontSize = 14.sp, color = Dim,
            )
        }
        item { Action("Bildirim erişimi") { s.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
        item {
            Action("İzleme geçmişini temizle") {
                s.history.clear()
                s.watchNext.clear()
                s.toast("Geçmiş temizlendi")
            }
        }
        item { Action("Varsayılan ana ekran yap") { s.start(Intent(Settings.ACTION_HOME_SETTINGS)) } }
    }
}

@Composable
private fun ParentalSettings(s: LauncherState, first: FocusRequester) {
    var settingPin by remember { mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(4.dp)) {
        item {
            Info(
                if (s.pin.isEmpty()) "PIN belirle, sonra kilitlemek istediğin uygulamaları seç. Kilitli uygulama açılırken PIN sorulur."
                else "Kilitli uygulamalar açılırken PIN sorulur.",
            )
        }
        item { Action(if (s.pin.isEmpty()) "PIN belirle" else "PIN'i değiştir", first) { settingPin = true } }
        if (s.pin.isNotEmpty()) {
            item { Action("PIN'i kaldır (tüm kilitler açılır)") { s.changePin("") } }
            item { Text("Kilitlenecek uygulamalar", fontSize = 15.sp, color = Faint, modifier = Modifier.padding(top = 10.dp)) }
            items(s.apps, key = { it.pkg }) { app ->
                val on = app.pkg in s.locked
                TvBox(Modifier.fillMaxWidth().padding(vertical = 3.dp), shape = RoundedCornerShape(16.dp), focusScale = 1.02f, onClick = { s.toggleLock(app.pkg) }) { _ ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(app.label, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Icon(if (on) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null, tint = if (on) Gold else Faint)
                    }
                }
            }
        }
    }
    if (settingPin) {
        PinDialog("Yeni 4 haneli PIN", onDismiss = { settingPin = false }) {
            s.changePin(it)
            settingPin = false
            s.toast("PIN kaydedildi")
        }
    }
}

@Composable
private fun TransferSettings(s: LauncherState, first: FocusRequester) {
    val ctx = LocalContext.current
    val inbox = remember { Inbox.get(ctx) }
    var anywhere by remember { mutableStateOf(inbox.canShowAnywhere()) }
    var trusted by remember { mutableStateOf(s.prefs.trusted) }
    var autoShow by remember { mutableStateOf(s.prefs.autoShow) }
    LaunchedEffect(Unit) { while (true) { delay(1500); anywhere = inbox.canShowAnywhere(); trusted = s.prefs.trusted } }
    LazyColumn(contentPadding = PaddingValues(4.dp)) {
        item { InfoLine("TV adresi", s.net.ip?.let { "$it:${inbox.port}" } ?: "bağlantı yok") }
        item { Action("Gelen dosyaları aç (${inbox.files().size})", first) { s.screen = Screen.Files } }
        item {
            Action("Gelen fotoğraf ve videoyu hemen aç: " + if (autoShow) "Açık" else "Kapalı") { autoShow = !autoShow; s.prefs.autoShow = autoShow }
        }
        item {
            if (anywhere) InfoLine("Onay ekranı", "her uygulamanın üstünde çıkar")
            else Column {
                Action("Onay ekranı her uygulamada çıksın") {
                    val uri = android.net.Uri.parse("package:${ctx.packageName}")
                    s.start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                }
                Info("Açılan ekranda Prizma Home'a izin ver. Bu izin yokken istekler yalnızca ana ekrandayken görünür. Ekran açılmazsa bilgisayardan:\nadb shell appops set ${ctx.packageName} SYSTEM_ALERT_WINDOW allow")
            }
        }
        item {
            Text("Güvenilen telefonlar", fontSize = 15.sp, color = Faint, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            if (trusted.isEmpty()) Info("Henüz yok. Telefon bir şey gönderince \"Her zaman\" dersen burada görünür ve bir daha sorulmaz.")
        }
        items(trusted, key = { it.hash }) { t ->
            Action("${t.name} · kaldırmak için OK") { s.prefs.untrust(t); trusted = s.prefs.trusted; s.toast("${t.name} kaldırıldı") }
        }
    }
}

@Composable
private fun UpdateSettings(s: LauncherState, first: FocusRequester) {
    val ctx = LocalContext.current
    val up = remember { Updater.get(ctx) }
    val list by up.items.collectAsState()
    val status by up.status.collectAsState()
    var auto by remember { mutableStateOf(s.prefs.autoUpdate) }
    var canReturn by remember { mutableStateOf(Comeback.allowed(ctx)) }
    LaunchedEffect(Unit) { up.check() }
    LaunchedEffect(Unit) { while (true) { delay(1500); canReturn = Comeback.allowed(ctx) } }
    LazyColumn(contentPadding = PaddingValues(4.dp)) {
        item {
            val n = list.count { it.installed && it.newer }
            Info(status.ifEmpty { if (list.isEmpty()) "Denetleniyor…" else if (n == 0) "Her şey güncel." else "$n güncelleme var." })
        }
        item {
            val pending = list.filter { it.installed && it.newer }
            Action(if (pending.isEmpty()) "Yeniden denetle" else "Hepsini güncelle", first) { if (pending.isEmpty()) up.check() else up.install(pending) }
        }
        items(list, key = { it.apk }) { a ->
            Action("${a.name} " + when { !a.installed -> "${a.latest} · kurulu değil, kur"; a.newer -> "${a.current} → ${a.latest} · güncelle"; else -> "${a.current} · güncel" }) { if (!a.installed || a.newer) up.install(listOf(a)) else s.toast("${a.name} güncel") }
            if (a.newer && a.change.isNotEmpty()) Info(a.change)
        }
        item { Action("Kendiliğinden güncelle: " + if (auto) "Açık" else "Kapalı") { auto = !auto; s.prefs.autoUpdate = auto } }
        item {
            if (canReturn) Column {
                InfoLine("Güncelleme bitince", "ana ekrana döner")
                s.prefs.comebackLog.takeIf { it.isNotEmpty() }?.let { InfoLine("Son güncelleme", it) }
            }
            else Column {
                Action("Ana ekrana dön iznini aç") { Comeback.openPermission(s, ctx) }
                Info("İzin yokken güncelleme bitince TV en son açık uygulamaya döner. Açılan ekranda Prizma Home'a izin ver. Ekran açılmazsa bilgisayardan:\nadb shell appops set ${ctx.packageName} SYSTEM_ALERT_WINDOW allow")
            }
        }
        item {
            if (!ctx.packageManager.canRequestPackageInstalls()) {
                Action("Kurma izni ver") { s.start(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${ctx.packageName}")), Intent(Settings.ACTION_SETTINGS)) }
                Info("Güncelleme kurabilmek için bir kez gerekli.")
            } else Info(
                if (android.os.Build.VERSION.SDK_INT >= 31) "Açıkken yeni sürüm iner, TV ekranı kapanınca kendiliğinden kurulur."
                else "Açıkken yeni sürüm kendiliğinden iner. Bu TV'nin Android'i kurarken bir kez onay ister."
            )
        }
    }
}
