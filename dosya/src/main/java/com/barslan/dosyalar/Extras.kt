package com.barslan.dosyalar

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val X_CARD = Color(0xFF1D1D22)
private val X_MUTED = Color(0xFF9C9CA6)
private val X_ACCENT = Color(0xFF8FA8FF)

private fun toast(c: Context, t: String) = Toast.makeText(c, t, Toast.LENGTH_SHORT).show()

@Composable
private fun Header(title: String, sub: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("‹", fontSize = 28.sp, color = Color.White) }
    }
    Text(title, Modifier.padding(horizontal = 24.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(sub, Modifier.padding(horizontal = 24.dp, vertical = 4.dp), fontSize = 13.sp, color = X_MUTED)
}

@Composable
private fun Pill(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text, Modifier.clip(RoundedCornerShape(18.dp)).background(if (enabled) X_ACCENT.copy(alpha = 0.18f) else X_CARD)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        color = if (enabled) X_ACCENT else X_MUTED, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
    )
}

// =====================================================================
// Bulut hesapları: telefonda kurulu bulut uygulamaları tek yerden.
// Dosya alma/gönderme Android'in belge sağlayıcıları üzerinden yapılır,
// yani hesaba giriş bulut uygulamasının kendisinde kalır.
// =====================================================================

private data class CloudApp(val pkg: String, val name: String)

private val CLOUDS = listOf(
    CloudApp("com.google.android.apps.docs", "Google Drive"),
    CloudApp("com.dropbox.android", "Dropbox"),
    CloudApp("com.microsoft.skydrive", "OneDrive"),
    CloudApp("mega.privacy.android.app", "MEGA"),
    CloudApp("ru.yandex.disk", "Yandex Disk"),
    CloudApp("com.box.android", "Box"),
    CloudApp("com.pcloud.pcloud", "pCloud"),
    CloudApp("com.dubox.drive", "TeraBox"),
    CloudApp("com.miui.cloudservice", "Xiaomi Cloud"),
    CloudApp("com.apple.android.icloud", "iCloud")
)

private fun cloudDir(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Bulut").apply { mkdirs() }

private fun nameOf(c: Context, uri: Uri): String =
    runCatching { c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }
        .getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "dosya"

private fun uniqueFile(dir: File, name: String): File {
    var f = File(dir, name); var i = 1
    while (f.exists()) { f = File(dir, "${name.substringBeforeLast('.')} ($i)" + (if ('.' in name) "." + name.substringAfterLast('.') else "")); i++ }
    return f
}

/** Bağlanan bulut klasörü (Dropbox gibi klasör izni veren sağlayıcılar için). */
private fun trees(c: Context) = c.contentResolver.persistedUriPermissions.filter { DocumentsContract.isTreeUri(it.uri) }.map { it.uri }

private data class Doc(val id: String, val name: String, val dir: Boolean, val size: Long)

private fun children(c: Context, tree: Uri, docId: String): List<Doc> {
    val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
    val out = mutableListOf<Doc>()
    runCatching {
        c.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { cur ->
            while (cur.moveToNext()) out.add(Doc(cur.getString(0), cur.getString(1).orEmpty(),
                cur.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR, if (cur.isNull(3)) 0 else cur.getLong(3)))
        }
    }
    return out.sortedWith(compareBy({ !it.dir }, { it.name.lowercase() }))
}

private fun treeTitle(c: Context, tree: Uri): String {
    val pkg = runCatching { c.packageManager.resolveContentProvider(tree.authority ?: "", 0)?.packageName }.getOrNull()
    val app = CLOUDS.firstOrNull { it.pkg == pkg }?.name
        ?: pkg?.let { runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(it, 0)).toString() }.getOrNull() }
    val folder = DocumentsContract.getTreeDocumentId(tree).substringAfterLast(':').substringAfterLast('/').ifBlank { "Ana klasör" }
    return listOfNotNull(app, folder).joinToString(" · ")
}

@Composable
fun CloudScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<CloudApp?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var browsing by remember { mutableStateOf<Pair<Uri, List<Pair<String, String>>>?>(null) } // ağaç + (id, ad) yolu
    BackHandler { if (browsing != null) browsing = null else onBack() }

    // Buluttan telefona: sistem seçicide Drive / Dropbox seçilir, dosyalar İndirilenler/Bulut'a kopyalanır
    val download = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val n = withContext(Dispatchers.IO) {
                uris.count { u -> runCatching {
                    c.contentResolver.openInputStream(u)!!.use { i -> uniqueFile(cloudDir(), nameOf(c, u)).outputStream().use { i.copyTo(it) } }
                }.isSuccess }
            }
            busy = false
            toast(c, "$n dosya İndirilenler › Bulut klasörüne alındı")
        }
    }
    // Telefondan buluta: dosyaları seç, seçilen bulut uygulamasına gönder
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val app = target ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        runCatching {
            val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
            else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            c.startActivity(send.setType("*/*").setPackage(app.pkg).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { toast(c, "${app.name} dosyayı kabul etmedi") }
    }
    val connect = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                .onFailure { toast(c, "Bu bulut klasör bağlamaya izin vermiyor; dosya al/gönder kullan") }
            reload++
        }
    }

    val b = browsing
    if (b != null) { CloudFolder(b.first, b.second, onOpen = { browsing = b.first to (b.second + it) }, onUp = {
        browsing = if (b.second.size <= 1) null else b.first to b.second.dropLast(1) }); return }

    val installed = remember { CLOUDS.filter { c.packageManager.getLaunchIntentForPackage(it.pkg) != null } }
    val linked = remember(reload) { trees(c) }
    Column(Modifier.fillMaxSize()) {
        Header("Bulut hesapları", "Telefondaki bulut uygulamaların tek yerde. Giriş, bulut uygulamasının kendi hesabıyla yapılır.", onBack)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (installed.isEmpty()) item {
                Text("Telefonunda Google Drive, Dropbox, OneDrive gibi bir bulut uygulaması bulunamadı. Birini kurup giriş yaptığında burada görünür.",
                    color = X_MUTED, fontSize = 14.sp)
            }
            items(installed, key = { it.pkg }) { app ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(X_CARD).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val icon = remember(app.pkg) { runCatching { iconBitmap(c.packageManager.getApplicationIcon(app.pkg)).asImageBitmap() }.getOrNull() }
                        if (icon != null) Image(icon, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                        Text(app.name, Modifier.weight(1f).padding(start = 14.dp), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Aç ›", color = X_MUTED, fontSize = 14.sp, modifier = Modifier.clickable {
                            c.packageManager.getLaunchIntentForPackage(app.pkg)?.let { c.startActivity(it) }
                        }.padding(6.dp))
                    }
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Buluttan al") { toast(c, "Sol menüden ${app.name}'ı seç"); download.launch(arrayOf("*/*")) }
                        Pill("Buluta gönder") { target = app; upload.launch(arrayOf("*/*")) }
                    }
                }
            }
            item {
                Text("Bağlı klasörler", color = X_ACCENT, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                Text("Dropbox, OneDrive gibi klasör izni veren bulutlardan bir klasörü bağlarsan buradan doğrudan gezip indirebilirsin.",
                    color = X_MUTED, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
            }
            items(linked, key = { it.toString() }) { tree ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(X_CARD)
                    .clickable { browsing = tree to listOf(DocumentsContract.getTreeDocumentId(tree) to treeTitle(c, tree)) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(Line.CLOUD, X_ACCENT, 24.dp)
                    Text(treeTitle(c, tree), Modifier.weight(1f).padding(start = 12.dp), color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Kaldır", color = Color(0xFFFF6B6B), fontSize = 13.sp, modifier = Modifier.clickable {
                        runCatching { c.contentResolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                        reload++
                    }.padding(6.dp))
                }
            }
            item { Box(Modifier.padding(top = 4.dp)) { Pill("+ Klasör bağla") { connect.launch(null) } } }
        }
    }
}

@Composable
private fun CloudFolder(tree: Uri, path: List<Pair<String, String>>, onOpen: (Pair<String, String>) -> Unit, onUp: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val here = path.last()
    var list by remember(here.first) { mutableStateOf<List<Doc>?>(null) }
    LaunchedEffect(here.first) { list = withContext(Dispatchers.IO) { children(c, tree, here.first) } }
    BackHandler(onBack = onUp)
    Column(Modifier.fillMaxSize()) {
        Header(here.second, path.joinToString(" › ") { it.second }, onUp)
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list.orEmpty(), key = { it.id }) { d ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (d.dir) onOpen(d.id to d.name) else scope.launch {
                        val ok = withContext(Dispatchers.IO) { runCatching {
                            c.contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, d.id))!!.use { i ->
                                uniqueFile(cloudDir(), d.name).outputStream().use { i.copyTo(it) } } }.isSuccess }
                        toast(c, if (ok) "${d.name} İndirilenler › Bulut'a indirildi" else "İndirilemedi")
                    }
                }.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(if (d.dir) Line.FOLDER else Line.FILE, Color.White, 24.dp)
                    Text(d.name, Modifier.weight(1f).padding(start = 14.dp), color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (d.dir) "›" else Formatter.formatShortFileSize(c, d.size), color = X_MUTED, fontSize = 13.sp)
                }
            }
        }
    }
}

// =====================================================================
// Yerel ağ aktarımı: telefon küçük bir web sunucusu açar. Aynı Wi-Fi'daki
// bilgisayar ya da TV tarayıcısından adres açılınca dosyalar indirilir/yüklenir.
// =====================================================================

private fun localIp(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
        .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
        .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
}.getOrNull()

private class LanServer(val root: File, val key: String) {
    private var socket: ServerSocket? = null
    @Volatile var hits = 0

    fun start(port: Int): Int {
        val s = runCatching { ServerSocket(port) }.getOrElse { ServerSocket(0) }
        socket = s
        Thread {
            while (!s.isClosed) {
                val client = runCatching { s.accept() }.getOrNull() ?: break
                Thread { runCatching { handle(client) }; runCatching { client.close() } }.start()
            }
        }.start()
        return s.localPort
    }

    fun stop() { runCatching { socket?.close() } }

    private fun readLine(i: InputStream): String {
        val sb = StringBuilder()
        while (true) { val b = i.read(); if (b < 0 || b == '\n'.code) break; if (b != '\r'.code) sb.append(b.toChar()) }
        return sb.toString()
    }

    private fun safe(p: String?): File? {
        val f = File(root, p.orEmpty()).canonicalFile
        return if (f.path.startsWith(root.canonicalPath)) f else null
    }

    private fun handle(client: Socket) {
        val input = BufferedInputStream(client.getInputStream())
        val out = client.getOutputStream()
        val first = readLine(input).split(" ")
        if (first.size < 2) return
        val method = first[0]
        val target = first[1]
        val headers = HashMap<String, String>()
        while (true) { val l = readLine(input); if (l.isEmpty()) break; headers[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':').trim() }
        val path = target.substringBefore('?')
        val q = target.substringAfter('?', "").split('&').filter { '=' in it }
            .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        if (q["k"] != key) return send(out, 403, "text/html; charset=utf-8", "<h2>Bağlantı kodu yanlış. Telefondaki adresi aynen yaz.</h2>".toByteArray())
        hits++
        when {
            method == "PUT" && path == "/up" -> {
                val dir = safe(q["d"]) ?: return send(out, 400, "text/plain", "hata".toByteArray())
                val name = q["n"].orEmpty().replace("/", "_").replace("\\", "_").ifBlank { "dosya" }
                var left = headers["content-length"]?.toLongOrNull() ?: 0L
                uniqueFile(dir, name).outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (left > 0) { val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (n < 0) break; o.write(buf, 0, n); left -= n }
                }
                send(out, 200, "text/plain", "ok".toByteArray())
            }
            path == "/dl" -> {
                val f = safe(q["p"])?.takeIf { it.isFile } ?: return send(out, 404, "text/plain", "yok".toByteArray())
                val head = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: ${f.length()}\r\n" +
                    "Content-Disposition: attachment; filename*=UTF-8''${enc(f.name)}\r\nConnection: close\r\n\r\n"
                out.write(head.toByteArray()); FileInputStream(f).use { it.copyTo(out, 64 * 1024) }; out.flush()
            }
            else -> {
                val dir = safe(q["p"])?.takeIf { it.isDirectory } ?: root
                send(out, 200, "text/html; charset=utf-8", page(dir).toByteArray())
            }
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun page(dir: File): String {
        val rel = dir.canonicalPath.removePrefix(root.canonicalPath).trimStart('/')
        val files = dir.listFiles().orEmpty().filter { !it.name.startsWith(".") }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        val rows = StringBuilder()
        if (rel.isNotEmpty()) rows.append("<a class=r href=\"/?k=$key&p=${enc(rel.substringBeforeLast('/', ""))}\"><span>⬆️</span><b>Üst klasör</b></a>")
        files.forEach { f ->
            val p = enc(if (rel.isEmpty()) f.name else "$rel/${f.name}")
            if (f.isDirectory) rows.append("<a class=r href=\"/?k=$key&p=$p\"><span>📁</span><b>${esc(f.name)}</b><i>›</i></a>")
            else rows.append("<a class=r href=\"/dl?k=$key&p=$p\"><span>📄</span><b>${esc(f.name)}</b><i>${size(f.length())} ⬇</i></a>")
        }
        return """<!doctype html><html lang=tr><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1">
<title>Dosyalar · ${esc(dir.name.ifBlank { "Telefon" })}</title><style>
body{margin:0;background:#0d0d10;color:#fff;font:16px system-ui,sans-serif}main{max-width:860px;margin:auto;padding:20px}
h1{font-size:28px;margin:8px 0}p{color:#9c9ca6;margin:4px 0 16px}.r{display:flex;align-items:center;gap:14px;padding:14px 16px;margin:6px 0;
background:#1d1d22;border-radius:14px;color:#fff;text-decoration:none}.r:hover{background:#2a2a32}.r b{flex:1;font-weight:500;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.r i{color:#9c9ca6;font-style:normal;font-size:14px}.up{display:block;padding:22px;border:2px dashed #8fa8ff;border-radius:16px;text-align:center;color:#8fa8ff;cursor:pointer;margin-bottom:12px}
#s{color:#9c9ca6}</style></head><body><main><h1>📱 ${esc(if (rel.isEmpty()) "Dahili depolama" else dir.name)}</h1><p>${esc("Dahili depolama/" + rel)}</p>
<label class=up>⬆️ Bu klasöre dosya yükle (seç ya da sürükle bırak)<input id=f type=file multiple hidden></label><div id=s></div>$rows
<script>const k="$key",d=${'"'}${esc(rel)}${'"'};const s=document.getElementById('s');
async function up(fs){for(const f of fs){s.textContent=f.name+' yükleniyor…';await fetch('/up?k='+k+'&d='+encodeURIComponent(d)+'&n='+encodeURIComponent(f.name),{method:'PUT',body:f});}
s.textContent='Yüklendi';location.reload();}
document.getElementById('f').onchange=e=>up(e.target.files);document.body.ondragover=e=>e.preventDefault();
document.body.ondrop=e=>{e.preventDefault();up(e.dataTransfer.files);};</script></main></body></html>"""
    }

    private fun size(b: Long): String = when {
        b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
        b >= 1L shl 20 -> "%.1f MB".format(b / (1L shl 20).toDouble())
        b >= 1L shl 10 -> "%.0f KB".format(b / 1024.0)
        else -> "$b B"
    }

    private fun send(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val text = when (code) { 200 -> "OK"; 403 -> "Forbidden"; 404 -> "Not Found"; else -> "Bad Request" }
        out.write("HTTP/1.1 $code $text\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(body); out.flush()
    }
}

@Composable
fun LanScreen(root: File, onBack: () -> Unit) {
    val c = LocalContext.current
    val view = LocalView.current
    BackHandler(onBack = onBack)
    val key = remember { (1000..9999).random().toString() }
    var server by remember { mutableStateOf<LanServer?>(null) }
    var port by remember { mutableIntStateOf(0) }
    val ip = remember(server) { localIp() }
    DisposableEffect(Unit) { onDispose { server?.stop(); view.keepScreenOn = false } }
    Column(Modifier.fillMaxSize()) {
        Header("Ağ üzerinden aktar", "Bilgisayar ya da TV ile aynı Wi-Fi'da ol. Aktarım açıkken ekran kapanmaz.", onBack)
        Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(22.dp)).background(X_CARD).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val s = server
            if (s == null) {
                LineIcon(Line.WIFI, X_ACCENT, 52.dp)
                Text("iPhone, iPad, Mac, bilgisayar ya da akıllı TV'nin tarayıcısından (Safari, Chrome…) telefonundaki dosyaları aç, indir veya telefona dosya yükle. Kablo ve uygulama gerekmez.",
                    color = X_MUTED, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                Button(onClick = {
                    if (ip == null && localIp() == null) { toast(c, "Önce Wi-Fi'a bağlan"); return@Button }
                    val srv = LanServer(root, key); port = srv.start(8080); server = srv; view.keepScreenOn = true
                }) { Text("Aktarımı başlat") }
            } else {
                Text("Aktarım açık", color = Color(0xFF5BD68A), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Aynı Wi-Fi'deki iPhone/Mac'te Safari'ye ya da başka bir tarayıcıya şu adresi yaz:", color = X_MUTED, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
                Text("http://${ip ?: "?"}:$port/?k=$key", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF)).padding(12.dp))
                Text("Sondaki k=$key kodu senin bağlantı kodun; kod olmadan kimse erişemez. Yüklenen dosyalar açtığın klasöre gelir.",
                    color = X_MUTED, fontSize = 12.sp)
                OutlinedButton(onClick = { s.stop(); server = null; view.keepScreenOn = false }, Modifier.padding(top = 16.dp)) { Text("Durdur") }
            }
        }
        Text("İpucu: TV'de tarayıcı yoksa telefondan \"Paylaş\" ile TV'ye gönderebilirsin; bu ekran tarayıcısı olan her cihazla çalışır.",
            Modifier.padding(horizontal = 24.dp), color = X_MUTED, fontSize = 12.sp)
    }
}

// =====================================================================
// Sıkıştırılmış dosyalar: ZIP, RAR, 7Z, TAR, GZ, TGZ, BZ2, XZ açma ve ZIP oluşturma
// =====================================================================

val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "jar", "apks", "xapk")
fun isArchive(f: File) = f.extension.lowercase() in ARCHIVE_EXTS

data class Entry(val name: String, val size: Long, val dir: Boolean)

private fun list(f: File): List<Entry> {
    val ext = f.extension.lowercase()
    val name = f.name.lowercase()
    return when {
        ext in setOf("zip", "jar", "apks", "xapk") -> ZipInputStream(f.inputStream().buffered()).use { z ->
            generateSequence { z.nextEntry }.map { Entry(it.name, it.size, it.isDirectory) }.toList()
        }
        ext == "rar" -> com.github.junrar.Archive(f).use { a -> a.fileHeaders.map { Entry(it.fileName.replace('\\', '/'), it.fullUnpackSize, it.isDirectory) } }
        ext == "7z" -> @Suppress("DEPRECATION") org.apache.commons.compress.archivers.sevenz.SevenZFile(f).use { s ->
            s.entries.map { Entry(it.name, it.size, it.isDirectory) }
        }
        name.endsWith(".tar") || name.endsWith(".tar.gz") || name.endsWith(".tgz") || name.endsWith(".tar.bz2") || name.endsWith(".tar.xz") ->
            org.apache.commons.compress.archivers.tar.TarArchiveInputStream(stream(f)).use { t ->
                generateSequence { t.nextEntry }.map { Entry(it.name, it.size, it.isDirectory) }.toList()
            }
        else -> listOf(Entry(f.nameWithoutExtension, -1, false)) // tek dosyalık .gz / .bz2 / .xz
    }
}

private fun stream(f: File): InputStream {
    val raw = f.inputStream().buffered()
    val n = f.name.lowercase()
    return when {
        n.endsWith(".gz") || n.endsWith(".tgz") -> java.util.zip.GZIPInputStream(raw)
        n.endsWith(".bz2") -> org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream(raw)
        n.endsWith(".xz") -> org.apache.commons.compress.compressors.xz.XZCompressorInputStream(raw)
        else -> raw
    }
}

private fun outFile(dest: File, name: String): File? {
    val f = File(dest, name).canonicalFile
    return if (f.path.startsWith(dest.canonicalPath)) f else null // klasör dışına yazma girişimlerini engelle
}

/** Arşivi yanındaki klasöre çıkarır, çıkan klasörü döndürür. */
fun extract(f: File): File {
    val base = f.name.removeSuffix(".gz").removeSuffix(".bz2").removeSuffix(".xz").removeSuffix(".tar").substringBeforeLast('.').ifBlank { f.nameWithoutExtension }
    val dest = uniqueFile(f.parentFile!!, base).apply { mkdirs() }
    fun write(name: String, dir: Boolean, src: InputStream) {
        val o = outFile(dest, name) ?: return
        if (dir) o.mkdirs() else { o.parentFile?.mkdirs(); o.outputStream().use { src.copyTo(it) } }
    }
    val ext = f.extension.lowercase(); val n = f.name.lowercase()
    when {
        ext in setOf("zip", "jar", "apks", "xapk") -> ZipInputStream(f.inputStream().buffered()).use { z ->
            generateSequence { z.nextEntry }.forEach { write(it.name, it.isDirectory, z) }
        }
        ext == "rar" -> com.github.junrar.Archive(f).use { a ->
            a.fileHeaders.forEach { h ->
                val o = outFile(dest, h.fileName.replace('\\', '/')) ?: return@forEach
                if (h.isDirectory) o.mkdirs() else { o.parentFile?.mkdirs(); o.outputStream().use { a.extractFile(h, it) } }
            }
        }
        ext == "7z" -> @Suppress("DEPRECATION") org.apache.commons.compress.archivers.sevenz.SevenZFile(f).use { s ->
            while (true) {
                val e = s.nextEntry ?: break
                val o = outFile(dest, e.name) ?: continue
                if (e.isDirectory) o.mkdirs() else { o.parentFile?.mkdirs(); o.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); while (true) { val r = s.read(buf); if (r < 0) break; out.write(buf, 0, r) } } }
            }
        }
        n.endsWith(".tar") || n.endsWith(".tar.gz") || n.endsWith(".tgz") || n.endsWith(".tar.bz2") || n.endsWith(".tar.xz") ->
            org.apache.commons.compress.archivers.tar.TarArchiveInputStream(stream(f)).use { t ->
                generateSequence { t.nextEntry }.forEach { write(it.name, it.isDirectory, t) }
            }
        else -> stream(f).use { write(f.nameWithoutExtension, false, it) }
    }
    return dest
}

/** Seçilen dosya ve klasörleri tek ZIP'te toplar. */
fun compress(files: List<File>, into: File): File {
    val zip = uniqueFile(into, (if (files.size == 1) files[0].nameWithoutExtension.ifBlank { files[0].name } else "Arşiv") + ".zip")
    ZipOutputStream(zip.outputStream().buffered()).use { z ->
        fun add(f: File, prefix: String) {
            if (f.isDirectory) {
                z.putNextEntry(ZipEntry("$prefix${f.name}/")); z.closeEntry()
                f.listFiles().orEmpty().forEach { add(it, "$prefix${f.name}/") }
            } else { z.putNextEntry(ZipEntry(prefix + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
        files.forEach { add(it, "") }
    }
    return zip
}

@Composable
fun ArchiveScreen(file: File, onBack: () -> Unit, onExtracted: (File) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<Entry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    LaunchedEffect(file) {
        entries = withContext(Dispatchers.IO) {
            runCatching { list(file) }.onFailure { error = if (it.message.orEmpty().contains("encrypt", true) || it.message.orEmpty().contains("password", true))
                "Bu arşiv şifreli; şifreli arşivler henüz açılamıyor." else "Arşiv okunamadı (bozuk ya da desteklenmeyen biçim)." }.getOrNull()
        }
    }
    Column(Modifier.fillMaxSize()) {
        val e = entries
        Header(file.name, if (e != null) "${e.count { !it.dir }} dosya · ${Formatter.formatShortFileSize(c, file.length())} sıkıştırılmış" else "Arşiv", onBack)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Buraya çıkar", enabled = e != null && !busy) {
                busy = true
                scope.launch {
                    val out = withContext(Dispatchers.IO) { runCatching { extract(file) }.getOrNull() }
                    busy = false
                    if (out != null) { toast(c, "${out.name} klasörüne çıkarıldı"); onExtracted(out) } else toast(c, "Çıkarılamadı")
                }
            }
            Pill("Paylaş") { shareFile(c, file) }
        }
        if (busy || (e == null && error == null)) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, Modifier.padding(24.dp), color = Color(0xFFFF6B6B)) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(e.orEmpty().filter { !it.dir }) { en ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(Line.FILE, Color.White, 22.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(en.name.substringAfterLast('/'), color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if ('/' in en.name.trimEnd('/')) Text(en.name.substringBeforeLast('/'), color = X_MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (en.size >= 0) Text(Formatter.formatShortFileSize(c, en.size), color = X_MUTED, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun iconBitmap(d: android.graphics.drawable.Drawable): android.graphics.Bitmap {
    val b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(b); d.setBounds(0, 0, 96, 96); d.draw(canvas); return b
}
