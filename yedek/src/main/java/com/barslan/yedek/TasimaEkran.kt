package com.barslan.yedek

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val STORE = "https://github.com/barslanargunn1011-creator/hava-durumu/releases/latest/download/burak-store.apk"
/** Verisi taşınmayan (tutmaya değer kaydı olmayan ya da yedek kapısı bulunmayan) ama yeni telefonda da istenecek uygulamalar. */
private val VERISIZ = listOf("com.barslan.belge" to "Belge", "com.barslan.muziktube" to "MüzikTube", "com.barslan.yansitma" to "Telefon Yansıtma", "com.barslan.sarj" to "Şarj Ekranı")
private fun ad(p: String) = (APPS + VERISIZ).firstOrNull { it.first == p }?.second ?: p
private fun kurulu(c: Context, p: String) = runCatching { c.packageManager.getPackageInfo(p, 0) }.isSuccess
private fun telefonAdi() = Build.MODEL ?: "Telefon"
private fun kimlik(c: Context) = c.getSharedPreferences("yedek", 0).let { p -> p.getString("kimlik", null) ?: Tasima.yeniKod().also { p.edit().putString("kimlik", it).apply() } }

/** Yeni telefon tarafı. Alınanlar uygulama kurulana kadar burada bekler; ekran kapansa da iş sürer. */
object Alici {
    private val is_ = MainScope()
    var durum by mutableStateOf<String?>(null); private set
    var oran by mutableFloatStateOf(0f); private set
    var hata by mutableStateOf<String?>(null)
    var tamam by mutableStateOf<List<String>>(emptyList()); private set
    var bekleyen by mutableStateOf<List<String>>(emptyList()); private set
    /** Eski telefonda olup burada kurulu olmayanlar. */
    var eksik by mutableStateOf<List<String>>(emptyList()); private set
    private fun kutu(c: Context) = File(c.filesDir, "tasima").apply { mkdirs() }
    private fun p(c: Context) = c.getSharedPreferences("tasima", 0)

    fun tazele(c: Context) {
        bekleyen = kutu(c).listFiles().orEmpty().filter { it.name.endsWith(".zip") }.map { it.name.removeSuffix(".zip") }
        eksik = p(c).getStringSet("hepsi", emptySet()).orEmpty().filter { !kurulu(c, it) }.sortedBy { ad(it) }
        tamam = p(c).getStringSet("tamam", emptySet()).orEmpty().toList()
    }

    fun al(c0: Context, h: Tasima.Hedef) { if (durum != null) return; val c = c0.applicationContext; durum = "Bağlanıyor…"; oran = 0f; hata = null
        is_.launch {
            val e = withContext(Dispatchers.IO) { runCatching { cek(c, h) }.exceptionOrNull() }
            // Yarıda kalsa da eksiksiz gelenler yerleştirilir; yeniden okutunca kalanlar tamamlanır
            withContext(Dispatchers.IO) { yerlestir(c) }
            durum = null; tazele(c); if (e != null) hata = (if (e is IOException) e.message?.takeIf { " " in it && !it.contains("ECONN") } else null) ?: "Bağlantı koptu. Aynı karekodu yeniden okut."
        }
    }

    private fun cek(c: Context, h: Tasima.Hedef) {
        Tasima.baglan(h).use { k ->
            val kim = try { k.yazi() } catch (e: java.io.EOFException) { throw IOException("Kod yanlış. Eski telefondaki karekodu yeniden okut.") }
            if (kim.substringBefore('\t') == kimlik(c)) throw IOException("Bu telefonun kendi karekodu. Öteki telefondakini okut.")
            val l = k.yazi().lines().map { it.split('\t') }.filter { it.size == 3 && Regex("com\\.barslan\\.[a-z]+").matches(it[0]) }
            p(c).edit().putStringSet("hepsi", l.map { it[0] }.toSet()).remove("tamam").apply()
            val v = l.filter { it[2] == "1" }
            v.forEachIndexed { i, (paket, isim) ->
                durum = "$isim alınıyor (${i + 1}/${v.size})"; oran = i.toFloat() / v.size
                k.yazi("al $paket"); if (k.yazi() != "var") return@forEachIndexed
                val ham = File(c.cacheDir, "gelen"); ham.outputStream().use { k.akisOku(it) }
                val y = File(kutu(c), "$paket.yeni"); y.outputStream().use { o -> Tasima.temizle(ham.inputStream(), o) }; ham.delete(); y.renameTo(File(kutu(c), "$paket.zip"))
            }
            oran = 1f; k.yazi("bitti"); runCatching { k.yazi() }
        }
    }

    /** Kurulu uygulamaların bekleyen verisini yerine koyar. */
    @Synchronized fun yerlestir(c: Context) {
        kutu(c).listFiles().orEmpty().filter { it.name.endsWith(".zip") }.forEach { f ->
            val paket = f.name.removeSuffix(".zip"); if (!Backup.supported(c, paket)) return@forEach
            val ok = runCatching {
                c.contentResolver.openOutputStream(Uri.parse("content://$paket.yedek/import.zip"), "wt")!!.use { o -> f.inputStream().use { it.copyTo(o) } }
                c.contentResolver.call(Uri.parse("content://$paket.yedek"), "restore", null, null)?.getBoolean("ok") == true
            }.getOrDefault(false)
            if (ok) { f.delete(); p(c).edit().putStringSet("tamam", p(c).getStringSet("tamam", emptySet()).orEmpty() + paket).apply() }
        }
    }
    fun dene(c0: Context) { val c = c0.applicationContext; tazele(c); if (durum == null && bekleyen.any { Backup.supported(c, it) }) { durum = "Veriler yerleştiriliyor…"; is_.launch { withContext(Dispatchers.IO) { yerlestir(c) }; durum = null; tazele(c) } } }
    fun sil(c: Context) { kutu(c).listFiles()?.forEach { it.delete() }; p(c).edit().clear().apply(); tazele(c) }
}

@Composable
fun TasimaEkrani(dark: Boolean, geri: () -> Unit) {
    val c = LocalContext.current; val v = LocalView.current
    val bg = if (dark) Color.Black else Color(0xFFF2F2F7); val card = if (dark) Color(0xFF1C1C1E) else Color.White; val ink = if (dark) Color.White else Color.Black; val muted = Color(0xFF8E8E93)
    var mod by remember { mutableIntStateOf(0) } // 1 eski, 2 yeni telefon
    BackHandler { if (mod == 0) geri() else mod = 0 }
    DisposableEffect(Unit) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } }
    val yasam = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(yasam) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { Alici.dene(c); if (mod == 0 && (Alici.durum != null || Alici.bekleyen.isNotEmpty())) mod = 2 } }; yasam.lifecycle.addObserver(o); onDispose { yasam.lifecycle.removeObserver(o) } }
    Column(Modifier.fillMaxSize().background(bg).systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ if (mod == 0) geri() else mod = 0 }) { Text("‹ Geri", fontSize = 17.sp) }
            Text(when (mod) { 1 -> "Eski telefon"; 2 -> "Yeni telefon"; else -> "Yeni telefona taşı" }, Modifier.padding(start = 4.dp), color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        when (mod) {
            0 -> {
                Section(card) {
                    ActionRow("↑", Green, "Bu eski telefonum", "Veriler buradan gidecek, burada hiçbir şey silinmez", true, ink, muted) { mod = 1 }
                    Hairline(muted)
                    ActionRow("↓", Blue, "Bu yeni telefonum", "Eski telefondaki karekodu okutacağım", true, ink, muted) { mod = 2 }
                }
                Not("İki telefon aynı Wi-Fi'da olmalı. Wi-Fi yoksa birinde internet paylaşımını aç, ötekini ona bağla. Veriler telefondan telefona şifreli geçer, internete çıkmaz.\n\nFotoğraf, SMS, arama kaydı ve rehber taşınmaz. Fotoğrafları Dosya Yöneticisi › Telefona gönder ile atabilirsin.", muted)
            }
            1 -> Eski(card, ink, muted)
            else -> Yeni(card, ink, muted)
        }
    }
}

@Composable
private fun Not(t: String, renk: Color) = Text(t, Modifier.padding(horizontal = 32.dp, vertical = 14.dp), color = renk, fontSize = 13.sp, lineHeight = 19.sp)

@Composable
private fun KareKutu(t: String, boy: Int) { val b = remember(t) { Kare.ciz(t) }; Image(b, "Karekod", Modifier.size(boy.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(6.dp), filterQuality = FilterQuality.None) }

@Composable
private fun Eski(card: Color, ink: Color, muted: Color) {
    val c = LocalContext.current; var s by remember { mutableStateOf<Tasima.Sunucu?>(null) }; var durum by remember { mutableStateOf("") }; var giden by remember { mutableStateOf("") }; var magaza by remember { mutableStateOf(false) }
    val adres by produceState(emptyList<String>()) { while (true) { value = withContext(Dispatchers.IO) { Tasima.adresler() }; delay(3000) } }
    val liste = remember { Backup.installed(c).filter { it.first != "com.barslan.anaekran" }.map { "${it.first}\t${it.second}\t${if (Backup.supported(c, it.first)) 1 else 0}" } + VERISIZ.filter { kurulu(c, it.first) }.map { "${it.first}\t${it.second}\t0" } }
    val el = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    DisposableEffect(Unit) {
        val x = Tasima.Sunucu(Tasima.yeniKod(), "${kimlik(c)}\t${telefonAdi()}", { liste }, { p -> c.contentResolver.openInputStream(Uri.parse("content://$p.yedek/export.zip")) }) { d, p -> el.post { durum = d; if (p.isNotEmpty()) giden = p } }
        s = x; onDispose { x.close() }
    }
    val x = s ?: return
    when (durum) {
        "bitti" -> { Section(card) { Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text("✓", color = Green, fontSize = 56.sp, fontWeight = FontWeight.Bold); Text("Veriler yeni telefona geçti", color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold) } }
            Not("Yeni telefonda uygulamaları açıp her şeyin yerinde olduğunu görmeden bu telefonu sıfırlama. Şifreler orada ana şifreni soracak.", muted) }
        "baglandi", "gidiyor" -> Section(card) { Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { Text(if (giden.isEmpty()) "Bağlandı" else "${ad(giden)} gönderiliyor", color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Ekranı kapatma, bu sayfada kal.", color = muted, fontSize = 13.sp) } }
        else -> {
            if (durum == "koptu") Not("Bağlantı koptu. Yeni telefonda karekodu yeniden okut.", Color(0xFFFF453A))
            if (kurulu(c, "com.barslan.sifre")) Not("Önce şunu kontrol et: Şifreler yeni telefonda ana şifreni sorar. Hatırlamıyorsan bu telefonu sıfırlama.", Color(0xFFFF9F0A))
            Head("1. Yeni telefona Yedekle'yi kur", muted)
            Section(card) { ActionRow("⬇", Blue, if (magaza) "Karekodu gizle" else "Burak Store karekodunu göster", "Yeni telefonun kamerasıyla okut, Store'dan Yedekle'yi yükle", true, ink, muted) { magaza = !magaza }
                if (magaza) Box(Modifier.fillMaxWidth().padding(bottom = 20.dp), contentAlignment = Alignment.Center) { KareKutu(STORE, 210) } }
            Head("2. Bu karekodu yeni telefondan okut", muted)
            Section(card) { Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (adres.isEmpty()) Text("Wi-Fi'ya bağlan ya da internet paylaşımını aç.", color = ink, fontSize = 16.sp)
                else { KareKutu(Tasima.yazi(Tasima.Hedef(adres, x.kapi, x.kod)), 250); Text("Yeni telefonda: Yedekle › Yeni telefona taşı › Bu yeni telefonum", color = muted, fontSize = 13.sp)
                    Text("Kamera okumazsa elle yaz:\n${adres[0]}${if (x.kapi == Tasima.KAPI) "" else ":${x.kapi}"} ${x.kod.chunked(4).joinToString(" ")}", color = muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace) } } }
            Not("${liste.size} uygulama hazır. Karekod bir kereliktir, bu sayfadan çıkınca geçersiz olur.", muted)
        }
    }
}

@Composable
private fun Yeni(card: Color, ink: Color, muted: Color) {
    val c = LocalContext.current; var tara by remember { mutableStateOf(false) }; var elle by remember { mutableStateOf("") }; var hedef by remember { mutableStateOf<Tasima.Hedef?>(null) }
    fun oku(t: String) { val h = Tasima.oku(t); if (h == null) Alici.hata = "Bu, taşıma karekodu değil. Eski telefonda Yedekle › Yeni telefona taşı ekranındaki ikinci karekodu okut." else { Alici.hata = null; hedef = h } }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) tara = true else Alici.hata = "Kamera izni verilmedi. Adresi elle de yazabilirsin." }
    if (tara) androidx.compose.ui.window.Dialog({ tara = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) { Tara({ tara = false }) { tara = false; oku(it) } }
    hedef?.let { h -> AlertDialog(onDismissRequest = { hedef = null }, title = { Text("Veriler alınsın mı?") }, text = { Text("Bu telefondaki uygulamaların şimdiki kayıtları, eski telefondakilerle değiştirilir. Eski telefonda bir şey değişmez.") }, confirmButton = { TextButton({ hedef = null; Alici.al(c, h) }) { Text("Al") } }, dismissButton = { TextButton({ hedef = null }) { Text("Vazgeç") } }) }
    Alici.hata?.let { Not(it, Color(0xFFFF453A)) }
    val d = Alici.durum
    if (d != null) { Section(card) { Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { Text(d, color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); LinearProgressIndicator({ Alici.oran }, Modifier.fillMaxWidth()); Text("Ekranı kapatma, bu sayfada kal.", color = muted, fontSize = 13.sp) } }; return }
    val al = Alici.tamam; val ek = Alici.eksik; val bek = Alici.bekleyen
    if (al.isNotEmpty() || ek.isNotEmpty() || bek.isNotEmpty()) {
        Section(card) { Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (ek.isEmpty()) "✓ Taşıma tamamlandı" else "${al.size} uygulamanın verisi yerleşti", color = if (ek.isEmpty()) Green else ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (al.isNotEmpty()) Text(al.map { ad(it) }.sorted().joinToString(", "), color = muted, fontSize = 14.sp, lineHeight = 20.sp)
        } }
        if (ek.isNotEmpty()) { Head("Kurulması gerekenler (${ek.size})", muted)
            Section(card) { Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(ek.joinToString(", ") { ad(it) }, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
                Text("Verileri geldi, uygulamalar kurulunca kendiliğinden yerleşir.", color = muted, fontSize = 13.sp)
                val store = kurulu(c, "com.barslan.magaza")
                Button({ runCatching { c.startActivity(if (store) Intent().setClassName("com.barslan.magaza", "com.barslan.magaza.MainActivity").putExtra("kur", ek.toTypedArray()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else Intent(Intent.ACTION_VIEW, Uri.parse(STORE))) } }, Modifier.fillMaxWidth()) { Text(if (store) "Hepsini Burak Store'dan kur" else "Önce Burak Store'u indir") }
            } } }
        val not = listOfNotNull(
            "Şifreler ilk açılışta ana şifreni sorar.".takeIf { "com.barslan.sifre" in al }, "Mektup'ta hesap şifresini bir kez yeniden gir.".takeIf { "com.barslan.eposta" in al }, "Ödemeler'deki kart numaralarını yeniden yaz; güvenlik için eski telefondan çıkmazlar.".takeIf { "com.barslan.abonelik" in al },
            "Uygulamalar izinleri yeniden sorar, ana ekran araçlarını da yeniden eklemen gerekir.")
        Not(not.joinToString("\n"), muted)
        if (ek.isEmpty() && bek.isEmpty()) TextButton({ Alici.sil(c) }, Modifier.padding(horizontal = 24.dp)) { Text("Listeyi temizle") }
    }
    if (bek.isEmpty() || ek.isEmpty()) {
        Head(if (al.isEmpty()) "Başla" else "Yeniden al", muted)
        Section(card) { ActionRow("▣", Blue, "Karekodu okut", "Eski telefonda: Yedekle › Yeni telefona taşı › Bu eski telefonum", true, ink, muted) { Alici.hata = null; if (c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) tara = true else izin.launch(Manifest.permission.CAMERA) }
            Hairline(muted)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(elle, { elle = it }, Modifier.fillMaxWidth(), label = { Text("Ya da adres ve kodu yaz") }, shape = RoundedCornerShape(16.dp)); if (elle.isNotBlank()) Button({ oku(elle) }) { Text("Bağlan") } } }
    }
}
