package com.barslan.sifre

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.autofill.AutofillManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.crypto.Cipher

/** Ekran görüntüsüne, son uygulamalar önizlemesine ve başka doldurma servislerine kapalı ekran. */
abstract class SecureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        window.decorView.filterTouchesWhenObscured = true
        enableEdgeToEdge(); Kasa.init(this)
    }
    override fun onStart() { super.onStart(); Kasa.check(); Kasa.back(); Kasa.visible++ }
    override fun onStop() { super.onStop(); Kasa.visible--; if (!isChangingConfigurations) Kasa.left() }

    fun biometric(title: String, cipher: Cipher, onDone: (Cipher) -> Unit, onFail: (String?) -> Unit) {
        runCatching {
            BiometricPrompt.Builder(this).setTitle(title).setNegativeButton("Ana şifreyi yaz", mainExecutor) { _, _ -> onFail(null) }.build()
                .authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { runCatching { onDone(r.cryptoObject!!.cipher!!) }.onFailure { onFail("Parmak iziyle açılamadı") } }
                    override fun onAuthenticationError(code: Int, m: CharSequence) { onFail(if (code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) null else m.toString()) }
                })
        }.onFailure { onFail("Parmak izi kullanılamıyor") }
    }
}

class MainActivity : SecureActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); if (savedInstanceState == null) al(intent); setContent { AppTheme(ACCENT) { Root(this) } } }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); al(intent) }
    /** Bir sitedeki "uygulamada aç" bağlantısı (otpauth://). */
    private fun al(i: Intent?) { if (i?.action == Intent.ACTION_VIEW) i.dataString?.takeIf { it.startsWith("otpauth", true) && it.length < 20_000 }?.let { GelenKod.uri = it } }
}

private val tr = Locale("tr")
fun find(l: List<Entry>, q: String) = l.filter { q.isBlank() || listOf(it.title, it.user, it.url).any { s -> s.lowercase(tr).contains(q.trim().lowercase(tr)) } }.sortedBy { it.title.lowercase(tr) }

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, secret: Boolean = false, ime: ImeAction = ImeAction.Next, onDone: () -> Unit = {}, onChange: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(20.dp),
        visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (secret) ({ TextButton({ show = !show }) { Text(if (show) "Gizle" else "Göster", fontSize = 13.sp) } }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text, autoCorrectEnabled = false, imeAction = ime), keyboardActions = KeyboardActions(onDone = { onDone() }))
}

@Composable
fun Search(q: String, onChange: (String) -> Unit) = OutlinedTextField(q, onChange, Modifier.fillMaxWidth(), placeholder = { Text("Ara") }, singleLine = true, shape = RoundedCornerShape(24.dp), leadingIcon = { LineIcon(Line.SEARCH, LocalPal.current.muted, 20.dp) })

@Composable
fun EntryRow(e: Entry, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val hue = (e.title.lowercase().hashCode() and 0xFFFF) % 360
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color.hsv(hue.toFloat(), 0.55f, 0.72f)), contentAlignment = Alignment.Center) { Text(e.title.take(1).uppercase(tr), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(e.title, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.user.ifEmpty { "Kullanıcı adı yok" }, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Unlock(a: SecureActivity, auto: Boolean = true) {
    val p = LocalPal.current; val scope = rememberCoroutineScope()
    var pass by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }
    fun bio() { val c = Kasa.bioCipher(); if (c == null) err = "Parmak izi yenilenmeli: ana şifreyle aç, Ayarlar'dan tekrar aç" else a.biometric("Kasa kilidini aç", c, { Kasa.bioUnlock(it) }, { err = it }) }
    fun go() {
        if (pass.isEmpty() || busy) return; busy = true; err = null
        scope.launch { val ok = withContext(Dispatchers.Default) { runCatching { Kasa.unlock(pass.toCharArray()) } }; busy = false; if (ok.isFailure) err = "Kasa okunamadı" else if (ok.getOrDefault(false)) pass = "" else { err = "Ana şifre yanlış" } }
    }
    // Uygulama öne gelmeden açılan parmak izi penceresi kaybolmasın diye kısa bir bekleme
    LaunchedEffect(Unit) { if (Kasa.bio && auto) { kotlinx.coroutines.delay(400); bio() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        LineIcon(Line.LOCK, p.accent, 56.dp); Title("Kasa")
        if (Kasa.bio) Btn("Parmak iziyle aç", Modifier.fillMaxWidth(), Line.SHIELD) { bio() }
        err?.let { Text(it, color = p.red, fontSize = 14.sp) }
        Field("Ana şifre", pass, secret = true, ime = ImeAction.Done, onDone = ::go) { pass = it }
        Btn(if (busy) "Açılıyor…" else "Aç", Modifier.fillMaxWidth(), enabled = !busy && pass.isNotEmpty()) { go() }
    }
}

@Composable
private fun Root(a: SecureActivity) {
    var made by remember { mutableStateOf(Kasa.exists()) }
    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) { if (!made) Create(a) { made = true } else if (!Kasa.open) Unlock(a) else Home(a) }
}

@Composable
private fun Create(a: SecureActivity, onDone: () -> Unit) {
    val p = LocalPal.current; val scope = rememberCoroutineScope()
    var x by remember { mutableStateOf("") }; var y by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    val weak = x.length < 10 || x.toSet().size < 5
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        LineIcon(Line.SHIELD, p.accent, 52.dp); Title("Ana şifreni belirle")
        Hint("Bütün şifrelerini bu tek şifre korur. En az 10 karakter olsun, birkaç kelimeyi yan yana yazmak kolay hatırlanır.")
        Text("Unutursan şifrelerini kimse kurtaramaz. Kâğıda yazıp güvenli bir yere koy.", color = p.red, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Field("Ana şifre", x, secret = true) { x = it }
        Field("Tekrar yaz", y, secret = true, ime = ImeAction.Done) { y = it }
        if (x.isNotEmpty() && weak) Hint("Daha uzun ve çeşitli olmalı.") else if (y.isNotEmpty() && x != y) Hint("İki yazım aynı değil.")
        Btn(if (busy) "Hazırlanıyor…" else "Devam", Modifier.fillMaxWidth(), enabled = !busy && !weak && x == y) {
            busy = true
            scope.launch {
                withContext(Dispatchers.Default) { Kasa.create(x.toCharArray()) }; onDone()
                runCatching { Kasa.bioEnroll() }.onSuccess { a.biometric("Parmak iziyle açılsın mı?", it, { c -> Kasa.bioStore(c) }, { Kasa.bioOff() }) }.onFailure { Kasa.bioOff() }
            }
        }
    }
}

@Composable
private fun Home(a: SecureActivity) {
    var tab by remember { mutableIntStateOf(0) }; var q by remember { mutableStateOf("") }; var edit by remember { mutableStateOf<Entry?>(null) }
    val p = LocalPal.current; val l = Kasa.entries
    DeleteAsk()
    GelenKod.uri?.let { u -> val c = LocalContext.current; val o = remember(u) { runCatching { Otp.oku(u) } }; val k = o.getOrNull()
        AlertDialog(onDismissRequest = { GelenKod.uri = null }, title = { Text(if (k == null) "Kod eklenemedi" else if (k.kodlar.size > 1) "${k.kodlar.size} kod eklensin mi?" else "Kod eklensin mi?") },
            text = { Text(if (k == null) hata(o.exceptionOrNull()!!) else k.kodlar.joinToString("\n") { listOf(it.issuer, it.name).filter { s -> s.isNotEmpty() }.joinToString(", ").ifEmpty { "Adsız kod" } } + "\n\nBunu sen başlatmadıysan ekleme.") },
            confirmButton = { if (k != null) TextButton({ GelenKod.uri = null; toast(c, runCatching { kodEkle(u) }.getOrElse { hata(it) }); tab = 1 }) { Text("Ekle") } }, dismissButton = { TextButton({ GelenKod.uri = null }) { Text(if (k == null) "Kapat" else "Vazgeç") } }) }
    // Şerit her sayfada üstte sabit; içerik altında kayar
    Column(Modifier.fillMaxSize()) {
    Baslik.su?.let { b -> IsimSeridi(b.ad, b.alt, 0xFF1F3B73, 0xFF4468B4, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), b.geri) { b.sag(this) } }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        edit?.let { e -> Edit(e) { edit = null }; return@Column }
        when (tab) {
            0 -> Column(Modifier.padding(horizontal = 16.dp)) {
                SeritBaslik("Kasa", if (l.isEmpty()) "Şifrelerin güvende" else "${l.size} kayıt") { SeritDugme({ Kasa.lock() }) { LineIcon(Line.LOCK, Color.White, 20.dp) }; SeritDugme({ edit = Entry("", "", "", "") }) { LineIcon(Line.PLUS, Color.White, 20.dp) } }
                if (l.isNotEmpty()) Search(q) { q = it }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (l.isEmpty()) item { ImportCard() }
                    items(find(l, q), key = { it.id }) { EntryRow(it) { edit = it } }
                    if (l.isNotEmpty() && q.isBlank()) item { Hint("${l.size} hesap", Modifier.padding(8.dp)) }
                }
            }
            1 -> { val c = LocalContext.current; Kodlar(l, { copy(c, it, true) }) { edit = it } }
            2 -> Check(l) { edit = it }
            else -> Ayarlar(a)
        }
        PillNav(listOf(Line.LOCK to "Şifreler", Line.TIMER to "Kodlar", Line.SHIELD to "Kontrol", Line.GEAR to "Ayarlar"), tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
    } }
}

private fun toast(c: Context, t: String) = Toast.makeText(c, t, Toast.LENGTH_LONG).show()

/** Aktarım sonucu; kart ekrandan kalksa da silme uyarısı görünsün diye kartın dışında durur. */
private object Aktarim { var sonuc by mutableStateOf(""); var dosya by mutableStateOf<Uri?>(null); val is_ = kotlinx.coroutines.MainScope() }

@Composable
private fun ImportCard() {
    val p = LocalPal.current; val c = LocalContext.current.applicationContext
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) Aktarim.is_.launch {
            withContext(Dispatchers.IO) { runCatching {
                val t = c.contentResolver.openInputStream(u)!!.use { it.readBytes() }; if (t.size > 20_000_000) throw Csv.Bad()
                val (l, n, m) = Csv.merge(Kasa.entries, Csv.entries(String(t), Kasa::newId, System.currentTimeMillis())); Kasa.save(l); "$n hesap eklendi" + if (m > 0) ", $m şifre güncellendi" else ""
            } }.onSuccess { Aktarim.sonuc = it; Aktarim.dosya = u }.onFailure { toast(c, if (it is Csv.Bad) it.message!! else "Dosya okunamadı. Kasa kilitlendiyse açıp yeniden dene.") }
        }
    }
    Column(Modifier.fillMaxWidth().glass(p).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Google'daki şifreleri getir", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Hint("1. Telefonda Ayarlar › Google › Otomatik doldurma › Google Şifre Yöneticisi'ni aç.\n2. Oradaki Ayarlar'dan \"Şifreleri dışa aktar\"a dokun, dosyayı telefona kaydet.\n3. Aşağıdan o dosyayı seç.")
        Btn("Dosyayı seç", Modifier.fillMaxWidth(), Line.DOWNLOAD) { Kasa.hold(); pick.launch(arrayOf("*/*")) }
        Hint("Chrome, Firefox ve Bitwarden dosyaları da olur. Dosyanın içinde şifreler açık yazılıdır, kimseye gönderme.")
    }
}

@Composable
private fun DeleteAsk() {
    val c = LocalContext.current; val u = Aktarim.dosya ?: return
    AlertDialog(onDismissRequest = {}, title = { Text(Aktarim.sonuc) }, text = { Text("Şimdi dışa aktarılan dosyayı sil. İçinde bütün şifrelerin açık olarak yazıyor, başka uygulamalar da okuyabilir.") },
        confirmButton = { TextButton({ val ok = runCatching { DocumentsContract.deleteDocument(c.contentResolver, u) }.getOrDefault(false); toast(c, if (ok) "Dosya silindi. Çöp kutusunda kaldıysa oradan da sil." else "Silinemedi. Dosya Yöneticisi'nden elle sil."); Aktarim.dosya = null }) { Text("Dosyayı sil") } },
        dismissButton = { TextButton({ Aktarim.dosya = null }) { Text("Ben silerim") } })
}

private val clip = Handler(Looper.getMainLooper())
/** Panoya hassas olarak kopyalar, 45 saniye sonra siler. */
private fun copy(c: Context, t: String, secret: Boolean) {
    val cm = c.applicationContext.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Kasa", t).apply { if (secret) description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) } })
    if (secret) { clip.removeCallbacksAndMessages(null); clip.postDelayed({ runCatching { cm.clearPrimaryClip() } }, 45_000) }
    Toast.makeText(c, if (secret) "Kopyalandı, 45 saniye sonra silinir" else "Kopyalandı", Toast.LENGTH_SHORT).show()
}

@Composable
private fun Edit(e: Entry, onBack: () -> Unit) {
    val p = LocalPal.current; val c = LocalContext.current; val new = e.id.isEmpty()
    var t by remember { mutableStateOf(e.title) }; var u by remember { mutableStateOf(e.user) }; var s by remember { mutableStateOf(e.pass) }; var w by remember { mutableStateOf(e.url) }; var n by remember { mutableStateOf(e.note) }; var apps by remember { mutableStateOf(e.apps) }; var otp by remember { mutableStateOf(e.otp) }; var kodAl by remember { mutableStateOf(false) }; var kodSil by remember { mutableStateOf(false) }
    var gen by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }; var hist by remember { mutableStateOf(false) }; var quit by remember { mutableStateOf(false) }
    val dirty = t != e.title || u != e.user || s != e.pass || w != e.url || n != e.note || apps != e.apps || otp != e.otp
    fun back() { if (dirty) quit = true else onBack() }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SeritBaslik(if (new) "Yeni hesap" else e.title, geri = { back() }) { if (!new) RoundIcon(Line.TRASH, tint = p.red) { del = true } }
        Field("Ad (ör. e-Devlet)", t) { t = it }
        Field("Site adresi", w) { w = it }
        Row(verticalAlignment = Alignment.CenterVertically) { Field("Kullanıcı adı", u, Modifier.weight(1f)) { u = it }; if (u.isNotEmpty()) { Spacer(Modifier.width(8.dp)); RoundIcon(Line.COPY) { copy(c, u, false) } } }
        Row(verticalAlignment = Alignment.CenterVertically) { Field("Şifre", s, Modifier.weight(1f), secret = true) { s = it }; if (s.isNotEmpty()) { Spacer(Modifier.width(8.dp)); RoundIcon(Line.COPY) { copy(c, s, true) } } }
        Btn("Güçlü şifre üret", Modifier.fillMaxWidth(), Line.SPARKLE, filled = false) { gen = true }
        val o = remember(otp) { Otp.of(otp) }
        if (o != null) { KodSatiri(o, "İki adımlı kod", "", { copy(c, it, true) }); TextButton({ kodSil = true }) { Text("Kodu kaldır", color = p.red) } }
        else Btn("İki adımlı kod ekle", Modifier.fillMaxWidth(), Line.TIMER, filled = false) { kodAl = true }
        OutlinedTextField(n, { n = it }, Modifier.fillMaxWidth(), label = { Text("Not") }, minLines = 2, shape = RoundedCornerShape(20.dp))
        if (apps.isNotEmpty()) { Label("Bağlı uygulamalar"); apps.forEach { a2 -> Row(Modifier.fillMaxWidth().glass(p).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text(Kasa.appName(a2.substringBefore('|')), Modifier.weight(1f), color = p.ink); TextButton({ apps = apps - a2 }) { Text("Kaldır") } } } }
        if (e.old.isNotEmpty()) { TextButton({ hist = !hist }) { Text(if (hist) "Eski şifreleri gizle" else "Eski şifreler (${e.old.size})") }; if (hist) e.old.forEach { Text(it, Modifier.clickable { copy(c, it, true) }.padding(8.dp), color = p.muted, fontFamily = FontFamily.Monospace) } }
        Btn("Kaydet", Modifier.fillMaxWidth(), Line.CHECK, enabled = (s.isNotEmpty() || otp.isNotEmpty()) && (t.isNotBlank() || w.isNotBlank())) {
            runCatching { Kasa.put(e.copy(id = e.id.ifEmpty { Kasa.newId() }, title = t.trim().ifEmpty { Site.host(w).ifEmpty { w } }, user = u.trim(), pass = s, url = w.trim(), note = n, apps = apps, old = if (!new && s != e.pass) (listOf(e.pass) + e.old).filter { it.isNotEmpty() }.take(5) else e.old, time = System.currentTimeMillis(), otp = otp)) }.onSuccess { onBack() }.onFailure { toast(c, "Kaydedilemedi") }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (gen) {
        var len by remember { mutableFloatStateOf(18f) }; var sym by remember { mutableStateOf(true) }; var g by remember { mutableStateOf(Kripto.password(18, true)) }
        AlertDialog(onDismissRequest = { gen = false }, title = { Text("Güçlü şifre") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(g, fontFamily = FontFamily.Monospace, fontSize = 18.sp); Text("${len.toInt()} karakter"); Slider(len, { len = it; g = Kripto.password(it.toInt(), sym) }, valueRange = 10f..40f)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Simgeler", Modifier.weight(1f)); Switch(sym, { sym = it; g = Kripto.password(len.toInt(), it) }) }
        } }, confirmButton = { TextButton({ s = g; gen = false }) { Text("Kullan") } }, dismissButton = { TextButton({ g = Kripto.password(len.toInt(), sym) }) { Text("Yenile") } })
    }
    if (kodAl) KodAl({ kodAl = false }) { x -> runCatching { Otp.oku(x).kodlar.singleOrNull() ?: throw Otp.Bad("Bu karede birden çok kod var. Kodlar sekmesinden okut.") }.onSuccess { k -> otp = k.uri(); if (t.isBlank()) t = k.issuer; if (u.isBlank()) u = k.name; kodAl = false; toast(c, "Kod eklendi, Kaydet'e dokun") }.exceptionOrNull()?.let { hata(it) } }
    if (kodSil) AlertDialog(onDismissRequest = { kodSil = false }, title = { Text("Kod kaldırılsın mı?") }, text = { Text("Önce sitede iki adımlı doğrulamayı kapat ya da kodu başka yere taşı. Yoksa hesaba giremeyebilirsin.") }, confirmButton = { TextButton({ otp = ""; kodSil = false }) { Text("Kaldır", color = p.red) } }, dismissButton = { TextButton({ kodSil = false }) { Text("Vazgeç") } })
    if (del) AlertDialog(onDismissRequest = { del = false }, title = { Text("${e.title} silinsin mi?") }, text = { Text(if (e.otp.isNotEmpty()) "İki adımlı giriş kodu da silinir, hesaba giremeyebilirsin. Geri alınamaz." else "Geri alınamaz.") }, confirmButton = { TextButton({ Kasa.remove(e.id); onBack() }) { Text("Sil", color = p.red) } }, dismissButton = { TextButton({ del = false }) { Text("Vazgeç") } })
    if (quit) AlertDialog(onDismissRequest = { quit = false }, title = { Text("Değişiklikler kaydedilmedi") }, confirmButton = { TextButton(onBack) { Text("Kaydetmeden çık") } }, dismissButton = { TextButton({ quit = false }) { Text("Düzenlemeye dön") } })
}

@Composable
private fun Check(l: List<Entry>, onOpen: (Entry) -> Unit) {
    val p = LocalPal.current
    val same = remember(l) { l.filter { it.pass.isNotEmpty() }.groupBy { it.pass }.values.filter { g -> g.size > 1 }.sortedByDescending { it.size } }
    val weak = remember(l) { l.filter { it.pass.isNotEmpty() && (it.pass.length < 8 || it.pass.all(Char::isDigit)) } }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { SeritBaslik("Kasa", "Kontrol"); Hint("Telefonunda yapılır, hiçbir yere gönderilmez.", Modifier.padding(top = 4.dp)) }
        if (same.isEmpty() && weak.isEmpty()) item { Text(if (l.isEmpty()) "Henüz kayıtlı şifre yok." else "Tekrarlanan veya zayıf şifre yok.", Modifier.padding(top = 20.dp), color = p.ink) }
        if (weak.isNotEmpty()) { item { Label("Zayıf (${weak.size})") }; items(weak, key = { "z" + it.id }) { EntryRow(it) { onOpen(it) } } }
        same.forEachIndexed { i, g -> item { Label("Aynı şifre, ${g.size} hesapta") }; items(g, key = { "a$i" + it.id }) { EntryRow(it) { onOpen(it) } } }
    }
}

@Composable
private fun Satir(t: String, s: String, icon: Line, tail: @Composable () -> Unit = { LineIcon(Line.NEXT, LocalPal.current.muted, 16.dp) }, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(icon, p.accent, 24.dp); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(t, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text(s, color = p.muted, fontSize = 13.sp, lineHeight = 17.sp) }; tail()
    }
}

@Composable
private fun Ayarlar(a: SecureActivity) {
    val c = LocalContext.current; val scope = rememberCoroutineScope(); val p = LocalPal.current
    val af = remember { c.getSystemService(AutofillManager::class.java) }
    var on by remember { mutableStateOf(af.hasEnabledAutofillServices()) }; var bio by remember { mutableStateOf(Kasa.bio) }; var sure by remember { mutableIntStateOf(Kasa.timeout) }
    var csv by remember { mutableStateOf(false) }; var chg by remember { mutableStateOf(false) }; var res by remember { mutableStateOf<ByteArray?>(null) }
    val setAf = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { on = af.hasEnabledAutofillServices() }
    fun out(u: Uri?, b: () -> ByteArray) { if (u != null) scope.launch { withContext(Dispatchers.IO) { runCatching { c.contentResolver.openOutputStream(u, "wt")!!.use { it.write(b()) } } }.onSuccess { toast(c, "Kaydedildi") }.onFailure { toast(c, "Kaydedilemedi") } } }
    val bk = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { out(it) { Kasa.backup() } }
    val ex = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> out(u) { Csv.write(Kasa.entries).toByteArray() } }
    val rs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) runCatching { c.contentResolver.openInputStream(u)!!.use { it.readBytes() } }.onSuccess { res = it }.onFailure { toast(c, "Dosya okunamadı") } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SeritBaslik("Kasa", "Ayarlar")
        Label("Kendiliğinden doldurma")
        Satir(if (on) "Açık" else "1. Bu uygulamayı seç", if (on) "Tarayıcılarda ve uygulamalarda şifrelerin çıkar" else "Google yerine Kasa'yı seç", Line.CHECK) { runCatching { Kasa.hold(); setAf.launch(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:${c.packageName}"))) }.onFailure { toast(c, "Ayarlar'da \"Otomatik doldurma\" diye ara") } }
        Satir("2. Chrome'da aç", "\"Başka bir hizmetle otomatik doldur\"u seç, Chrome'u yeniden başlat", Line.GLOBE) {
            runCatching { c.startActivity(Intent(Intent.ACTION_APPLICATION_PREFERENCES).addCategory(Intent.CATEGORY_DEFAULT).addCategory(Intent.CATEGORY_APP_BROWSER).addCategory(Intent.CATEGORY_PREFERENCE).setPackage("com.android.chrome").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { toast(c, "Chrome › Ayarlar › Otomatik doldurma hizmetleri") }
        }
        Hint("Firefox kaydetmeyi kendisi sorar, orada açtığın yeni hesapları buraya elle ekle.", Modifier.padding(horizontal = 8.dp))
        Label("Güvenlik")
        val flip = { if (bio) { Kasa.bioOff(); bio = false } else runCatching { Kasa.bioEnroll() }.onSuccess { a.biometric("Parmak izini aç", it, { x -> Kasa.bioStore(x); bio = true }, { m -> Kasa.bioOff(); if (m != null) toast(c, m) }) }.onFailure { Kasa.bioOff(); toast(c, "Telefonda kayıtlı parmak izi yok") }; Unit }
        Satir("Parmak iziyle aç", "Ana şifre yine geçerli kalır", Line.SHIELD, { Switch(bio, { flip() }) }, flip)
        Column(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Kilitlenme", Modifier.padding(start = 4.dp), color = p.ink, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { listOf(-1 to "Açık kalsın", 0 to "Hemen", 1 to "1 dk", 5 to "5 dk", 15 to "15 dk").forEach { (v, t) -> Text(t, Modifier.clip(RoundedCornerShape(14.dp)).background(if (sure == v) p.accent else p.press).clickable { sure = v; Kasa.timeout = v }.padding(horizontal = 9.dp, vertical = 7.dp), color = if (sure == v) Color.White else p.ink, fontSize = 13.sp) } }
        }
        Satir("Ana şifreyi değiştir", "Eski yedekler eski şifreyle açılır", Line.LOCK) { chg = true }
        Label("Yedek")
        Satir("Şifreli yedek al", "Telefon kaybolursa tek kurtarma yolu. Google Drive'a da koyabilirsin, ana şifre olmadan açılmaz", Line.UPLOAD) { Kasa.hold(); bk.launch("sifreler.kasa") }
        Satir("Yedekten geri yükle", "Eksik hesapları ekler, silme yapmaz", Line.UNDO) { Kasa.hold(); rs.launch(arrayOf("*/*")) }
        Label("Taşıma"); ImportCard()
        Satir("CSV olarak dışa aktar", "Şifreler ve iki adımlı kodlar açık yazılır, dikkatli kullan", Line.FILE) { csv = true }
        Hint("Geçiş anahtarları (passkey) taşınamaz, onlar Google'da kalır.", Modifier.padding(8.dp)); Spacer(Modifier.height(110.dp))
    }
    if (csv) AlertDialog(onDismissRequest = { csv = false }, title = { Text("Şifreler açık yazılacak") }, text = { Text("Dosyayı açan herkes bütün şifrelerini görür. İşin bitince sil.") }, confirmButton = { TextButton({ csv = false; Kasa.hold(); ex.launch("sifreler.csv") }) { Text("Dışa aktar", color = p.red) } }, dismissButton = { TextButton({ csv = false }) { Text("Vazgeç") } })
    var busy by remember { mutableStateOf(false) }
    if (chg) { var o by remember { mutableStateOf("") }; var n1 by remember { mutableStateOf("") }; var n2 by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!busy) chg = false }, title = { Text("Ana şifreyi değiştir") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Field("Şimdiki", o, secret = true) { o = it }; Field("Yeni (en az 10 karakter)", n1, secret = true) { n1 = it }; Field("Yeni, tekrar", n2, secret = true) { n2 = it } } },
            confirmButton = { TextButton({ busy = true; scope.launch { val ok = withContext(Dispatchers.Default) { runCatching { Kasa.changePass(o.toCharArray(), n1.toCharArray()) }.getOrDefault(false) }; busy = false; if (ok) { chg = false; toast(c, "Değişti. Yeni bir yedek al.") } else toast(c, "Şimdiki şifre yanlış") } }, enabled = !busy && n1.length >= 10 && n1.toSet().size >= 5 && n1 == n2) { Text(if (busy) "Bekle…" else "Değiştir") } }, dismissButton = { TextButton({ chg = false }) { Text("Vazgeç") } })
    }
    res?.let { b -> var o by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!busy) res = null }, title = { Text("Yedeğin ana şifresi") }, text = { Field("Ana şifre", o, secret = true) { o = it } },
            confirmButton = { TextButton({ busy = true; scope.launch { val r = withContext(Dispatchers.Default) { runCatching { Kasa.restore(b, o.toCharArray())?.also { Kasa.save(it.first) } } }; busy = false; val v = r.getOrNull(); if (r.isFailure) { res = null; toast(c, "Bu dosya bir yedek değil") } else if (v == null) toast(c, "Şifre yanlış") else { res = null; toast(c, "${v.second} hesap eklendi, ${v.third} güncellendi") } } }, enabled = !busy && o.isNotEmpty()) { Text(if (busy) "Bekle…" else "Geri yükle") } }, dismissButton = { TextButton({ res = null }) { Text("Vazgeç") } })
    }
}
