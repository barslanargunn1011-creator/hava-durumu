package com.barslan.notlar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.sp

/** Hazır not şablonu: listede görünen ad, not başlığı ve gövde metni. */
class NoteTemplate(val name: String, val title: String, val body: String)

val NOTE_TEMPLATES = listOf(
    NoteTemplate("Toplantı notu", "Toplantı notu", "Tarih: \nKatılımcılar: \n\n## Gündem\n• \n\n## Kararlar\n• \n\n## Yapılacaklar\n☐ "),
    NoteTemplate("Günlük", "Günlük", "Bugün nasıl geçti?\n\n## Bugün iyi giden\n• \n\n## Yarın yapacaklarım\n☐ "),
    NoteTemplate("Alışveriş listesi", "Alışveriş listesi", "☐ \n☐ \n☐ "),
    NoteTemplate("Proje planı", "Proje planı", "Hedef: \nSon tarih: \n\n## Adımlar\n1. \n2. \n3. "),
    NoteTemplate("Ders notu", "Ders notu", "Konu: \n\n## Önemli noktalar\n• \n\n## Sorular\n• ")
)

private val BOLD_RE = Regex("\\*\\*([^*\\n]+)\\*\\*")
private val ITALIC_RE = Regex("(?<!\\*)\\*([^*\\n]+)\\*(?!\\*)")
private val LINK_RE = Regex("\\[\\[([^\\[\\]\\n]+)\\]\\]")

/** Metindeki [[Not başlığı]] bağlantılarının başlıklarını döndürür. */
fun linkTitles(text: String): List<String> = LINK_RE.findAll(text).map { it.groupValues[1].trim() }.toList()

/** Seçili satırı başlık (# veya ##) yapar; zaten aynı başlıktaysa işareti kaldırır. */
fun headingLine(v: TextFieldValue, prefix: String): TextFieldValue {
    val text = v.text
    val cur = v.selection.start.coerceIn(0, text.length)
    val start = if (cur == 0) 0 else text.lastIndexOf('\n', cur - 1) + 1
    val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
    val line = text.substring(start, end)
    val old = listOf("## ", "# ").firstOrNull { line.startsWith(it) } ?: ""
    val next = if (old == prefix) "" else prefix
    val out = text.substring(0, start) + next + line.substring(old.length) + text.substring(end)
    return TextFieldValue(out, TextRange((cur - old.length + next.length).coerceIn(start, out.length)))
}

/** Seçili metni işaretle sarar (kalın için **, italik için *). Seçim yoksa işaret arasına imleç koyar. */
fun wrapSelection(v: TextFieldValue, mark: String): TextFieldValue {
    val s = v.selection.start.coerceIn(0, v.text.length)
    val e = v.selection.end.coerceIn(0, v.text.length)
    val lo = minOf(s, e)
    val hi = maxOf(s, e)
    val out = v.text.substring(0, lo) + mark + v.text.substring(lo, hi) + mark + v.text.substring(hi)
    return if (lo == hi) TextFieldValue(out, TextRange(lo + mark.length))
    else TextFieldValue(out, TextRange(lo + mark.length, hi + mark.length))
}

/** İmlecin olduğu yere metin ekler. */
fun insertAtCursor(v: TextFieldValue, t: String): TextFieldValue {
    val s = v.selection.start.coerceIn(0, v.text.length)
    val out = v.text.substring(0, s) + t + v.text.substring(s)
    return TextFieldValue(out, TextRange(s + t.length))
}

/** Başlık, kalın, italik, ayırıcı ve bağlantıları renklendirir. Metin uzunluğu değişmez, imleç konumu aynı kalır. */
fun styledNote(text: String, link: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    var pos = 0
    text.split('\n').forEach { line ->
        val end = pos + line.length
        when {
            line.startsWith("## ") -> addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp), pos, end)
            line.startsWith("# ") -> addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp), pos, end)
            line == "---" -> addStyle(SpanStyle(color = Color(0xFFB0ADA6)), pos, end)
        }
        pos = end + 1
    }
    BOLD_RE.findAll(text).forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1) }
    ITALIC_RE.findAll(text).forEach { addStyle(SpanStyle(fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1) }
    LINK_RE.findAll(text).forEach { addStyle(SpanStyle(color = link, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1) }
}

/** Düzenleyici gövdesine uygulanan görsel biçim; yalnızca gösterimi değiştirir. */
fun noteStyler(link: Color): VisualTransformation =
    VisualTransformation { t -> TransformedText(styledNote(t.text, link), OffsetMapping.Identity) }
