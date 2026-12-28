package com.barslan.yedek

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.text.format.Formatter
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal val Green = Color(0xFF30D158)

val APPS = listOf(
    "com.barslan.havadurumu" to "Hava Durumu", "com.barslan.notlar" to "Notlar", "com.barslan.takvim" to "Takvim",
    "com.barslan.abonelik" to "Ödemeler", "com.barslan.saat" to "Saat", "com.barslan.saglik" to "Sağlık",
    "com.barslan.telefon" to "Telefon", "com.barslan.kisiler" to "Kişiler", "com.barslan.mesajlar" to "Mesajlar",
    "com.barslan.galeri" to "Galeri", "com.barslan.dosyalar" to "Dosya Yöneticisi", "com.barslan.video" to "Video Oynatıcı",
    "com.barslan.kulaklik" to "Kulaklık", "com.barslan.spamengel" to "Spam Engel",
    "com.barslan.piyasa" to "Piyasa", "com.barslan.hesap" to "Hesap Makinesi", "com.barslan.sistem" to "Sistem Bilgisi",
    "com.barslan.anaekran" to "Prizma Home (TV)",
    "com.barslan.kumanda" to "TV Kumandası", "com.barslan.duvar" to "Duvar Kâğıdı", "com.barslan.sifre" to "Kasa",
    "com.barslan.ankara" to "Durak", "com.barslan.mesai" to "Mesailerim", "com.barslan.arac" to "Garaj", "com.barslan.tarayici" to "Tarayıcı", "com.barslan.ev" to "Yuva", "com.barslan.klavye" to "Klavye", "com.barslan.eposta" to "Mektup", "com.barslan.iptv" to "Prizma TV", "com.barslan.okey" to "Okey", "com.barslan.harfiyen" to "Harfiyen", "com.barslan.market" to "Etiket", "com.barslan.kurgu" to "Video Düzenleyici", "com.barslan.macskor" to "Tabela",)

object Backup {
    fun installed(c: Context) = APPS.filter { (p, _) ->
        runCatching { c.packageManager.getPackageInfo(p, 0) }.isSuccess
    }

    /** Uygulamanın yedek kapısı var mı (yeni sürüm kurulu mu)? */
    fun supported(c: Context, pkg: String) = c.packageManager.resolveContentProvider("$pkg.yedek", PackageManager.GET_META_DATA) != null

    /** Seçilen uygulamaları tek zip içine yazar. Dönen: yedeklenen uygulama sayısı. */
    fun export(c: Context, pkgs: List<String>, out: OutputStream): Int {
        var n = 0
        ZipOutputStream(out.buffered()).use { z ->
            val meta = JSONObject().put("tarih", LocalDateTime.now().toString()).put("surum", 1)
            for (p in pkgs) {
                val ok = runCatching {
                    c.contentResolver.openInputStream(Uri.parse("content://$p.yedek/export.zip"))?.use { inp ->
                        z.putNextEntry(ZipEntry("$p.zip")); inp.copyTo(z); z.closeEntry(); true
                    } ?: false
                }.getOrDefault(false)
                if (ok) { n++; meta.put(p, true) }
            }
            z.putNextEntry(ZipEntry("yedek.json")); z.write(meta.toString(2).toByteArray()); z.closeEntry()
        }
        return n
    }

    /** Yedek zip'ini okuyup her uygulamaya geri yükler. Dönen: geri yüklenen uygulama adları. */
    fun restore(c: Context, inp: InputStream, only: Set<String>?): List<String> {
        val done = ArrayList<String>()
        ZipInputStream(inp.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.name.endsWith(".zip")) continue
                val p = e.name.removeSuffix(".zip")
                if (only != null && p !in only) continue
                if (!supported(c, p)) continue
                val ok = runCatching {
                    c.contentResolver.openOutputStream(Uri.parse("content://$p.yedek/import.zip"), "wt")?.use { o -> z.copyTo(o) }
                    c.contentResolver.call(Uri.parse("content://$p.yedek"), "restore", null, null)?.getBoolean("ok") == true
                }.getOrDefault(false)
                if (ok) done.add(APPS.firstOrNull { it.first == p }?.second ?: p)
            }
        }
        return done
    }

    fun fileName() = "Yedek-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".yedek"

    /** Zip'i geçici dosyaya yazar, parolayla şifreleyip çıkışa aktarır. Dönen: yedeklenen uygulama sayısı. */
    fun exportEncrypted(c: Context, pkgs: List<String>, out: OutputStream, pass: String): Int {
        val tmp = File(c.cacheDir, "yedek-yaz.zip")
        return try {
            val n = tmp.outputStream().use { export(c, pkgs, it) }
            tmp.inputStream().buffered().use { Crypt.encrypt(it, out, pass) }
            n
        } finally { tmp.delete() }
    }

    fun isEncrypted(c: Context, u: Uri): Boolean = runCatching {
        c.contentResolver.openInputStream(u)?.buffered()?.use { Crypt.isEncrypted(it) } ?: false
    }.getOrDefault(false)

    /** Yedeği açar (şifreliyse parolasıyla çözer) ve seçili uygulamalara geri yükler. Dönen: kullanıcıya gösterilecek mesaj. */
    fun restoreUri(c: Context, u: Uri, only: Set<String>, pass: String?): String {
        val tmp = File(c.cacheDir, "geri-yukle.zip")
        return try {
            val src = c.contentResolver.openInputStream(u)?.buffered() ?: return "Dosya açılamadı"
            src.use { inp ->
                if (Crypt.isEncrypted(inp)) {
                    if (pass == null) return "Parola gerekli"
                    tmp.outputStream().use { Crypt.decrypt(inp, it, pass) }
                } else tmp.outputStream().use { inp.copyTo(it) }
            }
            val done = tmp.inputStream().use { restore(c, it, only) }
            if (done.isEmpty()) "Geri yüklenecek veri bulunamadı" else "Geri yüklendi: ${done.joinToString(", ")}"
        } catch (e: IOException) {
            "Parola yanlış ya da yedek bozuk"
        } finally { tmp.delete() }
    }

    data class Saved(val uri: Uri, val name: String, val size: Long, val time: Long)

    /** Seçili klasördeki yedekler, en yeni en başta. */
    fun listBackups(c: Context, tree: Uri?): List<Saved> {
        tree ?: return emptyList()
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = ArrayList<Saved>()
        runCatching {
            c.contentResolver.query(kids, arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED
            ), null, null, null)?.use { cur ->
                while (cur.moveToNext()) {
                    val name = cur.getString(1) ?: continue
                    if (!name.startsWith("Yedek-") || !(name.endsWith(".zip") || name.endsWith(".yedek"))) continue
                    val id = cur.getString(0) ?: continue
                    out.add(Saved(DocumentsContract.buildDocumentUriUsingTree(tree, id), name, cur.getLong(2), cur.getLong(3)))
                }
            }
        }
        return out.sortedByDescending { it.name }
    }

    // ---- Otomatik yedek ----
    private fun p(c: Context) = c.getSharedPreferences("yedek", Context.MODE_PRIVATE)
    fun folder(c: Context): Uri? = p(c).getString("folder", null)?.let(Uri::parse)
    fun setFolder(c: Context, u: Uri?) = p(c).edit().putString("folder", u?.toString()).apply()
    fun period(c: Context) = p(c).getInt("period", 0)   // 0 kapalı, 1 günlük, 7 haftalık
    fun last(c: Context) = p(c).getString("last", null)
    fun setLast(c: Context, s: String) = p(c).edit().putString("last", s).apply()

    fun setPeriod(c: Context, d: Int) {
        p(c).edit().putInt("period", d).apply()
        val js = c.getSystemService(JobScheduler::class.java) ?: return
        js.cancel(5)
        if (d > 0) js.schedule(JobInfo.Builder(5, ComponentName(c, AutoJob::class.java))
            .setPeriodic(d * 24L * 3600_000L).setRequiresBatteryNotLow(true).setPersisted(true).build())
    }

    /** Seçili klasöre yeni yedek dosyası yazar; en yeni 5 yedek kalır. */
    fun autoBackup(c: Context): Boolean = runCatching {
        val tree = folder(c) ?: return false
        val pass = Stash.load(c) ?: return false   // parolasız otomatik yedek alınmaz
        val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(c.contentResolver, dir, "application/octet-stream", fileName()) ?: return false
        c.contentResolver.openOutputStream(doc)?.use { exportEncrypted(c, installed(c).map { it.first }.filter { supported(c, it) }, it, pass) }
        setLast(c, LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH:mm", java.util.Locale("tr"))))
        prune(c, tree)
        true
    }.getOrDefault(false)

    private fun prune(c: Context, tree: Uri) {
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val list = ArrayList<Pair<String, String>>()
        c.contentResolver.query(kids, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cur ->
            while (cur.moveToNext()) {
                val name = cur.getString(1) ?: continue
                if (name.startsWith("Yedek-") && (name.endsWith(".zip") || name.endsWith(".yedek"))) list.add(cur.getString(0) to name)
            }
        }
        list.sortedByDescending { it.second }.drop(5).forEach { (id, _) ->
            runCatching { DocumentsContract.deleteDocument(c.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }
}

class AutoJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread { Backup.autoBackup(this); jobFinished(params, false) }.start()
        return true
    }
    override fun onStopJob(params: JobParameters) = true
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Green) else lightColorScheme(primary = Green)) {
                var tasi by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                if (tasi) TasimaEkrani(dark) { tasi = false } else Screen(dark) { tasi = true }
            }
        }
    }
}

@Composable
private fun Screen(dark: Boolean, tasi: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val bg = if (dark) Color.Black else Color(0xFFF2F2F7)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val ink = if (dark) Color.White else Color.Black
    val muted = Color(0xFF8E8E93)
    val apps = remember { Backup.installed(c) }
    val supported = remember { apps.associate { it.first to Backup.supported(c, it.first) } }
    var picked by remember { mutableStateOf(apps.filter { supported[it.first] == true }.map { it.first }.toSet()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var period by remember { mutableIntStateOf(Backup.period(c)) }
    var folder by remember { mutableStateOf(Backup.folder(c)) }
    var refresh by remember { mutableIntStateOf(0) }
    var backups by remember { mutableStateOf<List<Backup.Saved>>(emptyList()) }
    var askRestore by remember { mutableStateOf<Uri?>(null) }       // düz yedek: onay
    var askPassRestore by remember { mutableStateOf<Uri?>(null) }   // şifreli yedek: parola
    var askPassManual by remember { mutableStateOf(false) }         // elle yedek: yeni parola
    var askPassAuto by remember { mutableStateOf<Int?>(null) }      // otomatik yedek: yeni parola
    var pendingPass by remember { mutableStateOf<String?>(null) }
    val folderName = folder?.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Seçildi" } ?: "Henüz seçilmedi"

    LaunchedEffect(folder, refresh) {
        backups = withContext(Dispatchers.IO) { Backup.listBackups(c, folder) }
    }

    fun say(s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()

    fun restoreWith(u: Uri, pass: String?) {
        busy = "Geri yükleniyor…"
        scope.launch {
            val msg = withContext(Dispatchers.IO) { Backup.restoreUri(c, u, picked, pass) }
            busy = null
            say(msg)
        }
    }

    fun chooseRestore(u: Uri) {
        scope.launch {
            val enc = withContext(Dispatchers.IO) { Backup.isEncrypted(c, u) }
            if (enc) askPassRestore = u else askRestore = u
        }
    }

    fun setAuto(d: Int) {
        if (d == 0 || Stash.load(c) != null) { period = d; Backup.setPeriod(c, d) }
        else askPassAuto = d
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u ->
        val pass = pendingPass
        pendingPass = null
        if (u == null || pass == null) return@rememberLauncherForActivityResult
        busy = "Şifreleniyor ve yedekleniyor…"
        scope.launch {
            val n = withContext(Dispatchers.IO) {
                runCatching { c.contentResolver.openOutputStream(u)?.use { Backup.exportEncrypted(c, picked.toList(), it, pass) } ?: 0 }.getOrDefault(0)
            }
            busy = null
            refresh++
            say("$n uygulama şifreli yedeklendi")
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) chooseRestore(u) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            Backup.setFolder(c, u); folder = u
            if (period == 0) setAuto(7)
        }
    }

    LazyColumn(Modifier.fillMaxSize().background(bg), contentPadding = PaddingValues(bottom = 40.dp)) {
        item { Hero(picked.size, apps.size, period, Backup.last(c)) }
        item {
            Section(card) {
                ActionRow("↑", Green, "Şimdi yedekle", "Seçili uygulamaları parolayla şifreleyip kaydet", busy == null && picked.isNotEmpty(), ink, muted) { askPassManual = true }
                Hairline(muted)
                ActionRow("↓", Blue, "Yedekten geri yükle", "Daha önce aldığın bir yedek dosyasını seç", busy == null, ink, muted) {
                    open.launch(arrayOf("application/zip", "application/octet-stream"))
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)); Section(card) { ActionRow("⇄", Purple, "Yeni telefona taşı", "Karekodla, kablosuz ve dosyasız: bütün uygulamaların, ayarların ve kayıtların", busy == null, ink, muted, tasi) } }
        busy?.let { msg ->
            item {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(msg, color = ink)
                }
            }
        }
        if (folder != null) {
            item { Head("Klasördeki yedekler", muted) }
            item {
                Section(card) {
                    if (backups.isEmpty()) Text("Bu klasörde henüz yedek yok.", color = muted, modifier = Modifier.padding(16.dp))
                    val shown = backups.take(10)
                    shown.forEachIndexed { i, b ->
                        BackupRow(b, ink, muted) { chooseRestore(b.uri) }
                        if (i < shown.size - 1) Hairline(muted)
                    }
                }
            }
        }
        item { Head("Otomatik yedek", muted) }
        item {
            Section(card) {
                ActionRow("▤", Purple, "Klasör", folderName, true, ink, muted) { tree.launch(null) }
                Hairline(muted)
                Column(Modifier.padding(16.dp)) {
                    val cam = rememberSiviCam()
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(muted.copy(alpha = 0.15f)).padding(3.dp).siviCam(cam, when (period) { 0 -> 0; 1 -> 1; else -> 2 }, ink, ink.red > .5f, false)) {
                        listOf(0 to "Kapalı", 1 to "Her gün", 7 to "Her hafta").forEach { (d, label) ->
                            val sel = period == d
                            Box(
                                Modifier.weight(1f).camYer(cam, when (d) { 0 -> 0; 1 -> 1; else -> 2 }).clip(RoundedCornerShape(15.dp))
                                    .clickable(enabled = folder != null || d == 0) { setAuto(d) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (sel) ink else muted, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text((Backup.last(c)?.let { "Son otomatik yedek: $it · " } ?: "") + "En yeni 5 yedek saklanır. Otomatik yedek parolalıdır; klasörü Google Drive ya da USB yapabilirsin.",
                        color = muted, fontSize = 12.sp)
                }
            }
        }
        item { Head("Uygulamalar", muted) }
        item {
            Section(card) {
                if (apps.isEmpty()) Text("Kurulu uygulama bulunamadı.", color = muted, modifier = Modifier.padding(16.dp))
                apps.forEachIndexed { i, (p, name) ->
                    val ok = supported[p] == true
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = ok) { picked = if (p in picked) picked - p else picked + p }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Tile(name.take(1), Tints[i % Tints.size], ok)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, color = if (ok) ink else muted, fontSize = 16.sp)
                            if (!ok) Text("Güncel sürümü kurunca yedeklenebilir", color = muted, fontSize = 12.sp)
                        }
                        Checkbox(p in picked, { picked = if (it) picked + p else picked - p }, enabled = ok)
                    }
                    if (i < apps.size - 1) Hairline(muted)
                }
            }
        }
        item {
            Text("Yedek parolayla şifrelenir; parolasız açılamaz, parolayı unutursan geri alınamaz. Yedek; notları, abonelikleri, alarmları, ayarları ve uygulamaların kendi kayıtlarını içerir. Fotoğraf, video ve müzik dosyaların zaten telefonda durduğu için yedeğe girmez.",
                color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp))
        }
    }

    if (askPassManual) {
        PasswordDialog("Yedek parolası", confirm = true, minLen = 6, onDismiss = { askPassManual = false }) { p ->
            askPassManual = false
            pendingPass = p
            create.launch(Backup.fileName())
        }
    }
    askPassAuto?.let { d ->
        PasswordDialog("Otomatik yedek parolası", confirm = true, minLen = 6, onDismiss = { askPassAuto = null }) { p ->
            askPassAuto = null
            runCatching { Stash.save(c, p) }
            period = d
            Backup.setPeriod(c, d)
        }
    }
    askPassRestore?.let { u ->
        PasswordDialog("Yedek parolası", confirm = false, minLen = 1, onDismiss = { askPassRestore = null }) { p ->
            askPassRestore = null
            restoreWith(u, p)
        }
    }
    askRestore?.let { u ->
        AlertDialog(
            onDismissRequest = { askRestore = null },
            title = { Text("Geri yüklensin mi?") },
            text = { Text("Seçili uygulamalardaki şu anki veriler yedektekiyle değiştirilir. Uygulamalar kısa süreliğine kapanıp açılır.") },
            confirmButton = {
                TextButton({
                    askRestore = null
                    restoreWith(u, null)
                }) { Text("Geri yükle") }
            },
            dismissButton = { TextButton({ askRestore = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun PasswordDialog(title: String, confirm: Boolean, minLen: Int, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var pass by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val ok = pass.length >= minLen && (!confirm || pass == again)
    val opts = KeyboardOptions(keyboardType = KeyboardType.Password)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(pass, { pass = it }, singleLine = true, label = { Text("Parola") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = opts)
                if (confirm) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(again, { again = it }, singleLine = true, label = { Text("Parolayı tekrar yaz") },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = opts,
                        isError = again.isNotEmpty() && again != pass)
                    Spacer(Modifier.height(8.dp))
                    Text("En az $minLen karakter. Parolayı unutursan yedek açılamaz.", fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onOk(pass) }, enabled = ok) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

@Composable
private fun BackupRow(b: Backup.Saved, ink: Color, muted: Color, onClick: () -> Unit) {
    val c = LocalContext.current
    val date = remember(b.time) { SimpleDateFormat("d MMM yyyy HH:mm", java.util.Locale("tr")).format(Date(b.time)) }
    val kind = if (b.name.endsWith(".yedek")) "Şifreli" else "Şifresiz (eski)"
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile("Y", Teal)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(date, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("$kind · ${Formatter.formatShortFileSize(c, b.size)}", color = muted, fontSize = 13.sp)
        }
        Text("›", color = muted, fontSize = 22.sp)
    }
}

internal val Blue = Color(0xFF0A84FF)
private val Teal = Color(0xFF64D2FF)
private val Purple = Color(0xFFBF5AF2)
private val Tints = listOf(Color(0xFF30D158), Color(0xFF0A84FF), Color(0xFFFF9F0A), Color(0xFFBF5AF2), Color(0xFFFF375F), Color(0xFF64D2FF))

@Composable
private fun Hero(picked: Int, total: Int, period: Int, last: String?) {
    Box(
        Modifier.statusBarsPadding().padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Green, Teal, Blue)))
            .padding(20.dp)
    ) {
        Column {
            Text("Yedekle", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text("Uygulamalarının verileri tek dosyada, güvende", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroStat("Seçili", "$picked / $total", Modifier.weight(1f))
                HeroStat("Otomatik", when (period) { 1 -> "Her gün"; 7 -> "Her hafta"; else -> "Kapalı" }, Modifier.weight(1f))
            }
            if (last != null) {
                Spacer(Modifier.height(12.dp))
                Text("Son otomatik yedek: $last", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun HeroStat(k: String, v: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.2f)).padding(12.dp)) {
        Text(k, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Text(v, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
    }
}

@Composable
internal fun Section(card: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(card), content = content)
}

@Composable
internal fun Tile(glyph: String, color: Color, enabled: Boolean = true) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = if (enabled) 1f else 0.35f)), contentAlignment = Alignment.Center) {
        Text(glyph, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ActionRow(glyph: String, color: Color, title: String, sub: String, enabled: Boolean, ink: Color, muted: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(glyph, color, enabled)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) ink else muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = muted, fontSize = 13.sp)
        }
        Text("›", color = muted, fontSize = 22.sp)
    }
}

@Composable
internal fun Hairline(muted: Color) = Box(Modifier.padding(start = 70.dp).fillMaxWidth().height(0.5.dp).background(muted.copy(alpha = 0.3f)))

@Composable
internal fun Head(t: String, muted: Color) =
    Text(t.uppercase(java.util.Locale("tr")), color = muted, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 6.dp))
