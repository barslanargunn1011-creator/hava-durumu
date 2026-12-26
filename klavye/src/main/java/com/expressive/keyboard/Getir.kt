package com.expressive.keyboard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kelimeleri başka yerden getirme: Gboard kişisel sözlüğü, WhatsApp sohbeti, kişi adları. Hepsi telefonda kalır. */
object Getir {
    /** Paylaş ekranından gelen dosya; Sözlük sayfası açılınca işlenir. */
    var bekleyen by mutableStateOf<Uri?>(null)

    private const val SINIR = 40_000_000

    data class Kayit(val kisa: String, val metin: String, val dil: String)

    sealed interface Icerik {
        class Gboard(val kayitlar: List<Kayit>) : Icerik
        /** Gönderen → mesajları. */
        class Sohbet(val kisiler: Map<String, List<String>>) : Icerik
        class Metin(val satirlar: List<String>) : Icerik
    }

    fun paylasilan(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND && intent?.action != Intent.ACTION_SEND_MULTIPLE) return
        @Suppress("DEPRECATION")
        val uri = if (intent.action == Intent.ACTION_SEND) intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        else intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.firstOrNull()
        intent.action = null // ekran dönünce ikinci kez işlenmesin
        if (uri?.scheme != "content") return
        bekleyen = uri
        AyarAc.sayfa = SettingsPage.MY_WORDS
    }

    private fun sinirli(s: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val b = ByteArray(65536)
        while (out.size() < SINIR) { val n = s.read(b); if (n < 0) break; out.write(b, 0, n) }
        return out.toByteArray()
    }

    /** Zip ise içindeki ilk .txt, değilse dosyanın kendisi. */
    internal fun metin(s: InputStream): String {
        val ham = sinirli(s)
        if (ham.size > 3 && ham[0] == 'P'.code.toByte() && ham[1] == 'K'.code.toByte()) {
            ZipInputStream(ham.inputStream()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (!e.isDirectory && e.name.endsWith(".txt", true)) return coz(sinirli(z))
                }
            }
            error("Zip içinde metin dosyası yok")
        }
        return coz(ham)
    }

    private fun coz(b: ByteArray): String = when {
        b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, Charsets.UTF_16LE)
        b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> String(b, Charsets.UTF_16BE)
        else -> String(b, Charsets.UTF_8)
    }.removePrefix("\uFEFF")

    private val SOHBET = Regex("""^[\u200e\u202a]*\[?\d{1,4}[./-]\d{1,2}[./-]\d{1,4},?\s+\d{1,2}[:.]\d{2}(?:[:.]\d{2})?(?:\s?[AaPp]\.?[Mm]\.?)?\]?(?:\s+-)?\s+[\u200e]?([^:]{1,60}):\s(.*)$""")
    private val YENI_SATIR = Regex("""^[\u200e\u202a]*\[?\d{1,4}[./-]\d{1,2}[./-]\d{1,4},?\s+\d{1,2}[:.]\d{2}""")
    private val BAGLANTI = Regex("""\S*(?:://|www\.|@)\S*""")

    internal fun coz(metin: String): Icerik {
        val satir = metin.split('\n').map { it.trimEnd('\r') }
        val sekmeli = satir.filter { !it.startsWith("#") && it.count { c -> c == '\t' } >= 2 }
        if (metin.startsWith("# Gboard") || (sekmeli.isNotEmpty() && sekmeli.size >= satir.count { it.isNotBlank() } * 0.8))
            return Icerik.Gboard(sekmeli.map { l -> l.split('\t').let { Kayit(it[0].trim(), it[1].trim(), it[2].trim()) } }.filter { it.metin.isNotEmpty() })
        val kisiler = LinkedHashMap<String, MutableList<String>>()
        var son: MutableList<String>? = null
        for (l in satir) {
            val m = SOHBET.find(l)
            when {
                m != null -> son = kisiler.getOrPut(m.groupValues[1].trim()) { ArrayList() }.also { it += m.groupValues[2] }
                YENI_SATIR.containsMatchIn(l) -> son = null // "… gruba katıldı" gibi sistem satırı
                else -> son?.add(l)
            }
        }
        if (kisiler.values.sumOf { it.size } >= 3) return Icerik.Sohbet(kisiler.mapValues { (_, v) -> v.map(::temiz).filter { it.isNotBlank() } })
        return Icerik.Metin(satir.map(::temiz).filter { it.isNotBlank() })
    }

    /** Medya, silinmiş mesaj ve bağlantılar öğrenilmez. */
    private fun temiz(s: String): String {
        val t = s.replace("\u200e", "").trim()
        val k = t.lowercase()
        if (t.startsWith("<") || "dahil edilmedi" in k || "mesaj silindi" in k || "mesajı sildiniz" in k || "mesajı siz sildiniz" in k || "omitted" in k) return ""
        return t.replace("<Bu mesaj düzenlendi>", "").replace(BAGLANTI, ". ")
    }

    /** Gboard kayıtları: kısayolu olan Kısayollar'a, tek kelimeler Sözlük'e, kalan ifadeler kelime çiftlerine. */
    fun gboard(context: Context, l: List<Kayit>): String {
        val kisa = l.filter { it.kisa.isNotEmpty() }
        val n = Kisayollar.topluEkle(context, kisa.associate { it.kisa to it.metin })
        var kelime = 0
        for ((ingilizce, grup) in l.filter { k -> k.metin.none { it.isWhitespace() } }.groupBy { it.dil.startsWith("en", true) })
            kelime += WordPredictorEngine.addMyWords(context, if (ingilizce) KeyboardLanguage.EN else KeyboardLanguage.TR, grup.joinToString("\n") { it.metin })
        val ifade = l.filter { k -> k.metin.any { it.isWhitespace() } }.flatMap { k -> List(3) { k.metin } }
        if (ifade.isNotEmpty()) WordPredictorEngine.metindenOgren(context, KeyboardLanguage.TR, ifade)
        return "Gboard’dan alındı: $kelime yeni kelime, $n kısayol"
    }

    fun ogren(context: Context, satirlar: List<String>): String {
        // satır başına bir kelimelik liste: doğrudan sözlüğe
        if (satirlar.isNotEmpty() && satirlar.count { it.trim().none { c -> c.isWhitespace() } } > satirlar.size * 0.9 && satirlar.distinct().size > satirlar.size * 0.9)
            return "Eklenen kelime: ${WordPredictorEngine.addMyWords(context, KeyboardLanguage.TR, satirlar.joinToString("\n"))}"
        val (k, c) = WordPredictorEngine.metindenOgren(context, KeyboardLanguage.TR, satirlar)
        return "Öğrenildi: $k kelime, $c kelime çifti"
    }

    fun kisiler(context: Context): String {
        val ad = LinkedHashSet<String>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY), null, null, null
        )?.use { c ->
            while (c.moveToNext() && ad.size < 5000) c.getString(0)?.split(' ', '-', '.', '/')?.forEach { w ->
                if (w.length in 3..20 && w[0].isUpperCase() && w.all { it.isLetter() }) ad += if (w.all { it.isUpperCase() }) w.take(1) + w.drop(1).replace('I', 'ı').replace('İ', 'i').lowercase() else w
            }
        }
        return "Eklenen ad: ${WordPredictorEngine.addMyWords(context, KeyboardLanguage.TR, ad.joinToString("\n"))}"
    }
}

@Composable
internal fun GetirBolumu(bitti: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sohbet by remember { mutableStateOf<Getir.Icerik.Sohbet?>(null) }

    fun calistir(is_: () -> String) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(is_) }
            Toast.makeText(context, r.getOrElse { "Alınamadı: ${it.message ?: "dosya okunamadı"}" }, Toast.LENGTH_LONG).show()
            bitti()
        }
    }
    fun al(uri: Uri) {
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { Getir.coz(context.contentResolver.openInputStream(uri)!!.use { Getir.metin(it) }) }
            }
            r.exceptionOrNull()?.let { android.util.Log.w("ExpressiveKeyboard", "getir", it) }
            when (val i = r.getOrNull()) {
                null -> Toast.makeText(context, "Alınamadı: ${r.exceptionOrNull()?.message ?: "dosya okunamadı"}", Toast.LENGTH_LONG).show()
                is Getir.Icerik.Gboard -> calistir { Getir.gboard(context, i.kayitlar) }
                is Getir.Icerik.Sohbet -> sohbet = i
                is Getir.Icerik.Metin -> calistir { Getir.ogren(context, i.satirlar) }
            }
        }
    }
    LaunchedEffect(Getir.bekleyen) {
        Getir.bekleyen?.let { Getir.bekleyen = null; al(it) }
    }
    val dosya = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> if (u != null) al(u) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) calistir { Getir.kisiler(context) }
        else Toast.makeText(context, "Kişiler izni verilmedi", Toast.LENGTH_SHORT).show()
    }
    SettingsSection("Kelimelerini getir") {
        ActionItem(
            Icons.Rounded.Keyboard, "Gboard’dan al",
            "Gboard → Ayarlar → Sözlük → Kişisel sözlük → dil → ⋮ → Dışa aktar → Klavye. Dosyayı kaydettiyseniz buraya dokunup seçin",
            onClick = { runCatching { dosya.launch(arrayOf("*/*")) } }
        )
        ActionItem(
            Icons.Rounded.Forum, "WhatsApp sohbetinden öğren",
            "Sohbet → ⋮ → Diğer → Sohbeti dışa aktar → Medyasız → Klavye. Yalnızca kendi mesajlarınızdan öğrenir, hepsi telefonda kalır",
            onClick = { runCatching { dosya.launch(arrayOf("*/*")) } }
        )
        ActionItem(
            Icons.Rounded.Contacts, "Kişi adlarını ekle", "Rehberdeki adlar önerilsin ve düzeltilmesin",
            onClick = {
                if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) calistir { Getir.kisiler(context) }
                else izin.launch(Manifest.permission.READ_CONTACTS)
            }
        )
    }
    sohbet?.let { s ->
        AlertDialog(
            onDismissRequest = { sohbet = null },
            title = { Text("Hangisi sensin?") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Yalnızca seçtiğin kişinin mesajlarından öğrenilir.")
                    s.kisiler.entries.sortedByDescending { it.value.size }.take(30).forEach { (ad, m) ->
                        OutlinedButton(onClick = { sohbet = null; calistir { Getir.ogren(context, m) } }, modifier = Modifier.fillMaxWidth()) { Text("$ad (${m.size})", maxLines = 1) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sohbet = null }) { Text("Vazgeç") } }
        )
    }
}
