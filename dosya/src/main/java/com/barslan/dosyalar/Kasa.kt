package com.barslan.dosyalar

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.SystemClock
import android.util.Base64
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GREY = Color(0xFF9C9CA6)
private val RED = Color(0xFFFF6B6B)

/**
 * Kilitli kasa. Dosyalar uygulamanın kendi özel alanına taşınır (app_kasa/<kimlik>/<ad>); galeri ve diğer
 * uygulamalar göremez. Dosyalar ayrıca şifrelenmez, PIN yalnızca bu ekranı korur.
 * Yedeklere girmez (YedekProvider bu klasörü almaz, manifestteki kurallar bulut yedeğinden çıkarır).
 */
object Vault {
    private const val ORIGIN = ".konum"
    private fun prefs(c: Context) = c.getSharedPreferences("kasa", Context.MODE_PRIVATE)
    fun dir(c: Context): File = c.getDir("kasa", Context.MODE_PRIVATE)
    fun contains(c: Context, f: File) = f.path.startsWith(dir(c).path + File.separator)

    fun hasPin(c: Context) = prefs(c).contains("pin")
    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)).encoded
    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(c).edit().putString("tuz", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP)).putInt("yanlis", 0).commit()
    }

    /** null: doğru. Dolu: gösterilecek hata. Beş yanlıştan sonra her denemede bekletir. */
    fun check(c: Context, pin: String): String? {
        val p = prefs(c)
        val now = SystemClock.elapsedRealtime()
        // Telefon yeniden başlayınca sayaç sıfırlanır; o durumda bekleme en çok bir dakika sayılır
        val wait = (p.getLong("bekle", 0) - now).let { if (it > 60_000) 0 else it }
        if (wait > 0) return "Çok fazla yanlış deneme. ${wait / 1000 + 1} saniye bekle."
        val salt = Base64.decode(p.getString("tuz", ""), Base64.NO_WRAP)
        val want = Base64.decode(p.getString("pin", ""), Base64.NO_WRAP)
        if (MessageDigest.isEqual(hash(pin, salt), want)) { p.edit().putInt("yanlis", 0).remove("bekle").commit(); return null }
        val wrong = p.getInt("yanlis", 0) + 1
        p.edit().putInt("yanlis", wrong).apply { if (wrong >= 5) putLong("bekle", now + 60_000) }.commit()
        return if (wrong >= 5) "PIN yanlış. 60 saniye bekle." else "PIN yanlış."
    }

    fun list(c: Context): List<File> = dir(c).listFiles().orEmpty()
        .mapNotNull { d -> d.listFiles()?.firstOrNull { !it.name.startsWith(".") } }.sortedByDescending { it.parentFile!!.lastModified() }

    /** Kopya tamamlanıp boyutu doğrulanmadan asıl dosya silinmez. */
    fun add(c: Context, f: File): Boolean {
        if (!f.isFile) return false
        val box = File(dir(c), UUID.randomUUID().toString()).apply { mkdirs() }
        val ok = runCatching {
            val tmp = File(box, ".gecici")
            f.copyTo(tmp)
            check(tmp.length() == f.length())
            File(box, ORIGIN).writeText(f.parentFile!!.path)
            check(tmp.renameTo(File(box, f.name)))
            check(f.delete())
        }.isSuccess
        if (!ok && f.exists()) box.deleteRecursively()
        else MediaScannerConnection.scanFile(c, arrayOf(f.path), null, null)
        return ok
    }

    fun takeOut(c: Context, f: File): File? = runCatching {
        val box = f.parentFile!!
        val origin = File(box, ORIGIN).takeIf { it.exists() }?.readText()?.let(::File)?.takeIf { it.isDirectory || it.mkdirs() }
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val target = freeName(origin, f.name)
        try { f.copyTo(target); check(target.length() == f.length()) } catch (e: Exception) { target.delete(); throw e }
        box.deleteRecursively()
        MediaScannerConnection.scanFile(c, arrayOf(target.path), null, null)
        target
    }.getOrNull()

    fun remove(f: File) = f.parentFile!!.deleteRecursively()
}

@Composable
fun VaultScreen(pending: List<File>, resumes: Int, onPendingDone: () -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    // Uygulamadan çıkıp dönünce yeniden PIN istenir
    var open by remember(resumes) { mutableStateOf(false) }
    var viewing by remember(resumes) { mutableStateOf<File?>(null) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var chosen by remember { mutableStateOf<File?>(null) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    // Kasa ekranı ekran görüntüsünde ve son uygulamalarda görünmez
    DisposableEffect(Unit) {
        val w = (c as? Activity)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    if (!open) { PinGate(onBack) { open = true }; return }
    viewing?.let { f ->
        if (kindOf(f) == Kind.IMAGE) ImageFull(f) { viewing = null } else FileViewer(f) { viewing = null }
        return
    }
    BackHandler(onBack = onBack)
    LaunchedEffect(reload) { files = withContext(Dispatchers.IO) { Vault.list(c) } }

    fun work(job: () -> String) {
        busy = true
        scope.launch {
            val text = withContext(Dispatchers.IO) { job() }
            busy = false; reload++
            Toast.makeText(c, text, Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header("Kilitli kasa", "Dosya eklemek için listede dosyanın menüsünden \"Kasaya taşı\"yı seç. Uygulamayı silersen kasadakiler de silinir.", onBack)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (files.isEmpty()) item { Text("Kasa boş.", Modifier.padding(24.dp), color = GREY) }
            items(files, key = { it.path }) { f ->
                SimpleFileRow(f, fileDetail(c, f.lastModified(), f.length()), trailing = {
                    IconButton(onClick = { chosen = f }) { LineIcon(Line.DOTS, GREY, 26.dp) }
                }) { if (kindOf(f) == Kind.IMAGE || viewerKind(f) != null) viewing = f else openFile(c, f) }
            }
        }
    }
    if (pending.isNotEmpty()) AlertDialog(onDismissRequest = onPendingDone,
        title = { Text(if (pending.size == 1) "Kasaya taşınsın mı?" else "${pending.size} dosya kasaya taşınsın mı?") },
        text = { Text("Bulunduğu klasörden ve galeriden kalkar, yalnız PIN ile açılır. Kasadakiler yedeklere girmez.") },
        confirmButton = { TextButton(onClick = {
            val list = pending
            onPendingDone()
            work { val failed = list.count { !Vault.add(c, it) }; if (failed == 0) "Kasaya taşındı" else "$failed dosya taşınamadı" }
        }) { Text("Taşı") } },
        dismissButton = { TextButton(onClick = onPendingDone) { Text("Vazgeç") } })
    chosen?.let { f ->
        AlertDialog(onDismissRequest = { chosen = null }, title = { Text(f.name, maxLines = 2) }, text = { Text("Kasadan çıkarırsan eski klasörüne döner.") },
            confirmButton = { TextButton(onClick = { chosen = null; work { Vault.takeOut(c, f)?.let { "${it.parentFile?.name} klasörüne çıkarıldı" } ?: "Çıkarılamadı" } }) { Text("Kasadan çıkar") } },
            dismissButton = { TextButton(onClick = { chosen = null; deleting = f }) { Text("Sil", color = RED) } })
    }
    deleting?.let { f ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Kalıcı olarak silinsin mi?") }, text = { Text("${f.name} geri getirilemeyecek.") },
            confirmButton = { TextButton(onClick = { deleting = null; work { if (Vault.remove(f)) "Silindi" else "Silinemedi" } }) { Text("Sil", color = RED) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Vazgeç") } })
    }
}

@Composable
private fun PinGate(onBack: () -> Unit, onOpen: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val new = remember { !Vault.hasPin(c) }
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    @Composable
    fun field(value: String, label: String, set: (String) -> Unit) = OutlinedTextField(value, { v -> if (v.length <= 8 && v.all(Char::isDigit)) { set(v); error = null } },
        label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.padding(top = 12.dp))
    Column(Modifier.fillMaxSize()) {
        Header("Kilitli kasa", if (new) "Kasa için 4-8 haneli bir PIN belirle." else "Açmak için PIN'ini gir.", onBack)
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            LineIcon(Line.LOCK, Color(0xFF8FA8FF), 64.dp)
            field(pin, "PIN") { pin = it }
            if (new) {
                field(again, "PIN (tekrar)") { again = it }
                Text("PIN'i unutursan kasadaki dosyalara ulaşmanın yolu yok; sıfırlama seçeneği bulunmuyor.",
                    Modifier.padding(top = 12.dp), color = GREY, fontSize = 13.sp)
            }
            error?.let { Text(it, Modifier.padding(top = 12.dp), color = RED) }
            Button(enabled = pin.length >= 4 && !busy, modifier = Modifier.padding(top = 20.dp), onClick = {
                if (new && pin != again) { error = "İki PIN aynı değil."; return@Button }
                busy = true
                scope.launch {
                    val e = withContext(Dispatchers.Default) { if (new) { Vault.setPin(c, pin); null } else Vault.check(c, pin) }
                    busy = false; pin = ""; again = ""
                    if (e == null) onOpen() else error = e
                }
            }) { Text(if (new) "PIN'i kaydet" else "Aç") }
        }
    }
}

@Composable
private fun ImageFull(f: File, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var failed by remember { mutableStateOf(false) }
    val b by produceState<Bitmap?>(null, f.path) { value = withContext(Dispatchers.IO) { runCatching { decodeImage(f, 2048) }.getOrNull() }; failed = value == null }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        TextButton(onClick = onBack) { Text("‹", fontSize = 28.sp, color = Color.White) }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (failed) Text("Resim açılamadı.", color = GREY)
        }
    }
}
