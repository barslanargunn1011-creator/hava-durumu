package com.barslan.belge

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** PDF'in her sayfasının metni. Metni olmayan (taranmış) sayfalarda boş metin döner. */
fun pdfPageTexts(f: File): List<String> = runCatching {
    PDDocument.load(f).use { doc ->
        val stripper = PDFTextStripper()
        (1..doc.numberOfPages).map { p ->
            stripper.startPage = p
            stripper.endPage = p
            runCatching { stripper.getText(doc) }.getOrDefault("")
        }
    }
}.getOrDefault(emptyList())

/** Cihazda, sık geçen kelimelere göre cümle seçen çıkarımsal özet. Yapay zekâ değildir. */
fun extractiveSummary(text: String, count: Int = 5): String {
    val cumleler = text.split(Regex("(?<=[.!?])\\s+|\\n+")).map { it.trim() }.filter { it.length >= 20 }
    if (cumleler.isEmpty()) return ""
    if (cumleler.size <= count) return cumleler.joinToString("\n\n")
    val kelime = Regex("\\p{L}{3,}")
    val sayac = HashMap<String, Int>()
    cumleler.forEach { s -> kelime.findAll(s.lowercase()).forEach { m -> sayac.merge(m.value, 1) { a, b -> a + b } } }
    val secilen = cumleler.mapIndexed { i, s ->
        val kelimeler = kelime.findAll(s.lowercase()).map { it.value }.toList()
        val puan = if (kelimeler.isEmpty()) 0.0 else kelimeler.sumOf { sayac[it] ?: 0 }.toDouble() / kelimeler.size
        i to puan
    }.sortedByDescending { it.second }.take(count).map { it.first }.sorted()
    return secilen.joinToString("\n\n") { cumleler[it] }
}

/** Belge yorumu: hangi sayfaya yazıldığı (0 = belge geneli) ve metni. */
class BelgeYorum(val sayfa: Int, val metin: String, val zaman: Long)

/** Yorumlar uygulamanın kendi kayıtlarında tutulur; belgenin dosyasının içine yazılmaz. */
object Yorumlar {
    private const val TERCIH = "belge_yorum"

    fun oku(c: Context, f: File): MutableList<BelgeYorum> {
        val ham = c.getSharedPreferences(TERCIH, Context.MODE_PRIVATE).getString(f.absolutePath, null)
            ?: return mutableListOf()
        return runCatching {
            val dizi = JSONArray(ham)
            MutableList(dizi.length()) { i ->
                val o = dizi.getJSONObject(i)
                BelgeYorum(o.getInt("p"), o.getString("t"), o.getLong("z"))
            }
        }.getOrDefault(mutableListOf())
    }

    fun yaz(c: Context, f: File, liste: List<BelgeYorum>) {
        val dizi = JSONArray()
        liste.forEach { dizi.put(JSONObject().put("p", it.sayfa).put("t", it.metin).put("z", it.zaman)) }
        c.getSharedPreferences(TERCIH, Context.MODE_PRIVATE).edit().putString(f.absolutePath, dizi.toString()).apply()
    }
}

/** Word, Excel, PowerPoint ve metin dosyasını Google Docs/Sheets/Slides'ta açar. Orijinal dosya değişmez. */
fun editInDocs(c: Context, f: File) {
    val paket = when (f.extension.lowercase()) {
        "docx", "odt", "txt", "rtf", "md" -> "com.google.android.apps.docs.editors.docs"
        "xlsx", "xlsm", "csv", "tsv" -> "com.google.android.apps.docs.editors.sheets"
        "pptx" -> "com.google.android.apps.docs.editors.slides"
        else -> null
    }
    if (paket == null) {
        Toast.makeText(c, "Bu biçim Google'da düzenlenemiyor.", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(c, "com.barslan.belge.files", f)
        c.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(f)).setPackage(paket)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }.onFailure {
        Toast.makeText(c, "Google uygulaması yüklü değil ya da açılamadı.", Toast.LENGTH_SHORT).show()
    }
}

/** Aramayla eşleşen kısımları sarı zeminle işaretler. */
fun vurgula(metin: String, q: String): AnnotatedString = buildAnnotatedString {
    append(metin)
    if (q.isEmpty()) return@buildAnnotatedString
    var i = metin.indexOf(q, ignoreCase = true)
    while (i >= 0) {
        addStyle(SpanStyle(background = Color(0xFFFDD663), color = Color.Black), i, i + q.length)
        i = metin.indexOf(q, i + q.length, ignoreCase = true)
    }
}
