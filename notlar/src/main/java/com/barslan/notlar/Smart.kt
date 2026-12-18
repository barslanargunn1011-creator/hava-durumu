package com.barslan.notlar

import java.util.Locale
import kotlin.math.sqrt

/*
 * Telefonda, internete çıkmadan çalışan "akıllı" not araçları:
 * özet, yapılacak çıkarma, nota soru sorma ve zihin haritası.
 */

private val tr = Locale("tr", "TR")
private val STOP = setOf(
    "ve", "ile", "bir", "bu", "şu", "da", "de", "ki", "mi", "mı", "mu", "mü", "için", "gibi", "çok", "daha", "en", "ama", "fakat",
    "veya", "ya", "ne", "her", "olarak", "olan", "sonra", "önce", "kadar", "ben", "sen", "biz", "siz", "onlar", "var", "yok", "the",
    "and", "or", "of", "to", "in", "is", "diye", "ise", "hem", "bile", "çünkü", "nasıl", "neden", "nedir", "kim", "hangi", "mıydı", "miydi"
)

fun words(s: String): List<String> =
    Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase(tr)).map { it.value }.filter { it.length > 2 && it !in STOP }.toList()

fun sentences(text: String): List<String> =
    text.split(Regex("(?<=[.!?…])\\s+|\\n+")).map { it.trim().trimStart('-', '•', '*', '☐', '☑', ' ') }.filter { it.length > 3 }

/** Çıkarımsal özet: notta en sık geçen anlamlı kelimeleri taşıyan cümleler, nottaki sırasıyla. */
fun summarize(text: String, max: Int = 4): List<String> {
    val all = sentences(text)
    if (all.size <= max) return all
    val freq = words(text).groupingBy { it }.eachCount()
    return all.mapIndexed { i, s ->
        val w = words(s)
        val score = if (w.isEmpty()) 0.0 else w.sumOf { freq[it] ?: 0 }.toDouble() / sqrt(w.size.toDouble()) + if (i == 0) 0.6 else 0.0
        Triple(i, s, score)
    }.sortedByDescending { it.third }.take(max).sortedBy { it.first }.map { it.second }
}

private val TASK_HINTS = listOf(
    "yapılacak", "yapılması", "yap ", "alınacak", "satın al", "al ", "ara ", "aranacak", "gönder", "öde", "hazırla", "git ", "gidilecek",
    "kontrol et", "bitir", "unutma", "lazım", "gerek", "teslim", "randevu", "planla", "ayarla", "iptal et", "yenile", "götür", "getir", "yaz "
)
private val BULLET = Regex("^([-•*☐▢□]|\\d+[.)]|\\[ ?\\])\\s*")

/** Madde işaretli satırlar ve görev bildiren cümlelerden yapılacaklar listesi çıkarır. */
fun extractTodos(text: String): List<String> {
    val bullets = text.lines().map { it.trim() }.filter { BULLET.containsMatchIn(it) && !it.startsWith("☑") }.map { it.replace(BULLET, "") }
    val hinted = sentences(text).filter { s -> val l = " " + s.lowercase(tr) + " "; s.length < 140 && TASK_HINTS.any { l.contains(it) } }
    return (bullets + hinted).map { it.trim().trimEnd('.', '!', ' ') }.filter { it.length > 1 }.distinct().take(15)
}

/** Nota soru: sorudaki kelimelerle (Türkçe ekleri hesaba katarak) en çok örtüşen cümleler. */
fun answer(text: String, question: String): List<String> {
    val q = words(question)
    if (q.isEmpty()) return emptyList()
    fun near(a: String, b: String): Boolean { val n = minOf(5, a.length, b.length); return n >= 3 && a.take(n) == b.take(n) }
    return sentences(text).map { s -> s to words(s).count { w -> q.any { near(it, w) } } }
        .filter { it.second > 0 }.sortedByDescending { it.second }.take(3).map { it.first }
}

data class MindNode(val text: String, val children: List<MindNode> = emptyList())

private fun short(s: String) = if (s.length > 40) s.take(38).trimEnd() + "…" else s

/** Zihin haritası: başlık merkezde; paragraflar (ya da konu kümeleri) dallar, satır/cümleler yapraklar. */
fun mindMap(title: String, body: String): MindNode {
    val root = title.ifBlank { sentences(body).firstOrNull() ?: "Not" }
    val paras = body.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotBlank() }
    val branches = if (paras.size >= 2) paras.map { p ->
        val lines = p.lines().map { it.trim().replace(BULLET, "") }.filter { it.isNotBlank() }
        val rest = if (lines.size > 1) lines.drop(1) else sentences(p).drop(1)
        MindNode(short(lines.first()), rest.take(5).map { MindNode(short(it)) })
    } else {
        val lines = body.lines().map { it.trim().replace(BULLET, "") }.filter { it.isNotBlank() }
        val items = if (lines.size >= 3) lines else sentences(body)
        val size = maxOf(1, (items.size + 5) / 6)
        items.chunked(size).map { group ->
            if (group.size == 1) MindNode(short(group.first()))
            else {
                val f = words(group.joinToString(" ")).groupingBy { it }.eachCount()
                val key = f.maxByOrNull { it.value }?.key?.replaceFirstChar { it.titlecase(tr) } ?: group.first()
                MindNode(short(key), group.map { MindNode(short(it)) })
            }
        }
    }
    return MindNode(short(root), branches.take(8))
}
