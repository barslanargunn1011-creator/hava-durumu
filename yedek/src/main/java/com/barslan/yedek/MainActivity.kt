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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private val Green = Color(0xFF30D158)

val APPS = listOf(
    "com.barslan.havadurumu" to "Hava Durumu", "com.barslan.notlar" to "Notlar", "com.barslan.takvim" to "Takvim",
    "com.barslan.abonelik" to "Abonelikler", "com.barslan.saat" to "Saat", "com.barslan.saglik" to "Sağlık",
    "com.barslan.telefon" to "Telefon", "com.barslan.kisiler" to "Kişiler", "com.barslan.mesajlar" to "Mesajlar",
    "com.barslan.galeri" to "Galeri", "com.barslan.dosyalar" to "Dosya Yöneticisi", "com.barslan.video" to "Video Oynatıcı",
    "com.barslan.kulaklik" to "Kulaklık", "com.barslan.reklamengel" to "Reklam Engel", "com.barslan.spamengel" to "Spam Engel",
    "com.barslan.piyasa" to "Altın ve Döviz", "com.barslan.hesap" to "Hesap Makinesi", "com.barslan.sistem" to "Sistem Bilgisi",
    "com.barslan.anaekran" to "TV Başlatıcı", "com.barslan.klavye" to "Klavye",
    "com.barslan.kumanda" to "TV Kumandası", "com.barslan.duvar" to "Duvar Kâğıdı", "com.barslan.sifre" to "Şifreler"
)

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

    fun fileName() = "Yedek-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".zip"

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
        val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(c.contentResolver, dir, "application/zip", fileName()) ?: return false
        c.contentResolver.openOutputStream(doc)?.use { export(c, installed(c).map { it.first }.filter { supported(c, it) }, it) }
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
                if (name.startsWith("Yedek-") && name.endsWith(".zip")) list.add(cur.getString(0) to name)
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
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Green) else lightColorScheme(primary = Green)) { Screen(dark) }
        }
    }
}

@Composable
private fun Screen(dark: Boolean) {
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
    var askRestore by remember { mutableStateOf<Uri?>(null) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
        if (u == null) return@rememberLauncherForActivityResult
        busy = "Yedekleniyor…"
        scope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { c.contentResolver.openOutputStream(u)?.use { Backup.export(c, picked.toList(), it) } ?: 0 }.getOrDefault(0) }
            busy = null
            Toast.makeText(c, "$n uygulama yedeklendi", Toast.LENGTH_LONG).show()
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) askRestore = u }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            Backup.setFolder(c, u); folder = u
            if (period == 0) { period = 7; Backup.setPeriod(c, 7) }
        }
    }

    LazyColumn(Modifier.fillMaxSize().background(bg), contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Yedekle", color = ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text("Uygulamalarının tüm verileri tek dosyada", color = muted, fontSize = 15.sp)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Big("Şimdi yedekle", Green, enabled = busy == null && picked.isNotEmpty()) { create.launch(Backup.fileName()) }
                Spacer(Modifier.height(10.dp))
                Big("Yedekten geri yükle", Color(0xFF0A84FF), enabled = busy == null) { open.launch(arrayOf("application/zip", "application/octet-stream")) }
                busy?.let { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text(it, color = ink)
                } }
            }
        }
        item { Head("Otomatik yedek", muted) }
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card)) {
                Row(Modifier.fillMaxWidth().clickable { tree.launch(null) }.padding(16.dp)) {
                    Text("Klasör", color = ink, modifier = Modifier.weight(1f))
                    Text(folder?.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Seçildi" } ?: "Seç ›", color = muted, maxLines = 1)
                }
                Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(muted.copy(alpha = 0.3f)))
                Row(Modifier.fillMaxWidth().padding(12.dp)) {
                    listOf(0 to "Kapalı", 1 to "Her gün", 7 to "Her hafta").forEach { (d, t) ->
                        Text(t, color = if (period == d) Color.Black else ink, fontSize = 14.sp,
                            modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).background(if (period == d) Green else muted.copy(alpha = 0.15f))
                                .clickable(enabled = folder != null || d == 0) { period = d; Backup.setPeriod(c, d) }.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
                Text((Backup.last(c)?.let { "Son otomatik yedek: $it · " } ?: "") + "En yeni 5 yedek saklanır. Klasörü Google Drive ya da USB yapabilirsin.",
                    color = muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
            }
        }
        item { Head("Uygulamalar", muted) }
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card)) {
                if (apps.isEmpty()) Text("Kurulu uygulama bulunamadı.", color = muted, modifier = Modifier.padding(16.dp))
                apps.forEachIndexed { i, (p, name) ->
                    val ok = supported[p] == true
                    Row(Modifier.fillMaxWidth().clickable(enabled = ok) { picked = if (p in picked) picked - p else picked + p }.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(p in picked, { picked = if (it) picked + p else picked - p }, enabled = ok)
                        Column(Modifier.weight(1f)) {
                            Text(name, color = if (ok) ink else muted)
                            if (!ok) Text("Güncel sürümü kurunca yedeklenebilir", color = muted, fontSize = 12.sp)
                        }
                    }
                    if (i < apps.size - 1) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(0.5.dp).background(muted.copy(alpha = 0.3f)))
                }
            }
        }
        item {
            Text("Yedek; notları, abonelikleri, alarmları, ayarları ve uygulamaların kendi kayıtlarını içerir. Fotoğraf, video ve müzik dosyaların zaten telefonda durduğu için yedeğe girmez.",
                color = muted, fontSize = 12.sp, modifier = Modifier.padding(20.dp))
        }
    }

    askRestore?.let { u ->
        AlertDialog(
            onDismissRequest = { askRestore = null },
            title = { Text("Geri yüklensin mi?") },
            text = { Text("Seçili uygulamalardaki şu anki veriler yedektekiyle değiştirilir. Uygulamalar kısa süreliğine kapanıp açılır.") },
            confirmButton = {
                TextButton({
                    askRestore = null; busy = "Geri yükleniyor…"
                    scope.launch {
                        val done = withContext(Dispatchers.IO) { runCatching { c.contentResolver.openInputStream(u)?.use { Backup.restore(c, it, picked) } ?: emptyList() }.getOrDefault(emptyList()) }
                        busy = null
                        Toast.makeText(c, if (done.isEmpty()) "Geri yüklenecek veri bulunamadı" else "Geri yüklendi: ${done.joinToString(", ")}", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Geri yükle") }
            },
            dismissButton = { TextButton({ askRestore = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun Big(t: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = if (enabled) 1f else 0.4f))
        .clickable(enabled = enabled, onClick = onClick).padding(18.dp), contentAlignment = Alignment.Center) {
        Text(t, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Head(t: String, muted: Color) =
    Text(t.uppercase(java.util.Locale("tr")), color = muted, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 6.dp))
