package com.barslan.dosyalar

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// =====================================================================
// TV'ye gönder: aynı Wi-Fi'daki Prizma Home'u bulur, dosyaları gönderir (APK ise TV kurulumu açar).
// TV her gönderimde ekranda onay sorar. TV'deki dosyalar: TV'den izin alıp gelen dosyaları indirir.
// =====================================================================

private const val TV_SERVICE = "_tvbaslatici._tcp."
private const val TV_PORT = 8788
private val T_CARD = Color(0xFF1D1D22)
private val T_MUTED = Color(0xFF9C9CA6)
private val T_ACCENT = Color(0xFF7CC4FF)

private data class Tv(val name: String, val host: String, val port: Int)

/** Bir dosyanın gönderim durumu. */
private data class Sending(val file: File, val sent: Long = 0, val status: String = "Bekliyor", val done: Boolean = false, val failed: Boolean = false)

fun isApk(f: File) = !f.isDirectory && f.extension.lowercase() == "apk"

@Composable
fun TvSendScreen(files: List<File>, onBack: () -> Unit) {
    val c = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    val tvs = remember { mutableStateListOf<Tv>() }
    var searching by remember { mutableStateOf(true) }
    var manualIp by remember { mutableStateOf("") }
    var jobs by remember { mutableStateOf<List<Sending>?>(null) }
    var target by remember { mutableStateOf<Tv?>(null) }

    DisposableEffect(Unit) {
        val stop = discoverTvs(c) { tv -> if (tvs.none { it.host == tv.host && it.port == tv.port }) tvs += tv }
        onDispose { stop(); view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) { delay(8000); searching = false }

    fun send(tv: Tv) {
        target = tv
        jobs = files.map { Sending(it) }
        view.keepScreenOn = true
        scope.launch {
            // Hepsi tek gönderim sayılır: TV bir kez sorar.
            val batch = Batch(java.util.UUID.randomUUID().toString(), files.size, files.sumOf { it.length() })
            var refused: String? = null
            files.forEachIndexed { i, f ->
                fun update(s: Sending) { jobs = jobs?.toMutableList()?.also { it[i] = s } }
                refused?.let { update(Sending(f, 0, it, done = true, failed = true)); return@forEachIndexed }
                update(Sending(f, status = if (i > 0 || TvTrust.get(c, tv) != null) "Gönderiliyor…" else "TV'de onay bekleniyor… (kumandayla Kabul et'e bas)"))
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        sendFile(c, tv, f, batch) { sent -> scope.launch(Dispatchers.Main) { update(Sending(f, sent, "Gönderiliyor")) } }
                    }
                }
                (result.exceptionOrNull() as? Refused)?.let { refused = it.message }
                update(
                    result.fold(
                        { Sending(f, f.length(), if (isApk(f)) "Gönderildi, TV'de kurulum açılıyor" else "Gönderildi, TV'de Gelen dosyalar'a kaydedildi", done = true) },
                        { Sending(f, 0, it.message ?: "Gönderilemedi", done = true, failed = true) }
                    )
                )
            }
            view.keepScreenOn = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹", fontSize = 28.sp, color = Color.White) }
        }
        Text("TV'ye gönder", Modifier.padding(horizontal = 24.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            if (files.size == 1) files[0].name else "${files.size} dosya",
            Modifier.padding(horizontal = 24.dp, vertical = 4.dp), fontSize = 13.sp, color = T_MUTED, maxLines = 2, overflow = TextOverflow.Ellipsis
        )

        val running = jobs
        if (running == null) {
            Text("Telefon ve TV aynı Wi-Fi'da olmalı, TV'de Prizma Home (eski adı BuGök) kurulu olmalı.",
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = T_MUTED)
            Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(22.dp)).background(T_CARD).padding(8.dp)) {
                tvs.forEach { tv ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { send(tv) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LineIcon(Line.TV, Color.White, 28.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(tv.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(tv.host, color = T_MUTED, fontSize = 12.sp)
                        }
                        Text("Gönder ›", color = T_ACCENT, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (tvs.isEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (searching) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = T_ACCENT)
                        Text(
                            if (searching) "TV aranıyor…" else "TV bulunamadı. TV'de Prizma Home'u bir kez aç, sonra tekrar dene.",
                            Modifier.padding(start = 12.dp), color = T_MUTED, fontSize = 14.sp
                        )
                    }
                }
            }
            Text("TV listede çıkmazsa IP adresini yaz (TV'de Ayarlar › Ağ bölümünde görünür):",
                Modifier.padding(horizontal = 24.dp, vertical = 4.dp), fontSize = 12.sp, color = T_MUTED)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    manualIp, { manualIp = it.trim() }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("192.168.1.20") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                TextButton(enabled = manualIp.isNotBlank(), onClick = {
                    val host = manualIp.substringBefore(":")
                    val port = manualIp.substringAfter(":", "").toIntOrNull() ?: TV_PORT
                    send(Tv("TV ($host)", host, port))
                }) { Text("Gönder") }
            }
        } else {
            Text("Hedef: ${target?.name}", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 13.sp, color = T_MUTED)
            running.forEach { s ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(T_CARD).padding(16.dp)) {
                    Text(s.file.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val total = s.file.length().coerceAtLeast(1)
                    if (!s.done && s.sent > 0) {
                        LinearProgressIndicator({ s.sent.toFloat() / total }, Modifier.fillMaxWidth().padding(top = 10.dp), color = T_ACCENT)
                        Text("${Formatter.formatShortFileSize(c, s.sent)} / ${Formatter.formatShortFileSize(c, total)}",
                            color = T_MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Text(
                        s.status, Modifier.padding(top = 6.dp), fontSize = 13.sp,
                        color = when { s.failed -> Color(0xFFFF8A80); s.done -> Color(0xFF5BD68A); else -> T_MUTED }
                    )
                }
            }
            if (running.all { it.done }) {
                Button(onClick = onBack, Modifier.padding(16.dp).fillMaxWidth()) { Text("Tamam") }
            }
        }
    }
}

/** Prizma Home kurulu TV'leri ağda arar; bulduğu her TV için [onFound] ana iş parçacığında çağrılır. Durdurmak için dönen fonksiyonu çağır. */
private fun discoverTvs(context: Context, onFound: (Tv) -> Unit): () -> Unit {
    val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    val main = Handler(Looper.getMainLooper())
    // Eski Android'lerde aynı anda tek çözümleme yapılabildiği için sırayla çözülür.
    val queue = ArrayDeque<NsdServiceInfo>()
    var resolving = false
    var stopped = false

    fun next() {
        if (stopped || resolving) return
        val info = queue.removeFirstOrNull() ?: return
        resolving = true
        @Suppress("DEPRECATION")
        nsd.resolveService(info, object : NsdManager.ResolveListener {
            override fun onResolveFailed(s: NsdServiceInfo, code: Int) { main.post { resolving = false; next() } }
            override fun onServiceResolved(s: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                val host = (if (Build.VERSION.SDK_INT >= 34) s.hostAddresses.firstOrNull() else s.host)?.hostAddress
                main.post {
                    resolving = false
                    if (host != null && !stopped) onFound(Tv(s.serviceName, host, s.port))
                    next()
                }
            }
        })
    }

    val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) {}
        override fun onDiscoveryStopped(type: String) {}
        override fun onStartDiscoveryFailed(type: String, code: Int) {}
        override fun onStopDiscoveryFailed(type: String, code: Int) {}
        override fun onServiceLost(info: NsdServiceInfo) {}
        override fun onServiceFound(info: NsdServiceInfo) { main.post { queue.addLast(info); next() } }
    }
    runCatching { nsd.discoverServices(TV_SERVICE, NsdManager.PROTOCOL_DNS_SD, listener) }
    return { stopped = true; runCatching { nsd.stopServiceDiscovery(listener) } }
}

/** Birlikte gönderilen dosyalar. */
private class Batch(val id: String, val count: Int, val total: Long)

/** TV'de "Reddet" denmesi: kalan dosyalar için yeniden sorulmaz. */
private class Refused(m: String) : IOException(m)

/** TV'de "Her zaman" denince verilen anahtar; adresle değil başlıkla gönderilir, TV adına göre saklanır. */
private object TvTrust {
    private fun prefs(c: Context) = c.getSharedPreferences("tv_guven", Context.MODE_PRIVATE)
    fun get(c: Context, tv: Tv): String? = prefs(c).getString(tv.name, null)
    /** İstekten önce anahtarı ekler. */
    fun ask(c: Context, tv: Tv, h: HttpURLConnection) { get(c, tv)?.let { h.setRequestProperty("X-Guven", it) } }
    /** Yanıttan sonra TV yeni anahtar verdiyse saklar. */
    fun keep(c: Context, tv: Tv, h: HttpURLConnection) { h.getHeaderField("X-Guven")?.let { prefs(c).edit().putString(tv.name, it).apply() } }
    fun forget(c: Context, tv: Tv) { prefs(c).edit().remove(tv.name).apply() }
}

/** Önce TV'ye teklif gönderir (TV ekranda onay sorar), kabul edilirse dosyayı yükler. */
private fun sendFile(context: Context, tv: Tv, file: File, batch: Batch, onProgress: (Long) -> Unit) {
    val base = "http://${if (tv.host.contains(':')) "[${tv.host}]" else tv.host}:${tv.port}"
    val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
    val from = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

    val offer = (URL("$base/offer?name=${enc(file.name)}&size=${file.length()}&from=${enc(from)}&guven=1" +
        if (batch.count > 1) "&toplu=${batch.id}&adet=${batch.count}&toplam=${batch.total}" else "").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 8000; readTimeout = 100_000; doOutput = true
        TvTrust.ask(context, tv, this)
        setFixedLengthStreamingMode(0)
    }
    val id = try {
        offer.outputStream.close()
        when (offer.responseCode) {
            200 -> { TvTrust.keep(context, tv, offer); offer.inputStream.bufferedReader().readText().trim() }
            403 -> { TvTrust.forget(context, tv); throw Refused("TV'de reddedildi ya da yanıt verilmedi") }
            409 -> throw IOException("TV şu an başka bir gönderimle meşgul")
            else -> throw IOException("TV yanıt vermedi (${offer.responseCode})")
        }
    } catch (e: java.net.ConnectException) {
        throw IOException("TV'ye bağlanılamadı. TV açık ve aynı Wi-Fi'da mı?")
    } finally { offer.disconnect() }

    val upload = (URL("$base/upload?id=${enc(id)}").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 8000; readTimeout = 60_000; doOutput = true
        setRequestProperty("Content-Type", "application/octet-stream")
        setFixedLengthStreamingMode(file.length())
    }
    try {
        upload.outputStream.use { out ->
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var sent = 0L
                var last = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    sent += n
                    if (sent - last > 512 * 1024 || sent == file.length()) { last = sent; onProgress(sent) }
                }
            }
        }
        if (upload.responseCode != 200) throw IOException("TV dosyayı alamadı (${upload.responseCode})")
    } finally { upload.disconnect() }
}


// =====================================================================
// TV'deki dosyalar: TV ekranda izin verince gelen dosyaları listeler, Download/TV klasörüne indirir.
// =====================================================================

private data class TvFile(val name: String, val size: Long, val time: Long)

@Composable
fun TvFilesScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    val tvs = remember { mutableStateListOf<Tv>() }
    var searching by remember { mutableStateOf(true) }
    var tv by remember { mutableStateOf<Tv?>(null) }
    var token by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<TvFile>>(emptyList()) }
    val progress = remember { mutableStateMapOf<String, String>() }

    DisposableEffect(Unit) {
        val stop = discoverTvs(c) { found -> if (tvs.none { it.host == found.host && it.port == found.port }) tvs += found }
        onDispose { stop(); view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) { delay(8000); searching = false }

    fun connect(target: Tv) {
        tv = target
        status = "TV'de onay bekleniyor… (kumandayla İzin ver'e bas)"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { requestBrowse(c, target) } }
            r.onSuccess { t ->
                token = t
                status = ""
                files = withContext(Dispatchers.IO) { runCatching { listTv(target, t) }.getOrDefault(emptyList()) }
                if (files.isEmpty()) status = "TV'de gelen dosya yok."
            }.onFailure { status = it.message ?: "Bağlanılamadı"; tv = null }
        }
    }

    fun download(f: TvFile) {
        val target = tv ?: return
        val t = token ?: return
        progress[f.name] = "İndiriliyor…"
        view.keepScreenOn = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    downloadTv(target, t, f) { got -> scope.launch(Dispatchers.Main) {
                        progress[f.name] = "${Formatter.formatShortFileSize(c, got)} / ${Formatter.formatShortFileSize(c, f.size)}"
                    } }
                }
            }
            progress[f.name] = r.fold({ "İndirildi: Download/TV/${it.name}" }, { it.message ?: "İndirilemedi" })
            view.keepScreenOn = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹", fontSize = 28.sp, color = Color.White) }
        }
        Text("TV'deki dosyalar", Modifier.padding(horizontal = 24.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            tv?.let { "Bağlı: ${it.name}" } ?: "Telefon ve TV aynı Wi-Fi'da olmalı. TV seçince TV ekranında izin sorulur.",
            Modifier.padding(horizontal = 24.dp, vertical = 6.dp), fontSize = 13.sp, color = T_MUTED,
        )
        if (status.isNotEmpty()) Text(status, Modifier.padding(horizontal = 24.dp, vertical = 4.dp), fontSize = 14.sp, color = T_ACCENT)
        if (token == null) {
            Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(22.dp)).background(T_CARD).padding(8.dp)) {
                tvs.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled = tv == null) { connect(t) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LineIcon(Line.TV, Color.White, 28.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(t.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(t.host, color = T_MUTED, fontSize = 12.sp)
                        }
                        Text("Bağlan ›", color = T_ACCENT, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (tvs.isEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (searching) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = T_ACCENT)
                        Text(
                            if (searching) "TV aranıyor…" else "TV bulunamadı. TV'de Prizma Home açık olmalı.",
                            Modifier.padding(start = 12.dp), color = T_MUTED, fontSize = 14.sp
                        )
                    }
                }
            }
        } else {
            files.forEach { f ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clip(RoundedCornerShape(18.dp)).background(T_CARD)
                        .clickable(enabled = progress[f.name] == null) { download(f) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(progress[f.name] ?: Formatter.formatShortFileSize(c, f.size), color = T_MUTED, fontSize = 12.sp)
                    }
                    if (progress[f.name] == null) Text("İndir", color = T_ACCENT, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun baseUrl(tv: Tv) = "http://${if (tv.host.contains(':')) "[${tv.host}]" else tv.host}:${tv.port}"

private fun requestBrowse(context: Context, tv: Tv): String {
    val from = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    val c = (URL("${baseUrl(tv)}/browse?from=${URLEncoder.encode(from, "UTF-8")}&guven=1").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 8000; readTimeout = 100_000; doOutput = true
        TvTrust.ask(context, tv, this)
        setFixedLengthStreamingMode(0)
    }
    try {
        c.outputStream.close()
        return when (c.responseCode) {
            200 -> { TvTrust.keep(context, tv, c); c.inputStream.bufferedReader().readText().trim() }
            403 -> { TvTrust.forget(context, tv); throw IOException("TV'de izin verilmedi") }
            409 -> throw IOException("TV şu an başka bir istekle meşgul")
            404 -> throw IOException("TV'deki Prizma Home'u güncelle (bu özellik yeni sürümde)")
            else -> throw IOException("TV yanıt vermedi (${c.responseCode})")
        }
    } catch (e: java.net.ConnectException) {
        throw IOException("TV'ye bağlanılamadı. TV açık ve aynı Wi-Fi'da mı?")
    } finally { c.disconnect() }
}

private fun listTv(tv: Tv, token: String): List<TvFile> {
    val c = URL("${baseUrl(tv)}/list?token=${URLEncoder.encode(token, "UTF-8")}").openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 20_000
    try {
        if (c.responseCode != 200) throw IOException("Liste alınamadı (${c.responseCode})")
        val a = org.json.JSONArray(c.inputStream.bufferedReader().readText())
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            TvFile(o.getString("name"), o.optLong("size"), o.optLong("time"))
        }
    } finally { c.disconnect() }
}

private fun downloadTv(tv: Tv, token: String, f: TvFile, onProgress: (Long) -> Unit): File {
    val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
    val c = URL("${baseUrl(tv)}/download?token=${enc(token)}&name=${enc(f.name)}").openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 60_000
    val dir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "TV").apply { mkdirs() }
    var target = File(dir, File(f.name).name)
    var i = 1
    while (target.exists()) {
        val base = f.name.substringBeforeLast('.')
        val ext = f.name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        target = File(dir, "$base ($i)$ext"); i++
    }
    try {
        if (c.responseCode != 200) throw IOException("İndirilemedi (${c.responseCode})")
        c.inputStream.use { input ->
            target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var got = 0L
                var last = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    got += n
                    if (got - last > 512 * 1024) { last = got; onProgress(got) }
                }
            }
        }
        return target
    } catch (e: IOException) {
        target.delete()
        throw e
    } finally { c.disconnect() }
}
